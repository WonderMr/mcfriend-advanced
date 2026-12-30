//! Downloads that continue where they stopped and are used only when the checksum is right.

use std::path::{Component, Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::Duration;

use sha2::{Digest, Sha256};
use tokio::io::{AsyncReadExt, AsyncWriteExt};

use crate::catalog::{Item, Pack};
use crate::home::Home;

const TRIES: u32 = 5;

/// Tells the page how many bytes are there; stops the download when the person asks.
pub struct Progress<'a> {
    pub report: &'a (dyn Fn(u64) + Send + Sync),
    pub stop: &'a AtomicBool,
}

impl Progress<'_> {
    fn stopped(&self) -> Result<(), String> {
        if self.stop.load(Ordering::Relaxed) { Err("stopped".into()) } else { Ok(()) }
    }
}

pub fn folder(home: &Home, item: &Item) -> PathBuf {
    home.models().join(item.name)
}

/// The finished item, if it is there. The mark is written after everything else.
pub fn ready(home: &Home, item: &Item) -> Option<PathBuf> {
    let dir = folder(home, item);
    let marked = std::fs::read_to_string(dir.join(".ready")).is_ok_and(|text| text == item.sha256);
    (marked && dir.join(item.proof).is_file()).then_some(dir)
}

/// Downloads, checks and unpacks one item. Does nothing when it is already there.
pub async fn fetch(home: &Home, item: Item, progress: &Progress<'_>) -> Result<PathBuf, String> {
    if let Some(dir) = ready(home, &item) {
        (progress.report)(item.bytes);
        return Ok(dir);
    }
    let file = home.downloads().join(item.sha256);
    get(item.url, &file, item.bytes, item.sha256, progress).await?;
    let dir = folder(home, &item);
    let target = dir.clone();
    tokio::task::spawn_blocking(move || put(&item, &file, &target)).await.map_err(|e| e.to_string())??;
    Ok(dir)
}

fn put(item: &Item, file: &Path, dir: &Path) -> Result<(), String> {
    let fail = |e: std::io::Error| format!("{}: {e}", item.name);
    // Half an old folder must not mix with the new one.
    if dir.exists() {
        std::fs::remove_dir_all(dir).map_err(fail)?;
    }
    std::fs::create_dir_all(dir).map_err(fail)?;
    match item.pack {
        Pack::File => std::fs::rename(file, dir.join(item.proof)).map_err(fail)?,
        Pack::TarBz2 => untar(bzip2::read::BzDecoder::new(open(file).map_err(fail)?), dir).map_err(fail)?,
        Pack::TarGz => untar(flate2::read::GzDecoder::new(open(file).map_err(fail)?), dir).map_err(fail)?,
        Pack::Zip => unzip(open(file).map_err(fail)?, dir).map_err(fail)?,
    }
    if !dir.join(item.proof).is_file() {
        return Err(format!("{}: {} is missing after unpacking", item.name, item.proof));
    }
    std::fs::write(dir.join(".ready"), item.sha256).map_err(fail)?;
    let _ = std::fs::remove_file(file);
    Ok(())
}

fn open(file: &Path) -> std::io::Result<std::io::BufReader<std::fs::File>> {
    std::fs::File::open(file).map(std::io::BufReader::new)
}

/// Brings the file to `path` with exactly this content, continuing an earlier attempt.
pub async fn get(url: &str, path: &Path, bytes: u64, sha256: &str, progress: &Progress<'_>) -> Result<(), String> {
    let client = reqwest::Client::builder()
        .https_only(!cfg!(test))
        .connect_timeout(Duration::from_secs(20))
        // No limit for the whole file, a slow line is not an error. Silence is.
        .read_timeout(Duration::from_secs(60))
        .build()
        .map_err(|e| e.to_string())?;
    if let Some(dir) = path.parent() {
        tokio::fs::create_dir_all(dir).await.map_err(|e| e.to_string())?;
    }
    let mut why = String::new();
    for attempt in 0..TRIES {
        if attempt > 0 {
            tokio::time::sleep(Duration::from_secs(1 << attempt)).await;
        }
        progress.stopped()?;
        match more(&client, url, path, bytes, progress).await {
            Ok(()) if digest(path).await? == sha256 => return Ok(()),
            Ok(()) => {
                // The right length with the wrong content cannot be continued.
                tokio::fs::remove_file(path).await.map_err(|e| e.to_string())?;
                why = "the checksum is wrong".into();
            }
            Err(_) if progress.stop.load(Ordering::Relaxed) => return Err("stopped".into()),
            Err(e) => why = e,
        }
    }
    Err(format!("download failed: {why}"))
}

async fn more(client: &reqwest::Client, url: &str, path: &Path, bytes: u64, progress: &Progress<'_>) -> Result<(), String> {
    let mut have = tokio::fs::metadata(path).await.map_or(0, |m| m.len());
    if have > bytes {
        tokio::fs::remove_file(path).await.map_err(|e| e.to_string())?;
        have = 0;
    }
    if have == bytes {
        return Ok(());
    }
    let mut request = client.get(url);
    if have > 0 {
        request = request.header(reqwest::header::RANGE, format!("bytes={have}-"));
    }
    let mut reply = request.send().await.and_then(reqwest::Response::error_for_status).map_err(|e| e.without_url().to_string())?;
    // A server that ignores the range sends the file from the beginning.
    let continues = have > 0 && reply.status() == reqwest::StatusCode::PARTIAL_CONTENT;
    if continues {
        let place = reply.headers().get(reqwest::header::CONTENT_RANGE).and_then(|range| range.to_str().ok());
        if !place.is_some_and(|range| range.starts_with(&format!("bytes {have}-"))) {
            // Another part of the file must not be glued to this one, and asking again would bring the same.
            tokio::fs::remove_file(path).await.map_err(|e| e.to_string())?;
            return Err("the server continued from another place".into());
        }
    } else {
        have = 0;
    }
    let mut file = tokio::fs::OpenOptions::new()
        .create(true)
        .write(true)
        .append(continues)
        .truncate(!continues)
        .open(path)
        .await
        .map_err(|e| e.to_string())?;
    let mut too_long = false;
    let outcome = async {
        while let Some(part) = reply.chunk().await.map_err(|e| e.without_url().to_string())? {
            have += part.len() as u64;
            if have > bytes {
                too_long = true;
                return Err("the file is longer than it should be".to_string());
            }
            file.write_all(&part).await.map_err(|e| e.to_string())?;
            (progress.report)(have);
            progress.stopped()?;
        }
        Ok(())
    }
    .await;
    let flushed = file.flush().await;
    // Closed first: Windows does not delete an open file at once.
    drop(file);
    if too_long {
        // This is another file, so there is nothing to continue.
        tokio::fs::remove_file(path).await.map_err(|e| e.to_string())?;
    }
    outcome?;
    flushed.map_err(|e| e.to_string())?;
    if have == bytes { Ok(()) } else { Err("the connection was cut".into()) }
}

/// The file is there and has exactly this content.
pub async fn is_whole(path: &Path, sha256: &str) -> bool {
    digest(path).await.is_ok_and(|sum| sum == sha256)
}

async fn digest(path: &Path) -> Result<String, String> {
    let mut file = tokio::fs::File::open(path).await.map_err(|e| e.to_string())?;
    let mut sum = Sha256::new();
    let mut part = vec![0; 1 << 20];
    loop {
        let n = file.read(&mut part).await.map_err(|e| e.to_string())?;
        if n == 0 {
            break;
        }
        sum.update(&part[..n]);
    }
    Ok(sum.finalize().iter().map(|b| format!("{b:02x}")).collect())
}

/// The path inside the archive without its top folder, or nothing for the folder itself and for a path that climbs out.
fn inner(path: &Path) -> Option<PathBuf> {
    let parts: Vec<_> = path.components().filter(|c| !matches!(c, Component::CurDir)).collect();
    let normal = parts.iter().all(|c| matches!(c, Component::Normal(_)));
    (normal && parts.len() > 1).then(|| parts[1..].iter().collect())
}

fn untar(source: impl std::io::Read, dir: &Path) -> std::io::Result<()> {
    let mut links = Vec::new();
    for entry in tar::Archive::new(source).entries()? {
        let mut entry = entry?;
        let kind = entry.header().entry_type();
        let Some(path) = inner(&entry.path()?) else { continue };
        let to = dir.join(&path);
        if kind.is_dir() {
            std::fs::create_dir_all(&to)?;
        } else if kind.is_file() {
            if let Some(parent) = to.parent() {
                std::fs::create_dir_all(parent)?;
            }
            entry.unpack(&to)?;
        } else if kind.is_symlink() {
            // llama.cpp names its libraries through links. Only a plain neighbour is allowed.
            if let Some(target) = entry.link_name()? {
                if target.components().count() == 1 && matches!(target.components().next(), Some(Component::Normal(_))) {
                    links.push((to.with_file_name(target.as_os_str()), to));
                }
            }
        }
    }
    place_links(links)
}

#[cfg(unix)]
fn place_links(links: Vec<(PathBuf, PathBuf)>) -> std::io::Result<()> {
    links.into_iter().try_for_each(|(target, link)| std::os::unix::fs::symlink(target.file_name().unwrap_or_default(), link))
}

/// Links need special rights on Windows, copies do not. A link may point to another link, hence the rounds.
#[cfg(not(unix))]
fn place_links(mut links: Vec<(PathBuf, PathBuf)>) -> std::io::Result<()> {
    for _ in 0..links.len() {
        links.retain(|(target, link)| std::fs::copy(target, link).is_err());
    }
    Ok(())
}

fn unzip(source: impl std::io::Read + std::io::Seek, dir: &Path) -> std::io::Result<()> {
    let mut archive = zip::ZipArchive::new(source)?;
    // The Windows archive of llama.cpp has no top folder.
    let mut flat = false;
    for index in 0..archive.len() {
        let entry = archive.by_index(index)?;
        flat |= entry.is_file() && entry.enclosed_name().is_some_and(|name| name.components().count() == 1);
    }
    for index in 0..archive.len() {
        let mut entry = archive.by_index(index)?;
        let Some(name) = entry.enclosed_name() else { continue };
        let Some(path) = (if flat { Some(name) } else { inner(&name) }) else { continue };
        let to = dir.join(path);
        if entry.is_dir() {
            std::fs::create_dir_all(&to)?;
            continue;
        }
        if let Some(parent) = to.parent() {
            std::fs::create_dir_all(parent)?;
        }
        std::io::copy(&mut entry, &mut std::fs::File::create(&to)?)?;
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::{Arc, Mutex};
    use tokio::io::AsyncBufReadExt;

    const CONTENT: &[u8] = b"0123456789abcdefghij";

    fn sum(of: &[u8]) -> String {
        Sha256::digest(of).iter().map(|b| format!("{b:02x}")).collect()
    }

    /// Gives `first` bytes on the first request and the rest later. Returns the ranges that were asked for.
    async fn shaky(content: &'static [u8], first: usize, ranges: bool) -> (String, Arc<Mutex<Vec<String>>>) {
        serving(content, first, ranges, 0).await
    }

    /// The same, but the server continues `slip` bytes later than it was asked to.
    async fn serving(content: &'static [u8], first: usize, ranges: bool, slip: usize) -> (String, Arc<Mutex<Vec<String>>>) {
        let door = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let address = format!("http://{}/file", door.local_addr().unwrap());
        let asked = Arc::new(Mutex::new(Vec::new()));
        let log = Arc::clone(&asked);
        tokio::spawn(async move {
            for turn in 0.. {
                let (line, _) = door.accept().await.unwrap();
                let mut line = tokio::io::BufReader::new(line);
                let (mut from, mut range) = (0, String::new());
                loop {
                    let mut head = String::new();
                    line.read_line(&mut head).await.unwrap();
                    if let Some(r) = head.to_lowercase().strip_prefix("range: ") {
                        range = r.trim().to_string();
                        from = range.trim_start_matches("bytes=").trim_end_matches('-').parse().unwrap();
                    }
                    if head.trim().is_empty() { break }
                }
                log.lock().unwrap().push(range);
                let continued = ranges && from > 0;
                let from = if continued { from + slip } else { 0 };
                let part = &content[from..];
                let status = if continued {
                    format!("206 Partial Content\r\ncontent-range: bytes {from}-{}/{}", content.len() - 1, content.len())
                } else {
                    "200 OK".into()
                };
                let head = format!("HTTP/1.1 {status}\r\ncontent-length: {}\r\nconnection: close\r\n\r\n", part.len());
                line.write_all(head.as_bytes()).await.unwrap();
                let part = if turn == 0 { &part[..first.min(part.len())] } else { part };
                line.write_all(part).await.unwrap();
                line.shutdown().await.ok();
            }
        });
        (address, asked)
    }

    fn quiet(stop: &AtomicBool) -> Progress<'_> {
        Progress { report: &|_| {}, stop }
    }

    #[tokio::test]
    async fn continues_where_it_stopped() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("f");
        let (url, asked) = shaky(CONTENT, 7, true).await;
        let stop = AtomicBool::new(false);
        get(&url, &path, 20, &sum(CONTENT), &quiet(&stop)).await.unwrap();
        assert_eq!(std::fs::read(&path).unwrap(), CONTENT);
        assert_eq!(*asked.lock().unwrap(), ["", "bytes=7-"]);
    }

    #[tokio::test]
    async fn starts_again_when_the_server_cannot_continue() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("f");
        let (url, _) = shaky(CONTENT, 7, false).await;
        let stop = AtomicBool::new(false);
        get(&url, &path, 20, &sum(CONTENT), &quiet(&stop)).await.unwrap();
        assert_eq!(std::fs::read(&path).unwrap(), CONTENT);
    }

    #[tokio::test]
    async fn another_part_of_the_file_is_not_glued_on() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("f");
        let (url, asked) = serving(CONTENT, 7, true, 3).await;
        let stop = AtomicBool::new(false);
        get(&url, &path, 20, &sum(CONTENT), &quiet(&stop)).await.unwrap();
        assert_eq!(std::fs::read(&path).unwrap(), CONTENT);
        assert_eq!(*asked.lock().unwrap(), ["", "bytes=7-", ""]);
    }

    #[tokio::test]
    async fn a_longer_file_leaves_nothing_to_continue() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("f");
        std::fs::write(&path, &CONTENT[..5]).unwrap();
        let (url, _) = shaky(CONTENT, 100, true).await;
        let stop = AtomicBool::new(false);
        let client = reqwest::Client::new();
        assert!(more(&client, &url, &path, 12, &quiet(&stop)).await.unwrap_err().contains("longer"));
        assert!(!path.exists());
    }

    #[tokio::test]
    async fn a_damaged_leftover_is_replaced() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("f");
        std::fs::write(&path, b"XXXXXXXXXX").unwrap();
        let (url, _) = shaky(CONTENT, 100, true).await;
        let stop = AtomicBool::new(false);
        get(&url, &path, 20, &sum(CONTENT), &quiet(&stop)).await.unwrap();
        assert_eq!(std::fs::read(&path).unwrap(), CONTENT);
    }

    #[tokio::test]
    async fn stops_when_asked() {
        let dir = tempfile::tempdir().unwrap();
        let (url, _) = shaky(CONTENT, 100, true).await;
        let stop = AtomicBool::new(true);
        assert_eq!(get(&url, &dir.path().join("f"), 20, &sum(CONTENT), &quiet(&stop)).await, Err("stopped".into()));
    }

    #[test]
    fn an_archive_cannot_write_outside() {
        assert_eq!(inner(Path::new("top/a/b.txt")), Some("a/b.txt".into()));
        assert_eq!(inner(Path::new("./top/a")), Some("a".into()));
        for path in ["top", "top/../../x", "/etc/passwd", "../x"] {
            assert_eq!(inner(Path::new(path)), None, "{path}");
        }
    }

    #[test]
    fn links_become_copies_and_the_top_folder_is_dropped() {
        let mut archive = tar::Builder::new(Vec::new());
        let mut head = tar::Header::new_gnu();
        head.set_size(3);
        head.set_mode(0o755);
        archive.append_data(&mut head, "llama/lib.1.dylib", &b"abc"[..]).unwrap();
        for (name, target) in [("llama/lib.dylib", "lib.0.dylib"), ("llama/lib.0.dylib", "lib.1.dylib"), ("llama/bad", "../../x")] {
            let mut head = tar::Header::new_gnu();
            head.set_entry_type(tar::EntryType::Symlink);
            head.set_size(0);
            archive.append_link(&mut head, name, target).unwrap();
        }
        let dir = tempfile::tempdir().unwrap();
        untar(&archive.into_inner().unwrap()[..], dir.path()).unwrap();
        assert_eq!(std::fs::read(dir.path().join("lib.dylib")).unwrap(), b"abc");
        assert!(!dir.path().join("bad").exists());
    }
}
