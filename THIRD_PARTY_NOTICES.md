# Third-Party Notices

MindCore's own application source code is licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [`LICENSE`](LICENSE).

MindCore is built from scratch and uses the third-party libraries, icons, and optional on-device model weights listed below. Each component remains under its own upstream license; nothing in MindCore's GPL-3.0 license grants rights to third-party components or model weights beyond their upstream terms.

## 1. Libraries & Assets

| Component | Provider | License |
| --- | --- | --- |
| Kotlin Standard Library & Kotlin Coroutines | JetBrains | Apache License 2.0 |
| AndroidX / Jetpack Compose (UI, Foundation, Material 3, Runtime, Animation, Lifecycle, WorkManager, Security Crypto, Activity) | Android Open Source Project | Apache License 2.0 |
| Google Material Icons (`material-icons-extended`) | Google | Apache License 2.0 |
| Google AI Edge LiteRT-LM (`litertlm-android`) | Google | Apache License 2.0 |
| OkHttp | Square | Apache License 2.0 |
| Coil | Coil Contributors | Apache License 2.0 |
| Google ML Kit Text Recognition | Google | Google ML Kit Terms of Service |

Apache License 2.0 notices are available at <https://www.apache.org/licenses/LICENSE-2.0>. The Google ML Kit SDK is governed by Google's ML Kit terms and is not distributed under GPL-3.0.

## 2. AI / VLM Models

Optional on-device model weights are downloaded separately by the user and are governed by their upstream licenses, not by MindCore's GPL-3.0 license.

| Model | Provider | Upstream License / Terms | Notes |
| --- | --- | --- | --- |
| Qwen3-0.6B, Qwen3-1.7B, Qwen3-4B-Instruct-2507, Qwen3-4B-Thinking-2507 | Alibaba / Qwen | Apache License 2.0 | Qwen3-4B-Thinking-2507 targets reasoning with `maxTokens >= 2048`. |
| Gemma 3 1B IT | Google | Gemma Terms of Use | CPU/GPU only; requires a Hugging Face token. |
| Gemma 4 E2B IT, Gemma 4 E4B IT | Google | Gemma Terms of Use | Omnimodal models (text, vision, audio). |
| LFM2.5-VL-450M, LFM2.5-VL-3B, LFM2.5-VL-450M-Extract | Liquid AI | LFM Open License | LFM2.5-VL-450M-Extract is also used for multimodal OCR and structured JSON extraction. |
| SmolVLM2-500M, SmolVLM2-2.2B | Hugging Face | Apache License 2.0 | Vision + text models. |
| InternVL3.5-4B | OpenGVLab | MIT License / upstream model license | OCR + vision model. |

## 3. OCR & ASR

| Component | Provider | License / Terms | Notes |
| --- | --- | --- | --- |
| RapidOCR (built-in) | RapidOCR contributors | Apache License 2.0 | Default local OCR; no LLM required. |
| PP-OCRv5-LiteRT | PaddleOCR contributors | Apache License 2.0 | `.tflite` detector, recognizer, and dictionary; GPU supported. |
| Telegram Tiny ASR | Telegram / upstream contributors | Upstream Telegram license | On-device automatic speech recognition. |

## Model Distribution & GPL-3.0

MindCore's GPL-3.0 license applies to the application source code in this repository. Optional AI, VLM, OCR, and ASR model weights are not part of the GPL-3.0-licensed source code: they are fetched from upstream providers only when the user chooses to download them in the app. Users are responsible for reviewing and complying with each upstream model's license or terms of use before downloading and using those weights.
