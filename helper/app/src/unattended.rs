//! Setup without a window, for a script or for a person's own AI agent:
//! `borya --install [--player under13|under18|adult] [--brain local|without] [--character curious|playful|quiet|grumpy]`.
//!
//! Only what stays on this computer can be chosen here. A cloud provider needs an adult who has read what leaves the
//! computer, and that page is in the window. Repeating the command continues a stopped download or changes the choice.

use std::path::Path;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};

use borya_engine::brain::Question;
use borya_engine::engine::Engine;
use borya_engine::home::Home;
use borya_engine::minecraft::{self, Launcher, CHARACTERS};
use borya_engine::settings::{Player, Provider, Settings};
use borya_engine::setup::{self, Step, Work};
use borya_engine::{catalog, computer, server};

const USAGE: &str = "usage: borya --install [--player under13|under18|adult] [--brain local|without] [--character curious|playful|quiet|grumpy]";

#[derive(Debug, PartialEq)]
struct Wish {
    settings: Settings,
    /// Nothing means: leave the one he has.
    character: Option<String>,
}

fn wish(args: &[String], can_think: bool) -> Result<Wish, String> {
    let mut settings = Settings::default();
    let mut character = None;
    let mut local = can_think;
    for pair in args.chunks(2) {
        let [name, value] = pair else { return Err(USAGE.into()) };
        match (name.as_str(), value.as_str()) {
            ("--player", "under13") => settings.player = Player::Under13,
            ("--player", "under18") => settings.player = Player::Under18,
            ("--player", "adult") => settings.player = Player::Adult,
            ("--brain", "local") if can_think => local = true,
            ("--brain", "local") => return Err("this computer cannot run the local model: it needs 8 GB of memory. Use --brain without".into()),
            ("--brain", "without") => local = false,
            ("--brain", "openai" | "anthropic" | "google") => {
                return Err("a cloud provider can only be switched on by an adult, in the window of Borya".into())
            }
            ("--character", id) if CHARACTERS.contains(&id) => character = Some(id.to_string()),
            _ => return Err(USAGE.into()),
        }
    }
    if local {
        settings.provider = Provider::Local;
        settings.local_model = catalog::ADVISED.name.into();
    }
    Ok(Wish { settings, character })
}

fn megabytes(bytes: u64) -> u64 {
    bytes.div_ceil(1_000_000)
}

/// Everything said here is plain ASCII: a Windows console may not know other letters.
pub async fn install(home: Home, the_mod: &Path, args: &[String]) -> Result<(), String> {
    let memory = computer::memory();
    let wish = wish(args, catalog::RUNNER.is_some() && catalog::fits(&catalog::ADVISED, memory))?;
    let launcher = minecraft::folder().ok_or("no home folder")?;
    if minecraft::look(&launcher) != Launcher::Found {
        return Err("Minecraft is not found. Install the official launcher, open it once, sign in, close it, then repeat".into());
    }
    if server::is_open(&home) {
        return Err("Borya is running. Close Minecraft and the window of Borya, then repeat".into());
    }
    // A model without its Borya would keep its memory and its files.
    if let Ok(me) = std::env::current_exe() {
        setup::end_running(&home, &me);
    }
    let need = setup::size(&home, &wish.settings)?;
    if computer::free_space(home.path()).is_some_and(|free| free < need.disk) {
        return Err(format!("not enough space on the disk: {} MB must be free", megabytes(need.disk)));
    }
    let character = wish.character.unwrap_or_else(|| minecraft::character(&home));
    println!("to download: {} MB", megabytes(need.download));

    let shown = AtomicU64::new(0);
    let report = |step: Step| match step {
        Step::Download { have, all, .. } => {
            let percent = have * 100 / all.max(1);
            if shown.fetch_max(percent, Ordering::Relaxed) / 5 < percent / 5 {
                println!("downloaded: {percent}% of {} MB", megabytes(all));
            }
        }
        Step::Unpack { name } => println!("checked: {name}"),
        Step::Minecraft => println!("setting up Minecraft"),
        Step::Done => println!("the profile is in the launcher"),
    };
    let stop = AtomicBool::new(false);
    setup::set_up(Work { home: &home, settings: &wish.settings, character: &character, minecraft: &launcher, the_mod, memory, report: &report, stop: &stop })
        .await?;
    crate::remember_program(&home)?;
    let engine = Engine::new(home);
    engine.choose(wish.settings).await?;
    let tried = tokio::select! {
        tried = try_out(&engine) => tried,
        () = crate::told_to_leave() => Err("stopped. Everything is in its place, repeat to check it".into()),
    };
    engine.rest().await;
    tried
}

/// The cat says a phrase, hears it himself and answers a question. A microphone is not needed for this.
async fn try_out(engine: &std::sync::Arc<Engine>) -> Result<(), String> {
    engine.warm_up().await;
    let (rate, samples) = engine.say("Hello, I am a cat and I like fish.".into(), "en".into(), "calm".into()).await?.ok_or("the voice is silent")?;
    println!("voice: ok, {:.1} seconds", samples.len() as f32 / rate as f32);
    let heard = engine.understand(rate, &samples)?;
    println!("ears: {}", if heard.text.to_lowercase().contains("cat") { "ok" } else { "they work, but the phrase was not understood" });
    if engine.settings().provider == Provider::Local {
        let question = Question {
            system: "You are Borya, a talking cat in Minecraft. Answer in English in one short sentence.".into(),
            user: "What do you like to eat?".into(),
            max_tokens: 60,
            exact: false,
        };
        let answer = engine.think(&question).await.map_err(|trouble| format!("the model does not answer: {trouble}"))?;
        println!("brain: ok, {}", answer.replace(|c: char| !c.is_ascii() || c.is_control(), " ").trim());
    } else {
        println!("brain: without a model");
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn ask(line: &str, can_think: bool) -> Result<Wish, String> {
        wish(&line.split_whitespace().map(String::from).collect::<Vec<_>>(), can_think)
    }

    #[test]
    fn without_words_the_safest_choice_is_made() {
        let wish = ask("", true).unwrap();
        assert_eq!((wish.settings.player, wish.settings.provider, wish.character), (Player::Under13, Provider::Local, None));
        assert_eq!(wish.settings.local_model, catalog::ADVISED.name);
        assert_eq!(ask("", false).unwrap().settings.provider, Provider::Without);
    }

    #[test]
    fn the_choice_is_taken() {
        let wish = ask("--player adult --brain without --character quiet", true).unwrap();
        assert_eq!((wish.settings.player, wish.settings.provider), (Player::Adult, Provider::Without));
        assert_eq!(wish.character.as_deref(), Some("quiet"));
    }

    #[test]
    fn a_cloud_is_never_switched_on_from_here() {
        for cloud in ["openai", "anthropic", "google"] {
            assert!(ask(&format!("--player adult --brain {cloud}"), true).unwrap_err().contains("adult"));
        }
    }

    #[test]
    fn anything_unclear_is_refused() {
        for line in ["--player", "--player 7", "--character dragon", "--key secret", "yes"] {
            assert_eq!(ask(line, true).unwrap_err(), USAGE, "{line}");
        }
        assert!(ask("--brain local", false).unwrap_err().contains("8 GB"));
    }
}
