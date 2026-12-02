use serde::{Deserialize, Serialize};
use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime, UNIX_EPOCH};
use tauri::{AppHandle, Manager, State};
use tauri_plugin_shell::ShellExt;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpListener;
use tokio::sync::oneshot;

#[derive(Default)]
pub struct AuthCancelState {
    pub cancel_tx: Mutex<Option<oneshot::Sender<()>>>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FirebaseAuthLoopbackConfig {
    pub api_key: String,
    pub auth_domain: String,
    pub project_id: String,
    pub app_id: Option<String>,
}

#[derive(Debug, Serialize, Deserialize, Clone)]
#[serde(rename_all = "camelCase")]
pub struct GoogleAuthTokens {
    pub id_token: Option<String>,
    pub access_token: Option<String>,
    pub email: Option<String>,
    pub display_name: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct CallbackPayload {
    nonce: String,
    id_token: Option<String>,
    access_token: Option<String>,
    email: Option<String>,
    display_name: Option<String>,
    error: Option<String>,
}

fn generate_nonce() -> String {
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    let pid = std::process::id() as u128;
    let stack_hint = (&nanos as *const u128) as u128;
    let mut state = (nanos ^ (pid << 48) ^ (stack_hint << 13)) as u64;
    if state == 0 {
        state = 0x9E37_79B9_7F4A_7C15;
    }
    let mut out = String::with_capacity(32);
    for _ in 0..4 {
        state ^= state >> 12;
        state ^= state << 25;
        state ^= state >> 27;
        let v = state.wrapping_mul(0x2545_F491_4F6C_DD1D);
        out.push_str(&format!("{:08x}", (v >> 32) as u32));
    }
    out
}

fn build_auth_page_html(config: &FirebaseAuthLoopbackConfig, nonce: &str) -> String {
    let mut cfg_map = serde_json::Map::new();
    cfg_map.insert("apiKey".into(), serde_json::Value::String(config.api_key.clone()));
    cfg_map.insert("authDomain".into(), serde_json::Value::String(config.auth_domain.clone()));
    cfg_map.insert("projectId".into(), serde_json::Value::String(config.project_id.clone()));
    if let Some(app_id) = config.app_id.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
        cfg_map.insert("appId".into(), serde_json::Value::String(app_id.to_string()));
    }
    let cfg_json = serde_json::Value::Object(cfg_map).to_string();

    let nonce_json = serde_json::to_string(nonce).unwrap_or_else(|_| "\"\"".to_string());

    format!(
        r#"<!doctype html>
<html lang="pt-BR">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>Entrar no SquadVault</title>
  <style>
    * {{ box-sizing: border-box; margin: 0; padding: 0; }}
    body {{
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      background: radial-gradient(circle at top, #282346 0%, #181926 55%, #0e0f18 100%);
      color: #f1f5f9;
      font-family: 'Segoe UI', system-ui, -apple-system, sans-serif;
      padding: 20px;
    }}
    .card {{
      width: 100%;
      max-width: 400px;
      background: #24273a;
      border: 1px solid #363b54;
      border-radius: 22px;
      padding: 28px 24px;
      box-shadow: 0 24px 64px rgba(0,0,0,0.45);
      text-align: center;
    }}
    .badge {{
      display: inline-block;
      padding: 4px 12px;
      border-radius: 999px;
      background: rgba(203,166,247,0.16);
      border: 1px solid rgba(203,166,247,0.35);
      color: #cba6f7;
      font-size: 11px;
      font-weight: 700;
      letter-spacing: 0.08em;
      margin-bottom: 14px;
    }}
    h1 {{ font-size: 22px; font-weight: 700; margin-bottom: 8px; }}
    p {{ font-size: 13px; color: #a6adc8; line-height: 1.5; margin-bottom: 22px; }}
    button {{
      width: 100%;
      height: 48px;
      border: none;
      border-radius: 14px;
      background: #cba6f7;
      color: #12121a;
      font-size: 14px;
      font-weight: 700;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 10px;
      transition: opacity 0.15s, transform 0.1s;
    }}
    button:hover {{ opacity: 0.92; }}
    button:active {{ transform: scale(0.99); }}
    button:disabled {{ opacity: 0.55; cursor: wait; }}
    .status {{
      margin-top: 16px;
      font-size: 12px;
      padding: 10px 12px;
      border-radius: 12px;
      display: none;
      line-height: 1.45;
    }}
    .status.ok {{
      display: block;
      background: #11352b;
      border: 1px solid rgba(52,211,153,0.4);
      color: #34d399;
    }}
    .status.err {{
      display: block;
      background: #451218;
      border: 1px solid rgba(248,113,113,0.4);
      color: #fecaca;
    }}
  </style>
</head>
<body>
  <div class="card">
    <div class="badge">SQUADVAULT WINDOWS</div>
    <h1>Conectar com Google</h1>
    <p>Faça login na mesma conta Google que você usa no SquadVault Android para sincronizar suas famílias, contas, catálogos e chat em tempo real.</p>
    <button id="btn">Continuar com Google</button>
    <div id="status" class="status"></div>
  </div>
  <script type="module">
    import {{ initializeApp }} from 'https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js';
    import {{ getAuth, GoogleAuthProvider, signInWithPopup }} from 'https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js';

    const firebaseConfig = {cfg_json};
    const nonce = {nonce_json};
    const btn = document.getElementById('btn');
    const statusEl = document.getElementById('status');

    function setStatus(kind, msg) {{
      statusEl.className = 'status ' + kind;
      statusEl.textContent = msg;
    }}

    const app = initializeApp(firebaseConfig);
    const auth = getAuth(app);
    const provider = new GoogleAuthProvider();
    provider.setCustomParameters({{ prompt: 'select_account' }});

    async function doLogin() {{
      btn.disabled = true;
      btn.textContent = 'Abrindo login do Google...';
      statusEl.className = 'status';
      try {{
        const result = await signInWithPopup(auth, provider);
        const cred = GoogleAuthProvider.credentialFromResult(result);
        const idToken = cred?.idToken || null;
        const accessToken = cred?.accessToken || null;
        if (!idToken && !accessToken) {{
          throw new Error('O Google não retornou credencial OAuth válida.');
        }}
        await fetch('/callback', {{
          method: 'POST',
          headers: {{ 'Content-Type': 'application/json' }},
          body: JSON.stringify({{
            nonce,
            idToken,
            accessToken,
            email: result.user?.email || null,
            displayName: result.user?.displayName || null
          }})
        }});
        btn.textContent = 'Conectado com sucesso!';
        setStatus('ok', 'Login concluído! Você já pode fechar esta aba e voltar para o SquadVault.');
        setTimeout(() => {{ window.close(); }}, 1400);
      }} catch (err) {{
        btn.disabled = false;
        btn.textContent = 'Tentar novamente com Google';
        const code = err?.code || '';
        const msg = code === 'auth/popup-closed-by-user'
          ? 'Janela fechada antes de concluir o login. Clique novamente para entrar.'
          : code === 'auth/unauthorized-domain'
          ? 'Domínio localhost não autorizado no Firebase Authentication.'
          : (err?.message || 'Falha ao autenticar com Google.');
        setStatus('err', msg);
      }}
    }}

    btn.addEventListener('click', doLogin);
  </script>
</body>
</html>"#
    )
}

async fn write_http_response(
    stream: &mut tokio::net::TcpStream,
    status: &str,
    content_type: &str,
    body: &str,
) {
    let resp = format!(
        "HTTP/1.1 {status}\r\nContent-Type: {content_type}\r\nContent-Length: {}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n{body}",
        body.len()
    );
    let _ = stream.write_all(resp.as_bytes()).await;
    let _ = stream.flush().await;
}

async fn read_full_http_request(stream: &mut tokio::net::TcpStream) -> Option<String> {
    let mut buf = Vec::with_capacity(4096);
    let mut chunk = [0u8; 2048];
    let mut header_end: Option<usize> = None;
    let mut content_length: usize = 0;

    loop {
        let n = tokio::time::timeout(Duration::from_secs(5), stream.read(&mut chunk))
            .await
            .ok()?
            .ok()?;
        if n == 0 {
            break;
        }
        buf.extend_from_slice(&chunk[..n]);
        if buf.len() > 64 * 1024 {
            return None;
        }
        if header_end.is_none() {
            if let Some(pos) = buf.windows(4).position(|w| w == b"\r\n\r\n") {
                let end = pos + 4;
                header_end = Some(end);
                let headers_str = String::from_utf8_lossy(&buf[..pos]);
                for line in headers_str.lines() {
                    let lower = line.to_ascii_lowercase();
                    if let Some(val) = lower.strip_prefix("content-length:") {
                        content_length = val.trim().parse::<usize>().unwrap_or(0);
                    }
                }
            }
        }
        if let Some(end) = header_end {
            if buf.len() >= end + content_length {
                break;
            }
        }
    }

    Some(String::from_utf8_lossy(&buf).into_owned())
}

#[tauri::command]
pub async fn cancel_google_auth(state: State<'_, Arc<AuthCancelState>>) -> Result<(), String> {
    if let Ok(mut guard) = state.cancel_tx.lock() {
        if let Some(tx) = guard.take() {
            let _ = tx.send(());
        }
    }
    Ok(())
}

#[tauri::command]
pub async fn start_google_auth(
    app: AppHandle,
    state: State<'_, Arc<AuthCancelState>>,
    config: FirebaseAuthLoopbackConfig,
) -> Result<GoogleAuthTokens, String> {
    if config.api_key.trim().is_empty() || config.auth_domain.trim().is_empty() {
        return Err("Configuração Firebase incompleta (apiKey ou authDomain ausente).".to_string());
    }

    // Cancel any previous pending login flow cleanly
    if let Ok(mut guard) = state.cancel_tx.lock() {
        if let Some(prev) = guard.take() {
            let _ = prev.send(());
        }
    }

    let listener = TcpListener::bind("127.0.0.1:0")
        .await
        .map_err(|e| format!("Não foi possível abrir porta local para login: {e}"))?;
    let port = listener
        .local_addr()
        .map_err(|e| format!("Erro ao obter porta local: {e}"))?
        .port();

    let nonce = generate_nonce();
    let html = build_auth_page_html(&config, &nonce);
    let auth_url = format!("http://localhost:{port}/auth?nonce={nonce}");

    let (cancel_tx, mut cancel_rx) = oneshot::channel::<()>();
    if let Ok(mut guard) = state.cancel_tx.lock() {
        *guard = Some(cancel_tx);
    }

    #[allow(deprecated)]
    app.shell()
        .open(&auth_url, None)
        .map_err(|e| format!("Não foi possível abrir o navegador para login: {e}"))?;

    let deadline = tokio::time::Instant::now() + Duration::from_secs(300);

    let result: Result<GoogleAuthTokens, String> = loop {
        tokio::select! {
            _ = &mut cancel_rx => {
                break Err("Login cancelado.".to_string());
            }
            _ = tokio::time::sleep_until(deadline) => {
                break Err("Tempo limite do login expirado (5 minutos). Tente novamente.".to_string());
            }
            accept_res = listener.accept() => {
                let (mut stream, _) = match accept_res {
                    Ok(pair) => pair,
                    Err(e) => break Err(format!("Erro na conexão local de login: {e}")),
                };

                let Some(raw) = read_full_http_request(&mut stream).await else {
                    continue;
                };

                let first_line = raw.lines().next().unwrap_or("");
                let parts: Vec<&str> = first_line.split_whitespace().collect();
                if parts.len() < 2 {
                    write_http_response(&mut stream, "400 Bad Request", "text/plain", "Bad Request").await;
                    continue;
                }
                let method = parts[0];
                let path = parts[1];

                if method == "GET" && path.starts_with("/auth") {
                    write_http_response(
                        &mut stream,
                        "200 OK",
                        "text/html; charset=utf-8",
                        &html,
                    )
                    .await;
                } else if method == "POST" && path == "/callback" {
                    let body = raw.split("\r\n\r\n").nth(1).unwrap_or("");
                    match serde_json::from_str::<CallbackPayload>(body) {
                        Ok(payload) if payload.nonce == nonce => {
                            if let Some(err) = payload.error {
                                write_http_response(&mut stream, "200 OK", "application/json", r#"{"ok":false}"#).await;
                                break Err(err);
                            }
                            if payload.id_token.is_none() && payload.access_token.is_none() {
                                write_http_response(&mut stream, "400 Bad Request", "application/json", r#"{"ok":false}"#).await;
                                continue;
                            }
                            write_http_response(&mut stream, "200 OK", "application/json", r#"{"ok":true}"#).await;
                            // Bring SquadVault window back to foreground
                            if let Some(win) = app.get_webview_window("main") {
                                let _ = win.show();
                                let _ = win.unminimize();
                                let _ = win.set_focus();
                            }
                            break Ok(GoogleAuthTokens {
                                id_token: payload.id_token,
                                access_token: payload.access_token,
                                email: payload.email,
                                display_name: payload.display_name,
                            });
                        }
                        _ => {
                            write_http_response(&mut stream, "403 Forbidden", "application/json", r#"{"ok":false}"#).await;
                        }
                    }
                } else {
                    write_http_response(&mut stream, "404 Not Found", "text/plain", "Not Found").await;
                }
            }
        }
    };

    if let Ok(mut guard) = state.cancel_tx.lock() {
        guard.take();
    }

    result
}
