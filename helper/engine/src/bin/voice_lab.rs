//! Workbench: renders phrases in every mood and checks with the recogniser how many words survive.
use std::path::PathBuf;
use std::time::Instant;

use borya_engine::speech::cat::Mood;
use borya_engine::speech::{ears::Ears, voice::Voice, Lang};

const LINES: [&str; 10] = [
    "Привет! Я ждал тебя весь день. Пойдём к воде, там рыба плещется.",
    "Вчера мы нашли деревню и посидели у костра. Мне понравилось.",
    "Осторожно, там темно. Давай сначала поставим факел.",
    "Хочешь, я покажу тебе красивое место у реки?",
    "Спасибо за рыбу! Я её сейчас съем, а потом поспим.",
    "Hello! I waited for you all day. Shall we go to the river?",
    "Yesterday we found a village and sat by the fire. I liked it.",
    "Careful, it is dark in there. Let us put a torch first.",
    "Do you want to see a beautiful place near the water?",
    "Thank you for the fish! I will eat it now and then we can sleep.",
];

fn words(text: &str) -> Vec<String> {
    text.to_lowercase().replace('ё', "е").split(|c: char| !c.is_alphanumeric()).filter(|w| !w.is_empty()).map(String::from).collect()
}

fn distance(a: &[String], b: &[String]) -> usize {
    let mut row: Vec<usize> = (0..=b.len()).collect();
    for (i, x) in a.iter().enumerate() {
        let mut corner = row[0];
        row[0] = i + 1;
        for (j, y) in b.iter().enumerate() {
            let next = (corner + usize::from(x != y)).min(row[j] + 1).min(row[j + 1] + 1);
            corner = row[j + 1];
            row[j + 1] = next;
        }
    }
    row[b.len()]
}

/// Median pitch by autocorrelation over loud windows.
fn pitch(samples: &[f32], rate: f32) -> f32 {
    let size = (rate * 0.04) as usize;
    let mut found: Vec<f32> = samples.chunks_exact(size).filter_map(|w| {
        let power: f32 = w.iter().map(|s| s * s).sum();
        if power / (size as f32) < 0.002 { return None; }
        let (from, to) = ((rate / 600.0) as usize, (rate / 75.0) as usize);
        let at = |lag: usize| w[lag..].iter().zip(w).map(|(a, b)| a * b).sum::<f32>() / (size - lag) as f32 * size as f32;
        let best = (from..to.min(size / 2 + size / 4)).map(|lag| (at(lag), lag)).max_by(|a, b| a.0.total_cmp(&b.0))?;
        (best.0 > 0.5 * power).then(|| rate / best.1 as f32)
    }).collect();
    found.sort_by(f32::total_cmp);
    found.get(found.len() / 2).copied().unwrap_or(0.0)
}

fn main() -> Result<(), String> {
    let usage = "usage: voice_lab MODELS OUT [style:share,style:share]";
    let mut args = std::env::args().skip(1);
    let models = PathBuf::from(args.next().ok_or(usage)?);
    let out = PathBuf::from(args.next().ok_or(usage)?);
    let blend = args.next().map(|text| text.split(',').map(|part| {
        let (style, share) = part.split_once(':').ok_or(usage)?;
        Ok((style.parse().map_err(|_| usage)?, share.parse().map_err(|_| usage)?))
    }).collect::<Result<Vec<_>, &str>>()).transpose()?;
    std::fs::create_dir_all(&out).map_err(|e| e.to_string())?;
    let voice = match &blend {
        Some(blend) => Voice::with_blend(&models.join("supertonic"), &out, 4, blend)?,
        None => Voice::load(&models.join("supertonic"), &out, 4)?,
    };
    let ears = Ears::load(&models.join("gigaam"), 4)?;
    let rate = voice.sample_rate();
    for mood in [None].into_iter().chain(Mood::ALL.map(Some)) {
        let (mut wrong, mut all, mut took, mut long, mut pitches) = ([0, 0], [0, 0], 0.0, 0.0, Vec::new());
        for (i, text) in LINES.iter().enumerate() {
            let lang = Lang::of(text, "");
            let from = Instant::now();
            let samples = match mood {
                None => voice.raw(text, lang, 1.0),
                Some(mood) => voice.say(text, lang, mood),
            }.ok_or("no sound")?;
            took += from.elapsed().as_secs_f32();
            long += samples.len() as f32 / rate as f32;
            pitches.push(pitch(&samples, rate as f32));
            let name = mood.map_or("raw".into(), |m| format!("{m:?}").to_lowercase());
            sherpa_onnx::write(&out.join(format!("{name}-{i}.wav")).to_string_lossy(), &samples, rate);
            let heard = ears.hear(rate, &samples);
            let (asked, got) = (words(text), words(&heard));
            let side = usize::from(lang == Lang::En);
            let missed = distance(&asked, &got);
            wrong[side] += missed;
            all[side] += asked.len();
            if missed > 0 { println!("    {name} {i}: {heard}"); }
        }
        pitches.sort_by(f32::total_cmp);
        println!("{:<9} wrong words ru {}/{} en {}/{}, pitch {:.0} Hz, {took:.1}s for {long:.1}s of sound",
            mood.map_or("raw".into(), |m| format!("{m:?}")), wrong[0], all[0], wrong[1], all[1], pitches[pitches.len() / 2]);
    }
    Ok(())
}
