
use std::collections::HashMap;
use tao::{
    event::{Event, WindowEvent},
    event_loop::{ControlFlow, EventLoop},
    window::{Window, WindowBuilder},
};
use wry::{WebView, WebViewBuilder};

fn build_tab(window: &Window, url: &str, adblock: bool) -> WebView {
    let builder = WebViewBuilder::new();

    let builder = if adblock {
        builder.with_initialization_script(
            r#"
            (() => {
                const removeAds = () => {
                    document.querySelectorAll(
                        'iframe, ins, .ad, .ads, [class*="advert"]'
                    ).forEach(e => e.remove());
                };
                removeAds();
                new MutationObserver(removeAds).observe(document.documentElement, {
                    childList: true,
                    subtree: true
                });
            })();
            "#
        )
    } else {
        builder
    };

    builder
        .with_url(url)
        .build(window)
        .expect("Failed to create browser tab")
}

fn main() {
    let event_loop = EventLoop::new();

    let window = WindowBuilder::new()
        .with_title("Bunny Browser")
        .with_inner_size(tao::dpi::LogicalSize::new(1200.0, 800.0))
        .build(&event_loop)
        .expect("Failed to create window");

    let mut tabs = vec!["https://example.com".to_string()];
    let mut active = 0usize;
    let mut adblock = true;
    let mut views: HashMap<usize, WebView> = HashMap::new();

    let ui_html = r#"<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<style>
*{box-sizing:border-box}
body{margin:0;padding:8px;background:#171717;color:white;font:14px Arial;display:flex;gap:6px}
input{flex:1;min-width:0;padding:10px;border:1px solid #444;border-radius:8px;background:#252525;color:white}
button{padding:10px 14px;border:0;border-radius:8px;background:#333;color:white;cursor:pointer}
button:hover{background:#555}
</style>
</head>
<body>
<input id="u" value="https://example.com" placeholder="Search or enter URL">
<button onclick="ipc('go:'+document.getElementById('u').value)">Go</button>
<button onclick="ipc('back')">Back</button>
<button onclick="ipc('forward')">Forward</button>
<button onclick="ipc('reload')">Reload</button>
<button onclick="ipc('ad')">Adblock</button>
<button onclick="ipc('new')">New Tab</button>
<script>
const ipc=m=>window.ipc.postMessage(m);
</script>
</body>
</html>"#;

    let (tx, rx) = std::sync::mpsc::channel::<String>();

    let _ui = WebViewBuilder::new()
        .with_html(ui_html)
        .with_bounds(wry::Rect {
            position: wry::dpi::Position::Logical(
                tao::dpi::LogicalPosition::new(0.0, 0.0)
            ),
            size: wry::dpi::Size::Logical(
                tao::dpi::LogicalSize::new(1200.0, 48.0)
            ),
        })
        .with_ipc_handler(move |msg| {
            let _ = tx.send(msg.body().to_string());
        })
        .build(&window)
        .expect("Failed to create browser toolbar");

    views.insert(active, build_tab(&window, &tabs[active], adblock));

    event_loop.run(move |event, _, control_flow| {
        *control_flow = ControlFlow::Poll;

        while let Ok(message) = rx.try_recv() {
            if message == "reload" {
                if let Some(view) = views.get(&active) {
                    let _ = view.evaluate_script("location.reload()");
                }
            } else if message == "back" {
                if let Some(view) = views.get(&active) {
                    let _ = view.evaluate_script("history.back()");
                }
            } else if message == "forward" {
                if let Some(view) = views.get(&active) {
                    let _ = view.evaluate_script("history.forward()");
                }
            } else if message == "ad" {
                adblock = !adblock;
                if let Some(view) = views.get(&active) {
                    let _ = view.evaluate_script(if adblock {
                        "document.querySelectorAll('iframe,ins,.ad,.ads').forEach(e=>e.remove())"
                    } else {
                        ""
                    });
                }
            } else if message == "new" {
                let id = tabs.len();
                let url = "https://example.com".to_string();
                tabs.push(url.clone());
                active = id;
                views.insert(id, build_tab(&window, &url, adblock));
            } else if let Some(input) = message.strip_prefix("go:") {
                let input = input.trim();
                let url = if input.starts_with("http://") || input.starts_with("https://") {
                    input.to_string()
                } else if input.contains('.') && !input.contains(' ') {
                    format!("https://{}", input)
                } else {
                    format!("https://www.google.com/search?q={}", input.replace(' ', "+"))
                };

                if let Some(tab) = tabs.get_mut(active) {
                    *tab = url.clone();
                }

                if let Some(view) = views.get(&active) {
                    let _ = view.load_url(&url);
                }
            }
        }

        match event {
            Event::WindowEvent {
                event: WindowEvent::CloseRequested,
                ..
            } => *control_flow = ControlFlow::Exit,

            Event::WindowEvent {
                event: WindowEvent::Resized(size),
                ..
            } => {
                let logical_width = size.width as f64;
                let logical_height = size.height as f64;

                let _ = _ui.set_bounds(wry::Rect {
                    position: wry::dpi::Position::Logical(
                        tao::dpi::LogicalPosition::new(0.0, 0.0)
                    ),
                    size: wry::dpi::Size::Logical(
                        tao::dpi::LogicalSize::new(logical_width, 48.0)
                    ),
                });

                for (id, view) in views.iter() {
                    if *id == active {
                        let _ = view.set_bounds(wry::Rect {
                            position: wry::dpi::Position::Logical(
                                tao::dpi::LogicalPosition::new(0.0, 48.0)
                            ),
                            size: wry::dpi::Size::Logical(
                                tao::dpi::LogicalSize::new(
                                    logical_width,
                                    (logical_height - 48.0).max(0.0)
                                )
                            ),
                        });
                    }
                }
            }

            _ => {}
        }
    });
}
