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

## Limitations

* Ollama is not supported.
* Local models do not stream tokens (output is returned after completion).
* Backup and export are not yet supported.

## Supported local models

### Lite (4 GB RAM)

* `Qwen3-0.6B`: text-only (tier default)
* `LFM2.5-VL-450M`: multimodal (vision + text)
* `Gemma 3 1B IT`: text-only, CPU/GPU only (requires Hugging Face token)
* `SmolVLM2-500M`: multimodal (vision + text)

### Standard (8 GB RAM)

* `Gemma 4 E2B IT`: omnimodal (text, vision, audio; tier default)
* `Qwen3-1.7B`: text-only (Adreno GPU INT4 supported)
* `LFM2.5-VL-3B`: multimodal (OCR + vision)
* `SmolVLM2-2.2B`: multimodal (vision + text)

### Advanced (12 GB+ RAM)

* `Gemma 4 E4B IT`: omnimodal (text, vision, audio; tier default)
* `Qwen3-4B-Instruct-2507`: text-only, mixed INT4
* `Qwen3-4B-Thinking-2507`: text-only, reasoning (`maxTokens >= 2048`)
* `InternVL3.5-4B`: multimodal (OCR + vision)

### Optional local OCR models

* `RapidOCR (Built-In)`: default, no LLM required
* `PP-OCRv5-LiteRT`: `.tflite` detector, recognizer, and dict (GPU)
* `LFM2.5-VL-450M-Extract`: multimodal OCR and structured JSON

## Build

Open in Android Studio (or configure `ANDROID_HOME` / `local.properties`) and build `:app`. Targets `arm64-v8a`, SDK 35, `minSdk 29`.

## License

GNU General Public License v3.0 (GPL-3.0). See [LICENSE](LICENSE).
