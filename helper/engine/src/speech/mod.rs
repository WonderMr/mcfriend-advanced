//! Ears and voice. Both run on this computer; no sound ever leaves it.

pub mod cat;
pub mod ears;
pub mod voice;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Lang {
    Ru,
    En,
    Es,
}

impl Lang {
    pub fn code(self) -> &'static str {
        match self {
            Lang::Ru => "ru",
            Lang::En => "en",
            Lang::Es => "es",
        }
    }

    /// Letters decide first, because the cat may answer in another language than the menu of the game.
    pub fn of(text: &str, hint: &str) -> Self {
        if text.chars().any(|c| ('\u{0400}'..='\u{04FF}').contains(&c)) {
            Lang::Ru
        } else if hint.starts_with("es") || text.chars().any(|c| "ñ¿¡".contains(c)) {
            Lang::Es
        } else {
            Lang::En
        }
    }
}
