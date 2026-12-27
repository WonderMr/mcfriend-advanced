use std::path::Path;

use sherpa_onnx::{
    OfflineModelConfig, OfflineRecognizer, OfflineRecognizerConfig, OfflineTransducerModelConfig,
};

/// Speech recognition: GigaAM v4, Russian and English.
pub struct Ears {
    recognizer: OfflineRecognizer,
}

impl Ears {
    pub fn load(dir: &Path, threads: i32) -> Result<Self, String> {
        let file = |name: &str| super::voice::existing(dir, name).map(Some);
        let config = OfflineRecognizerConfig {
            model_config: OfflineModelConfig {
                transducer: OfflineTransducerModelConfig {
                    encoder: file("encoder.int8.onnx")?,
                    decoder: file("decoder.onnx")?,
                    joiner: file("joiner.onnx")?,
                },
                tokens: file("tokens.txt")?,
                num_threads: threads,
                model_type: Some("nemo_transducer".into()),
                ..Default::default()
            },
            ..Default::default()
        };
        let recognizer = OfflineRecognizer::create(&config)
            .ok_or_else(|| format!("speech recognition did not start from {}", dir.display()))?;
        Ok(Self { recognizer })
    }

    pub fn hear(&self, sample_rate: i32, samples: &[f32]) -> String {
        let stream = self.recognizer.create_stream();
        stream.accept_waveform(sample_rate, samples);
        self.recognizer.decode(&stream);
        stream.get_result().map(|r| r.text.trim().to_string()).unwrap_or_default()
    }
}
