//! Cloud models. Only the text of the question leaves the computer, and only after an adult has allowed it.
//!
//! Models, prices and request formats were read in the providers' documentation on 28 December 2026.

use anthropic::error::{ApiErrorKind, CallError};
use anthropic::types::messages::{
    EffortLevel, MessageCreateParams, MessageParam, OutputConfig, StopReason, ThinkingConfigDisabled,
};
use serde_json::{json, Value};

use super::{from_reqwest, from_status, Question, Trouble, PATIENCE};

pub const OPENAI_MODEL: &str = "gpt-6-luna";
pub const ANTHROPIC_MODEL: &str = "claude-haiku-5-5";
pub const GOOGLE_MODEL: &str = "gemini-3.5-flash-lite";

const OPENAI: &str = "https://api.openai.com";
const GOOGLE: &str = "https://generativelanguage.googleapis.com";

pub async fn openai(key: &str, question: &Question) -> Result<String, Trouble> {
    openai_at(OPENAI, key, question).await
}

pub async fn google(key: &str, question: &Question) -> Result<String, Trouble> {
    google_at(GOOGLE, key, question).await
}

pub async fn anthropic(key: &str, question: &Question) -> Result<String, Trouble> {
    let client = anthropic::Client::builder()
        .api_key(key)
        .timeout(PATIENCE)
        .max_retries(1)
        .build()
        .map_err(|_| Trouble::Other("the Anthropic client did not start".into()))?;
    anthropic_with(&client, question).await
}

async fn anthropic_with(client: &anthropic::Client, question: &Question) -> Result<String, Trouble> {
    let params = MessageCreateParams::new(ANTHROPIC_MODEL, [MessageParam::user(question.user.as_str())], i64::from(question.max_tokens))
        .system(question.system.as_str())
        // A cat's reply needs no reasoning, and the child is waiting.
        .thinking(ThinkingConfigDisabled::new())
        .output_config(OutputConfig::new().effort(EffortLevel::Low));
    let message = client.messages().create(params).await.map_err(|error| match error {
        CallError::Api(e) => match e.kind() {
            ApiErrorKind::Authentication | ApiErrorKind::PermissionDenied => Trouble::Key,
            ApiErrorKind::RateLimit => Trouble::TooMany,
            _ => Trouble::Other("Anthropic answered with an error".into()),
        },
        CallError::Timeout(..) => Trouble::Other("the provider did not answer in time".into()),
        _ => Trouble::Other("the provider cannot be reached".into()),
    })?;
    if message.stop_reason == Some(StopReason::Refusal) {
        return Err(Trouble::Declined);
    }
    spoken(message.text())
}

async fn openai_at(base: &str, key: &str, question: &Question) -> Result<String, Trouble> {
    let request = client()?.post(format!("{base}/v1/responses")).bearer_auth(key).json(&json!({
        "model": OPENAI_MODEL,
        "instructions": question.system,
        "input": question.user,
        "max_output_tokens": question.max_tokens,
        "reasoning": {"effort": "none"},
        // OpenAI keeps no copy for later retrieval.
        "store": false,
    }));
    let reply = send(request).await?;
    let parts = blocks(&reply["output"], "message");
    if parts.iter().any(|part| part["type"] == "refusal") {
        return Err(Trouble::Declined);
    }
    spoken(texts(&parts, "output_text"))
}

async fn google_at(base: &str, key: &str, question: &Question) -> Result<String, Trouble> {
    let request = client()?.post(format!("{base}/v1beta/interactions")).header("x-goog-api-key", key).json(&json!({
        "model": GOOGLE_MODEL,
        "system_instruction": question.system,
        "input": question.user,
        "generation_config": {"max_output_tokens": question.max_tokens, "thinking_level": "minimal"},
        "store": false,
    }));
    let reply = send(request).await?;
    spoken(texts(&blocks(&reply["steps"], "model_output"), "text"))
}

fn client() -> Result<reqwest::Client, Trouble> {
    reqwest::Client::builder()
        .timeout(PATIENCE)
        // A redirect could carry the key to another address.
        .redirect(reqwest::redirect::Policy::none())
        .build()
        .map_err(|_| Trouble::Other("the network client did not start".into()))
}

async fn send(request: reqwest::RequestBuilder) -> Result<Value, Trouble> {
    let reply = request.send().await.map_err(|e| from_reqwest(&e))?;
    if !reply.status().is_success() {
        return Err(from_status(reply.status()));
    }
    reply.json().await.map_err(|_| Trouble::Other("the provider's reply cannot be read".into()))
}

/// The content blocks of all output items of one type.
fn blocks<'a>(items: &'a Value, wanted: &str) -> Vec<&'a Value> {
    let items = items.as_array().map(Vec::as_slice).unwrap_or_default();
    items.iter().filter(|item| item["type"] == wanted).filter_map(|item| item["content"].as_array()).flatten().collect()
}

fn texts(parts: &[&Value], wanted: &str) -> String {
    parts.iter().filter(|part| part["type"] == wanted).filter_map(|part| part["text"].as_str()).collect()
}

fn spoken(text: impl Into<String>) -> Result<String, Trouble> {
    let text = text.into().trim().to_string();
    if text.is_empty() { Err(Trouble::Declined) } else { Ok(text) }
}

#[cfg(test)]
mod tests {
    use super::*;
    use anthropic::transport::mock::MockHttpClient;
    use anthropic::types::messages::Message;
    use tokio::io::{AsyncReadExt, AsyncWriteExt};

    fn question() -> Question {
        Question { system: "You are a cat.".into(), user: "Привет!".into(), max_tokens: 120, exact: false }
    }

    /// Answers one request like the provider would and gives back what was asked.
    async fn stand_in(status: &str, body: Value) -> (String, tokio::task::JoinHandle<(String, Value)>) {
        let door = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let address = format!("http://{}", door.local_addr().unwrap());
        let status = status.to_string();
        let asked = tokio::spawn(async move {
            let (mut line, _) = door.accept().await.unwrap();
            let (mut got, mut part) = (Vec::new(), [0; 4096]);
            loop {
                let n = line.read(&mut part).await.unwrap();
                got.extend_from_slice(&part[..n]);
                let text = String::from_utf8_lossy(&got).into_owned();
                let Some((head, sent)) = text.split_once("\r\n\r\n") else { continue };
                let long: usize = head.lines().find_map(|l| l.to_lowercase().strip_prefix("content-length: ").map(|n| n.parse().unwrap())).unwrap();
                if sent.len() < long { continue }
                let body = body.to_string();
                let reply = format!("HTTP/1.1 {status}\r\ncontent-type: application/json\r\ncontent-length: {}\r\nconnection: close\r\n\r\n{body}", body.len());
                line.write_all(reply.as_bytes()).await.unwrap();
                return (head.to_string(), serde_json::from_str(sent).unwrap());
            }
        });
        (address, asked)
    }

    #[tokio::test]
    async fn openai_stores_nothing_and_answers() {
        let (at, asked) = stand_in("200 OK", json!({"output": [
            {"type": "reasoning", "summary": []},
            {"type": "message", "content": [{"type": "output_text", "text": " Мур, привет! "}]}]})).await;
        assert_eq!(openai_at(&at, "test-key", &question()).await, Ok("Мур, привет!".into()));
        let (head, body) = asked.await.unwrap();
        assert!(head.starts_with("POST /v1/responses ") && head.contains("Bearer test-key"));
        assert_eq!((&body["store"], &body["model"], &body["input"]), (&json!(false), &json!(OPENAI_MODEL), &json!("Привет!")));
    }

    #[tokio::test]
    async fn openai_refusal_is_not_an_answer() {
        let (at, _) = stand_in("200 OK", json!({"output": [{"type": "message", "content": [{"type": "refusal", "refusal": "No."}]}]})).await;
        assert_eq!(openai_at(&at, "test-key", &question()).await, Err(Trouble::Declined));
    }

    #[tokio::test]
    async fn google_answers() {
        let (at, asked) = stand_in("200 OK", json!({"steps": [{"type": "model_output", "content": [{"type": "text", "text": "Мяу"}]}]})).await;
        assert_eq!(google_at(&at, "test-key", &question()).await, Ok("Мяу".into()));
        let (head, body) = asked.await.unwrap();
        assert!(head.starts_with("POST /v1beta/interactions ") && head.contains("x-goog-api-key: test-key"));
        assert_eq!(body["store"], json!(false));
    }

    #[tokio::test]
    async fn troubles_say_what_to_do_and_never_the_key() {
        for (status, expected) in [("401 Unauthorized", Trouble::Key), ("429 Too Many Requests", Trouble::TooMany)] {
            let (at, _) = stand_in(status, json!({"error": "test-key is wrong"})).await;
            assert_eq!(openai_at(&at, "test-key", &question()).await, Err(expected));
        }
        let (at, _) = stand_in("500 Oops", json!({"error": "test-key"})).await;
        let trouble = openai_at(&at, "test-key", &question()).await.unwrap_err();
        assert!(!trouble.to_string().contains("test-key"));
    }

    #[tokio::test]
    async fn anthropic_answers() {
        let api = MockHttpClient::new();
        api.push_message(Message::mock("Мур!"));
        assert_eq!(anthropic_with(&api.client(), &question()).await, Ok("Мур!".into()));
    }
}
