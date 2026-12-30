//! The microphone. It is open only between `start` and `stop`, and the sound stays in memory.

use std::sync::mpsc::{sync_channel, Receiver, RecvTimeoutError, SyncSender};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
use cpal::{FromSample, Sample, SampleFormat, SizedSample};

/// The microphone closes by itself after this, even if the game never says that the key was released.
pub const LONGEST: Duration = Duration::from_secs(20);
/// A key that is still held at the limit is released soon after. A game that crashed never asks.
const ASKED_WITHIN: Duration = Duration::from_secs(10);

pub struct Recording {
    pub rate: i32,
    pub samples: Vec<f32>,
}

impl Recording {
    /// A closed microphone gives exact zeros, a silent room does not.
    pub fn is_dead(&self) -> bool {
        self.samples.iter().all(|s| *s == 0.0)
    }

    pub fn seconds(&self) -> f32 {
        self.samples.len() as f32 / self.rate.max(1) as f32
    }
}

struct Open {
    stop: SyncSender<()>,
    done: Receiver<Result<Recording, String>>,
}

#[derive(Default)]
pub struct Microphone {
    now: Mutex<Option<Open>>,
    /// Heard instead of the room, so that the whole way can be tested without a person at the computer.
    pretended: Option<(i32, Vec<f32>)>,
}

impl Microphone {
    pub fn pretending(rate: i32, samples: Vec<f32>) -> Self {
        Self { now: Mutex::default(), pretended: Some((rate, samples)) }
    }

    /// Opens the microphone. An earlier recording that nobody asked for is thrown away.
    pub fn start(&self) -> Result<(), String> {
        if self.pretended.is_some() {
            return Ok(());
        }
        let mut now = self.now.lock().unwrap_or_else(|e| e.into_inner());
        *now = None;
        let (stop, stopped) = sync_channel(1);
        let (finish, done) = sync_channel(1);
        let (opened, ready) = sync_channel(1);
        // The sound stream may not move between threads, so one thread owns it from open to close.
        std::thread::Builder::new()
            .name("borya-ears".into())
            .spawn(move || {
                let _ = finish.send(record(&stopped, &opened));
            })
            .map_err(|e| e.to_string())?;
        match ready.recv() {
            Ok(()) => {
                *now = Some(Open { stop, done });
                Ok(())
            }
            Err(_) => Err(done.recv().ok().and_then(Result::err).unwrap_or_else(|| "the microphone did not open".into())),
        }
    }

    /// Closes the microphone and gives what it heard.
    pub fn stop(&self) -> Result<Recording, String> {
        if let Some((rate, samples)) = &self.pretended {
            return Ok(Recording { rate: *rate, samples: samples.clone() });
        }
        let open = self.now.lock().unwrap_or_else(|e| e.into_inner()).take().ok_or("the microphone is not open")?;
        let _ = open.stop.try_send(());
        open.done.recv().map_err(|_| "the recording was lost".to_string())?
    }

    /// Closes the microphone and forgets what it heard.
    pub fn cancel(&self) {
        self.now.lock().unwrap_or_else(|e| e.into_inner()).take();
    }
}

fn record(stopped: &Receiver<()>, opened: &SyncSender<()>) -> Result<Recording, String> {
    let device = cpal::default_host().default_input_device().ok_or("no microphone found")?;
    let config = device.default_input_config().map_err(|e| format!("microphone: {e}"))?;
    let rate = config.sample_rate() as i32;
    let heard = Arc::new(Mutex::new(Vec::new()));
    let stream = match config.sample_format() {
        SampleFormat::F32 => open::<f32>(&device, config, &heard),
        SampleFormat::I16 => open::<i16>(&device, config, &heard),
        SampleFormat::I32 => open::<i32>(&device, config, &heard),
        SampleFormat::U8 => open::<u8>(&device, config, &heard),
        other => Err(format!("microphone format {other} is not supported")),
    }?;
    stream.play().map_err(|e| format!("microphone: {e}"))?;
    let _ = opened.send(());
    // Ends on `stop`, on `cancel` (the sender is gone) and on the time limit alike.
    let end = stopped.recv_timeout(LONGEST);
    drop(stream);
    if !is_asked_for(end, stopped, ASKED_WITHIN) {
        return Err("nobody asked for the recording".into());
    }
    let samples = std::mem::take(&mut *heard.lock().unwrap_or_else(|e| e.into_inner()));
    Ok(Recording { rate, samples })
}

/// What nobody comes for is forgotten at once and not kept until the next talk.
fn is_asked_for(end: Result<(), RecvTimeoutError>, stopped: &Receiver<()>, within: Duration) -> bool {
    match end {
        Ok(()) => true,
        Err(RecvTimeoutError::Disconnected) => false,
        Err(RecvTimeoutError::Timeout) => stopped.recv_timeout(within).is_ok(),
    }
}

fn open<T>(device: &cpal::Device, config: cpal::SupportedStreamConfig, heard: &Arc<Mutex<Vec<f32>>>) -> Result<cpal::Stream, String>
where
    T: SizedSample,
    f32: FromSample<T>,
{
    let channels = usize::from(config.channels()).max(1);
    let heard = Arc::clone(heard);
    device
        .build_input_stream(
            config.into(),
            move |data: &[T], _: &_| {
                if let Ok(mut all) = heard.lock() {
                    all.extend(data.chunks(channels).map(|frame| {
                        frame.iter().map(|s| f32::from_sample(*s)).sum::<f32>() / frame.len() as f32
                    }));
                }
            },
            |error| eprintln!("microphone: {error}"),
            None,
        )
        .map_err(|e| format!("microphone: {e}"))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_recording_nobody_comes_for_is_forgotten() {
        let soon = Duration::from_millis(50);
        let (stop, stopped) = sync_channel(1);
        assert!(is_asked_for(Ok(()), &stopped, soon));
        assert!(!is_asked_for(Err(RecvTimeoutError::Timeout), &stopped, soon));
        stop.send(()).unwrap();
        assert!(is_asked_for(Err(RecvTimeoutError::Timeout), &stopped, soon), "asked right after the limit");
        assert!(!is_asked_for(Err(RecvTimeoutError::Disconnected), &stopped, soon));
    }
}
