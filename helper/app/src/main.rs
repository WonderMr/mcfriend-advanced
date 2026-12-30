//! Sets Borya up in Minecraft and stays next to the game as his ears, voice and brain.
//!
//! With a window it is the installer and the adult's settings. The mod starts it with `--background`, without a window,
//! and it leaves by itself when the game is gone. `--install` sets everything up without a window, see [`unattended`].
//! `--remove` undoes everything; the Windows uninstaller calls it.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod unattended;

use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::time::Duration;

use borya_engine::brain::Question;
use borya_engine::engine::{Engine, Heard};
use borya_engine::home::Home;
use borya_engine::minecraft::{self, Installed, Launcher};
use borya_engine::settings::{Provider, Refusal, Settings};
use borya_engine::setup::{self, Size, Step, Work};
use borya_engine::{catalog, computer, keys, server};
use serde::Serialize;
use tauri::ipc::Response;
use tauri::{AppHandle, Emitter, Manager, RunEvent, State, WebviewUrl, WebviewWindowBuilder};

const WINDOW: &str = "main";

struct App {
    engine: Arc<Engine>,
    stop: AtomicBool,
    /// One setup or removal at a time.
    busy: tokio::sync::Mutex<()>,
}

#[derive(Serialize)]
struct Model {
    name: &'static str,
    bytes: u64,
    fits: bool,
}

/// Everything the first page needs to know about this computer.
#[derive(Serialize)]
struct Computer {
    system: &'static str,
    memory: u64,
    free: Option<u64>,
    /// The program runs from the disk image or from a temporary copy; it must be put into its place first.
    must_move: bool,
    launcher: Launcher,
    installed: bool,
    settings: Settings,
    character: String,
    models: Vec<Model>,
    /// The local model to advise, when this computer can run it.
    advised: Option<&'static str>,
}

#[tauri::command]
fn look(app: State<'_, App>) -> Computer {
    let home = app.engine.home();
    let memory = computer::memory();
    let can_run = catalog::RUNNER.is_some();
    Computer {
        system: std::env::consts::OS,
        memory,
        free: computer::free_space(home.path()),
        must_move: program().is_some_and(|path| is_temporary(&path)),
        launcher: minecraft::folder().map_or(Launcher::NeverOpened, |folder| minecraft::look(&folder)),
        installed: Installed::load(home).launcher.is_some(),
        settings: app.engine.settings(),
        character: minecraft::character(home),
        models: catalog::LOCAL_MODELS.iter().filter(|_| can_run)
            .map(|item| Model { name: item.name, bytes: item.bytes, fits: catalog::fits(item, memory) }).collect(),
        advised: (can_run && catalog::fits(&catalog::ADVISED, memory)).then_some(catalog::ADVISED.name),
    }
}

#[derive(Serialize)]
struct Check {
    refusal: Option<Refusal>,
    size: Size,
}

/// What this choice costs in bytes, and whether it is allowed for this player.
#[tauri::command]
fn check(app: State<'_, App>, settings: Settings) -> Result<Check, String> {
    Ok(Check { refusal: settings.check().err(), size: setup::size(app.engine.home(), &settings)? })
}

#[tauri::command]
async fn set_up(handle: AppHandle, app: State<'_, App>, settings: Settings, character: String) -> Result<(), String> {
    let _busy = app.busy.try_lock().map_err(|_| "busy")?;
    app.stop.store(false, Ordering::Relaxed);
    let home = app.engine.home();
    let report = |step: Step| {
        let _ = handle.emit("step", step);
    };
    setup::set_up(Work {
        home,
        settings: &settings,
        character: &character,
        minecraft: &minecraft::folder().ok_or("no home folder")?,
        the_mod: &the_mod(handle.package_info())?,
        memory: computer::memory(),
        report: &report,
        stop: &app.stop,
    })
    .await?;
    remember_program(home)?;
    app.engine.choose(settings).await?;
    app.engine.warm_up().await;
    Ok(())
}

#[tauri::command]
fn set_character(app: State<'_, App>, id: String) -> Result<(), String> {
    minecraft::set_character(app.engine.home(), &id)
}

#[tauri::command]
fn pause(app: State<'_, App>) {
    app.stop.store(true, Ordering::Relaxed);
}

/// The key goes from the page straight into the system keychain and never comes back.
#[tauri::command]
async fn save_key(provider: Provider, key: String) -> Result<(), String> {
    in_background(move || keys::save(provider, &key)).await
}

#[tauri::command]
async fn has_key(provider: Provider) -> Result<bool, String> {
    in_background(move || keys::read(provider).map(|key| key.is_some())).await
}

#[tauri::command]
async fn hear_start(app: State<'_, App>) -> Result<(), String> {
    app.engine.listen().await
}

#[tauri::command]
async fn hear_stop(app: State<'_, App>) -> Result<Heard, String> {
    app.engine.heard().await
}

/// A WAV file with the cat's voice, or an empty one when he cannot pronounce this.
#[tauri::command]
async fn say(app: State<'_, App>, text: String, lang: String, mood: String) -> Result<Response, String> {
    let sound = app.engine.say(text, lang, mood).await?;
    Ok(Response::new(sound.map_or_else(Vec::new, |(rate, samples)| wav(rate, &samples))))
}

/// One short question, to see that the chosen model answers.
#[tauri::command]
async fn try_brain(app: State<'_, App>, system: String, user: String) -> Result<String, String> {
    app.engine.think(&Question { system, user, max_tokens: 60, exact: false }).await.map_err(|trouble| trouble.to_string())
}

#[tauri::command]
async fn remove(app: State<'_, App>, with_worlds: bool) -> Result<setup::Removed, String> {
    let _busy = app.busy.try_lock().map_err(|_| "busy")?;
    app.engine.rest().await;
    let home = app.engine.home().clone();
    in_background(move || setup::remove(&home, with_worlds)).await
}

/// Shows this program in Finder, so that the person can put it into the Trash.
#[tauri::command]
fn show_program() -> Result<(), String> {
    let path = program().ok_or("the program was not found")?;
    if cfg!(target_os = "macos") {
        std::process::Command::new("/usr/bin/open").arg("-R").arg(path).spawn().map_err(|e| e.to_string())?;
    }
    Ok(())
}

/// A game may still need his voice: then only the window goes away.
#[tauri::command]
fn leave(handle: AppHandle, app: State<'_, App>) {
    let removed = Installed::load(app.engine.home()).launcher.is_none();
    match handle.get_webview_window(WINDOW) {
        Some(window) if !removed && !app.engine.is_alone() => {
            let _ = window.close();
        }
        _ => handle.exit(0),
    }
}

async fn in_background<T: Send + 'static>(work: impl FnOnce() -> Result<T, String> + Send + 'static) -> Result<T, String> {
    tokio::task::spawn_blocking(work).await.map_err(|e| e.to_string())?
}

/// The application the person sees: the bundle on a Mac, the file itself elsewhere.
fn program() -> Option<PathBuf> {
    let file = std::env::current_exe().ok()?;
    let bundle = file.ancestors().find(|path| path.extension().is_some_and(|ending| ending == "app"));
    Some(bundle.unwrap_or(&file).to_path_buf())
}

/// A Mac opens a freshly downloaded program from a hidden copy until the person moves it.
fn is_temporary(path: &Path) -> bool {
    path.starts_with("/Volumes") || path.components().any(|part| part.as_os_str() == "AppTranslocation")
}

fn remember_program(home: &Home) -> Result<(), String> {
    let mut installed = Installed::load(home);
    let now = program().filter(|path| !is_temporary(path));
    if installed.launcher.is_none() || now.is_none() || installed.app == now {
        return Ok(());
    }
    installed.app = now;
    installed.save(home)
}

fn the_mod(program: &tauri::PackageInfo) -> Result<PathBuf, String> {
    Ok(tauri::utils::platform::resource_dir(program, &tauri::Env::default()).map_err(|e| e.to_string())?.join("borya.jar"))
}

fn wav(rate: i32, samples: &[f32]) -> Vec<u8> {
    let rate = rate as u32;
    let length = samples.len() as u32 * 2;
    let mut file = Vec::with_capacity(44 + length as usize);
    file.extend_from_slice(b"RIFF");
    file.extend_from_slice(&(36 + length).to_le_bytes());
    file.extend_from_slice(b"WAVEfmt ");
    file.extend_from_slice(&16u32.to_le_bytes());
    file.extend_from_slice(&1u16.to_le_bytes()); // plain samples
    file.extend_from_slice(&1u16.to_le_bytes()); // one channel
    file.extend_from_slice(&rate.to_le_bytes());
    file.extend_from_slice(&(rate * 2).to_le_bytes());
    file.extend_from_slice(&2u16.to_le_bytes());
    file.extend_from_slice(&16u16.to_le_bytes());
    file.extend_from_slice(b"data");
    file.extend_from_slice(&length.to_le_bytes());
    file.extend(samples.iter().flat_map(|s| ((s.clamp(-1.0, 1.0) * 32767.0) as i16).to_le_bytes()));
    file
}

fn show(handle: &AppHandle) {
    #[cfg(target_os = "macos")]
    let _ = handle.set_activation_policy(tauri::ActivationPolicy::Regular);
    if let Some(window) = handle.get_webview_window(WINDOW) {
        let _ = window.unminimize();
        let _ = window.set_focus();
        return;
    }
    let window = WebviewWindowBuilder::new(handle, WINDOW, WebviewUrl::App("index.html".into()))
        .title("Боря")
        .inner_size(940.0, 680.0)
        .min_inner_size(760.0, 560.0);
    #[cfg(feature = "rehearsal")]
    let window = rehearsal::play(handle, window);
    if let Err(e) = window.build() {
        eprintln!("window: {e}");
        handle.exit(1);
    }
}

/// A test build plays the script named in BORYA_REHEARSAL in the real window and prints every event "note" it sends.
#[cfg(feature = "rehearsal")]
mod rehearsal {
    use tauri::utils::config::BackgroundThrottlingPolicy;
    use tauri::{AppHandle, Listener, Manager, Runtime, WebviewWindowBuilder};

    pub fn play<'a, R: Runtime, M: Manager<R>>(handle: &AppHandle, window: WebviewWindowBuilder<'a, R, M>) -> WebviewWindowBuilder<'a, R, M> {
        handle.listen_any("note", |event| eprintln!("note: {}", event.payload()));
        let script = std::env::var_os("BORYA_REHEARSAL").and_then(|path| std::fs::read_to_string(path).ok());
        // The system freezes the page of a window that nobody sees, for example on a locked screen.
        window.initialization_script(script.unwrap_or_default()).background_throttling(BackgroundThrottlingPolicy::Disabled)
    }
}

/// macOS puts a program without a visible window to sleep after a few minutes, and then the cat answers many times slower.
#[cfg(target_os = "macos")]
fn stay_awake() {
    use objc2_foundation::{NSActivityOptions, NSProcessInfo, NSString};
    let activity = NSProcessInfo::processInfo().beginActivityWithOptions_reason(
        NSActivityOptions::UserInitiatedAllowingIdleSystemSleep,
        &NSString::from_str("Borya hears and answers the player"),
    );
    // The token keeps the program awake for as long as it lives, that is until the program leaves.
    std::mem::forget(activity);
}

fn remove_and_leave(home: &Home) -> ! {
    if let Ok(me) = std::env::current_exe() {
        setup::end_running(home, &me);
    }
    match setup::remove(home, false) {
        Ok(removed) if !removed.keys_left => std::process::exit(0),
        Ok(_) => eprintln!("the system keychain would not let the keys be deleted"),
        Err(e) => eprintln!("{e}"),
    }
    std::process::exit(1)
}

fn install_and_leave(home: Home, program_info: &tauri::PackageInfo, args: &[String]) -> ! {
    let outcome = match program().filter(|path| !is_temporary(path)) {
        None => Err("put Borya into the Applications folder first".into()),
        Some(_) => the_mod(program_info).and_then(|the_mod| tauri::async_runtime::block_on(unattended::install(home, &the_mod, args))),
    };
    match &outcome {
        Ok(()) => println!("done"),
        // Both streams: a script may read only one of them.
        Err(e) => {
            println!("failed: {e}");
            eprintln!("failed: {e}");
        }
    }
    std::process::exit(i32::from(outcome.is_err()))
}

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    let asked = |what: &str| args.iter().any(|arg| arg == what);
    let home = Home::find().unwrap_or_else(|e| {
        eprintln!("{e}");
        std::process::exit(1)
    });
    if asked("--remove") {
        remove_and_leave(&home);
    }
    let context = tauri::generate_context!();
    if args.first().is_some_and(|arg| arg == "--install") {
        install_and_leave(home, context.package_info(), &args[1..]);
    }
    #[cfg(target_os = "macos")]
    stay_awake();
    let background = asked("--background");
    let engine = Engine::new(home);
    let app = App { engine: engine.clone(), stop: AtomicBool::new(false), busy: tokio::sync::Mutex::new(()) };

    tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|handle, args, _| {
            if !args.iter().any(|arg| arg == "--background") {
                show(handle);
            }
        }))
        .manage(app)
        .invoke_handler(tauri::generate_handler![
            look, check, set_up, set_character, pause, save_key, has_key, hear_start, hear_stop, say, try_brain, remove, show_program, leave
        ])
        .setup(move |app| {
            #[cfg(target_os = "macos")]
            if background {
                app.set_activation_policy(tauri::ActivationPolicy::Accessory);
            }
            if !background {
                show(app.handle());
            }
            start(app.handle(), engine);
            Ok(())
        })
        .build(context)
        .expect("the window system is not available")
        .run(|handle, event| match event {
            // The last window is closed. A game may still need his voice.
            RunEvent::ExitRequested { code: None, api, .. } if !handle.state::<App>().engine.is_alone() => {
                api.prevent_exit();
                #[cfg(target_os = "macos")]
                let _ = handle.set_activation_policy(tauri::ActivationPolicy::Accessory);
            }
            RunEvent::Exit => {
                // The process ends without running destructors, and the model is a process of its own.
                let engine = handle.state::<App>().engine.clone();
                tauri::async_runtime::block_on(engine.rest());
                server::close_door(engine.home());
            }
            #[cfg(target_os = "macos")]
            RunEvent::Reopen { .. } => show(handle),
            _ => {}
        });
}

fn start(handle: &AppHandle, engine: Arc<Engine>) {
    let home = engine.home();
    let set_up = Installed::load(home).launcher.is_some();
    if set_up {
        if let Err(e) = remember_program(home).and_then(|()| minecraft::renew(home, &the_mod(handle.package_info())?)) {
            // A running game holds its files; the next start brings the new mod.
            eprintln!("{e}");
        }
        let warm = engine.clone();
        tauri::async_runtime::spawn(async move { warm.warm_up().await });
    }
    let door = engine.clone();
    tauri::async_runtime::spawn(async move {
        if let Err(e) = server::serve(door, std::future::pending()).await {
            eprintln!("door: {e}");
        }
    });
    let told = handle.clone();
    tauri::async_runtime::spawn(async move {
        told_to_leave().await;
        told.exit(0);
    });
    let handle = handle.clone();
    tauri::async_runtime::spawn(async move {
        loop {
            tokio::time::sleep(Duration::from_secs(5)).await;
            if engine.is_forgotten() && handle.webview_windows().is_empty() {
                handle.exit(0);
            }
        }
    });
}

/// Activity Monitor, `kill` and Ctrl+C ask with a signal. Without this the model would stay in memory on its own.
#[cfg(unix)]
async fn told_to_leave() {
    use tokio::signal::unix::{signal, SignalKind};
    if let (Ok(mut end), Ok(mut stop)) = (signal(SignalKind::terminate()), signal(SignalKind::interrupt())) {
        tokio::select! {
            _ = end.recv() => {}
            _ = stop.recv() => {}
        }
    } else {
        std::future::pending::<()>().await;
    }
}

/// Windows has no such question for a program with a window; the next start ends what was left behind.
#[cfg(not(unix))]
async fn told_to_leave() {
    std::future::pending::<()>().await;
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_program_that_was_not_moved_is_noticed() {
        assert!(is_temporary(Path::new("/Volumes/Borya/Borya.app")));
        assert!(is_temporary(Path::new("/private/var/folders/x/AppTranslocation/1/d/Borya.app")));
        assert!(!is_temporary(Path::new("/Applications/Borya.app")));
    }

    #[test]
    fn the_wave_file_is_as_long_as_it_says() {
        let file = wav(44_100, &[0.0, 1.0, -1.0]);
        assert_eq!(file.len(), 50);
        assert_eq!(u32::from_le_bytes(file[4..8].try_into().unwrap()) as usize, file.len() - 8);
        assert_eq!(&file[46..48], &32767i16.to_le_bytes());
    }
}
