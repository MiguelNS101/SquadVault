mod auth_loopback;
mod http_proxy;
mod updater;

use auth_loopback::{cancel_google_auth, start_google_auth, AuthCancelState};
use http_proxy::proxy_http_request;
use std::sync::{
    atomic::{AtomicBool, Ordering},
    Arc,
};
use tauri::{
    menu::{Menu, MenuItem, PredefinedMenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    AppHandle, Emitter, Manager, State, WindowEvent,
};
use tauri_plugin_shell::ShellExt;
use updater::{check_for_github_update, download_and_apply_portable_update, get_app_version};
use url::Url;

pub struct AppBehaviorState {
    pub close_to_tray: AtomicBool,
}

impl Default for AppBehaviorState {
    fn default() -> Self {
        Self {
            close_to_tray: AtomicBool::new(true),
        }
    }
}

#[tauri::command]
fn set_always_on_top(window: tauri::WebviewWindow, enabled: bool) -> Result<bool, String> {
    window
        .set_always_on_top(enabled)
        .map_err(|e| format!("Não foi possível alterar modo sempre no topo: {e}"))?;
    Ok(enabled)
}

#[tauri::command]
fn get_always_on_top(window: tauri::WebviewWindow) -> Result<bool, String> {
    window
        .is_always_on_top()
        .map_err(|e| format!("Erro ao consultar modo sempre no topo: {e}"))
}

#[tauri::command]
fn set_close_to_tray(state: State<'_, AppBehaviorState>, enabled: bool) -> bool {
    state.close_to_tray.store(enabled, Ordering::Relaxed);
    enabled
}

#[tauri::command]
fn hide_to_tray(window: tauri::WebviewWindow) -> Result<(), String> {
    window
        .hide()
        .map_err(|e| format!("Erro ao minimizar para bandeja: {e}"))
}

#[tauri::command]
fn show_window_and_focus(window: tauri::WebviewWindow) -> Result<(), String> {
    let _ = window.show();
    let _ = window.unminimize();
    let _ = window.set_focus();
    Ok(())
}

#[tauri::command]
fn quit_app(app: AppHandle) {
    app.exit(0);
}

#[tauri::command]
fn open_external_url(app: AppHandle, url: String) -> Result<(), String> {
    let parsed = Url::parse(url.trim()).map_err(|e| format!("URL inválida: {e}"))?;
    if parsed.scheme() != "https" && parsed.scheme() != "http" {
        return Err("Apenas links HTTP/HTTPS podem ser abertos.".into());
    }
    #[allow(deprecated)]
    app.shell()
        .open(parsed.as_str(), None)
        .map_err(|e| format!("Não foi possível abrir o navegador: {e}"))
}

fn reveal_main_window(app: &AppHandle) {
    if let Some(win) = app.get_webview_window("main") {
        let _ = win.show();
        let _ = win.unminimize();
        let _ = win.set_focus();
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    if updater::maybe_run_cli_updater_helper() {
        return;
    }
    updater::spawn_startup_cleanup();

    tauri::Builder::default()
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_notification::init())
        .manage(Arc::new(AuthCancelState::default()))
        .manage(AppBehaviorState::default())
        .invoke_handler(tauri::generate_handler![
            get_app_version,
            set_always_on_top,
            get_always_on_top,
            set_close_to_tray,
            hide_to_tray,
            show_window_and_focus,
            quit_app,
            open_external_url,
            proxy_http_request,
            start_google_auth,
            cancel_google_auth,
            check_for_github_update,
            download_and_apply_portable_update,
        ])
        .setup(|app| {
            let show_item = MenuItem::with_id(app, "show", "Abrir SquadVault", true, None::<&str>)?;
            let pin_item = MenuItem::with_id(app, "toggle_pin", "Alternar Fixar no Topo", true, None::<&str>)?;
            let update_item = MenuItem::with_id(app, "check_updates", "Verificar atualizações", true, None::<&str>)?;
            let sep = PredefinedMenuItem::separator(app)?;
            let quit_item = MenuItem::with_id(app, "quit", "Sair do SquadVault", true, None::<&str>)?;

            let menu = Menu::with_items(app, &[&show_item, &pin_item, &update_item, &sep, &quit_item])?;

            let mut tray_builder = TrayIconBuilder::with_id("squadvault-tray")
                .menu(&menu)
                .tooltip("SquadVault")
                .show_menu_on_left_click(false)
                .on_menu_event(|app, event| match event.id.as_ref() {
                    "show" => reveal_main_window(app),
                    "toggle_pin" => {
                        if let Some(win) = app.get_webview_window("main") {
                            let next = !win.is_always_on_top().unwrap_or(false);
                            let _ = win.set_always_on_top(next);
                            let _ = app.emit("tray-pin-changed", next);
                        }
                    }
                    "check_updates" => {
                        reveal_main_window(app);
                        let _ = app.emit("tray-check-updates", ());
                    }
                    "quit" => {
                        app.exit(0);
                    }
                    _ => {}
                })
                .on_tray_icon_event(|tray, event| {
                    if let TrayIconEvent::Click {
                        button: MouseButton::Left,
                        button_state: MouseButtonState::Up,
                        ..
                    } = event
                    {
                        let app = tray.app_handle();
                        if let Some(win) = app.get_webview_window("main") {
                            let visible = win.is_visible().unwrap_or(false);
                            let minimized = win.is_minimized().unwrap_or(false);
                            if visible && !minimized {
                                let _ = win.hide();
                            } else {
                                reveal_main_window(app);
                            }
                        }
                    }
                });

            if let Some(icon) = app.default_window_icon() {
                tray_builder = tray_builder.icon(icon.clone());
            }

            let _tray = tray_builder.build(app)?;
            Ok(())
        })
        .on_window_event(|window, event| {
            if window.label() == "main" {
                if let WindowEvent::CloseRequested { api, .. } = event {
                    let behavior = window.state::<AppBehaviorState>();
                    if behavior.close_to_tray.load(Ordering::Relaxed) {
                        api.prevent_close();
                        let _ = window.hide();
                    }
                }
            }
        })
        .run(tauri::generate_context!())
        .expect("Erro fatal ao iniciar o SquadVault Windows");
}
