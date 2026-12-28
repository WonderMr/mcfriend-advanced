//! What can be downloaded, from where, how big it is and what its checksum must be.
//!
//! Every address points to the original publisher; the project itself hosts none of these files.

use serde::Serialize;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Pack {
    /// One file that is used as it is.
    File,
    /// An archive that is unpacked into the folder of the item; its single top folder is dropped.
    TarBz2,
    TarGz,
    Zip,
}

#[derive(Clone, Copy, Debug, Serialize)]
pub struct Item {
    /// Also the name of its folder under `models`.
    pub name: &'static str,
    pub url: &'static str,
    pub bytes: u64,
    pub sha256: &'static str,
    pub pack: Pack,
    pub license: &'static str,
    /// A file that is there only after a complete unpacking.
    pub proof: &'static str,
}

pub const EARS: Item = Item {
    name: "gigaam-v4",
    url: "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-transducer-punct-giga-am-v4-ru-en-2026-11-28.tar.bz2",
    bytes: 166_999_918,
    sha256: "e4221f872c942dd8b552df3c855eb7a7a01ab11893a0aceae7578bef2b5b2b23",
    pack: Pack::TarBz2,
    license: "MIT",
    proof: "encoder.int8.onnx",
};

pub const VOICE: Item = Item {
    name: "supertonic-3",
    url: "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2",
    bytes: 128_774_318,
    sha256: "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427",
    pack: Pack::TarBz2,
    license: "OpenRAIL-M",
    proof: "vocoder.int8.onnx",
};

pub const GEMMA: Item = Item {
    name: "gemma-4-e2b",
    url: "https://huggingface.co/unsloth/gemma-4-E2B-it-qat-GGUF/resolve/66a399f68ddd113b06dff02fca9523e55465d11d/gemma-4-E2B-it-qat-UD-Q4_K_XL.gguf",
    bytes: 2_620_370_976,
    sha256: "e531007218dfab990486a5de7676a6932d6ea8dea233d1f698d7c21cf8a16889",
    pack: Pack::File,
    license: "Apache-2.0",
    proof: "gemma-4-E2B-it-qat-UD-Q4_K_XL.gguf",
};

pub const QWEN: Item = Item {
    name: "qwen3.5-2b",
    url: "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/f6d5376be1edb4d416d56da11e5397a961aca8ae/Qwen3.5-2B-IQ4_XS.gguf",
    bytes: 1_172_996_352,
    sha256: "3639f34b5ca22aa1c51f3616566eae8c355111554f6924ad97ee2652ed11c1cd",
    pack: Pack::File,
    license: "Apache-2.0",
    proof: "Qwen3.5-2B-IQ4_XS.gguf",
};

pub const LOCAL_MODELS: [Item; 2] = [QWEN, GEMMA];

/// The one the cat was examined with. A parent may take another, but it is not put in front of a child unexamined.
pub const ADVISED: Item = QWEN;

/// llama.cpp for this computer, or nothing when it cannot run here.
pub const RUNNER: Option<Item> = if cfg!(all(target_os = "macos", target_arch = "aarch64")) {
    Some(Item {
        name: "llama-b13735",
        url: "https://github.com/ggml-org/llama.cpp/releases/download/b13735/llama-b13735-bin-macos-arm64.tar.gz",
        bytes: 17_927_272,
        sha256: "2a8e235b089ba4153fda75624be15b431543e180b1824c9f8c4ea7cc7567d578",
        pack: Pack::TarGz,
        license: "MIT",
        proof: "llama-server",
    })
} else if cfg!(all(windows, target_arch = "x86_64")) {
    // The processor version works on every computer. A graphics driver must not decide whether the cat talks.
    Some(Item {
        name: "llama-b13735",
        url: "https://github.com/ggml-org/llama.cpp/releases/download/b13735/llama-b13735-bin-win-cpu-x64.zip",
        bytes: 27_794_999,
        sha256: "00c6c040dd4937e81dd1a0c9960a2e7c26d6b72eb80c0c69d4c42e1f679c21fc",
        pack: Pack::Zip,
        license: "MIT",
        proof: "llama-server.exe",
    })
} else {
    None
};

pub fn local_model(name: &str) -> Option<Item> {
    LOCAL_MODELS.into_iter().find(|item| item.name == name)
}

const GIB: u64 = 1 << 30;

/// Minecraft itself needs about 4 GB next to the model, so the bigger one is for 16 GB and the other for 8 GB.
pub fn fits(model: &Item, memory: u64) -> bool {
    // A computer sold with 16 GB reports a little less.
    memory >= if model.name == GEMMA.name { 15 * GIB } else { 7 * GIB }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn addresses_are_pinned_and_secure() {
        for item in [EARS, VOICE, GEMMA, QWEN].into_iter().chain(RUNNER) {
            assert!(item.url.starts_with("https://"), "{}", item.name);
            assert!(!item.url.contains("/main/") && !item.url.contains("/latest/"), "{}", item.name);
            assert!(item.sha256.len() == 64 && item.sha256.chars().all(|c| matches!(c, '0'..='9' | 'a'..='f')), "{}", item.name);
        }
    }

    #[test]
    fn the_model_fits_the_memory() {
        assert!(fits(&GEMMA, 16 * GIB - 300_000_000));
        assert!(!fits(&GEMMA, 8 * GIB) && fits(&QWEN, 8 * GIB - 200_000_000));
        assert!(!fits(&QWEN, 4 * GIB));
    }
}
