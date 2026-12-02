use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::time::Duration;
use url::Url;

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ProxyHttpRequest {
    pub url: String,
    pub method: Option<String>,
    pub headers: Option<HashMap<String, String>>,
    pub body: Option<String>,
    pub timeout_ms: Option<u64>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ProxyHttpResponse {
    pub status: u16,
    pub ok: bool,
    pub body: String,
}

#[tauri::command]
pub async fn proxy_http_request(req: ProxyHttpRequest) -> Result<ProxyHttpResponse, String> {
    let parsed = Url::parse(req.url.trim()).map_err(|e| format!("URL inválida: {e}"))?;
    if parsed.scheme() != "https" {
        return Err("Apenas requisições HTTPS são permitidas pelo proxy nativo.".to_string());
    }

    let timeout_ms = req.timeout_ms.unwrap_or(15_000).clamp(1_000, 30_000);
    let client = reqwest::Client::builder()
        .timeout(Duration::from_millis(timeout_ms))
        .user_agent(format!("SquadVault-Windows/{}", env!("CARGO_PKG_VERSION")))
        .build()
        .map_err(|e| format!("Erro ao criar cliente HTTP: {e}"))?;

    let method = req
        .method
        .as_deref()
        .unwrap_or("GET")
        .trim()
        .to_uppercase();

    let mut builder = match method.as_str() {
        "GET" => client.get(parsed),
        "POST" => client.post(parsed),
        other => return Err(format!("Método HTTP não suportado: {other}")),
    };

    if let Some(headers) = req.headers {
        for (k, v) in headers {
            if !k.trim().is_empty() {
                builder = builder.header(k.trim(), v);
            }
        }
    }

    if let Some(body) = req.body {
        builder = builder.body(body);
    }

    let response = builder
        .send()
        .await
        .map_err(|e| format!("Erro de rede: {e}"))?;

    let status = response.status().as_u16();
    let ok = response.status().is_success();
    let body = response
        .text()
        .await
        .map_err(|e| format!("Erro ao ler resposta HTTP: {e}"))?;

    Ok(ProxyHttpResponse { status, ok, body })
}
