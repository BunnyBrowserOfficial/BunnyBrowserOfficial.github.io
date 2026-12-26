
use std::collections::HashMap;
use tao::{
    event::{Event, WindowEvent},
    event_loop::{ControlFlow, EventLoop},
    window::{Window, WindowBuilder},
};
use wry::WebViewBuilder;

fn build_tab(window: &Window, url: &str, adblock: bool) -> wry::WebView {
    let builder = WebViewBuilder::new();

    let builder = if adblock {
        builder.with_initialization_script(
            "document.querySelectorAll('iframe,ins,.ad,.ads').forEach(e=>e.remove());"
        )
    } else {
        builder
    };

    builder.with_url(url).build(window).unwrap()
}

fn main() {
    println!("Bunny Browser starting");

    let event_loop = EventLoop::new();

    let window = WindowBuilder::new()
        .with_title("Bunny Browser")
        .build(&event_loop)
        .unwrap();

    let mut tabs = vec!["https://example.com".to_string()];
    let mut active = 0usize;
    let mut adblock = true;

    let mut views: HashMap<usize, wry::WebView> = HashMap::new();

    let ui_html = r#"<!doctype html>
<html>
<body>
<input id="u" value="https://example.com"/>
<button onclick="ipc('go:'+u.value)">Go</button>
<button onclick="ipc('reload')">Reload</button>
<button onclick="ipc('ad')">Adblock</button>
<button onclick="ipc('new')">New Tab</button>
<script>const ipc=m=>window.ipc.postMessage(m);</script>
</body>
</html>"#;

    let (tx, rx) = std::sync::mpsc::channel::<String>();

    let _ui = WebViewBuilder::new()
        .with_html(ui_html)
        .with_ipc_handler(move |msg| {
            let _ = tx.send(msg.body().to_string());
        })
        .build(&window)
        .unwrap();

    views.insert(active, build_tab(&window, &tabs[active], adblock));

    event_loop.run(move |event, _, control_flow| {
        *control_flow = ControlFlow::Poll;

        while let Ok(m) = rx.try_recv() {
            if m == "reload" {
                if let Some(v) = views.get(&active) {
                    let _ = v.evaluate_script("location.reload()");
                }
            } else if m == "ad" {
                adblock = !adblock;

                if let Some(v) = views.get(&active) {
                    let _ = v.evaluate_script(
                        if adblock {
                            "document.querySelectorAll('iframe,ins,.ad,.ads').forEach(e=>e.remove());"
                        } else {
                            ""
                        },
                    );
                }
            } else if m == "new" {
                let id = tabs.len();
                let url = "https://example.com".to_string();

                tabs.push(url.clone());
                active = id;

                views.insert(id, build_tab(&window, &url, adblock));
            } else if let Some(url) = m.strip_prefix("go:") {
                if let Some(tab) = tabs.get_mut(active) {
                    *tab = url.to_string();
                }

                if let Some(v) = views.get(&active) {
                    let _ = v.load_url(url);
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
                for v in views.values() {
                    let _ = v.set_bounds(wry::Rect {
                        position: wry::dpi::Position::Logical(
                            wry::dpi::LogicalPosition::new(0.0, 48.0),
                        ),
                        size: wry::dpi::Size::Physical(size),
                    });
                }
            }

            _ => {}
        }
    });
}
