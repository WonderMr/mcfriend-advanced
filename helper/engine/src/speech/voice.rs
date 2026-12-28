use std::collections::HashMap;
use std::path::Path;

use sherpa_onnx::{
    GenerationConfig, OfflineTts, OfflineTtsConfig, OfflineTtsModelConfig,
    OfflineTtsSupertonicModelConfig,
};

use super::cat::{self, Mood};
use super::Lang;

/// Preset styles that are mixed into Borya, with their shares. Nobody but him speaks with the mixture.
const BLEND: [(usize, f32); 2] = [(1, 0.6), (8, 0.4)];
const STYLE_FILE: &str = "borya-style.bin";
const STEPS: i32 = 6;

/// Speech synthesis: Supertonic 3 speaks, [`super::cat`] makes it Borya.
pub struct Voice {
    tts: OfflineTts,
}

pub(super) fn existing(dir: &Path, name: &str) -> Result<String, String> {
    let path = dir.join(name);
    if path.is_file() {
        Ok(path.to_string_lossy().into_owned())
    } else {
        Err(format!("missing model file {}", path.display()))
    }
}

impl Voice {
    /// `work` is where the mixed style is written; the downloaded files stay as they are.
    pub fn load(dir: &Path, work: &Path, threads: i32) -> Result<Self, String> {
        Self::with_blend(dir, work, threads, &BLEND)
    }

    pub fn with_blend(dir: &Path, work: &Path, threads: i32, blend: &[(usize, f32)]) -> Result<Self, String> {
        let file = |name: &str| existing(dir, name).map(Some);
        let presets = std::fs::read(existing(dir, "voice.bin")?).map_err(|e| format!("voice styles: {e}"))?;
        let style = work.join(STYLE_FILE);
        std::fs::create_dir_all(work)
            .and_then(|()| std::fs::write(&style, mix(&presets, blend)?))
            .map_err(|e| format!("cannot write {}: {e}", style.display()))?;
        let config = OfflineTtsConfig {
            model: OfflineTtsModelConfig {
                supertonic: OfflineTtsSupertonicModelConfig {
                    duration_predictor: file("duration_predictor.int8.onnx")?,
                    text_encoder: file("text_encoder.int8.onnx")?,
                    vector_estimator: file("vector_estimator.int8.onnx")?,
                    vocoder: file("vocoder.int8.onnx")?,
                    tts_json: file("tts.json")?,
                    unicode_indexer: file("unicode_indexer.bin")?,
                    voice_style: Some(style.to_string_lossy().into_owned()),
                },
                num_threads: threads,
                ..Default::default()
            },
            ..Default::default()
        };
        let tts = OfflineTts::create(&config)
            .ok_or_else(|| format!("speech synthesis did not start from {}", dir.display()))?;
        Ok(Self { tts })
    }

    pub fn sample_rate(&self) -> i32 {
        self.tts.sample_rate()
    }

    /// Mono samples of the finished phrase, or nothing when there is nothing to pronounce.
    pub fn say(&self, text: &str, lang: Lang, mood: Mood) -> Option<Vec<f32>> {
        let rate = self.sample_rate() as f32;
        if !text.chars().any(char::is_alphanumeric) {
            return (mood == Mood::Purr).then(|| cat::purring(rate, 2.5));
        }
        if text.chars().any(is_unknown_script) {
            return None;
        }
        let raw = self.raw(text, lang, mood.delivery().synthesis_speed())?;
        let out = cat::perform(&raw, rate, mood);
        (!out.is_empty()).then_some(out)
    }

    /// The synthetic voice before it becomes a cat.
    pub fn raw(&self, text: &str, lang: Lang, speed: f32) -> Option<Vec<f32>> {
        let config = GenerationConfig {
            speed,
            num_steps: STEPS,
            extra: Some(HashMap::from([("lang".to_string(), lang.code().into())])),
            ..Default::default()
        };
        // The library takes a C string, so a zero byte would end the process.
        self.tts
            .generate_with_config(&text.replace('\0', " "), &config, None::<fn(&[f32], f32) -> bool>)
            .map(|audio| audio.samples().to_vec())
    }
}

/// He reads the Latin and the Cyrillic alphabet; anything else would come out as noise.
fn is_unknown_script(c: char) -> bool {
    c.is_alphabetic() && !matches!(c, '\0'..='\u{024F}' | '\u{0400}'..='\u{04FF}')
}

/// Averages the chosen presets into a file with one style. Layout: six little-endian i64 sizes, then two tables of f32.
fn mix(presets: &[u8], blend: &[(usize, f32)]) -> std::io::Result<Vec<u8>> {
    const HEAD: usize = 48;
    let bad = |why: &str| std::io::Error::new(std::io::ErrorKind::InvalidData, why.to_string());
    let size = |i: usize| presets.get(i * 8..i * 8 + 8).and_then(|b| b.try_into().ok()).map(|b| i64::from_le_bytes(b) as usize);
    let sizes: Vec<usize> = (0..6).map_while(size).collect();
    let &[count, a, b, count_again, c, d] = sizes.as_slice() else { return Err(bad("too short")) };
    let (first, second) = (a.saturating_mul(b), c.saturating_mul(d));
    let floats = count.saturating_mul(first.saturating_add(second));
    if count != count_again || presets.len() != floats.saturating_mul(4).saturating_add(HEAD) {
        return Err(bad("unexpected sizes"));
    }
    if blend.iter().any(|(style, _)| *style >= count) {
        return Err(bad("no such style"));
    }
    let table: Vec<f32> = presets[HEAD..].chunks_exact(4).map(|b| f32::from_le_bytes([b[0], b[1], b[2], b[3]])).collect();
    let whole: f32 = blend.iter().map(|(_, share)| share).sum();
    let mixed = |from: usize, each: usize| {
        let table = &table;
        (0..each).map(move |i| blend.iter().map(|(style, share)| table[from + style * each + i] * share / whole).sum::<f32>())
    };
    let mut out = Vec::with_capacity(HEAD + (first + second) * 4);
    for size in [1, a, b, 1, c, d] {
        out.extend_from_slice(&(size as i64).to_le_bytes());
    }
    for value in mixed(0, first).chain(mixed(count * first, second)) {
        out.extend_from_slice(&value.to_le_bytes());
    }
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn presets() -> Vec<u8> {
        let mut file: Vec<u8> = [2i64, 1, 2, 2, 1, 1].iter().flat_map(|n| n.to_le_bytes()).collect();
        for value in [1.0f32, 2.0, 3.0, 6.0, 10.0, 20.0] {
            file.extend_from_slice(&value.to_le_bytes());
        }
        file
    }

    #[test]
    fn styles_are_averaged() {
        let out = mix(&presets(), &[(0, 1.0), (1, 1.0)]).unwrap();
        let floats: Vec<f32> = out[48..].chunks_exact(4).map(|b| f32::from_le_bytes(b.try_into().unwrap())).collect();
        assert_eq!(floats, [2.0, 4.0, 15.0]);
        assert_eq!(out[..8], 1i64.to_le_bytes());
    }

    #[test]
    fn a_damaged_style_file_is_refused() {
        assert!(mix(&presets()[..50], &BLEND).is_err());
        assert!(mix(&[], &BLEND).is_err());
        assert!(mix(&presets(), &[(7, 1.0)]).is_err());
    }
}
