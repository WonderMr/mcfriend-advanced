//! What the adult has chosen, and which choices are open for a player of this age.

use serde::{Deserialize, Serialize};

use crate::home::{write_whole, Home};

/// The three ages that the providers' terms tell apart.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Player {
    #[default]
    Under13,
    Under18,
    Adult,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Provider {
    /// The cat answers with what he knows and remembers himself.
    #[default]
    Without,
    Local,
    Openai,
    Anthropic,
    Google,
}

impl Provider {
    pub fn is_cloud(self) -> bool {
        matches!(self, Provider::Openai | Provider::Anthropic | Provider::Google)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Refusal {
    /// The provider does not let people of this age use it, whatever the parent says.
    AdultsOnly,
    ParentMustAgree,
    /// OpenAI: no personal data of children under 13 without zero data retention.
    ZeroRetentionNeeded,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct Settings {
    pub player: Player,
    pub provider: Provider,
    /// Name of the local model in the catalog.
    pub local_model: String,
    /// The adult has read what leaves the computer and agreed.
    pub parent_agreed: bool,
    /// The adult has confirmed that zero data retention is on in their OpenAI account.
    pub zero_retention: bool,
}

impl Settings {
    /// Checked before every request, so a hand-edited file does not open a closed door either.
    pub fn check(&self) -> Result<(), Refusal> {
        let adult = self.player == Player::Adult;
        match self.provider {
            Provider::Without | Provider::Local => Ok(()),
            Provider::Google if !adult => Err(Refusal::AdultsOnly),
            _ if !self.parent_agreed => Err(Refusal::ParentMustAgree),
            Provider::Openai if self.player == Player::Under13 && !self.zero_retention => Err(Refusal::ZeroRetentionNeeded),
            _ => Ok(()),
        }
    }

    /// A missing or damaged file means the safest choice: no model at all.
    pub fn load(home: &Home) -> Self {
        std::fs::read(home.settings()).ok().and_then(|text| serde_json::from_slice(&text).ok()).unwrap_or_default()
    }

    pub fn save(&self, home: &Home) -> std::io::Result<()> {
        write_whole(&home.settings(), &serde_json::to_vec_pretty(self)?)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn of(player: Player, provider: Provider) -> Settings {
        Settings { player, provider, ..Default::default() }
    }

    #[test]
    fn nothing_leaves_the_computer_by_default() {
        let fresh = Settings::default();
        assert_eq!(fresh.player, Player::Under13);
        assert!(!fresh.provider.is_cloud());
        assert!(fresh.check().is_ok());
    }

    #[test]
    fn local_is_open_for_everybody() {
        for player in [Player::Under13, Player::Under18, Player::Adult] {
            assert!(of(player, Provider::Local).check().is_ok());
        }
    }

    #[test]
    fn a_cloud_needs_an_adult_who_agrees() {
        for provider in [Provider::Openai, Provider::Anthropic] {
            for player in [Player::Under13, Player::Under18, Player::Adult] {
                assert_eq!(of(player, provider).check(), Err(Refusal::ParentMustAgree));
            }
        }
    }

    #[test]
    fn openai_under_13_needs_zero_retention_too() {
        let mut settings = Settings { parent_agreed: true, ..of(Player::Under13, Provider::Openai) };
        assert_eq!(settings.check(), Err(Refusal::ZeroRetentionNeeded));
        settings.zero_retention = true;
        assert!(settings.check().is_ok());
        settings.zero_retention = false;
        settings.player = Player::Under18;
        assert!(settings.check().is_ok());
    }

    #[test]
    fn google_is_for_adults_only() {
        for player in [Player::Under13, Player::Under18] {
            let settings = Settings { parent_agreed: true, zero_retention: true, ..of(player, Provider::Google) };
            assert_eq!(settings.check(), Err(Refusal::AdultsOnly));
        }
        assert!(Settings { parent_agreed: true, ..of(Player::Adult, Provider::Google) }.check().is_ok());
    }

    #[test]
    fn a_damaged_file_is_the_safest_choice() {
        let dir = tempfile::tempdir().unwrap();
        let home = Home::at(dir.path());
        let chosen = Settings { parent_agreed: true, local_model: "x".into(), ..of(Player::Adult, Provider::Google) };
        chosen.save(&home).unwrap();
        assert_eq!(Settings::load(&home), chosen);
        std::fs::write(home.settings(), "{\"provider\": \"goo").unwrap();
        assert_eq!(Settings::load(&home), Settings::default());
    }
}
