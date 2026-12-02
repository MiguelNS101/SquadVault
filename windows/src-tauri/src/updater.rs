use futures_util::StreamExt;
use serde::{Deserialize, Serialize};
use std::path::PathBuf;
use std::time::Duration;
use tauri::{AppHandle, Emitter};
use tokio::io::AsyncWriteExt;
use url::Url;

const DEFAULT_GITHUB_REPO: &str = "MiguelNS101/SquadVault";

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

    if let Some(best) = exe_assets.iter().find(|a| {
        let lower = a.name.to_ascii_lowercase();
        lower.contains("portable") || lower.contains("windows") || lower.contains("win64")
    }) {
        return Some(*best);
    }

    exe_assets.into_iter().next()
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

    let client = match reqwest::Client::builder()
        .timeout(Duration::from_secs(12))
        .user_agent(format!("SquadVault-Windows/{current}"))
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

    let latest_url = format!("https://api.github.com/repos/{clean_repo}/releases/latest");
    let release_opt: Result<Option<GitHubReleaseApi>, String> = match client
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
                Ok(r) => Err(format!("Erro ao consultar releases (HTTP {}).", r.status().as_u16())),
                Err(e) => Err(format!("Sem conexão com o GitHub: {e}")),
            }
        }
        Ok(resp) if resp.status().as_u16() == 403 => {
            Err("Limite temporário da API do GitHub atingido. Tente novamente em alguns minutos.".into())
        }
        Ok(resp) => Err(format!("Não foi possível consultar o GitHub (HTTP {}).", resp.status().as_u16())),
        Err(e) => Err(format!("Sem conexão com o GitHub: {e}")),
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

fn escape_ps_single_quoted(path: &str) -> String {
    path.replace('\'', "''")
}

#[tauri::command]
pub async fn download_and_apply_portable_update(
    app: AppHandle,
    download_url: String,
) -> Result<(), String> {
    if !is_allowed_github_download_url(&download_url) {
        return Err("URL de download fora dos domínios oficiais do GitHub.".into());
    }

    let current_exe = std::env::current_exe()
        .map_err(|e| format!("Não foi possível localizar o executável atual: {e}"))?;

    let parent_dir = current_exe
        .parent()
        .map(PathBuf::from)
        .unwrap_or_else(std::env::temp_dir);

    let staged_path = parent_dir.join(".squadvault-update.exe.tmp");
    let final_staged = if tokio::fs::File::create(&staged_path).await.is_ok() {
        staged_path
    } else {
        std::env::temp_dir().join(format!("squadvault-update-{}.exe.tmp", std::process::id()))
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
        .map_err(|e| format!("Falha ao baixar atualização: {e}"))?;

    if !resp.status().is_success() {
        return Err(format!("GitHub retornou HTTP {} ao baixar o executável.", resp.status().as_u16()));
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
        let chunk = chunk_res.map_err(|e| format!("Erro durante o download: {e}"))?;
        if header_filled < 2 {
            for &b in chunk.iter().take(2 - header_filled) {
                header_bytes[header_filled] = b;
                header_filled += 1;
            }
        }
        file.write_all(&chunk)
            .await
            .map_err(|e| format!("Erro ao salvar atualização no disco: {e}"))?;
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

    file.flush()
        .await
        .map_err(|e| format!("Erro ao finalizar gravação: {e}"))?;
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

    if downloaded < 500_000 || header_bytes != *b"MZ" {
        let _ = tokio::fs::remove_file(&final_staged).await;
        return Err("Arquivo baixado não é um executável Windows válido. Atualização cancelada.".into());
    }

    let pid = std::process::id();
    let target_str = current_exe.to_string_lossy().to_string();
    let staged_str = final_staged.to_string_lossy().to_string();
    let backup_str = format!("{target_str}.bak");
    let script_path = std::env::temp_dir().join(format!("squadvault-portable-updater-{pid}.ps1"));

    let ps_script = format!(
        r#"$ErrorActionPreference = 'Stop'
$oldPid = {pid}
$target = '{target}'
$staged = '{staged}'
$backup = '{backup}'
$selfScript = '{script}'

for ($i = 0; $i -lt 60; $i++) {{
    if (-not (Get-Process -Id $oldPid -ErrorAction SilentlyContinue)) {{ break }}
    Start-Sleep -Milliseconds 300
}}

$swapped = $false
for ($attempt = 0; $attempt -lt 15; $attempt++) {{
    try {{
        if (Test-Path -LiteralPath $backup) {{ Remove-Item -LiteralPath $backup -Force -ErrorAction SilentlyContinue }}
        if (Test-Path -LiteralPath $target) {{ Move-Item -LiteralPath $target -Destination $backup -Force }}
        Move-Item -LiteralPath $staged -Destination $target -Force
        $swapped = $true
        break
    }} catch {{
        Start-Sleep -Milliseconds 350
    }}
}}

if ($swapped) {{
    if (Test-Path -LiteralPath $backup) {{ Remove-Item -LiteralPath $backup -Force -ErrorAction SilentlyContinue }}
    Start-Process -FilePath $target
}} else {{
    if ((Test-Path -LiteralPath $backup) -and (-not (Test-Path -LiteralPath $target))) {{
        Move-Item -LiteralPath $backup -Destination $target -Force -ErrorAction SilentlyContinue
    }}
    if (Test-Path -LiteralPath $target) {{ Start-Process -FilePath $target }}
}}

Remove-Item -LiteralPath $selfScript -Force -ErrorAction SilentlyContinue
"#,
        pid = pid,
        target = escape_ps_single_quoted(&target_str),
        staged = escape_ps_single_quoted(&staged_str),
        backup = escape_ps_single_quoted(&backup_str),
        script = escape_ps_single_quoted(&script_path.to_string_lossy()),
    );

    tokio::fs::write(&script_path, ps_script)
        .await
        .map_err(|e| format!("Erro ao criar script de atualização: {e}"))?;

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
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        std::process::Command::new("powershell.exe")
            .args([
                "-NoProfile",
                "-ExecutionPolicy",
                "Bypass",
                "-WindowStyle",
                "Hidden",
                "-File",
                &script_path.to_string_lossy(),
            ])
            .creation_flags(CREATE_NO_WINDOW)
            .spawn()
            .map_err(|e| format!("Erro ao iniciar atualizador automático: {e}"))?;
    }

    #[cfg(not(target_os = "windows"))]
    {
        return Err("Auto-atualização portátil suportada apenas no Windows.".into());
    }

    app.exit(0);
    Ok(())
}
