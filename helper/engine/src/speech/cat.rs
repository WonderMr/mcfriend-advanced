//! What turns a synthetic human voice into Borya: one small cat, the same for everybody.
//!
//! His identity is fixed: a blend of two preset styles and a constant shift of pitch and formants, as if the throat were
//! smaller. An emotion only bends that voice: a little higher or lower, faster or slower, with a purr, a trill or a growl.

use std::f32::consts::TAU;

/// The throat is this much smaller than a human one. Raising pitch and formants together is what a small animal does.
const SMALL_THROAT: f32 = 1.26;
/// A cat purrs at about 25 pulses a second.
const PURR_HZ: f32 = 25.0;
const PEAK: f32 = 0.89;

/// The moods of the mod, under the names it uses.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Default)]
pub enum Mood {
    #[default]
    Calm,
    Joy,
    Fear,
    Question,
    Grumble,
    Angry,
    Purr,
    Hurt,
}

impl Mood {
    pub const ALL: [Mood; 8] = [
        Mood::Calm, Mood::Joy, Mood::Fear, Mood::Question, Mood::Grumble, Mood::Angry, Mood::Purr, Mood::Hurt,
    ];

    /// An unknown name is spoken calmly.
    pub fn named(name: &str) -> Self {
        match name {
            "радость" | "joy" => Mood::Joy,
            "испуг" | "fear" => Mood::Fear,
            "вопрос" | "question" => Mood::Question,
            "ворчит" | "grumble" => Mood::Grumble,
            "злой" | "angry" => Mood::Angry,
            "мурчит" | "purr" => Mood::Purr,
            "урон" | "hurt" => Mood::Hurt,
            _ => Mood::Calm,
        }
    }

    pub fn delivery(self) -> Delivery {
        let calm = Delivery { semitones: 0.0, tempo: 1.06, loud: 0.85, melody: 0.5, tail: 0.0, trill: 0.0, purr: 0.0, growl: 0.0, shiver: 0.0 };
        match self {
            Mood::Calm => calm,
            Mood::Joy => Delivery { semitones: 1.4, tempo: 1.14, loud: 1.0, melody: 1.1, tail: 1.0, trill: 1.0, ..calm },
            Mood::Fear => Delivery { semitones: 1.8, tempo: 1.22, loud: 0.95, melody: 0.4, shiver: 0.5, ..calm },
            Mood::Question => Delivery { semitones: 0.6, melody: 0.7, tail: 2.4, trill: 0.6, ..calm },
            Mood::Grumble => Delivery { semitones: -1.8, tempo: 1.0, loud: 0.85, melody: 0.3, tail: -1.4, growl: 0.35, ..calm },
            Mood::Angry => Delivery { semitones: -0.8, tempo: 1.08, loud: 1.0, melody: 0.9, tail: -1.0, growl: 0.55, ..calm },
            Mood::Purr => Delivery { semitones: -0.6, tempo: 0.98, loud: 0.75, melody: 0.6, tail: -0.6, trill: 0.5, purr: 0.5, ..calm },
            Mood::Hurt => Delivery { semitones: 1.6, tempo: 1.12, loud: 1.0, melody: 0.6, tail: -1.8, shiver: 0.3, ..calm },
        }
    }
}

/// How the one voice bends for a mood.
#[derive(Clone, Copy, Debug)]
pub struct Delivery {
    pub semitones: f32,
    pub tempo: f32,
    pub loud: f32,
    /// Slow rise and fall of the pitch, in semitones.
    pub melody: f32,
    /// Where the pitch goes at the very end, in semitones.
    pub tail: f32,
    /// Loudness of the short "mrr" before the words.
    pub trill: f32,
    pub purr: f32,
    pub growl: f32,
    pub shiver: f32,
}

impl Delivery {
    fn shift(&self) -> f32 {
        SMALL_THROAT * semitones(self.semitones)
    }

    /// The model has to speak this much slower, because the shift shortens the sound by the same factor.
    pub fn synthesis_speed(&self) -> f32 {
        self.tempo / self.shift()
    }
}

fn semitones(value: f32) -> f32 {
    2f32.powf(value / 12.0)
}

/// Turns the raw voice into the cat's, at the same sample rate.
pub fn perform(raw: &[f32], rate: f32, mood: Mood) -> Vec<f32> {
    let how = mood.delivery();
    let spoken = trim(raw, rate);
    if spoken.is_empty() {
        return Vec::new();
    }
    let mut words = bend(spoken, rate, &how);
    let level = envelope(&words, rate);
    throat(&mut words, rate);
    if how.growl > 0.0 {
        growl(&mut words, rate, how.growl);
    }
    if how.shiver > 0.0 {
        tremble(&mut words, rate, how.shiver);
    }
    let mut out = trill(rate, how.trill, how.semitones);
    let lead = out.len();
    out.extend_from_slice(&words);
    if how.purr > 0.0 {
        let tail = (rate * 0.9) as usize;
        out.resize(out.len() + tail, 0.0);
        purr(&mut out, rate, how.purr, lead, &level);
    }
    finish(&mut out, rate, how.loud);
    out
}

/// Only the purr, for the moments when the cat has nothing to say.
pub fn purring(rate: f32, seconds: f32) -> Vec<f32> {
    let mut out = vec![0.0; (rate * seconds) as usize];
    purr(&mut out, rate, 1.0, 0, &[]);
    finish(&mut out, rate, 0.5);
    out
}

fn trim(raw: &[f32], rate: f32) -> &[f32] {
    const QUIET: f32 = 0.01;
    let (Some(from), Some(to)) = (raw.iter().position(|s| s.abs() > QUIET), raw.iter().rposition(|s| s.abs() > QUIET)) else {
        return &[];
    };
    let margin = (rate * 0.03) as usize;
    &raw[from.saturating_sub(margin)..(to + margin).min(raw.len())]
}

/// Reads the sound at a changing speed, which moves the pitch and the formants together.
fn bend(raw: &[f32], rate: f32, how: &Delivery) -> Vec<f32> {
    let base = how.shift();
    let long = raw.len() as f32;
    let tail_from = (long - rate * 0.45 * base).max(long * 0.4);
    let mut out = Vec::with_capacity((long / base) as usize + 1);
    let mut at = 0.0f64;
    while (at as usize) < raw.len() {
        let here = at as f32;
        let seconds = out.len() as f32 / rate;
        // Two slow waves that never line up, so that the melody does not repeat.
        let melody = how.melody * (0.6 * (TAU * 0.9 * seconds).sin() + 0.4 * (TAU * 1.7 * seconds + 1.0).sin());
        let ending = ((here - tail_from) / (long - tail_from)).clamp(0.0, 1.0);
        out.push(sample(raw, at));
        at += f64::from(base * semitones(melody + how.tail * ending * ending));
    }
    out
}

/// Windowed sinc over sixteen samples. The cutoff follows the largest speed, so nothing folds back as noise.
fn sample(raw: &[f32], at: f64) -> f32 {
    const HALF: i64 = 8;
    const CUTOFF: f32 = 0.7;
    let middle = at.floor() as i64;
    let part = (at - at.floor()) as f32;
    let (mut sum, mut weight) = (0.0, 0.0);
    for k in (1 - HALF)..=HALF {
        let x = k as f32 - part;
        let window = 0.5 + 0.5 * (std::f32::consts::PI * x / HALF as f32).cos();
        let y = std::f32::consts::PI * CUTOFF * x;
        let sinc = if y.abs() < 1e-4 { 1.0 } else { y.sin() / y };
        let w = window * sinc;
        weight += w;
        if let Some(s) = usize::try_from(middle + k).ok().and_then(|i| raw.get(i)) {
            sum += s * w;
        }
    }
    sum / weight
}

fn envelope(samples: &[f32], rate: f32) -> Vec<f32> {
    let fall = (-1.0 / (rate * 0.05)).exp();
    let mut level = 0.0f32;
    samples.iter().map(|s| { level = s.abs().max(level * fall); level }).collect()
}

/// The colour of the voice: a little nose, less chest, a soft top.
fn throat(samples: &mut [f32], rate: f32) {
    Filter::high_pass(rate, 170.0).run(samples);
    Filter::peak(rate, 1350.0, 1.1, 3.5).run(samples);
    Filter::peak(rate, 2900.0, 1.4, 2.0).run(samples);
    Filter::peak(rate, 6800.0, 0.9, -3.0).run(samples);
}

fn growl(samples: &mut [f32], rate: f32, amount: f32) {
    for (i, s) in samples.iter_mut().enumerate() {
        let t = i as f32 / rate;
        // A rough throat closes unevenly, so the frequency itself wanders.
        let phase = TAU * 48.0 * t + 1.7 * (TAU * 5.3 * t).sin();
        let rough = 1.0 - amount * (0.5 + 0.5 * phase.sin());
        *s = (*s * rough * (1.0 + 1.5 * amount)).tanh();
    }
}

fn tremble(samples: &mut [f32], rate: f32, amount: f32) {
    for (i, s) in samples.iter_mut().enumerate() {
        *s *= 1.0 - 0.6 * amount * (0.5 + 0.5 * (TAU * 9.0 * i as f32 / rate).sin());
    }
}

/// "Mrr?": a rising, rolled sound that cats greet with.
fn trill(rate: f32, amount: f32, semitone: f32) -> Vec<f32> {
    if amount <= 0.0 {
        return Vec::new();
    }
    let long = 0.26;
    let count = (rate * long) as usize;
    let mut phase = 0.0f32;
    let mut out: Vec<f32> = (0..count).map(|i| {
        let t = i as f32 / rate;
        let part = t / long;
        let pitch = (330.0 + 260.0 * part * part) * semitones(semitone);
        phase += TAU * pitch / rate;
        let voice: f32 = (1..=9).map(|h| (phase * h as f32).sin() / (h as f32).powf(1.2)).sum();
        let roll = 0.45 + 0.55 * (TAU * 27.0 * t).sin().max(-0.6);
        voice * roll * (std::f32::consts::PI * part).sin().powf(0.7) * 0.16 * amount
    }).collect();
    Filter::peak(rate, 900.0, 1.0, 5.0).run(&mut out);
    Filter::low_pass(rate, 4200.0).run(&mut out);
    out.resize(count + (rate * 0.05) as usize, 0.0);
    out
}

/// Purring under the words: quieter while he speaks, louder in the pauses.
fn purr(out: &mut [f32], rate: f32, amount: f32, lead: usize, speech: &[f32]) {
    let mut noise = Noise(0x2F6E_2B1D);
    let mut rumble: Vec<f32> = (0..out.len()).map(|i| {
        let t = i as f32 / rate;
        // Cats purr in and out, and breathing in is quieter and a bit faster.
        let breath = (TAU * 0.45 * t).sin();
        let beat = (t * (PURR_HZ + 1.5 * breath)).fract();
        let pulse = (-beat * 7.0).exp();
        (noise.next() * 0.9 + 0.5 * (TAU * 92.0 * t).sin()) * pulse * (0.75 + 0.25 * breath)
    }).collect();
    Filter::low_pass(rate, 520.0).run(&mut rumble);
    Filter::low_pass(rate, 900.0).run(&mut rumble);
    let edge = rate * 0.18;
    let count = out.len() as f32;
    for (i, (s, r)) in out.iter_mut().zip(rumble).enumerate() {
        let level = i.checked_sub(lead).and_then(|k| speech.get(k)).copied().unwrap_or(0.0);
        let room = 1.0 - 0.6 * (level * 4.0).min(1.0);
        let fade = (i as f32 / edge).min(1.0) * ((count - i as f32) / edge).min(1.0);
        *s += r * amount * room * fade * 1.4;
    }
}

fn finish(samples: &mut [f32], rate: f32, loud: f32) {
    let peak = samples.iter().fold(0.0f32, |a, s| a.max(s.abs()));
    if peak <= 0.0 {
        return;
    }
    let gain = PEAK * loud / peak;
    let edge = (rate * 0.008) as usize;
    let count = samples.len();
    for (i, s) in samples.iter_mut().enumerate() {
        let fade = (i.min(count - 1 - i) as f32 / edge as f32).min(1.0);
        *s *= gain * fade;
    }
}

struct Noise(u32);

impl Noise {
    fn next(&mut self) -> f32 {
        self.0 ^= self.0 << 13;
        self.0 ^= self.0 >> 17;
        self.0 ^= self.0 << 5;
        self.0 as f32 / u32::MAX as f32 * 2.0 - 1.0
    }
}

/// A second-order filter after the Audio EQ Cookbook.
struct Filter {
    b: [f32; 3],
    a: [f32; 2],
}

impl Filter {
    fn new(b: [f32; 3], a: [f32; 3]) -> Self {
        Self { b: b.map(|x| x / a[0]), a: [a[1] / a[0], a[2] / a[0]] }
    }

    fn high_pass(rate: f32, hz: f32) -> Self {
        let (sin, cos) = (TAU * hz / rate).sin_cos();
        let alpha = sin * std::f32::consts::FRAC_1_SQRT_2;
        Self::new([(1.0 + cos) / 2.0, -1.0 - cos, (1.0 + cos) / 2.0], [1.0 + alpha, -2.0 * cos, 1.0 - alpha])
    }

    fn low_pass(rate: f32, hz: f32) -> Self {
        let (sin, cos) = (TAU * hz / rate).sin_cos();
        let alpha = sin * std::f32::consts::FRAC_1_SQRT_2;
        Self::new([(1.0 - cos) / 2.0, 1.0 - cos, (1.0 - cos) / 2.0], [1.0 + alpha, -2.0 * cos, 1.0 - alpha])
    }

    fn peak(rate: f32, hz: f32, q: f32, db: f32) -> Self {
        let (sin, cos) = (TAU * hz / rate).sin_cos();
        let alpha = sin / (2.0 * q);
        let gain = 10f32.powf(db / 40.0);
        Self::new([1.0 + alpha * gain, -2.0 * cos, 1.0 - alpha * gain], [1.0 + alpha / gain, -2.0 * cos, 1.0 - alpha / gain])
    }

    fn run(&self, samples: &mut [f32]) {
        let (mut x1, mut x2, mut y1, mut y2) = (0.0, 0.0, 0.0, 0.0);
        for s in samples {
            let y = self.b[0] * *s + self.b[1] * x1 + self.b[2] * x2 - self.a[0] * y1 - self.a[1] * y2;
            (x2, x1, y2, y1) = (x1, *s, y1, y);
            *s = y;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const RATE: f32 = 44_100.0;

    fn tone(hz: f32, seconds: f32) -> Vec<f32> {
        (0..(RATE * seconds) as usize).map(|i| 0.5 * (TAU * hz * i as f32 / RATE).sin()).collect()
    }

    fn crossings_per_second(samples: &[f32]) -> f32 {
        let up = samples.windows(2).filter(|w| w[0] <= 0.0 && w[1] > 0.0).count();
        up as f32 / (samples.len() as f32 / RATE)
    }

    #[test]
    fn the_throat_is_small() {
        let calm = Delivery { melody: 0.0, ..Mood::Calm.delivery() };
        let out = bend(&tone(200.0, 1.0), RATE, &calm);
        assert!((crossings_per_second(&out) - 200.0 * SMALL_THROAT).abs() < 4.0);
    }

    #[test]
    fn slower_synthesis_gives_the_length_back() {
        for mood in Mood::ALL {
            let how = Delivery { melody: 0.0, tail: 0.0, ..mood.delivery() };
            let asked = 1.0 / how.synthesis_speed();
            let out = bend(&tone(200.0, asked), RATE, &how);
            assert!((out.len() as f32 / RATE - 1.0 / how.tempo).abs() < 0.01, "{mood:?}");
        }
    }

    #[test]
    fn every_mood_is_audible_and_never_clips() {
        for mood in Mood::ALL {
            let out = perform(&tone(220.0, 1.0), RATE, mood);
            let peak = out.iter().fold(0.0f32, |a, s| a.max(s.abs()));
            assert!(peak > 0.4 && peak <= PEAK, "{mood:?} {peak}");
            assert!(out.iter().all(|s| s.is_finite()));
        }
    }

    #[test]
    fn silence_stays_silence() {
        assert!(perform(&[0.0; 4000], RATE, Mood::Joy).is_empty());
        assert!(perform(&[], RATE, Mood::Purr).is_empty());
    }

    #[test]
    fn a_question_goes_up_and_a_grumble_goes_down() {
        let end = |mood| {
            let out = bend(&tone(200.0, 2.0), RATE, &Delivery { melody: 0.0, semitones: 0.0, ..Mood::delivery(mood) });
            let from = out.len() - (RATE * 0.1) as usize;
            crossings_per_second(&out[from..])
        };
        assert!(end(Mood::Question) > end(Mood::Calm) * 1.05);
        assert!(end(Mood::Grumble) < end(Mood::Calm) * 0.97);
    }

    #[test]
    fn unknown_moods_are_calm() {
        assert_eq!(Mood::named("что-то новое"), Mood::Calm);
        assert_eq!(Mood::named("радость"), Mood::Joy);
    }
}
