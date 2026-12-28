//! The helper without a window, for development and tests.
//!
//! `borya_helper HOME` serves the game; `borya_helper HOME get NAME...` downloads items of the catalog;
//! `borya_helper HOME hears FILE.wav` serves the game and hears this file instead of the microphone.
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};

use borya_engine::{catalog, download, engine::Engine, home::Home, mic::Microphone, server};

#[tokio::main]
async fn main() -> Result<(), String> {
    let mut args = std::env::args().skip(1);
    let home = args.next().map_or_else(Home::find, |path| Ok(Home::at(path)))?;
    let known: Vec<_> = [catalog::EARS, catalog::VOICE].into_iter().chain(catalog::LOCAL_MODELS).chain(catalog::RUNNER).collect();
    let command = args.next();
    if command.as_deref() == Some("get") {
        for name in args {
            let item = *known.iter().find(|item| item.name == name).ok_or_else(|| format!("unknown item {name}"))?;
            let shown = AtomicU64::new(0);
            let report = |have: u64| {
                let percent = have * 100 / item.bytes;
                if shown.fetch_max(percent, Ordering::Relaxed) / 10 != percent / 10 { println!("{name}: {percent}%"); }
            };
            let stop = AtomicBool::new(false);
            let dir = download::fetch(&home, item, &download::Progress { report: &report, stop: &stop }).await?;
            println!("{name}: ready in {}", dir.display());
        }
        return Ok(());
    }
    let engine = if command.as_deref() == Some("hears") {
        let wave = args.next().and_then(|file| sherpa_onnx::Wave::read(&file)).ok_or("the sound file cannot be read")?;
        Engine::with_microphone(home, Microphone::pretending(wave.sample_rate(), wave.samples().to_vec()))
    } else {
        Engine::new(home)
    };
    let warm = engine.clone();
    tokio::spawn(async move { warm.warm_up().await; println!("ready: {:?}", warm.health()) });
    server::serve(engine, async { let _ = tokio::signal::ctrl_c().await; }).await
}
