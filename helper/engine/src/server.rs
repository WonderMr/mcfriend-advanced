//! The door for the game: plain HTTP on 127.0.0.1, open only to who knows the token.

use std::sync::Arc;

use axum::body::Bytes;
use axum::extract::{DefaultBodyLimit, Request, State};
use axum::http::{header, HeaderMap, StatusCode};
use axum::middleware::{self, Next};
use axum::response::{IntoResponse, Response};
use axum::routing::{get, post};
use axum::{Json, Router};
use serde::Deserialize;
use serde_json::{json, Value};

use crate::brain::{Question, Trouble};
use crate::engine::Engine;
use crate::home::{write_private, Home};

/// The question of the mod with all the memory of the cat is a few kilobytes.
const LARGEST_BODY: usize = 64 * 1024;

#[derive(Clone)]
struct Door {
    engine: Arc<Engine>,
    token: Arc<str>,
}

/// Opens the door on a free port and writes for the mod where it is. Runs until `leave` ends.
pub async fn serve(engine: Arc<Engine>, leave: impl std::future::Future<Output = ()> + Send + 'static) -> Result<(), String> {
    let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.map_err(|e| e.to_string())?;
    let port = listener.local_addr().map_err(|e| e.to_string())?.port();
    let token = crate::random_token();
    let home = engine.home().clone();
    let file = home.door();
    let note = json!({"port": port, "token": token, "pid": std::process::id()});
    write_private(&file, note.to_string().as_bytes()).map_err(|e| format!("{}: {e}", file.display()))?;
    let outcome = axum::serve(listener, router(engine, &token)).with_graceful_shutdown(leave).await.map_err(|e| e.to_string());
    close_door(&home);
    outcome
}

/// Somebody answers at the address in the note. A note left by a crash leads nowhere.
pub fn is_open(home: &Home) -> bool {
    note(home).and_then(|note| note["port"].as_u64()).and_then(|port| u16::try_from(port).ok())
        .is_some_and(|port| std::net::TcpStream::connect_timeout(&([127, 0, 0, 1], port).into(), std::time::Duration::from_secs(2)).is_ok())
}

/// For a program that ends without waiting for [`serve`]: the mod must not look for it at the old address.
pub fn close_door(home: &Home) {
    if pid(home) == Some(std::process::id()) {
        let _ = std::fs::remove_file(home.door());
    }
}

/// The process that has written the note. It may be gone, and the number may belong to another program by now.
pub fn pid(home: &Home) -> Option<u32> {
    note(home)?["pid"].as_u64().and_then(|pid| u32::try_from(pid).ok())
}

fn note(home: &Home) -> Option<Value> {
    std::fs::read(home.door()).ok().and_then(|text| serde_json::from_slice(&text).ok())
}

pub fn router(engine: Arc<Engine>, token: &str) -> Router {
    let door = Door { engine, token: token.into() };
    Router::new()
        .route("/health", get(health))
        .route("/listen/start", post(listen))
        .route("/listen/stop", post(heard))
        .route("/listen/cancel", post(cancel))
        .route("/say", post(say))
        .route("/v1/chat/completions", post(think))
        .layer(DefaultBodyLimit::max(LARGEST_BODY))
        .layer(middleware::from_fn_with_state(door.clone(), guard))
        .with_state(door)
}

/// Lets in only the token, and never a browser: a web page must not be able to open the microphone.
async fn guard(State(door): State<Door>, request: Request, next: Next) -> Response {
    let headers = request.headers();
    let known = headers
        .get(header::AUTHORIZATION)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.strip_prefix("Bearer "))
        .is_some_and(|given| same(given.as_bytes(), door.token.as_bytes()));
    if !known || headers.contains_key(header::ORIGIN) {
        return StatusCode::UNAUTHORIZED.into_response();
    }
    door.engine.asked();
    next.run(request).await
}

/// Takes the same time for every wrong token of the right length.
fn same(a: &[u8], b: &[u8]) -> bool {
    a.len() == b.len() && a.iter().zip(b).fold(0, |all, (x, y)| all | (x ^ y)) == 0
}

async fn health(State(door): State<Door>) -> Response {
    Json(door.engine.health()).into_response()
}

async fn listen(State(door): State<Door>) -> Response {
    match door.engine.listen().await {
        Ok(()) => StatusCode::NO_CONTENT.into_response(),
        Err(why) => trouble(StatusCode::SERVICE_UNAVAILABLE, &why),
    }
}

async fn heard(State(door): State<Door>) -> Response {
    match door.engine.heard().await {
        Ok(heard) => Json(heard).into_response(),
        Err(why) => trouble(StatusCode::SERVICE_UNAVAILABLE, &why),
    }
}

async fn cancel(State(door): State<Door>) -> StatusCode {
    door.engine.forget();
    StatusCode::NO_CONTENT
}

#[derive(Deserialize)]
struct Phrase {
    text: String,
    #[serde(default)]
    lang: String,
    #[serde(default)]
    mood: String,
}

/// Gives signed 16-bit mono samples, lowest byte first; their rate is in `X-Sample-Rate`.
async fn say(State(door): State<Door>, Json(phrase): Json<Phrase>) -> Response {
    match door.engine.say(phrase.text, phrase.lang, phrase.mood).await {
        Ok(Some((rate, samples))) => {
            let sound: Vec<u8> = samples.iter().flat_map(|s| ((s.clamp(-1.0, 1.0) * 32767.0) as i16).to_le_bytes()).collect();
            let mut headers = HeaderMap::new();
            headers.insert(header::CONTENT_TYPE, "application/octet-stream".parse().expect("a constant"));
            headers.insert("x-sample-rate", rate.into());
            (headers, Bytes::from(sound)).into_response()
        }
        Ok(None) => StatusCode::NO_CONTENT.into_response(),
        Err(why) => trouble(StatusCode::SERVICE_UNAVAILABLE, &why),
    }
}

/// Speaks the protocol that the mod already knows.
async fn think(State(door): State<Door>, Json(body): Json<Value>) -> Response {
    let Some(question) = Question::read(&body) else {
        return trouble(StatusCode::BAD_REQUEST, "there is no question");
    };
    match door.engine.think(&question).await {
        Ok(text) => Json(json!({
            "object": "chat.completion",
            "choices": [{"index": 0, "finish_reason": "stop", "message": {"role": "assistant", "content": text}}],
        }))
        .into_response(),
        Err(why) => {
            let status = match why {
                Trouble::Key => StatusCode::FORBIDDEN,
                Trouble::TooMany => StatusCode::TOO_MANY_REQUESTS,
                Trouble::NotReady => StatusCode::SERVICE_UNAVAILABLE,
                Trouble::Declined | Trouble::Other(_) => StatusCode::BAD_GATEWAY,
            };
            trouble(status, &why.to_string())
        }
    }
}

fn trouble(status: StatusCode, why: &str) -> Response {
    (status, Json(json!({"error": {"message": why}}))).into_response()
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::Duration;

    async fn open() -> (tempfile::TempDir, String, String) {
        let dir = tempfile::tempdir().unwrap();
        let engine = Engine::new(Home::at(dir.path()));
        tokio::spawn(serve(engine, std::future::pending()));
        for _ in 0..200 {
            if let Ok(text) = std::fs::read(dir.path().join("running.json")) {
                let note: Value = serde_json::from_slice(&text).unwrap();
                return (dir, format!("http://127.0.0.1:{}", note["port"]), note["token"].as_str().unwrap().into());
            }
            tokio::time::sleep(Duration::from_millis(10)).await;
        }
        panic!("the door did not open");
    }

    #[tokio::test]
    async fn only_the_token_opens_the_door() {
        let (_dir, at, token) = open().await;
        let http = reqwest::Client::new();
        let status = |request: reqwest::RequestBuilder| async { request.send().await.unwrap().status().as_u16() };
        assert_eq!(status(http.get(format!("{at}/health"))).await, 401);
        assert_eq!(status(http.get(format!("{at}/health")).bearer_auth("0".repeat(64))).await, 401);
        assert_eq!(status(http.post(format!("{at}/listen/start"))).await, 401);
        assert_eq!(status(http.get(format!("{at}/health")).bearer_auth(&token)).await, 200);
        assert_eq!(status(http.get(format!("{at}/health")).bearer_auth(&token).header("Origin", "https://example.org")).await, 401);
    }

    #[cfg(unix)]
    #[tokio::test]
    async fn nobody_else_can_read_the_token() {
        use std::os::unix::fs::PermissionsExt;
        let (dir, _, _) = open().await;
        let mode = std::fs::metadata(dir.path().join("running.json")).unwrap().permissions().mode();
        assert_eq!(mode & 0o777, 0o600);
    }

    #[tokio::test]
    async fn the_door_is_closed_only_by_its_own_program() {
        let (dir, _, _) = open().await;
        let home = Home::at(dir.path());
        close_door(&home);
        assert!(!home.door().exists());
        std::fs::write(home.door(), "{\"port\": 1, \"token\": \"x\", \"pid\": 1}").unwrap();
        close_door(&home);
        assert!(home.door().exists());
    }

    #[tokio::test]
    async fn without_models_everything_says_so_and_nothing_breaks() {
        let (_dir, at, token) = open().await;
        let http = reqwest::Client::new();
        let health: Value = http.get(format!("{at}/health")).bearer_auth(&token).send().await.unwrap().json().await.unwrap();
        assert_eq!((&health["ears"], &health["voice"], &health["brain"], &health["provider"]),
            (&json!(false), &json!(false), &json!(false), &json!("without")));
        let ask = |path: &str, body: Value| http.post(format!("{at}{path}")).bearer_auth(&token).json(&body).send();
        assert_eq!(ask("/say", json!({"text": "Мур"})).await.unwrap().status().as_u16(), 503);
        let question = json!({"messages": [{"role": "user", "content": "Hi"}]});
        assert_eq!(ask("/v1/chat/completions", question).await.unwrap().status().as_u16(), 503);
        assert_eq!(ask("/v1/chat/completions", json!({})).await.unwrap().status().as_u16(), 400);
        assert_eq!(ask("/say", json!({"text": "x".repeat(LARGEST_BODY)})).await.unwrap().status().as_u16(), 413);
    }
}
