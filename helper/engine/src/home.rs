//! Where the helper keeps its things. Everything lives in one folder, so removing it removes everything.

use std::path::{Path, PathBuf};

/// On Windows the installer puts the program itself into `%LOCALAPPDATA%\Borya`, and removing the data must not touch it.
/// The mod looks for the same folder, see `HelperLink.home()`.
const FOLDER: &str = if cfg!(windows) { "Borya data" } else { "Borya" };

#[derive(Clone, Debug)]
pub struct Home(PathBuf);

impl Home {
    /// `~/Library/Application Support/Borya` on a Mac, `%LOCALAPPDATA%\Borya data` on Windows.
    pub fn find() -> Result<Self, String> {
        let dirs = directories::BaseDirs::new().ok_or("no home folder")?;
        Ok(Self(dirs.data_local_dir().join(FOLDER)))
    }

    pub fn at(path: impl Into<PathBuf>) -> Self {
        Self(path.into())
    }

    pub fn path(&self) -> &Path {
        &self.0
    }

    pub fn models(&self) -> PathBuf {
        self.0.join("models")
    }

    pub fn downloads(&self) -> PathBuf {
        self.0.join("downloads")
    }

    pub fn settings(&self) -> PathBuf {
        self.0.join("settings.json")
    }

    /// Tells the mod where the running helper listens. It exists only while the helper runs.
    pub fn door(&self) -> PathBuf {
        self.0.join("running.json")
    }

    /// The number of the model's process, to end one that a crashed helper has left behind.
    pub fn runner(&self) -> PathBuf {
        self.0.join("runner.pid")
    }

    /// What the installer has done, so that it can undo exactly that.
    pub fn installed(&self) -> PathBuf {
        self.0.join("installed.json")
    }

    /// The game's own folder for Borya: other mods and worlds are elsewhere and stay untouched.
    pub fn game(&self) -> PathBuf {
        self.0.join("game")
    }
}

/// Writes the whole file or nothing: a crash in the middle must not damage what was there.
pub fn write_whole(path: &Path, content: &[u8]) -> std::io::Result<()> {
    write_with(path, content, false)
}

/// The same for a file that nobody but this user may read.
pub fn write_private(path: &Path, content: &[u8]) -> std::io::Result<()> {
    write_with(path, content, true)
}

fn write_with(path: &Path, content: &[u8], private: bool) -> std::io::Result<()> {
    use std::io::Write;
    if let Some(dir) = path.parent() {
        std::fs::create_dir_all(dir)?;
    }
    let mut name = path.file_name().unwrap_or_default().to_os_string();
    name.push(".new");
    let fresh = path.with_file_name(name);
    let mut options = std::fs::OpenOptions::new();
    options.write(true).create(true).truncate(true);
    #[cfg(unix)]
    if private {
        use std::os::unix::fs::OpenOptionsExt;
        // An old leftover would keep its own permissions.
        let _ = std::fs::remove_file(&fresh);
        options.mode(0o600);
    }
    #[cfg(not(unix))]
    let _ = private; // %LOCALAPPDATA% is already closed to other users.
    let mut file = options.open(&fresh)?;
    file.write_all(content)?;
    file.sync_all()?;
    drop(file);
    std::fs::rename(&fresh, path)
}
