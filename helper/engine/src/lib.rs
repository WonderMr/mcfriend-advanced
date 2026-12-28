//! The part of Borya that lives outside the game: ears, voice and brain, on this computer.

pub mod brain;
pub mod catalog;
pub mod computer;
pub mod download;
pub mod engine;
pub mod home;
pub mod keys;
pub mod mic;
pub mod minecraft;
pub mod server;
pub mod settings;
pub mod setup;
pub mod speech;

/// 256 random bits in hex: knowing it proves that the caller could read this user's own files.
pub fn random_token() -> String {
    let bytes: [u8; 32] = rand::random();
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}
