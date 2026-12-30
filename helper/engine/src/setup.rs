//! Everything the installer does, step by step, so that it can be stopped and continued.

use std::path::Path;
use std::sync::atomic::{AtomicBool, Ordering};

use serde::Serialize;

use crate::catalog::{self, Item};
use crate::download::{fetch, ready, Progress};
use crate::home::Home;
use crate::settings::{Provider, Settings};
use crate::brain::local::{end_left_behind, end_process, find_server};
use crate::{keys, minecraft, server};

/// Unpacked models, the game's own files and a little air.
const SPARE: u64 = 1_500_000_000;

/// What these settings need, in the order of downloading: ears and voice first, they work with every provider.
pub fn needed(settings: &Settings) -> Result<Vec<Item>, String> {
    let mut items = vec![catalog::EARS, catalog::VOICE];
    if settings.provider == Provider::Local {
        items.push(catalog::RUNNER.ok_or("a local model cannot run on this computer")?);
        items.push(catalog::local_model(&settings.local_model).ok_or("no local model is chosen")?);
    }
    Ok(items)
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize)]
pub struct Size {
    /// Still to be downloaded.
    pub download: u64,
    /// Must be free on the disk before it starts.
    pub disk: u64,
}

pub fn size(home: &Home, settings: &Settings) -> Result<Size, String> {
    let half_done = |item: &Item| std::fs::metadata(home.downloads().join(item.sha256)).map_or(0, |file| file.len());
    let download = needed(settings)?
        .iter()
        .filter(|item| ready(home, item).is_none())
        .map(|item| item.bytes.saturating_sub(half_done(item)))
        .sum::<u64>();
    Ok(Size { download, disk: download + SPARE })
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
#[serde(tag = "at", rename_all = "snake_case")]
pub enum Step {
    Download { name: &'static str, have: u64, all: u64 },
    Unpack { name: &'static str },
    Minecraft,
    Done,
}

pub struct Work<'a> {
    pub home: &'a Home,
    pub settings: &'a Settings,
    pub character: &'a str,
    pub minecraft: &'a Path,
    pub the_mod: &'a Path,
    pub memory: u64,
    pub report: &'a (dyn Fn(Step) + Send + Sync),
    pub stop: &'a AtomicBool,
}

pub async fn set_up(work: Work<'_>) -> Result<(), String> {
    let Work { home, settings, report, stop, .. } = work;
    settings.check().map_err(|why| format!("not allowed by the settings: {why:?}"))?;
    // Better to hear about the launcher now than after an hour of downloading.
    if minecraft::look(work.minecraft) != minecraft::Launcher::Found {
        return Err("the launcher has never been opened".into());
    }
    let items = needed(settings)?;
    let all = items.iter().map(|item| item.bytes).sum();
    let mut before = 0;
    for item in items {
        let told = |have: u64| {
            report(Step::Download { name: item.name, have: before + have, all });
            if have == item.bytes {
                report(Step::Unpack { name: item.name });
            }
        };
        fetch(home, item, &Progress { report: &told, stop }).await?;
        before += item.bytes;
    }
    if stop.load(Ordering::Relaxed) {
        return Err("stopped".into());
    }
    report(Step::Minecraft);
    minecraft::install(home, work.minecraft, work.the_mod, work.character, work.memory, &Progress { report: &|_| {}, stop }).await?;
    // What is left there belongs to a choice that was changed.
    let _ = std::fs::remove_dir_all(home.downloads());
    report(Step::Done);
    Ok(())
}

/// Ends a Borya that runs next to a game, or a model that a crash left behind: files in use cannot be removed on Windows.
pub fn end_running(home: &Home, program: &Path) {
    if let Some(pid) = server::pid(home) {
        end_process(pid, program);
    }
    if let Some(runner) = catalog::RUNNER.and_then(|item| ready(home, &item)).and_then(|dir| find_server(&dir)) {
        end_left_behind(&runner, &home.runner());
    }
}

/// Removes everything that was put on this computer. Gives back where the worlds are now, if they were kept.
pub fn remove(home: &Home, with_worlds: bool) -> Result<Removed, String> {
    // The keys go first: they must not stay when a file is in use and the rest has to be repeated.
    let keys_left = keys::forget_all().is_err();
    Ok(Removed { worlds: minecraft::uninstall(home, with_worlds)?, keys_left })
}

#[derive(Debug, Serialize)]
pub struct Removed {
    /// Where the worlds were moved to, when they were kept.
    pub worlds: Option<std::path::PathBuf>,
    /// The system would not let the keys be deleted, so the person has to look there.
    pub keys_left: bool,
}

#[cfg(test)]
mod tests {
    use super::*;

    fn local(model: &str) -> Settings {
        Settings { provider: Provider::Local, local_model: model.into(), ..Default::default() }
    }

    #[test]
    fn ears_and_voice_are_always_needed_and_a_model_only_locally() {
        assert_eq!(needed(&Settings::default()).unwrap().len(), 2);
        assert_eq!(needed(&local(catalog::QWEN.name)).unwrap().last().unwrap().name, catalog::QWEN.name);
        assert!(needed(&local("something else")).is_err());
    }

    #[test]
    fn the_size_gets_smaller_with_every_downloaded_part() {
        let dir = tempfile::tempdir().unwrap();
        let home = Home::at(dir.path());
        let whole = size(&home, &Settings::default()).unwrap().download;
        assert_eq!(whole, catalog::EARS.bytes + catalog::VOICE.bytes);
        std::fs::create_dir_all(home.downloads()).unwrap();
        std::fs::write(home.downloads().join(catalog::EARS.sha256), vec![0; 1000]).unwrap();
        // Half of a model that is not chosen any more does not make the chosen ones smaller.
        std::fs::write(home.downloads().join(catalog::QWEN.sha256), vec![0; 5000]).unwrap();
        assert_eq!(size(&home, &Settings::default()).unwrap().download, whole - 1000);
    }

    #[tokio::test]
    async fn without_a_launcher_nothing_is_downloaded() {
        let dir = tempfile::tempdir().unwrap();
        let home = Home::at(dir.path().join("Borya"));
        let stop = AtomicBool::new(false);
        let outcome = set_up(Work {
            home: &home,
            settings: &Settings::default(),
            character: "curious",
            minecraft: &dir.path().join("minecraft"),
            the_mod: Path::new("borya.jar"),
            memory: 0,
            report: &|step| panic!("{step:?}"),
            stop: &stop,
        })
        .await;
        assert_eq!(outcome, Err("the launcher has never been opened".into()));
        assert!(!home.path().exists());
    }
}
