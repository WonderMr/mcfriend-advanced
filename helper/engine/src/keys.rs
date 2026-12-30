//! Provider keys. They live in the system keychain only: never in a file, a log or the mod.

use keyring::{Entry, Error};

use crate::settings::Provider;

const SERVICE: &str = "Borya companion";

fn entry(provider: Provider) -> Result<Entry, String> {
    let name = match provider {
        Provider::Openai => "openai",
        Provider::Anthropic => "anthropic",
        Provider::Google => "google",
        Provider::Without | Provider::Local => return Err("this provider has no key".into()),
    };
    Entry::new(SERVICE, name).map_err(|e| format!("system keychain: {e}"))
}

pub fn save(provider: Provider, key: &str) -> Result<(), String> {
    let key = key.trim();
    if key.is_empty() || key.chars().any(|c| c.is_whitespace() || c.is_control()) {
        return Err("this does not look like a key".into());
    }
    entry(provider)?.set_password(key).map_err(|e| format!("system keychain: {e}"))
}

pub fn read(provider: Provider) -> Result<Option<String>, String> {
    match entry(provider)?.get_password() {
        Ok(key) => Ok(Some(key)),
        Err(Error::NoEntry) => Ok(None),
        Err(e) => Err(format!("system keychain: {e}")),
    }
}

pub fn forget(provider: Provider) -> Result<(), String> {
    match entry(provider)?.delete_credential() {
        Ok(()) | Err(Error::NoEntry) => Ok(()),
        Err(e) => Err(format!("system keychain: {e}")),
    }
}

/// Tries every key, also after one that the system would not let go.
pub fn forget_all() -> Result<(), String> {
    [Provider::Openai, Provider::Anthropic, Provider::Google].map(forget).into_iter().collect()
}
