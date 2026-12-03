use futures_util::StreamExt;
use serde::{Deserialize, Serialize};
use std::ffi::OsString;
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::time::Duration;
use tauri::{AppHandle, Emitter};
use tokio::io::AsyncWriteExt;
use url::Url;

const DEFAULT_GITHUB_REPO: &str = "MiguelNS101/SquadVault";
const MIN_VALID_EXE_BYTES: u64 = 500_000;

#[derive(Debug, Serialize, Clone)]
#[serde(rename_all = "camelCase")]
pub struct GitHubReleaseUpdate {
    pub current_version: String,
    pub latest_version: String,
    pub tag_name: String,
    pub title: String,
    pub release_notes: String,
    pub published_at: String,
    pub download_url: Option<String>,
    pub asset_name: Option<String>,
    pub release_page_url: String,
    pub asset_size_bytes: Option<u64>,
}

#[derive(Debug, Serialize, Clone)]
#[serde(rename_all = "camelCase")]
pub struct UpdateCheckResponse {
    pub status: String, // "update_available" | "up_to_date" | "error"
    pub current_version: String,
    pub latest_tag: Option<String>,
    pub update: Option<GitHubReleaseUpdate>,
    pub message: Option<String>,
}

#[derive(Debug, Serialize, Clone)]
#[serde(rename_all = "camelCase")]
pub struct UpdateProgressPayload {
    pub stage: String, // "downloading" | "verifying" | "applying"
    pub downloaded_bytes: u64,
    pub total_bytes: Option<u64>,
    pub percent: u8,
}

#[derive(Debug, Deserialize)]
struct GitHubAsset {
    name: String,
    browser_download_url: String,
    size: Option<u64>,
}

#[derive(Debug, Deserialize)]
struct GitHubReleaseApi {
    tag_name: Option<String>,
    name: Option<String>,
    body: Option<String>,
    html_url: Option<String>,
    published_at: Option<String>,
    assets: Option<Vec<GitHubAsset>>,
}

struct UpdaterLogger {
    file: Option<std::fs::File>,
}

impl UpdaterLogger {
    fn new(log_path: &Path) -> Self {
        let file = std::fs::OpenOptions::new()
            .create(true)
            .write(true)
            .truncate(true)
            .open(log_path)
            .ok();
        Self { file }
    }

    fn log(&mut self, msg: &str) {
        if let Some(ref mut f) = self.file {
            use std::io::Write;
            let secs = std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map(|d| d.as_secs())
                .unwrap_or(0);
            let _ = writeln!(f, "[{secs}] {msg}");
            let _ = f.flush();
        }
    }
}

fn strip_windows_verbatim_prefix(path: &Path) -> PathBuf {
    if let Some(s) = path.to_str() {
        if let Some(rest) = s.strip_prefix(r"\\?\UNC\") {
            return PathBuf::from(format!(r"\\{rest}"));
        }
        if let Some(rest) = s.strip_prefix(r"\\?\") {
            return PathBuf::from(rest);
        }
    }
    path.to_path_buf()
}

fn append_extension(path: &Path, suffix: &str) -> PathBuf {
    let mut os = path.as_os_str().to_os_string();
    os.push(suffix);
    PathBuf::from(os)
}

fn clear_readonly_if_needed(path: &Path) {
    if let Ok(meta) = std::fs::metadata(path) {
        let mut perms = meta.permissions();
        if perms.readonly() {
            perms.set_readonly(false);
            let _ = std::fs::set_permissions(path, perms);
        }
    }
}

fn relaunch_target(target: &Path, logger: &mut UpdaterLogger) {
    if !target.exists() {
        logger.log("Cannot relaunch: target executable does not exist.");
        return;
    }

    let target_dir = target.parent().unwrap_or_else(|| Path::new("."));
    let self_exe = std::env::current_exe()
        .ok()
        .map(|p| strip_windows_verbatim_prefix(&p));

    let mut cmd = std::process::Command::new(target);
    cmd.current_dir(target_dir)
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::null());

    if let Some(ref helper) = self_exe {
        if helper != target {
            cmd.arg("--cleanup-updater-file").arg(helper);
        }
    }

    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NEW_PROCESS_GROUP: u32 = 0x0000_0200;
        cmd.creation_flags(CREATE_NEW_PROCESS_GROUP);
    }

    match cmd.spawn() {
        Ok(child) => {
            logger.log(&format!("Relaunched target executable (pid={}).", child.id()));
        }
        Err(err) => {
            logger.log(&format!("Direct relaunch failed: {err}. Trying explorer.exe fallback."));
            #[cfg(target_os = "windows")]
            {
                let _ = std::process::Command::new("explorer.exe")
                    .arg(target)
                    .stdin(Stdio::null())
                    .stdout(Stdio::null())
                    .stderr(Stdio::null())
                    .spawn();
            }
        }
    }
}

fn run_native_apply_update(raw_target: PathBuf, raw_staged: PathBuf, old_pid: Option<u32>) {
    let log_path = std::env::temp_dir().join("squadvault-updater.log");
    let mut logger = UpdaterLogger::new(&log_path);

    let target = strip_windows_verbatim_prefix(&raw_target);
    let staged = strip_windows_verbatim_prefix(&raw_staged);
    let backup = append_extension(&target, ".bak");

    logger.log(&format!(
        "Native updater helper started. old_pid={old_pid:?} target={} staged={}",
        target.display(),
        staged.display()
    ));

    // Give the old process a brief head start to initiate exit.
    std::thread::sleep(Duration::from_millis(400));

    // Wait until Windows releases the executable image lock on target.
    for attempt in 0..60 {
        if !target.exists() {
            logger.log("Target no longer exists; proceeding to swap.");
            break;
        }
        match std::fs::OpenOptions::new().read(true).write(true).open(&target) {
            Ok(file) => {
                drop(file);
                logger.log(&format!("Target executable unlocked after {attempt} checks."));
                break;
            }
            Err(_) => {
                std::thread::sleep(Duration::from_millis(300));
            }
        }
    }

    // Extra settle delay for WebView2 child processes & antivirus scanners.
    std::thread::sleep(Duration::from_millis(450));

    let staged_len = std::fs::metadata(&staged).map(|m| m.len()).unwrap_or(0);
    if !staged.exists() || staged_len < MIN_VALID_EXE_BYTES {
        logger.log(&format!(
            "Staged executable missing or invalid (size={staged_len}). Relaunching existing target."
        ));
        relaunch_target(&target, &mut logger);
        return;
    }

    let mut swapped = false;
    for attempt in 0..30 {
        clear_readonly_if_needed(&target);
        clear_readonly_if_needed(&staged);

        // Move target -> backup only while target still exists so backup is never lost on retry.
        if target.exists() {
            if backup.exists() {
                clear_readonly_if_needed(&backup);
                let _ = std::fs::remove_file(&backup);
            }
            if let Err(err) = std::fs::rename(&target, &backup) {
                logger.log(&format!("Attempt {attempt}: rename target->backup failed: {err}"));
                std::thread::sleep(Duration::from_millis(400));
                continue;
            }
        }

        let moved_staged = match std::fs::rename(&staged, &target) {
            Ok(()) => true,
            Err(rename_err) => {
                logger.log(&format!(
                    "Attempt {attempt}: rename staged->target failed ({rename_err}), trying copy fallback."
                ));
                match std::fs::copy(&staged, &target) {
                    Ok(copied) if copied >= MIN_VALID_EXE_BYTES => {
                        let _ = std::fs::remove_file(&staged);
                        true
                    }
                    Ok(copied) => {
                        logger.log(&format!("Attempt {attempt}: copy produced too few bytes ({copied})."));
                        let _ = std::fs::remove_file(&target);
                        false
                    }
                    Err(copy_err) => {
                        logger.log(&format!("Attempt {attempt}: copy staged->target failed: {copy_err}"));
                        false
                    }
                }
            }
        };

        let target_len = std::fs::metadata(&target).map(|m| m.len()).unwrap_or(0);
        if moved_staged && target_len >= MIN_VALID_EXE_BYTES {
            swapped = true;
            logger.log(&format!(
                "Swap succeeded on attempt {attempt} (new size={target_len} bytes)."
            ));
            break;
        }

        std::thread::sleep(Duration::from_millis(400));
    }

    if swapped {
        let _ = std::fs::remove_file(&backup);
        let _ = std::fs::remove_file(&staged);
    } else {
        logger.log("All swap attempts failed; restoring backup if needed.");
        if backup.exists() && !target.exists() {
            let _ = std::fs::rename(&backup, &target);
        }
    }

    relaunch_target(&target, &mut logger);
}

/// If invoked with `--apply-portable-update`, executes the native Rust self-swap helper
/// and returns `true` so `main()` exits before initializing Tauri/WebView2.
pub fn maybe_run_cli_updater_helper() -> bool {
    let args: Vec<OsString> = std::env::args_os().collect();
    if !args.iter().any(|a| a == "--apply-portable-update") {
        return false;
    }

    let mut target: Option<PathBuf> = None;
    let mut staged: Option<PathBuf> = None;
    let mut old_pid: Option<u32> = None;

    let mut i = 1;
    while i < args.len() {
        if args[i] == "--target" && i + 1 < args.len() {
            target = Some(PathBuf::from(args[i + 1].as_os_str()));
            i += 2;
        } else if args[i] == "--staged" && i + 1 < args.len() {
            staged = Some(PathBuf::from(args[i + 1].as_os_str()));
            i += 2;
        } else if args[i] == "--old-pid" && i + 1 < args.len() {
            old_pid = args[i + 1].to_str().and_then(|s| s.parse::<u32>().ok());
            i += 2;
        } else {
            i += 1;
        }
    }

    if let (Some(target_path), Some(staged_path)) = (target, staged) {
        run_native_apply_update(target_path, staged_path, old_pid);
    }
    true
}

/// Cleans up temporary updater helper binaries, `.bak` backups, and leftover `.tmp` files
/// asynchronously after a fresh app launch.
pub fn spawn_startup_cleanup() {
    let args: Vec<OsString> = std::env::args_os().collect();
    let mut files_to_remove: Vec<PathBuf> = Vec::new();

    let mut i = 1;
    while i < args.len() {
        if args[i] == "--cleanup-updater-file" && i + 1 < args.len() {
            files_to_remove.push(PathBuf::from(args[i + 1].as_os_str()));
            i += 2;
        } else {
            i += 1;
        }
    }

    if let Ok(raw_exe) = std::env::current_exe() {
        let exe = strip_windows_verbatim_prefix(&raw_exe);
        files_to_remove.push(append_extension(&exe, ".bak"));
        if let Some(parent) = exe.parent() {
            files_to_remove.push(parent.join(".squadvault-update.exe.tmp"));
            if let Ok(entries) = std::fs::read_dir(parent) {
                for entry in entries.flatten() {
                    let path = entry.path();
                    if let Some(name) = path.file_name().and_then(|n| n.to_str()) {
                        if name.starts_with(".squadvault-update-") && name.ends_with(".exe.tmp") {
                            files_to_remove.push(path);
                        }
                    }
                }
            }
        }
    }

    let existing: Vec<PathBuf> = files_to_remove.into_iter().filter(|p| p.exists()).collect();
    if existing.is_empty() {
        return;
    }

    std::thread::spawn(move || {
        let mut pending = existing;
        std::thread::sleep(Duration::from_millis(800));
        for _ in 0..12 {
            pending.retain(|p| {
                if !p.exists() {
                    return false;
                }
                clear_readonly_if_needed(p);
                std::fs::remove_file(p).is_err()
            });
            if pending.is_empty() {
                break;
            }
            std::thread::sleep(Duration::from_millis(500));
        }
    });
}

pub fn normalize_version(raw: &str) -> String {
    let s = raw.trim();
    let s = s.strip_prefix('v').or_else(|| s.strip_prefix('V')).unwrap_or(s);
    let s = s.split('-').next().unwrap_or(s);
    let s = s.split('+').next().unwrap_or(s);
    s.trim().to_string()
}

pub fn compare_versions(remote: &str, local: &str) -> std::cmp::Ordering {
    let r_parts: Vec<u64> = normalize_version(remote)
        .split('.')
        .map(|p| p.parse::<u64>().unwrap_or(0))
        .collect();
    let l_parts: Vec<u64> = normalize_version(local)
        .split('.')
        .map(|p| p.parse::<u64>().unwrap_or(0))
        .collect();
    let max_len = r_parts.len().max(l_parts.len());
    for i in 0..max_len {
        let r = *r_parts.get(i).unwrap_or(&0);
        let l = *l_parts.get(i).unwrap_or(&0);
        if r != l {
            return r.cmp(&l);
        }
    }
    std::cmp::Ordering::Equal
}

fn pick_windows_portable_asset(assets: &[GitHubAsset]) -> Option<&GitHubAsset> {
    let exe_assets: Vec<&GitHubAsset> = assets
        .iter()
        .filter(|a| {
            a.name.to_ascii_lowercase().ends_with(".exe")
                && a.browser_download_url.starts_with("https://")
        })
        .collect();

    if let Some(best) = exe_assets
        .iter()
        .find(|a| a.name.to_ascii_lowercase().contains("portable"))
    {
        return Some(*best);
    }

    if let Some(best) = exe_assets.iter().find(|a| {
        let lower = a.name.to_ascii_lowercase();
        (lower.contains("windows") || lower.contains("win64"))
            && !lower.contains("setup")
            && !lower.contains("installer")
    }) {
        return Some(*best);
    }

    exe_assets
        .iter()
        .find(|a| {
            let lower = a.name.to_ascii_lowercase();
            !lower.contains("setup") && !lower.contains("installer")
        })
        .copied()
        .or_else(|| exe_assets.first().copied())
}

fn percent_decode(raw: &str) -> String {
    let bytes = raw.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            if let (Some(hi), Some(lo)) = (
                (bytes[i + 1] as char).to_digit(16),
                (bytes[i + 2] as char).to_digit(16),
            ) {
                out.push(((hi << 4) | lo) as u8);
                i += 3;
                continue;
            }
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

fn extract_tag_from_release_url(raw: &str) -> Option<String> {
    let marker = "/releases/tag/";
    let idx = raw.find(marker)?;
    let tail = &raw[idx + marker.len()..];
    let tag_part = tail
        .split(['?', '#'])
        .next()
        .unwrap_or("")
        .trim_matches('/');
    if tag_part.is_empty() {
        return None;
    }
    let decoded = percent_decode(tag_part).trim().to_string();
    if decoded.is_empty() {
        None
    } else {
        Some(decoded)
    }
}

fn parse_expanded_assets_html(html: &str, clean_repo: &str) -> Vec<GitHubAsset> {
    let expected_prefix = format!("/{}/releases/download/", clean_repo.to_ascii_lowercase());
    let expected_full = format!("https://github.com{expected_prefix}");
    let mut assets = Vec::new();
    let mut seen = std::collections::HashSet::new();

    let mut rest = html;
    while let Some(pos) = rest.find("href=") {
        let after = &rest[pos + 5..];
        let mut chars = after.chars();
        let Some(quote) = chars.next() else {
            break;
        };
        if quote != '"' && quote != '\'' {
            rest = after;
            continue;
        }
        let quoted_rest = chars.as_str();
        let Some(end) = quoted_rest.find(quote) else {
            break;
        };
        let href = quoted_rest[..end].trim();
        rest = &quoted_rest[end + 1..];

        let href_lower = href.to_ascii_lowercase();
        let full_url = if href_lower.starts_with(&expected_prefix) {
            format!("https://github.com{href}")
        } else if href_lower.starts_with(&expected_full) {
            href.to_string()
        } else {
            continue;
        };

        let clean_url = full_url.split(['?', '#']).next().unwrap_or(&full_url).to_string();
        if !seen.insert(clean_url.clone()) {
            continue;
        }
        let raw_name = clean_url.rsplit('/').next().unwrap_or("");
        let name = percent_decode(raw_name);
        if name.is_empty() {
            continue;
        }
        assets.push(GitHubAsset {
            name,
            browser_download_url: clean_url,
            size: None,
        });
    }

    assets
}

async fn resolve_latest_tag_via_web_redirect(
    user_agent: &str,
    clean_repo: &str,
) -> Option<String> {
    let no_redirect = reqwest::Client::builder()
        .timeout(Duration::from_secs(10))
        .redirect(reqwest::redirect::Policy::none())
        .user_agent(user_agent)
        .build()
        .ok()?;

    let url = format!("https://github.com/{clean_repo}/releases/latest");
    let resp = match no_redirect.head(&url).send().await {
        Ok(r) if r.status().as_u16() == 405 => no_redirect.get(&url).send().await.ok()?,
        Ok(r) => r,
        Err(_) => return None,
    };

    if resp.status().is_redirection() {
        if let Some(loc) = resp.headers().get(reqwest::header::LOCATION).and_then(|v| v.to_str().ok()) {
            return extract_tag_from_release_url(loc);
        }
    }
    None
}

async fn probe_asset_content_length(client: &reqwest::Client, url: &str) -> Option<(bool, Option<u64>)> {
    let resp = client
        .head(url)
        .timeout(Duration::from_secs(8))
        .send()
        .await
        .ok()?;
    if !resp.status().is_success() {
        return Some((false, None));
    }
    let len = resp
        .content_length()
        .or_else(|| {
            resp.headers()
                .get(reqwest::header::CONTENT_LENGTH)
                .and_then(|v| v.to_str().ok())
                .and_then(|s| s.parse::<u64>().ok())
        })
        .filter(|&n| n > 0);
    Some((true, len))
}

async fn resolve_release_via_web_fallback(
    client: &reqwest::Client,
    clean_repo: &str,
    tag_name: &str,
    latest_version: &str,
) -> GitHubReleaseApi {
    let mut picked_assets: Vec<GitHubAsset> = Vec::new();
    let expanded_url = format!("https://github.com/{clean_repo}/releases/expanded_assets/{tag_name}");
    if let Ok(resp) = client
        .get(&expanded_url)
        .header("Accept", "text/html")
        .send()
        .await
    {
        if resp.status().is_success() {
            if let Ok(html) = resp.text().await {
                picked_assets = parse_expanded_assets_html(&html, clean_repo);
            }
        }
    }

    if let Some(best) = pick_windows_portable_asset(&picked_assets) {
        let dl_url = best.browser_download_url.clone();
        let name = best.name.clone();
        let size = probe_asset_content_length(client, &dl_url)
            .await
            .and_then(|(_, len)| len);
        picked_assets = vec![GitHubAsset {
            name,
            browser_download_url: dl_url,
            size,
        }];
    } else {
        // Deterministic artifact filename fallback matching windows-build-release.yml
        let candidate_name = format!("SquadVault-Windows-Portable-v{latest_version}.exe");
        let candidate_url = format!(
            "https://github.com/{clean_repo}/releases/download/{tag_name}/{candidate_name}"
        );
        if let Some((true, len)) = probe_asset_content_length(client, &candidate_url).await {
            picked_assets = vec![GitHubAsset {
                name: candidate_name,
                browser_download_url: candidate_url,
                size: len,
            }];
        }
    }

    GitHubReleaseApi {
        tag_name: Some(tag_name.to_string()),
        name: Some(format!("SquadVault {tag_name}")),
        body: Some(
            "Nova versão disponível no GitHub com melhorias e correções. (Notas completas disponíveis na página da Release.)"
                .into(),
        ),
        html_url: Some(format!("https://github.com/{clean_repo}/releases/tag/{tag_name}")),
        published_at: None,
        assets: Some(picked_assets),
    }
}

#[tauri::command]
pub fn get_app_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

#[tauri::command]
pub async fn check_for_github_update(repo_slug: Option<String>) -> UpdateCheckResponse {
    let current = normalize_version(env!("CARGO_PKG_VERSION"));
    let clean_repo = repo_slug
        .unwrap_or_else(|| DEFAULT_GITHUB_REPO.to_string())
        .trim()
        .trim_start_matches("https://github.com/")
        .trim_matches('/')
        .to_string();

    if !clean_repo.contains('/') {
        return UpdateCheckResponse {
            status: "error".into(),
            current_version: current,
            latest_tag: None,
            update: None,
            message: Some("Repositório GitHub inválido.".into()),
        };
    }

    let user_agent = format!("SquadVault-Windows/{current}");
    let client = match reqwest::Client::builder()
        .timeout(Duration::from_secs(12))
        .user_agent(&user_agent)
        .build()
    {
        Ok(c) => c,
        Err(e) => {
            return UpdateCheckResponse {
                status: "error".into(),
                current_version: current,
                latest_tag: None,
                update: None,
                message: Some(format!("Erro HTTP: {e}")),
            }
        }
    };

    // 1. Zero-API-quota check via github.com/releases/latest 302 redirect.
    // Avoids GitHub's 60 req/hr per-IP unauthenticated REST API limit (common on CGNAT ISPs).
    let web_tag = resolve_latest_tag_via_web_redirect(&user_agent, &clean_repo).await;
    if let Some(ref tag_name) = web_tag {
        let latest_version = normalize_version(tag_name);
        if compare_versions(&latest_version, &current) != std::cmp::Ordering::Greater {
            return UpdateCheckResponse {
                status: "up_to_date".into(),
                current_version: current,
                latest_tag: Some(tag_name.clone()),
                update: None,
                message: None,
            };
        }
    }

    // 2. Fetch full release metadata from API when an update is available (or web redirect wasn't conclusive).
    let release_opt: Result<Option<GitHubReleaseApi>, String> = if let Some(ref tag_name) = web_tag
    {
        let tag_api_url = format!("https://api.github.com/repos/{clean_repo}/releases/tags/{tag_name}");
        match client
            .get(&tag_api_url)
            .header("Accept", "application/vnd.github+json")
            .send()
            .await
        {
            Ok(resp) if resp.status().as_u16() == 200 => match resp.json::<GitHubReleaseApi>().await {
                Ok(parsed) => Ok(Some(parsed)),
                Err(_) => {
                    let latest_ver = normalize_version(tag_name);
                    Ok(Some(
                        resolve_release_via_web_fallback(&client, &clean_repo, tag_name, &latest_ver).await,
                    ))
                }
            },
            // On 403/429 rate limit or any API failure, seamlessly resolve assets from github.com web endpoints.
            _ => {
                let latest_ver = normalize_version(tag_name);
                Ok(Some(
                    resolve_release_via_web_fallback(&client, &clean_repo, tag_name, &latest_ver).await,
                ))
            }
        }
    } else {
        let latest_url = format!("https://api.github.com/repos/{clean_repo}/releases/latest");
        match client
            .get(&latest_url)
            .header("Accept", "application/vnd.github+json")
            .send()
            .await
        {
            Ok(resp) if resp.status().as_u16() == 200 => resp
                .json::<GitHubReleaseApi>()
                .await
                .map(Some)
                .map_err(|e| format!("Resposta inválida do GitHub: {e}")),
            Ok(resp) if resp.status().as_u16() == 404 => {
                let list_url = format!("https://api.github.com/repos/{clean_repo}/releases?per_page=1");
                match client
                    .get(&list_url)
                    .header("Accept", "application/vnd.github+json")
                    .send()
                    .await
                {
                    Ok(r) if r.status().is_success() => r
                        .json::<Vec<GitHubReleaseApi>>()
                        .await
                        .map(|mut v| v.drain(..).next())
                        .map_err(|e| format!("Erro ao ler lista de releases: {e}")),
                    Ok(r) if r.status().as_u16() == 404 => Ok(None),
                    Ok(r) if r.status().as_u16() == 403 || r.status().as_u16() == 429 => Err(
                        "Limite temporário da API do GitHub atingido. Clique em Releases para baixar diretamente ou tente novamente em alguns minutos."
                            .into(),
                    ),
                    Ok(r) => Err(format!("Erro ao consultar releases (HTTP {}).", r.status().as_u16())),
                    Err(e) => Err(format!("Sem conexão com o GitHub: {e}")),
                }
            }
            Ok(resp) if resp.status().as_u16() == 403 || resp.status().as_u16() == 429 => Err(
                "Limite temporário da API do GitHub atingido. Clique em Releases para baixar diretamente ou tente novamente em alguns minutos."
                    .into(),
            ),
            Ok(resp) => Err(format!("Não foi possível consultar o GitHub (HTTP {}).", resp.status().as_u16())),
            Err(e) => Err(format!("Sem conexão com o GitHub: {e}")),
        }
    };

    let release = match release_opt {
        Ok(Some(r)) => r,
        Ok(None) => {
            return UpdateCheckResponse {
                status: "up_to_date".into(),
                current_version: current,
                latest_tag: None,
                update: None,
                message: None,
            }
        }
        Err(msg) => {
            return UpdateCheckResponse {
                status: "error".into(),
                current_version: current,
                latest_tag: None,
                update: None,
                message: Some(msg),
            }
        }
    };

    let tag_name = release.tag_name.unwrap_or_default().trim().to_string();
    if tag_name.is_empty() {
        return UpdateCheckResponse {
            status: "up_to_date".into(),
            current_version: current,
            latest_tag: None,
            update: None,
            message: None,
        };
    }

    let latest_version = normalize_version(&tag_name);
    let html_url = release
        .html_url
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(|| format!("https://github.com/{clean_repo}/releases"));
    let title = release
        .name
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(|| format!("SquadVault {tag_name}"));
    let body = release
        .body
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
        .unwrap_or_else(|| "Nova versão disponível no GitHub com melhorias e correções.".into());
    let published_at: String = release
        .published_at
        .unwrap_or_default()
        .chars()
        .take(10)
        .collect();

    let assets = release.assets.unwrap_or_default();
    let picked = pick_windows_portable_asset(&assets);

    if compare_versions(&latest_version, &current) == std::cmp::Ordering::Greater {
        UpdateCheckResponse {
            status: "update_available".into(),
            current_version: current.clone(),
            latest_tag: Some(tag_name.clone()),
            update: Some(GitHubReleaseUpdate {
                current_version: current,
                latest_version,
                tag_name,
                title,
                release_notes: body,
                published_at,
                download_url: picked.map(|a| a.browser_download_url.clone()),
                asset_name: picked.map(|a| a.name.clone()),
                release_page_url: html_url,
                asset_size_bytes: picked.and_then(|a| a.size),
            }),
            message: None,
        }
    } else {
        UpdateCheckResponse {
            status: "up_to_date".into(),
            current_version: current,
            latest_tag: Some(tag_name),
            update: None,
            message: None,
        }
    }
}

fn is_allowed_github_download_url(raw: &str) -> bool {
    let Ok(parsed) = Url::parse(raw.trim()) else {
        return false;
    };
    if parsed.scheme() != "https" {
        return false;
    }
    let host = parsed.host_str().unwrap_or("").to_ascii_lowercase();
    host == "github.com"
        || host == "objects.githubusercontent.com"
        || host == "release-assets.githubusercontent.com"
        || host == "github-releases.githubusercontent.com"
}

#[cfg(any(target_os = "windows", test))]
fn escape_ps_single_quoted(path: &str) -> String {
    path.replace('\'', "''")
}

#[cfg(any(target_os = "windows", test))]
fn encode_powershell_utf16le_base64(script: &str) -> String {
    const TABLE: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    let mut bytes = Vec::with_capacity(script.len() * 2);
    for unit in script.encode_utf16() {
        let le = unit.to_le_bytes();
        bytes.push(le[0]);
        bytes.push(le[1]);
    }
    let mut out = String::with_capacity((bytes.len() + 2) / 3 * 4);
    let mut chunks = bytes.chunks_exact(3);
    for chunk in &mut chunks {
        let n = ((chunk[0] as u32) << 16) | ((chunk[1] as u32) << 8) | (chunk[2] as u32);
        out.push(TABLE[((n >> 18) & 0x3F) as usize] as char);
        out.push(TABLE[((n >> 12) & 0x3F) as usize] as char);
        out.push(TABLE[((n >> 6) & 0x3F) as usize] as char);
        out.push(TABLE[(n & 0x3F) as usize] as char);
    }
    let rem = chunks.remainder();
    match rem.len() {
        1 => {
            let n = (rem[0] as u32) << 16;
            out.push(TABLE[((n >> 18) & 0x3F) as usize] as char);
            out.push(TABLE[((n >> 12) & 0x3F) as usize] as char);
            out.push('=');
            out.push('=');
        }
        2 => {
            let n = ((rem[0] as u32) << 16) | ((rem[1] as u32) << 8);
            out.push(TABLE[((n >> 18) & 0x3F) as usize] as char);
            out.push(TABLE[((n >> 12) & 0x3F) as usize] as char);
            out.push(TABLE[((n >> 6) & 0x3F) as usize] as char);
            out.push('=');
        }
        _ => {}
    }
    out
}

#[cfg(target_os = "windows")]
fn resolve_powershell_exe() -> PathBuf {
    if let Ok(root) = std::env::var("SystemRoot") {
        let full = PathBuf::from(root)
            .join("System32")
            .join("WindowsPowerShell")
            .join("v1.0")
            .join("powershell.exe");
        if full.exists() {
            return full;
        }
    }
    PathBuf::from("powershell.exe")
}

#[cfg(target_os = "windows")]
fn spawn_windows_updater(current_exe: &Path, final_staged: &Path, pid: u32) -> Result<(), String> {
    use std::os::windows::process::CommandExt;

    const CREATE_NO_WINDOW: u32 = 0x0800_0000;
    const CREATE_NEW_PROCESS_GROUP: u32 = 0x0000_0200;

    let temp_dir = std::env::temp_dir();

    // Primary strategy: copy the current native Rust executable into %TEMP% and run it in
    // `--apply-portable-update` mode. This avoids PowerShell ExecutionPolicy, UTF-8/ANSI
    // codepage issues on accented paths (e.g. "Área de Trabalho"), and .ps1 AV blocks.
    let helper_exe = temp_dir.join(format!("squadvault-updater-helper-{pid}.exe"));
    let native_err = match std::fs::copy(current_exe, &helper_exe) {
        Ok(_) => {
            match std::process::Command::new(&helper_exe)
                .arg("--apply-portable-update")
                .arg("--old-pid")
                .arg(pid.to_string())
                .arg("--target")
                .arg(current_exe)
                .arg("--staged")
                .arg(final_staged)
                .current_dir(&temp_dir)
                .stdin(Stdio::null())
                .stdout(Stdio::null())
                .stderr(Stdio::null())
                .creation_flags(CREATE_NEW_PROCESS_GROUP)
                .spawn()
            {
                Ok(_) => return Ok(()),
                Err(e) => {
                    let _ = std::fs::remove_file(&helper_exe);
                    format!("Falha ao iniciar helper nativo: {e}")
                }
            }
        }
        Err(e) => format!("Falha ao preparar helper nativo: {e}"),
    };

    // Fallback strategy: PowerShell with UTF-16LE Base64 -EncodedCommand (handles all Unicode
    // paths natively and bypasses .ps1 ExecutionPolicy without dropping a script file).
    let target_str = current_exe.to_string_lossy().to_string();
    let target_dir_str = current_exe
        .parent()
        .map(|p| p.to_string_lossy().to_string())
        .unwrap_or_else(|| ".".into());
    let staged_str = final_staged.to_string_lossy().to_string();
    let backup_str = append_extension(current_exe, ".bak").to_string_lossy().to_string();
    let log_str = temp_dir.join("squadvault-updater.log").to_string_lossy().to_string();

    let ps_script = format!(
        r#"$ErrorActionPreference = 'Stop'
$oldPid = {pid}
$target = '{target}'
$targetDir = '{target_dir}'
$staged = '{staged}'
$backup = '{backup}'
$logFile = '{log_file}'

function Write-Log([string]$msg) {{
    try {{
        $ts = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')
        Add-Content -LiteralPath $logFile -Value "[$ts] [ps-fallback] $msg" -Encoding UTF8 -ErrorAction SilentlyContinue
    }} catch {{}}
}}

Write-Log "Start pid=$oldPid target=$target staged=$staged"

for ($i = 0; $i -lt 100; $i++) {{
    if (-not (Get-Process -Id $oldPid -ErrorAction SilentlyContinue)) {{ break }}
    Start-Sleep -Milliseconds 300
}}
Start-Sleep -Milliseconds 600

$swapped = $false
for ($attempt = 0; $attempt -lt 30; $attempt++) {{
    try {{
        if (Test-Path -LiteralPath $target) {{
            if (Test-Path -LiteralPath $backup) {{
                Remove-Item -LiteralPath $backup -Force -ErrorAction SilentlyContinue
            }}
            Move-Item -LiteralPath $target -Destination $backup -Force
        }}
        try {{
            Move-Item -LiteralPath $staged -Destination $target -Force
        }} catch {{
            Copy-Item -LiteralPath $staged -Destination $target -Force
            Remove-Item -LiteralPath $staged -Force -ErrorAction SilentlyContinue
        }}
        if ((Test-Path -LiteralPath $target) -and ((Get-Item -LiteralPath $target).Length -ge {min_bytes})) {{
            $swapped = $true
            break
        }}
    }} catch {{
        Write-Log "Attempt $attempt failed: $($_.Exception.Message)"
        Start-Sleep -Milliseconds 400
    }}
}}

if ($swapped) {{
    Write-Log "Swap succeeded"
    if (Test-Path -LiteralPath $backup) {{ Remove-Item -LiteralPath $backup -Force -ErrorAction SilentlyContinue }}
    if (Test-Path -LiteralPath $staged) {{ Remove-Item -LiteralPath $staged -Force -ErrorAction SilentlyContinue }}
    try {{
        Start-Process -FilePath $target -WorkingDirectory $targetDir
    }} catch {{
        Write-Log "Start-Process failed: $($_.Exception.Message)"
        Start-Process -FilePath 'explorer.exe' -ArgumentList $target -ErrorAction SilentlyContinue
    }}
}} else {{
    Write-Log "Swap failed; restoring backup"
    if ((Test-Path -LiteralPath $backup) -and (-not (Test-Path -LiteralPath $target))) {{
        Move-Item -LiteralPath $backup -Destination $target -Force -ErrorAction SilentlyContinue
    }}
    if (Test-Path -LiteralPath $target) {{
        Start-Process -FilePath $target -WorkingDirectory $targetDir -ErrorAction SilentlyContinue
    }}
}}
"#,
        pid = pid,
        target = escape_ps_single_quoted(&target_str),
        target_dir = escape_ps_single_quoted(&target_dir_str),
        staged = escape_ps_single_quoted(&staged_str),
        backup = escape_ps_single_quoted(&backup_str),
        log_file = escape_ps_single_quoted(&log_str),
        min_bytes = MIN_VALID_EXE_BYTES,
    );

    let encoded = encode_powershell_utf16le_base64(&ps_script);
    std::process::Command::new(resolve_powershell_exe())
        .args([
            "-NoProfile",
            "-NonInteractive",
            "-WindowStyle",
            "Hidden",
            "-EncodedCommand",
            &encoded,
        ])
        .current_dir(&temp_dir)
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::null())
        .creation_flags(CREATE_NO_WINDOW | CREATE_NEW_PROCESS_GROUP)
        .spawn()
        .map_err(|ps_err| {
            format!("Erro ao iniciar atualizador automático ({native_err}; fallback PowerShell: {ps_err})")
        })?;

    Ok(())
}

#[tauri::command]
pub async fn download_and_apply_portable_update(
    app: AppHandle,
    download_url: String,
) -> Result<(), String> {
    if !is_allowed_github_download_url(&download_url) {
        return Err("URL de download fora dos domínios oficiais do GitHub.".into());
    }

    let raw_current_exe = std::env::current_exe()
        .map_err(|e| format!("Não foi possível localizar o executável atual: {e}"))?;
    let current_exe = strip_windows_verbatim_prefix(&raw_current_exe);

    let parent_dir = current_exe
        .parent()
        .map(PathBuf::from)
        .ok_or_else(|| "Não foi possível identificar a pasta do executável atual.".to_string())?;

    let pid = std::process::id();
    let preferred_staged = parent_dir.join(".squadvault-update.exe.tmp");
    let alt_staged = parent_dir.join(format!(".squadvault-update-{pid}.exe.tmp"));

    let final_staged = if tokio::fs::File::create(&preferred_staged).await.is_ok() {
        preferred_staged
    } else if tokio::fs::File::create(&alt_staged).await.is_ok() {
        alt_staged
    } else {
        return Err(
            "Sem permissão de escrita na pasta do SquadVault. Mova o aplicativo para outra pasta (ex: Documentos ou Área de Trabalho) ou baixe a atualização manualmente pelo GitHub."
                .into(),
        );
    };

    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(300))
        .user_agent(format!("SquadVault-Windows/{}", env!("CARGO_PKG_VERSION")))
        .build()
        .map_err(|e| format!("Erro ao inicializar download: {e}"))?;

    let resp = client
        .get(download_url.trim())
        .send()
        .await
        .map_err(|e| {
            let _ = std::fs::remove_file(&final_staged);
            format!("Falha ao baixar atualização: {e}")
        })?;

    if !resp.status().is_success() {
        let _ = tokio::fs::remove_file(&final_staged).await;
        return Err(format!(
            "GitHub retornou HTTP {} ao baixar o executável.",
            resp.status().as_u16()
        ));
    }

    let total_bytes = resp.content_length();
    let mut file = tokio::fs::File::create(&final_staged)
        .await
        .map_err(|e| format!("Não foi possível gravar arquivo temporário: {e}"))?;

    let mut stream = resp.bytes_stream();
    let mut downloaded: u64 = 0;
    let mut header_bytes: [u8; 2] = [0, 0];
    let mut header_filled: usize = 0;
    let mut last_emitted_pct: u8 = 255;

    while let Some(chunk_res) = stream.next().await {
        let chunk = match chunk_res {
            Ok(c) => c,
            Err(e) => {
                drop(file);
                let _ = tokio::fs::remove_file(&final_staged).await;
                return Err(format!("Erro durante o download: {e}"));
            }
        };
        if header_filled < 2 {
            for &b in chunk.iter().take(2 - header_filled) {
                header_bytes[header_filled] = b;
                header_filled += 1;
            }
        }
        if let Err(e) = file.write_all(&chunk).await {
            drop(file);
            let _ = tokio::fs::remove_file(&final_staged).await;
            return Err(format!("Erro ao salvar atualização no disco: {e}"));
        }
        downloaded += chunk.len() as u64;

        let pct = match total_bytes {
            Some(total) if total > 0 => ((downloaded.saturating_mul(100)) / total).min(100) as u8,
            _ => 0,
        };
        if pct != last_emitted_pct {
            last_emitted_pct = pct;
            let _ = app.emit(
                "portable-update-progress",
                UpdateProgressPayload {
                    stage: "downloading".into(),
                    downloaded_bytes: downloaded,
                    total_bytes,
                    percent: pct,
                },
            );
        }
    }

    if let Err(e) = file.flush().await {
        drop(file);
        let _ = tokio::fs::remove_file(&final_staged).await;
        return Err(format!("Erro ao finalizar gravação: {e}"));
    }
    let _ = file.sync_all().await;
    drop(file);

    let _ = app.emit(
        "portable-update-progress",
        UpdateProgressPayload {
            stage: "verifying".into(),
            downloaded_bytes: downloaded,
            total_bytes,
            percent: 100,
        },
    );

    if downloaded < MIN_VALID_EXE_BYTES || header_bytes != *b"MZ" {
        let _ = tokio::fs::remove_file(&final_staged).await;
        return Err(
            "Arquivo baixado não é um executável Windows válido. Atualização cancelada.".into(),
        );
    }

    let _ = app.emit(
        "portable-update-progress",
        UpdateProgressPayload {
            stage: "applying".into(),
            downloaded_bytes: downloaded,
            total_bytes,
            percent: 100,
        },
    );

    #[cfg(target_os = "windows")]
    {
        use tauri::Manager;

        if let Err(err) = spawn_windows_updater(&current_exe, &final_staged, pid) {
            let _ = tokio::fs::remove_file(&final_staged).await;
            return Err(err);
        }

        if let Some(behavior) = app.try_state::<crate::AppBehaviorState>() {
            behavior
                .close_to_tray
                .store(false, std::sync::atomic::Ordering::Relaxed);
        }

        let app_for_exit = app.clone();
        tauri::async_runtime::spawn(async move {
            tokio::time::sleep(Duration::from_millis(200)).await;
            app_for_exit.exit(0);
            // Hard fallback in case WebView2 / tray shutdown hangs holding a lock on the exe.
            tokio::time::sleep(Duration::from_millis(2500)).await;
            std::process::exit(0);
        });

        Ok(())
    }

    #[cfg(not(target_os = "windows"))]
    {
        let _ = tokio::fs::remove_file(&final_staged).await;
        Err("Auto-atualização portátil suportada apenas no Windows.".into())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn encodes_utf16le_base64_for_powershell() {
        assert_eq!(encode_powershell_utf16le_base64("A"), "QQA=");
        assert_eq!(encode_powershell_utf16le_base64("AB"), "QQBCAA==");
        assert_eq!(
            encode_powershell_utf16le_base64("Área"),
            "wQByAGUAYQA="
        );
    }

    #[test]
    fn strips_windows_verbatim_prefixes() {
        assert_eq!(
            strip_windows_verbatim_prefix(Path::new(r"\\?\C:\Users\João\SquadVault.exe")),
            PathBuf::from(r"C:\Users\João\SquadVault.exe")
        );
        assert_eq!(
            strip_windows_verbatim_prefix(Path::new(r"\\?\UNC\server\share\SquadVault.exe")),
            PathBuf::from(r"\\server\share\SquadVault.exe")
        );
    }

    #[test]
    fn compares_semantic_versions() {
        assert_eq!(compare_versions("v1.0.2", "1.0.1"), std::cmp::Ordering::Greater);
        assert_eq!(compare_versions("1.0.2", "v1.0.2"), std::cmp::Ordering::Equal);
        assert_eq!(compare_versions("1.0.1", "1.0.2"), std::cmp::Ordering::Less);
    }

    #[test]
    fn extracts_tag_from_github_release_redirect_url() {
        assert_eq!(
            extract_tag_from_release_url("https://github.com/MiguelNS101/SquadVault/releases/tag/v0.1.5"),
            Some("v0.1.5".into())
        );
        assert_eq!(
            extract_tag_from_release_url("/MiguelNS101/SquadVault/releases/tag/v0.2.0?utm=1#top"),
            Some("v0.2.0".into())
        );
        assert_eq!(
            extract_tag_from_release_url("https://github.com/MiguelNS101/SquadVault/releases"),
            None
        );
    }

    #[test]
    fn parses_expanded_assets_html_and_picks_portable_exe() {
        let html = r#"
          <a href="/MiguelNS101/SquadVault/releases/download/v0.1.5/SquadVault-v0.1.5.apk" rel="nofollow">
          <a href="/MiguelNS101/SquadVault/releases/download/v0.1.5/SquadVault-Windows-Portable-v0.1.5.exe" rel="nofollow">
          <a href="/other/repo/releases/download/v9.9.9/evil.exe">
        "#;
        let assets = parse_expanded_assets_html(html, "miguelns101/squadvault");
        assert_eq!(assets.len(), 2);
        let picked = pick_windows_portable_asset(&assets).expect("should pick portable exe");
        assert_eq!(picked.name, "SquadVault-Windows-Portable-v0.1.5.exe");
        assert_eq!(
            picked.browser_download_url,
            "https://github.com/MiguelNS101/SquadVault/releases/download/v0.1.5/SquadVault-Windows-Portable-v0.1.5.exe"
        );
    }
}
