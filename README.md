<p align="center">
  <img src="assets/icons/mindcore-icon-blue.png" alt="MindCore" width="128" />
</p>

<h1 align="center">MindCore</h1>

<p align="center">
  Open-source Android app (<code>com.mindcore.oss</code>) for storing and searching screenshots and voice notes. Built with Kotlin, Jetpack Compose, and Material 3 as an alternative to Oppo MindSpace, MindPilot, Nothing Essential Space, and Google Pixel Screenshots.
</p>

## Screenshots

<table align="center">
  <tr>
    <td><img src="assets/screenshots/01-home-memories.webp" alt="Home and Memories" width="260" /></td>
    <td><img src="assets/screenshots/02-reminders.webp" alt="Reminders" width="260" /></td>
  </tr>
  <tr>
    <td><img src="assets/screenshots/03-collections-detail.webp" alt="Collections Detail" width="260" /></td>
    <td><img src="assets/screenshots/04-chat-empty.webp" alt="Chat Empty" width="260" /></td>
  </tr>
  <tr>
    <td><img src="assets/screenshots/05-chat-conversation.webp" alt="Chat Conversation" width="260" /></td>
    <td><img src="assets/screenshots/06-tasks.webp" alt="Tasks" width="260" /></td>
  </tr>
  <tr>
    <td><img src="assets/screenshots/07-settings-appearance.webp" alt="Settings Appearance" width="260" /></td>
    <td><img src="assets/screenshots/08-settings-ai-models.webp" alt="Settings AI Models" width="260" /></td>
  </tr>
  <tr>
    <td><img src="assets/screenshots/09-summarizer-llm.webp" alt="Summarizer LLM" width="260" /></td>
    <td><img src="assets/screenshots/10-ocr-engine.webp" alt="OCR Engine" width="260" /></td>
  </tr>
  <tr>
    <td><img src="assets/screenshots/11-voice-asr.webp" alt="Voice ASR" width="260" /></td>
    <td><img src="assets/screenshots/12-engine-and-storage.webp" alt="Engine and Storage" width="260" /></td>
  </tr>
</table>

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

## How to Get API Keys & Tokens

### Gemini API Token (Cloud AI)

1. Open [Google AI Studio API Keys](https://aistudio.google.com/apikey) and sign in with your Google account.
2. Click **Create API key** and copy the generated key.
3. In MindCore, open **Settings > AI Models > Endpoint & API Key**.
4. Set **Base URL** to `https://generativelanguage.googleapis.com/v1beta/openai`.
5. Paste your key into **API Key** and save (stored encrypted in Android Keystore).

### Hugging Face Token (Local Gemma Models)

1. Open [Hugging Face](https://huggingface.co/) and sign in or create an account.
2. Go to **Settings > [Access Tokens](https://huggingface.co/settings/tokens)**.
3. Click **Create new token**, choose **Read** access, and copy the token (`hf_...`).
4. In MindCore, open **Settings > AI Models > Summarizer LLM**.
5. Paste your token into **HF Token (optional)** and save.

### Allow Gemma Model Acknowledgement (Required for Gated Models)

Gated Gemma repositories (such as **Gemma 3 1B IT**) require a one-time license acknowledgement on your Hugging Face account before MindCore can download them:

1. Sign in to the **same Hugging Face account** that owns the Read token saved in MindCore.
2. Open the model page — for example, [litert-community/Gemma3-1B-IT](https://huggingface.co/litert-community/Gemma3-1B-IT) (or the matching gated Gemma repo).
3. Review the Gemma terms and click **Acknowledge license** (or **Agree and access repository**).
4. Once access is granted on Hugging Face, return to MindCore and start the model download again.

> Never share your API key or Hugging Face token publicly.

## Build

Open in Android Studio (or configure `ANDROID_HOME` / `local.properties`) and build `:app`. Targets `arm64-v8a`, SDK 35, `minSdk 29`.

## License

MindCore's application source code is licensed under the **GNU General Public License v3.0** (`LICENSE`).

Third-party libraries, icons, and optional on-device AI/OCR/ASR models are subject to their respective upstream licenses. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
