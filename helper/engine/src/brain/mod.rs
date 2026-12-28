//! Who thinks up the answers. The mod always speaks one protocol; this is where providers differ.

pub mod cloud;
pub mod local;

use std::time::Duration;

/// The cat speaks in one or two sentences; more tokens than this is a model that lost its way.
const MOST_TOKENS: u32 = 300;
const PATIENCE: Duration = Duration::from_secs(40);

/// What the mod asks for: who the cat is and what he remembers, and what he was told.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Question {
    pub system: String,
    pub user: String,
    pub max_tokens: u32,
    /// A question with one right answer, not a talk: the mod asks for temperature 0.
    pub exact: bool,
}

impl Question {
    /// Reads the chat-completions body that the mod sends.
    pub fn read(body: &serde_json::Value) -> Option<Self> {
        let of = |role: &str| {
            let parts: Vec<&str> = body["messages"]
                .as_array()?
                .iter()
                .filter(|m| m["role"] == role)
                .filter_map(|m| m["content"].as_str())
                .collect();
            Some(parts.join("\n\n"))
        };
        let user = of("user").filter(|text| !text.trim().is_empty())?;
        let max_tokens = body["max_tokens"].as_u64().unwrap_or(120).clamp(16, u64::from(MOST_TOKENS)) as u32;
        let exact = body["temperature"].as_f64() == Some(0.0);
        Some(Self { system: of("system")?, user, max_tokens, exact })
    }
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Trouble {
    /// The provider declined to answer; nothing is broken.
    Declined,
    /// The key is wrong, or the account has no access or money.
    Key,
    TooMany,
    NotReady,
    /// Never contains the key, the question or the reply.
    Other(String),
}

impl std::fmt::Display for Trouble {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Trouble::Declined => write!(f, "the provider declined to answer"),
            Trouble::Key => write!(f, "the provider refused the key"),
            Trouble::TooMany => write!(f, "the provider asks to wait"),
            Trouble::NotReady => write!(f, "the model is not ready"),
            Trouble::Other(why) => write!(f, "{why}"),
        }
    }
}

fn from_status(status: reqwest::StatusCode) -> Trouble {
    match status.as_u16() {
        401..=403 => Trouble::Key,
        429 => Trouble::TooMany,
        503 => Trouble::NotReady,
        code => Trouble::Other(format!("the provider answered with code {code}")),
    }
}

fn from_reqwest(error: &reqwest::Error) -> Trouble {
    // The full text of the error holds the address and nothing else is worth telling.
    Trouble::Other(if error.is_timeout() { "the provider did not answer in time" } else { "the provider cannot be reached" }.into())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn reads_what_the_mod_sends() {
        let body = json!({"model": "borya", "max_tokens": 120, "messages": [
            {"role": "system", "content": "You are a cat."}, {"role": "user", "content": "Hi"}]});
        assert_eq!(Question::read(&body), Some(Question { system: "You are a cat.".into(), user: "Hi".into(), max_tokens: 120, exact: false }));
    }

    #[test]
    fn a_question_with_one_right_answer_is_marked() {
        let ask = |heat: f64| Question::read(&json!({"temperature": heat, "messages": [{"role": "user", "content": "Hi"}]})).unwrap().exact;
        assert_eq!((ask(0.0), ask(0.7)), (true, false));
    }

    #[test]
    fn an_empty_or_strange_question_is_refused() {
        assert_eq!(Question::read(&json!({})), None);
        assert_eq!(Question::read(&json!({"messages": [{"role": "user", "content": "  "}]})), None);
        assert_eq!(Question::read(&json!({"messages": "hi"})), None);
    }

    #[test]
    fn the_length_of_an_answer_is_limited() {
        let ask = |n: u64| Question::read(&json!({"max_tokens": n, "messages": [{"role": "user", "content": "Hi"}]})).unwrap().max_tokens;
        assert_eq!((ask(1_000_000), ask(0)), (300, 16));
    }
}
