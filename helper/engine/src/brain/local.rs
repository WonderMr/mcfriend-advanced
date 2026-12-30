//! The local model: llama.cpp's own server as a separate process, reachable from this computer only.

use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::time::{Duration, Instant};

use serde_json::{json, Value};
use sysinfo::{Pid, ProcessRefreshKind, ProcessesToUpdate, RefreshKind, System, UpdateKind};
use tokio::process::{Child, Command};

use super::{from_reqwest, from_status, Question, Trouble, PATIENCE};

/// Reading a model of 2.6 GB from a slow disk takes a while.
const WARM_UP: Duration = Duration::from_secs(180);

pub struct LocalModel {
    process: Child,
    line: Line,
}

/// The way to the running model. Every question takes its own copy, so nobody waits for somebody else's answer.
#[derive(Clone)]
pub struct Line {
    address: String,
    token: String,
    http: reqwest::Client,
}

impl LocalModel {
    /// Starts the server. The model is still being read when this returns, see [`Self::wait`].
    pub fn start(program: &Path, model: &Path, note: &Path) -> Result<Self, String> {
        end_left_behind(program, note);
        let port = free_port()?;
        let token = crate::random_token();
        let mut command = Command::new(program);
        command
            .args(["--host", "127.0.0.1", "--port", &port.to_string()])
            .arg("--model").arg(model)
            // Two places: the talk and the second look at the child's words each keep their own beginning read.
            .args(["--ctx-size", "8192", "--parallel", "2", "--reasoning", "off", "--no-webui", "--offline"])
            // The environment is closed to other users, the command line is not.
            .env("LLAMA_API_KEY", &token)
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .kill_on_drop(true);
        #[cfg(windows)]
        command.creation_flags(0x0800_0000); // CREATE_NO_WINDOW
        let process = command.spawn().map_err(|e| format!("the local model did not start: {e}"))?;
        if let Some(pid) = process.id() {
            let _ = std::fs::write(note, pid.to_string());
        }
        let http = reqwest::Client::builder().no_proxy().timeout(PATIENCE).build().map_err(|e| e.to_string())?;
        Ok(Self { process, line: Line { address: format!("http://127.0.0.1:{port}"), token, http } })
    }

    pub fn line(&self) -> Line {
        self.line.clone()
    }

    pub async fn wait(&mut self) -> Result<(), String> {
        let started = Instant::now();
        while started.elapsed() < WARM_UP {
            if let Ok(Some(status)) = self.process.try_wait() {
                return Err(format!("the local model stopped: {status}"));
            }
            let health = self.line.http.get(format!("{}/health", self.line.address)).timeout(Duration::from_secs(2)).send().await;
            // Somebody else may have taken the port in between; then our own server has ended.
            if health.is_ok_and(|reply| reply.status().is_success()) && self.is_running() {
                return Ok(());
            }
            tokio::time::sleep(Duration::from_millis(250)).await;
        }
        Err("the local model did not get ready in time".into())
    }

    pub fn is_running(&mut self) -> bool {
        matches!(self.process.try_wait(), Ok(None))
    }

    /// Ends the model and waits for its end: Windows does not delete the files of a program that still runs.
    pub async fn end(mut self) {
        let _ = self.process.kill().await;
    }

    /// A model that somebody else answers for, next to a process that only sleeps.
    #[cfg(all(test, unix))]
    pub fn pretending(address: String) -> Self {
        let process = Command::new("sleep").arg("60").kill_on_drop(true).spawn().unwrap();
        Self { process, line: Line { address, token: "x".into(), http: reqwest::Client::new() } }
    }
}

impl Line {
    pub async fn ask(&self, question: &Question) -> Result<String, Trouble> {
        let reply = self
            .http
            .post(format!("{}/v1/chat/completions", self.address))
            .bearer_auth(&self.token)
            .json(&json!({
                "messages": [
                    {"role": "system", "content": question.system},
                    {"role": "user", "content": question.user},
                ],
                "max_tokens": question.max_tokens,
                "temperature": if question.exact { 0.0 } else { 0.7 },
                "top_p": 0.9,
                "repeat_penalty": 1.05,
                "cache_prompt": true,
            }))
            .send()
            .await
            .map_err(|e| from_reqwest(&e))?;
        if !reply.status().is_success() {
            return Err(from_status(reply.status()));
        }
        let reply: Value = reply.json().await.map_err(|_| Trouble::Other("the local model's reply cannot be read".into()))?;
        let choice = &reply["choices"][0];
        let text = choice["message"]["content"].as_str().unwrap_or_default().trim();
        let text = if choice["finish_reason"] == "length" { whole_sentences(text) } else { text };
        if text.is_empty() { Err(Trouble::Declined) } else { Ok(text.to_string()) }
    }
}

/// Cuts a reply that ran out of tokens after its last finished sentence.
fn whole_sentences(text: &str) -> &str {
    text.rfind(['.', '!', '?', '…']).map_or("", |at| {
        let end = at + text[at..].chars().next().map_or(0, char::len_utf8);
        &text[..end]
    })
}

/// A helper that crashed could not end its model, and the model holds gigabytes of memory.
/// The number may belong to somebody else by now, so the program behind it is compared first.
pub fn end_left_behind(program: &Path, note: &Path) {
    let Some(pid) = std::fs::read_to_string(note).ok().and_then(|text| text.trim().parse::<u32>().ok()) else { return };
    let _ = std::fs::remove_file(note);
    end_process(pid, program);
}

/// Ends the process with this number if it runs this very program, and waits until it is gone.
pub fn end_process(pid: u32, program: &Path) {
    // An old note may by chance name this very process.
    if pid == std::process::id() {
        return;
    }
    let pid = Pid::from_u32(pid);
    let what = ProcessRefreshKind::nothing().with_exe(UpdateKind::Always);
    let Ok(mut system) = System::new_with_specifics(RefreshKind::nothing()) else { return };
    system.refresh_processes_specifics(ProcessesToUpdate::Some(&[pid]), true, what);
    let same = |exe: &Path| std::fs::canonicalize(exe).is_ok_and(|exe| std::fs::canonicalize(program).is_ok_and(|program| exe == program));
    if let Some(process) = system.process(pid).filter(|process| process.exe().is_some_and(same)) {
        process.kill();
        // Windows does not delete the files of a program that is still ending.
        for _ in 0..50 {
            if system.refresh_processes_specifics(ProcessesToUpdate::Some(&[pid]), true, ProcessRefreshKind::nothing()) == 0 {
                break;
            }
            std::thread::sleep(Duration::from_millis(100));
        }
    }
}

fn free_port() -> Result<u16, String> {
    std::net::TcpListener::bind("127.0.0.1:0").and_then(|door| door.local_addr()).map(|a| a.port()).map_err(|e| e.to_string())
}

/// The unpacked archive keeps the server in a folder named after its version.
pub fn find_server(dir: &Path) -> Option<PathBuf> {
    let name = if cfg!(windows) { "llama-server.exe" } else { "llama-server" };
    let direct = dir.join(name);
    if direct.is_file() {
        return Some(direct);
    }
    std::fs::read_dir(dir).ok()?.flatten().map(|entry| entry.path().join(name)).find(|path| path.is_file())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_cut_reply_ends_with_a_sentence() {
        assert_eq!(whole_sentences("Мур! Пойдём к ре"), "Мур!");
        assert_eq!(whole_sentences("Жду… и ещё"), "Жду…");
        assert_eq!(whole_sentences("Пойдём к"), "");
    }

    #[cfg(unix)]
    #[test]
    fn only_our_own_program_is_ended() {
        let sleep = Path::new("/bin/sleep");
        let mut left = std::process::Command::new(sleep).arg("60").spawn().unwrap();
        end_process(left.id(), Path::new("/bin/ls"));
        assert!(left.try_wait().unwrap().is_none(), "the number belongs to another program");
        let dir = tempfile::tempdir().unwrap();
        let note = dir.path().join("runner.pid");
        std::fs::write(&note, left.id().to_string()).unwrap();
        // An ended program is there until its parent asks for the outcome; a crashed parent is replaced by the system.
        let gone = std::thread::spawn(move || left.wait().unwrap());
        end_left_behind(sleep, &note);
        assert!(!gone.join().unwrap().success() && !note.exists());
    }
}
