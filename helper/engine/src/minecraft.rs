//! Puts Borya into the official Minecraft Launcher as a separate profile with its own folder, and takes him out again.
//!
//! Other profiles, mods and worlds are not touched: the only shared file that changes is the list of profiles, and a copy
//! of it is made first.

use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

use crate::download::{get, is_whole, Progress};
use crate::home::{write_whole, Home};

pub const GAME: &str = "1.21.1";
pub const LOADER: &str = "0.20.1";
const PROFILE: &str = "borya";
const PROFILE_FILES: [&str; 2] = ["launcher_profiles.json", "launcher_profiles_microsoft_store.json"];
const COPY: &str = ".before-borya";

const FABRIC_API_URL: &str = "https://cdn.modrinth.com/data/P7dR8mSH/versions/xAFIszFy/fabric-api-0.116.19%2B1.21.1.jar";
const FABRIC_API_BYTES: u64 = 2_453_994;
const FABRIC_API_SHA256: &str = include_str!("fabric-api.sha256");
const FABRIC_API_FILE: &str = "fabric-api-0.116.19+1.21.1.jar";
const MOD_FILE: &str = "borya.jar";

/// The characters of the cat; the mod knows the same names, see `Temper.java`. The first one is the usual Borya.
pub const CHARACTERS: [&str; 4] = ["curious", "playful", "quiet", "grumpy"];

/// The profile of the loader, exactly as Fabric publishes it: libraries with their addresses and checksums.
const LOADER_PROFILE: &str = include_str!("fabric-loader-0.20.1-1.21.1.json");

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Launcher {
    /// Ready for a new profile.
    Found,
    /// The launcher has never been opened: it makes its files on the first start.
    NeverOpened,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct Installed {
    /// The helper program, for the mod to start it.
    pub app: Option<PathBuf>,
    /// The folder of the launcher that got the profile.
    pub launcher: Option<PathBuf>,
    /// The version folder was not there before, so it goes away with Borya.
    pub made_version: bool,
}

impl Installed {
    pub fn load(home: &Home) -> Self {
        std::fs::read(home.installed()).ok().and_then(|text| serde_json::from_slice(&text).ok()).unwrap_or_default()
    }

    pub fn save(&self, home: &Home) -> Result<(), String> {
        let text = serde_json::to_vec_pretty(self).map_err(|e| e.to_string())?;
        write_whole(&home.installed(), &text).map_err(|e| e.to_string())
    }
}

/// The folder of the official launcher.
pub fn folder() -> Option<PathBuf> {
    let dirs = directories::BaseDirs::new()?;
    Some(if cfg!(target_os = "macos") {
        dirs.data_dir().join("minecraft")
    } else if cfg!(windows) {
        dirs.data_dir().join(".minecraft")
    } else {
        dirs.home_dir().join(".minecraft")
    })
}

pub fn look(minecraft: &Path) -> Launcher {
    if PROFILE_FILES.iter().any(|name| minecraft.join(name).is_file()) { Launcher::Found } else { Launcher::NeverOpened }
}

fn version_id() -> String {
    format!("fabric-loader-{LOADER}-{GAME}")
}

pub async fn install(home: &Home, minecraft: &Path, the_mod: &Path, character: &str, memory: u64, progress: &Progress<'_>) -> Result<(), String> {
    if look(minecraft) != Launcher::Found {
        return Err("the launcher has never been opened".into());
    }
    let mods = home.game().join("mods");
    let api = mods.join(FABRIC_API_FILE);
    let sha256 = FABRIC_API_SHA256.trim();
    if !is_whole(&api, sha256).await {
        // Not straight into the mods: the game would not start with half a file there.
        let fresh = home.downloads().join(sha256);
        get(FABRIC_API_URL, &fresh, FABRIC_API_BYTES, sha256, progress).await?;
        std::fs::create_dir_all(&mods).and_then(|()| std::fs::rename(&fresh, &api)).map_err(|e| format!("{FABRIC_API_FILE}: {e}"))?;
    }
    put_mod(&mods, the_mod)?;
    write_config(&home.game(), |config| {
        config["provider"] = json!("helper");
        config["enabled"] = json!(true);
    })?;
    set_character(home, character)?;
    let made_version = add_version(minecraft)?;
    add_profile(minecraft, &home.game(), memory)?;
    let before = Installed::load(home);
    Installed {
        launcher: Some(minecraft.to_path_buf()),
        made_version: made_version || before.made_version && before.launcher.as_deref() == Some(minecraft),
        ..before
    }
    .save(home)
}

/// Gives the game the mod that came with this version of the program. Does nothing before the first setup.
pub fn renew(home: &Home, the_mod: &Path) -> Result<(), String> {
    let mods = home.game().join("mods");
    let there = mods.join(MOD_FILE);
    if !there.is_file() {
        return Ok(());
    }
    let read = |path: &Path| std::fs::read(path).map_err(|e| format!("the mod: {e}"));
    if read(&there)? == read(the_mod)? { Ok(()) } else { put_mod(&mods, the_mod) }
}

fn put_mod(mods: &Path, the_mod: &Path) -> Result<(), String> {
    let fail = |e: std::io::Error| format!("the mod: {e}");
    let fresh = mods.join(format!("{MOD_FILE}.new"));
    std::fs::copy(the_mod, &fresh).map_err(fail)?;
    std::fs::rename(&fresh, mods.join(MOD_FILE)).map_err(fail)
}

fn config_file(game: &Path) -> PathBuf {
    game.join("config").join("mcfriend.json")
}

fn read_config(game: &Path) -> Value {
    std::fs::read(config_file(game)).ok().and_then(|text| serde_json::from_slice::<Value>(&text).ok()).filter(Value::is_object).unwrap_or_else(|| json!({}))
}

/// Changes the settings of the mod and keeps every other one that is there.
fn write_config(game: &Path, change: impl FnOnce(&mut Value)) -> Result<(), String> {
    let mut config = read_config(game);
    change(&mut config);
    write_whole(&config_file(game), config.to_string().as_bytes()).map_err(|e| format!("settings of the mod: {e}"))
}

/// What the cat is like, as the settings of the mod say.
pub fn character(home: &Home) -> String {
    let there = read_config(&home.game());
    CHARACTERS.into_iter().find(|id| there["character"] == *id).unwrap_or(CHARACTERS[0]).to_string()
}

/// A running game keeps the old one until its next start.
pub fn set_character(home: &Home, id: &str) -> Result<(), String> {
    if !CHARACTERS.contains(&id) {
        return Err(format!("unknown character {id}"));
    }
    write_config(&home.game(), |config| config["character"] = json!(id))
}

fn add_version(minecraft: &Path) -> Result<bool, String> {
    let fail = |e: std::io::Error| format!("the version folder: {e}");
    let id = version_id();
    let dir = minecraft.join("versions").join(&id);
    let made = !dir.exists();
    write_whole(&dir.join(format!("{id}.json")), LOADER_PROFILE.as_bytes()).map_err(fail)?;
    let jar = dir.join(format!("{id}.jar"));
    if !jar.exists() {
        // Fabric's own installer leaves an empty file here for older launchers.
        std::fs::write(jar, []).map_err(fail)?;
    }
    Ok(made)
}

fn add_profile(minecraft: &Path, game: &Path, memory: u64) -> Result<(), String> {
    change_profiles(minecraft, true, |profiles| {
        let created = profiles.get(PROFILE).and_then(|old| old["created"].as_str()).unwrap_or("2026-12-28T00:00:00.000Z").to_string();
        profiles.insert(PROFILE.into(), json!({
            "name": "Боря",
            "type": "custom",
            "icon": "Grass",
            "created": created,
            // The newest one is offered first.
            "lastUsed": now(),
            "lastVersionId": version_id(),
            "gameDir": game,
            "javaArgs": format!("-Xmx{}G -XX:+UseG1GC", game_memory(memory)),
        }));
    })
}

/// Gigabytes for the game: the model and the system need their part.
fn game_memory(memory: u64) -> u64 {
    match memory >> 30 {
        0..=7 => 2,
        8..=14 => 3,
        _ => 4,
    }
}

fn now() -> String {
    let seconds = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_or(0, |d| d.as_secs());
    let (days, rest) = ((seconds / 86_400) as i64, seconds % 86_400);
    // Civil date from days since 1970, after Howard Hinnant.
    let z = days + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z.rem_euclid(146_097);
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let (day, month) = (doy - (153 * mp + 2) / 5 + 1, if mp < 10 { mp + 3 } else { mp - 9 });
    let year = yoe + era * 400 + i64::from(month <= 2);
    format!("{year:04}-{month:02}-{day:02}T{:02}:{:02}:{:02}.000Z", rest / 3600, rest / 60 % 60, rest % 60)
}

type Profiles = serde_json::Map<String, Value>;

fn change_profiles(minecraft: &Path, copy: bool, change: impl Fn(&mut Profiles)) -> Result<(), String> {
    let mut changed = Vec::new();
    for name in PROFILE_FILES {
        let text = match std::fs::read(minecraft.join(name)) {
            Ok(text) => text,
            Err(e) if e.kind() == std::io::ErrorKind::NotFound => continue,
            Err(e) => return Err(format!("{name} cannot be read, nothing was changed: {e}")),
        };
        let mut all: Value = serde_json::from_slice(&text).map_err(|e| format!("{name} cannot be read, nothing was changed: {e}"))?;
        let profiles = all.get_mut("profiles").and_then(Value::as_object_mut).ok_or_else(|| format!("{name} has no list of profiles, nothing was changed"))?;
        change(profiles);
        changed.push((name, text, serde_json::to_vec_pretty(&all).map_err(|e| e.to_string())?));
    }
    for (name, before, after) in changed {
        let kept = minecraft.join(format!("{name}{COPY}"));
        if copy && !kept.exists() {
            std::fs::write(&kept, &before).map_err(|e| format!("a copy of {name}: {e}"))?;
        }
        write_whole(&minecraft.join(name), &after).map_err(|e| format!("{name}: {e}"))?;
    }
    Ok(())
}

/// Takes Borya out of the launcher and removes his folder. The worlds stay unless the person says otherwise.
pub fn uninstall(home: &Home, with_worlds: bool) -> Result<Option<PathBuf>, String> {
    let done = Installed::load(home);
    if let Some(minecraft) = &done.launcher {
        change_profiles(minecraft, false, |profiles| {
            profiles.remove(PROFILE);
        })?;
        if done.made_version {
            let used = PROFILE_FILES.iter().any(|name| std::fs::read_to_string(minecraft.join(name)).is_ok_and(|text| text.contains(&version_id())));
            let dir = minecraft.join("versions").join(version_id());
            if !used && dir.is_dir() {
                std::fs::remove_dir_all(dir).map_err(|e| format!("the version folder: {e}"))?;
            }
        }
        for name in PROFILE_FILES {
            let _ = std::fs::remove_file(minecraft.join(format!("{name}{COPY}")));
        }
    }
    let worlds = home.game().join("saves");
    let kept = if !with_worlds && worlds.is_dir() { Some(keep_worlds(home, &worlds)?) } else { None };
    if home.path().exists() {
        std::fs::remove_dir_all(home.path()).map_err(|e| format!("{}: {e}", home.path().display()))?;
    }
    Ok(kept)
}

/// Moves the worlds next to the removed folder, where nothing is overwritten.
fn keep_worlds(home: &Home, worlds: &Path) -> Result<PathBuf, String> {
    let parent = home.path().parent().ok_or("no folder for the worlds")?;
    let to = (1..1000)
        .map(|n| parent.join(if n == 1 { "Borya worlds".to_string() } else { format!("Borya worlds {n}") }))
        .find(|path| !path.exists())
        .ok_or("no free name for the worlds")?;
    std::fs::rename(worlds, &to).map_err(|e| format!("the worlds were not moved and stay in {}: {e}", worlds.display()))?;
    Ok(to)
}

#[cfg(test)]
mod tests {
    use super::*;

    const BEFORE: &str = r#"{"clientToken": "x", "profiles": {"zeta": {"name": "Mine", "gameDir": "/old"}, "alpha": {"name": "Other"}}, "settings": {"keepLauncherOpen": true}, "version": 3}"#;

    fn launcher() -> (tempfile::TempDir, Home, PathBuf) {
        let dir = tempfile::tempdir().unwrap();
        let home = Home::at(dir.path().join("Borya"));
        let minecraft = dir.path().join("minecraft");
        std::fs::create_dir_all(minecraft.join("versions/1.20.1")).unwrap();
        std::fs::create_dir_all(minecraft.join("mods")).unwrap();
        std::fs::write(minecraft.join("mods/other.jar"), "other").unwrap();
        std::fs::write(minecraft.join("launcher_profiles.json"), BEFORE).unwrap();
        // The API is there already, so the test needs no network.
        let source = dir.path().join("mod.jar");
        std::fs::write(&source, "mod").unwrap();
        (dir, home, minecraft)
    }

    fn put(home: &Home, minecraft: &Path) {
        std::fs::create_dir_all(home.game().join("mods")).unwrap();
        put_mod(&home.game().join("mods"), &minecraft.with_file_name("mod.jar")).unwrap();
        set_character(home, "quiet").unwrap();
        let made_version = add_version(minecraft).unwrap();
        add_profile(minecraft, &home.game(), 16 << 30).unwrap();
        Installed { launcher: Some(minecraft.into()), made_version, app: None }.save(home).unwrap();
    }

    fn profiles(minecraft: &Path) -> Value {
        serde_json::from_slice(&std::fs::read(minecraft.join("launcher_profiles.json")).unwrap()).unwrap()
    }

    #[test]
    fn others_stay_as_they_were_and_removal_leaves_no_trace() {
        let (_dir, home, minecraft) = launcher();
        put(&home, &minecraft);
        let after = profiles(&minecraft);
        assert_eq!(after["profiles"]["zeta"], json!({"name": "Mine", "gameDir": "/old"}));
        assert_eq!(after["settings"]["keepLauncherOpen"], json!(true));
        assert_eq!(after["profiles"]["borya"]["lastVersionId"], json!(version_id()));
        assert_eq!(after["profiles"]["borya"]["gameDir"], json!(home.game()));
        assert_eq!(std::fs::read_to_string(minecraft.join("launcher_profiles.json.before-borya")).unwrap(), BEFORE);

        assert_eq!(uninstall(&home, true).unwrap(), None);
        assert_eq!(profiles(&minecraft), serde_json::from_str::<Value>(BEFORE).unwrap());
        assert!(!home.path().exists() && !minecraft.join("versions").join(version_id()).exists());
        assert!(!minecraft.join("launcher_profiles.json.before-borya").exists());
        assert!(minecraft.join("mods/other.jar").exists() && minecraft.join("versions/1.20.1").exists());
    }

    #[test]
    fn the_order_of_profiles_is_kept() {
        let (_dir, home, minecraft) = launcher();
        put(&home, &minecraft);
        let text = std::fs::read_to_string(minecraft.join("launcher_profiles.json")).unwrap();
        assert!(text.find("zeta").unwrap() < text.find("alpha").unwrap());
    }

    #[test]
    fn a_new_version_of_the_mod_replaces_the_old_one_only_after_setup() {
        let (dir, home, minecraft) = launcher();
        let newer = dir.path().join("newer.jar");
        std::fs::write(&newer, "newer").unwrap();
        renew(&home, &newer).unwrap();
        assert!(!home.game().exists());
        put(&home, &minecraft);
        renew(&home, &newer).unwrap();
        assert_eq!(std::fs::read_to_string(home.game().join("mods/borya.jar")).unwrap(), "newer");
    }

    #[test]
    fn worlds_survive_the_removal() {
        let (dir, home, minecraft) = launcher();
        put(&home, &minecraft);
        std::fs::create_dir_all(home.game().join("saves/My world")).unwrap();
        let kept = uninstall(&home, false).unwrap().unwrap();
        assert_eq!(kept, dir.path().join("Borya worlds"));
        assert!(kept.join("My world").is_dir() && !home.path().exists());
    }

    #[test]
    fn a_version_that_was_there_or_is_used_stays() {
        let (_dir, home, minecraft) = launcher();
        std::fs::create_dir_all(minecraft.join("versions").join(version_id())).unwrap();
        put(&home, &minecraft);
        uninstall(&home, true).unwrap();
        assert!(minecraft.join("versions").join(version_id()).exists());
    }

    #[test]
    fn a_strange_list_of_profiles_is_not_touched() {
        let (_dir, home, minecraft) = launcher();
        for strange in ["not json", "{\"profiles\": []}"] {
            std::fs::write(minecraft.join("launcher_profiles.json"), strange).unwrap();
            assert!(add_profile(&minecraft, &home.game(), 0).is_err());
            assert_eq!(std::fs::read_to_string(minecraft.join("launcher_profiles.json")).unwrap(), strange);
        }
    }

    #[test]
    fn a_list_that_cannot_be_read_is_not_passed_over() {
        let (_dir, home, minecraft) = launcher();
        std::fs::create_dir(minecraft.join("launcher_profiles_microsoft_store.json")).unwrap();
        assert!(add_profile(&minecraft, &home.game(), 0).unwrap_err().contains("nothing was changed"));
        assert_eq!(std::fs::read_to_string(minecraft.join("launcher_profiles.json")).unwrap(), BEFORE);
    }

    #[test]
    fn settings_of_the_mod_are_kept() {
        let (_dir, home, _) = launcher();
        std::fs::create_dir_all(home.game().join("config")).unwrap();
        std::fs::write(home.game().join("config/mcfriend.json"), "{\"hearingRange\": 9.5, \"provider\": \"ollama\"}").unwrap();
        write_config(&home.game(), |config| config["provider"] = json!("helper")).unwrap();
        assert_eq!(character(&home), "curious");
        set_character(&home, "grumpy").unwrap();
        assert_eq!(character(&home), "grumpy");
        assert!(set_character(&home, "dragon").is_err());
        let config: Value = serde_json::from_slice(&std::fs::read(home.game().join("config/mcfriend.json")).unwrap()).unwrap();
        assert_eq!((&config["hearingRange"], &config["provider"]), (&json!(9.5), &json!("helper")));
    }

    #[test]
    fn a_launcher_that_was_never_opened_is_noticed() {
        let dir = tempfile::tempdir().unwrap();
        assert_eq!(look(dir.path()), Launcher::NeverOpened);
    }

    #[test]
    fn dates_are_written_like_the_launcher_does() {
        assert!(now().as_str() > "2026-12-01T00:00:00.000Z" && now().len() == 24);
    }

    #[test]
    fn the_loader_profile_is_the_right_one() {
        let profile: Value = serde_json::from_str(LOADER_PROFILE).unwrap();
        assert_eq!(profile["id"], json!(version_id()));
        assert_eq!(profile["inheritsFrom"], json!(GAME));
    }
}
