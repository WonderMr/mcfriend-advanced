//! Holds the loaded models and does the work behind every request of the game.

use std::path::PathBuf;
use std::sync::{Arc, RwLock};
use std::time::{Duration, Instant};

use serde::Serialize;
use tokio::sync::Mutex;

use crate::brain::{cloud, local::{find_server, Line, LocalModel}, Question, Trouble};
use crate::home::Home;
use crate::mic::Microphone;
use crate::settings::{Provider, Settings};
use crate::speech::{cat::Mood, ears::Ears, voice::Voice, Lang};
use crate::{catalog, download, keys};

/// Shorter than this is a key touched by accident.
const SHORTEST_SECONDS: f32 = 0.25;
/// A cat does not hold speeches, and a long text would keep the child waiting.
const LONGEST_TEXT: usize = 400;
/// The mod asks for health every 30 seconds.
const GAME_IS_GONE_AFTER: Duration = Duration::from_secs(150);

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Deaf {
    NoMicrophone,
    /// The system has not allowed the microphone: it gives nothing but zeros.
    NotAllowed,
    TooShort,
    NothingHeard,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
pub struct Heard {
    pub text: String,
    pub lang: Option<&'static str>,
    pub problem: Option<Deaf>,
}

impl Heard {
    fn nothing(problem: Deaf) -> Self {
        Self { text: String::new(), lang: None, problem: Some(problem) }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
pub struct Health {
    pub version: &'static str,
    pub ears: bool,
    pub voice: bool,
    pub provider: Provider,
    /// A model can be asked right now, and the chosen settings allow it.
    pub brain: bool,
}

pub struct Engine {
    home: Home,
    settings: RwLock<Settings>,
    microphone: Microphone,
    ears: Loaded<Ears>,
    voice: Loaded<Voice>,
    local: Mutex<Option<LocalModel>>,
    started: Instant,
    game_asked: RwLock<Option<Instant>>,
}

impl Engine {
    pub fn new(home: Home) -> Arc<Self> {
        Self::with_microphone(home, Microphone::default())
    }

    pub fn with_microphone(home: Home, microphone: Microphone) -> Arc<Self> {
        let settings = Settings::load(&home);
        Arc::new(Self {
            home,
            settings: RwLock::new(settings),
            microphone,
            ears: Loaded::default(),
            voice: Loaded::default(),
            local: Mutex::new(None),
            started: Instant::now(),
            game_asked: RwLock::new(None),
        })
    }

    pub fn home(&self) -> &Home {
        &self.home
    }

    pub fn settings(&self) -> Settings {
        self.settings.read().unwrap_or_else(|e| e.into_inner()).clone()
    }

    /// Takes a new choice at once: the next answer already comes from the new provider.
    pub async fn choose(&self, settings: Settings) -> Result<(), String> {
        settings.save(&self.home).map_err(|e| format!("settings were not saved: {e}"))?;
        let before = std::mem::replace(&mut *self.settings.write().unwrap_or_else(|e| e.into_inner()), settings.clone());
        if before.provider != settings.provider || before.local_model != settings.local_model {
            *self.local.lock().await = None;
        }
        Ok(())
    }

    /// Lets go of every model, so that their files can be replaced or removed.
    pub async fn rest(&self) {
        self.microphone.cancel();
        if let Some(model) = self.local.lock().await.take() {
            model.end().await;
        }
        self.ears.drop_it();
        self.voice.drop_it();
    }

    /// Reads the models before the child says the first word.
    pub async fn warm_up(self: &Arc<Self>) {
        let me = Arc::clone(self);
        let _ = tokio::task::spawn_blocking(move || {
            if let Err(e) = me.ears() { eprintln!("ears: {e}") }
            if let Err(e) = me.voice() { eprintln!("voice: {e}") }
        })
        .await;
        if self.settings().provider == Provider::Local {
            if let Err(e) = self.start_local().await { eprintln!("local model: {e}") }
        }
    }

    pub fn health(&self) -> Health {
        let settings = self.settings();
        let brain = settings.check().is_ok() && match settings.provider {
            Provider::Without => false,
            // Being read into memory counts too: a question asked now is answered a little later.
            Provider::Local => self.local.try_lock().map_or(true, |mut local| local.as_mut().is_some_and(LocalModel::is_running)),
            // The keychain is not asked on every heartbeat; a missing key is told when it is needed.
            Provider::Openai | Provider::Anthropic | Provider::Google => true,
        };
        Health {
            version: env!("CARGO_PKG_VERSION"),
            ears: self.ears.is_there(),
            voice: self.voice.is_there(),
            provider: settings.provider,
            brain,
        }
    }

    /// The game has asked for something.
    pub fn asked(&self) {
        *self.game_asked.write().unwrap_or_else(|e| e.into_inner()) = Some(Instant::now());
    }

    /// No game runs next to this helper any more, or none has come yet.
    pub fn is_alone(&self) -> bool {
        !self.game_asked.read().unwrap_or_else(|e| e.into_inner()).is_some_and(|at| at.elapsed() < GAME_IS_GONE_AFTER)
    }

    /// The same, but gives a game that is still loading the time to come.
    pub fn is_forgotten(&self) -> bool {
        self.is_alone() && self.started.elapsed() >= GAME_IS_GONE_AFTER
    }

    pub async fn listen(self: &Arc<Self>) -> Result<(), String> {
        let me = Arc::clone(self);
        tokio::task::spawn_blocking(move || me.microphone.start()).await.map_err(|e| e.to_string())?
    }

    pub fn forget(&self) {
        self.microphone.cancel();
    }

    pub async fn heard(self: &Arc<Self>) -> Result<Heard, String> {
        let me = Arc::clone(self);
        tokio::task::spawn_blocking(move || {
            let Ok(recording) = me.microphone.stop() else { return Ok(Heard::nothing(Deaf::NoMicrophone)) };
            if recording.seconds() < SHORTEST_SECONDS {
                return Ok(Heard::nothing(Deaf::TooShort));
            }
            if recording.is_dead() {
                return Ok(Heard::nothing(Deaf::NotAllowed));
            }
            me.understand(recording.rate, &recording.samples)
        })
        .await
        .map_err(|e| e.to_string())?
    }

    pub fn understand(&self, rate: i32, samples: &[f32]) -> Result<Heard, String> {
        let text = self.ears()?.hear(rate, samples);
        if !text.chars().any(char::is_alphanumeric) {
            return Ok(Heard::nothing(Deaf::NothingHeard));
        }
        let lang = Lang::of(&text, "").code();
        Ok(Heard { text, lang: Some(lang), problem: None })
    }

    /// Mono samples and their rate, or nothing when the cat cannot pronounce this.
    pub async fn say(self: &Arc<Self>, text: String, lang: String, mood: String) -> Result<Option<(i32, Vec<f32>)>, String> {
        let me = Arc::clone(self);
        tokio::task::spawn_blocking(move || {
            let text: String = text.chars().take(LONGEST_TEXT).collect();
            let voice = me.voice()?;
            Ok(voice.say(&text, Lang::of(&text, &lang), Mood::named(&mood)).map(|samples| (voice.sample_rate(), samples)))
        })
        .await
        .map_err(|e| e.to_string())?
    }

    pub async fn think(&self, question: &Question) -> Result<String, Trouble> {
        let settings = self.settings();
        settings.check().map_err(|why| Trouble::Other(format!("not allowed by the settings: {why:?}")))?;
        let key = || keys::read(settings.provider).map_err(Trouble::Other)?.ok_or(Trouble::Key);
        match settings.provider {
            Provider::Without => Err(Trouble::NotReady),
            Provider::Local => {
                let line = self.start_local().await.map_err(Trouble::Other)?;
                line.ask(question).await
            }
            Provider::Openai => cloud::openai(&key()?, question).await,
            Provider::Anthropic => cloud::anthropic(&key()?, question).await,
            Provider::Google => cloud::google(&key()?, question).await,
        }
    }

    async fn start_local(&self) -> Result<Line, String> {
        let mut local = self.local.lock().await;
        if let Some(model) = local.as_mut() {
            if model.is_running() {
                return Ok(model.line());
            }
        }
        let (program, model) = self.local_files()?;
        let mut started = LocalModel::start(&program, &model, &self.home.runner())?;
        started.wait().await?;
        let line = started.line();
        *local = Some(started);
        Ok(line)
    }

    fn local_files(&self) -> Result<(PathBuf, PathBuf), String> {
        let runner = catalog::RUNNER.ok_or("a local model cannot run on this computer")?;
        let item = catalog::local_model(&self.settings().local_model).ok_or("no local model is chosen")?;
        let program = download::ready(&self.home, &runner).and_then(|dir| find_server(&dir)).ok_or("the model runner is not downloaded")?;
        let model = download::ready(&self.home, &item).ok_or("the local model is not downloaded")?.join(item.proof);
        Ok((program, model))
    }

    fn ears(&self) -> Result<Arc<Ears>, String> {
        self.ears.get(|| Ears::load(&self.ready(&catalog::EARS)?, threads()))
    }

    fn voice(&self) -> Result<Arc<Voice>, String> {
        self.voice.get(|| Voice::load(&self.ready(&catalog::VOICE)?, &self.home.models(), threads()))
    }

    fn ready(&self, item: &catalog::Item) -> Result<PathBuf, String> {
        download::ready(&self.home, item).ok_or_else(|| format!("{} is not downloaded", item.name))
    }
}

/// A model that is read once. A failure is not kept: the files may be downloaded a minute later.
struct Loaded<T>(std::sync::Mutex<Option<Arc<T>>>);

impl<T> Default for Loaded<T> {
    fn default() -> Self {
        Self(std::sync::Mutex::new(None))
    }
}

impl<T> Loaded<T> {
    fn get(&self, load: impl FnOnce() -> Result<T, String>) -> Result<Arc<T>, String> {
        let mut now = self.0.lock().unwrap_or_else(|e| e.into_inner());
        if now.is_none() {
            *now = Some(Arc::new(load()?));
        }
        now.clone().ok_or_else(|| "not loaded".into())
    }

    fn drop_it(&self) {
        *self.0.lock().unwrap_or_else(|e| e.into_inner()) = None;
    }

    /// Does not wait for a loading that is under way.
    fn is_there(&self) -> bool {
        self.0.try_lock().is_ok_and(|now| now.is_some())
    }
}

/// Half of the processor at most: the game needs the rest.
fn threads() -> i32 {
    let all = std::thread::available_parallelism().map_or(2, usize::from);
    (all / 2).clamp(1, 4) as i32
}

#[cfg(all(test, unix))]
mod tests {
    use super::*;
    use axum::{routing::post, Json, Router};
    use serde_json::json;

    /// The second look at the child's words and the answer are asked at the same moment.
    #[tokio::test]
    async fn two_questions_do_not_wait_for_each_other() {
        let both = Arc::new(tokio::sync::Barrier::new(2));
        let answer = move || {
            let both = both.clone();
            async move {
                both.wait().await;
                Json(json!({"choices": [{"message": {"content": "Мур."}}]}))
            }
        };
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let address = format!("http://{}", listener.local_addr().unwrap());
        tokio::spawn(async move { axum::serve(listener, Router::new().route("/v1/chat/completions", post(answer))).await });

        let dir = tempfile::tempdir().unwrap();
        let engine = Engine::new(Home::at(dir.path()));
        engine.choose(Settings { provider: Provider::Local, local_model: catalog::ADVISED.name.into(), ..Default::default() }).await.unwrap();
        *engine.local.lock().await = Some(LocalModel::pretending(address));
        let question = Question { system: String::new(), user: "Кто ты?".into(), max_tokens: 20, exact: false };
        let answers = tokio::time::timeout(Duration::from_secs(5), async { tokio::join!(engine.think(&question), engine.think(&question)) }).await;
        assert_eq!(answers.expect("one question waits for the other"), (Ok("Мур.".to_string()), Ok("Мур.".to_string())));
        engine.rest().await;
        assert!(!engine.health().brain);
    }
}
