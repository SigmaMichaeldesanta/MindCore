# MindCore

Open-source Android app (`com.mindcore.oss`) for storing and searching screenshots and voice notes. Built with Kotlin, Jetpack Compose, and Material 3 as an alternative to Oppo MindSpace, MindPilot, Nothing Essential Space, and Google Pixel Screenshots.

## Features

* **Screenshot capture:** Quick Settings tile using an accessibility service for one-tap capture without saving to the gallery, plus manual image import.
* **Local OCR:** On-device text extraction (ML Kit v2 / built-in RapidOCR) indexed in SQLite FTS5. Optional local OCR models: `PP-OCRv5-LiteRT` (GPU) and `LFM2.5-VL-450M-Extract` (multimodal JSON extraction).
* **Local AI models:** On-device inference via LiteRT-LM (`arm64-v8a`), selected by device RAM tier.
* **Custom cloud API:** Support for any OpenAI-compatible endpoint with a custom base URL and API key (e.g., OpenRouter or Gemini OpenAI endpoint). API keys are encrypted in Android Keystore.
* **Voice memos:** Audio recording in-app or via Quick Settings tile, with transcription, summary, tags, and to-do extraction via the configured API endpoint.
* **Memory chat:** Search and ask questions across saved screenshots and memos using a cloud API.
* **Privacy and sensitive content hold:** Local regex scan on OCR text before auto-upload. Screenshots containing 16-digit card numbers, OTP/verification codes, or CVV/PIN prompts are held locally and blocked from upload unless manually approved.
* **Reminders and alarms:** Extracts dates, times, and ticket details from screenshots to set Android alarms that persist across reboots.
* **Collections:** Manual and AI-based auto-categorization for screenshots and memos, including retroactive scanning for new collections.
* **Selective ZIP export:** Export Text & Notes (JSON + Markdown), Images, and Audio into a local `.zip` archive using Android's Storage Access Framework. No legacy storage permissions and zero third-party ZIP dependencies.

## Built With

* **Language:** Pure Kotlin
* **UI:** Jetpack Compose & Google Material Icons
* **Architecture:** 100% built from scratch, offline-first on-device AI note-taking

## Supported On-Device Models

### Lite Tier (4 GB RAM)

| Model | Capabilities | Notes |
| --- | --- | --- |
| **Qwen3-0.6B** | Text-only | Tier default |
| **LFM2.5-VL-450M** | Multimodal (Vision + Text) | — |
| **Gemma 3 1B IT** | Text-only | CPU/GPU only; requires Hugging Face token |
| **SmolVLM2-500M** | Multimodal (Vision + Text) | — |

### Standard Tier (8 GB RAM)

| Model | Capabilities | Notes |
| --- | --- | --- |
| **Gemma 4 E2B IT** | Omnimodal (Text, Vision, Audio) | Tier default |
| **Qwen3-1.7B** | Text-only | Adreno GPU INT4 supported |
| **LFM2.5-VL-3B** | Multimodal (OCR + Vision) | — |
| **SmolVLM2-2.2B** | Multimodal (Vision + Text) | — |

### Advanced Tier (12 GB+ RAM)

| Model | Capabilities | Notes |
| --- | --- | --- |
| **Gemma 4 E4B IT** | Omnimodal (Text, Vision, Audio) | Tier default |
| **Qwen3-4B-Instruct-2507** | Text-only | Mixed INT4 |
| **Qwen3-4B-Thinking-2507** | Text-only (Reasoning) | `maxTokens >= 2048` |
| **InternVL3.5-4B** | Multimodal (OCR + Vision) | — |

### Optional Local OCR Models

* **RapidOCR (Built-In):** Default, no LLM required
* **PP-OCRv5-LiteRT:** `.tflite` detector, recognizer, and dictionary (GPU)
* **LFM2.5-VL-450M-Extract:** Multimodal OCR and structured JSON extraction

### Speech Recognition (ASR)

* **Telegram Tiny ASR:** On-device automatic speech recognition

## Limitations

* Ollama is not supported.
* Local models do not stream tokens (output is returned after completion).
* Archive import/restore is not yet supported.

## Build

Open in Android Studio (or configure `ANDROID_HOME` / `local.properties`) and build `:app`. Targets `arm64-v8a`, SDK 35, `minSdk 29`.

## License

MindCore's application source code is licensed under the **GNU General Public License v3.0** (`LICENSE`).

Third-party libraries, icons, and optional on-device AI/OCR/ASR models are subject to their respective upstream licenses. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
