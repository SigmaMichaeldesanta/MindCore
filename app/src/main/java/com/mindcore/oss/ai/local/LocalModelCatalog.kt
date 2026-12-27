package com.mindcore.oss.ai.local

enum class LocalModelTier(
    val label: String,
    val minDeviceRamGb: Int,
    val recommendedRamGb: Int,
    val maxTokens: Int
) {
    LITE("Lite (4 GB)", minDeviceRamGb = 0, recommendedRamGb = 4, maxTokens = 2048),
    STANDARD("Standard (8 GB)", minDeviceRamGb = 6, recommendedRamGb = 8, maxTokens = 4096),
    ADVANCED("Advanced (12 GB+)", minDeviceRamGb = 11, recommendedRamGb = 12, maxTokens = 4096)
}

enum class LocalModelRole {
    OCR_ENGINE,
    MAIN_LLM,
    ASR_ENGINE
}

enum class LocalBackendPreference(val label: String, val storageValue: String) {
    AUTO("Auto", "auto"),
    CPU("CPU", "cpu"),
    GPU("GPU", "gpu");

    companion object {
        fun fromStorage(value: String?): LocalBackendPreference {
            return entries.firstOrNull { it.storageValue == value } ?: AUTO
        }
    }
}

data class ModelArtifactFile(
    val filename: String,
    val sizeBytes: Long,
    val localFilename: String = filename,
    val isShared: Boolean = false
) {
    val decompressGzip: Boolean
        get() = filename.endsWith(".gz", ignoreCase = true) &&
            !localFilename.endsWith(".gz", ignoreCase = true)
}

data class LocalModelSpec(
    val id: String,
    val displayName: String,
    val role: LocalModelRole,
    val tier: LocalModelTier,
    val repoId: String,
    val filename: String,
    val sizeBytes: Long,
    val chips: List<String>,
    val description: String = "",
    val isBuiltIn: Boolean = false,
    val requiresHfToken: Boolean = false,
    val isGemma4: Boolean = false,
    val isLfm25Vl: Boolean = false,
    val isMultimodal: Boolean = false,
    val isDefault: Boolean = false,
    val isBestInTier: Boolean = false,
    val disableNpu: Boolean = false,
    val enableThinkingDefault: Boolean = false,
    val isThinkingModel: Boolean = false,
    val minMaxTokens: Int = 0,
    val localFilename: String = filename,
    val adrenoGpuFilename: String? = null,
    val adrenoGpuSizeBytes: Long? = null,
    val additionalFiles: List<ModelArtifactFile> = emptyList(),
    val extraCacheHeadroomBytes: Long = LocalModelCatalog.DEFAULT_CACHE_HEADROOM_BYTES,
    val recommendedMinRamGb: Int = 4,
    val supportedLanguageCodes: List<String> = emptyList(),
    val supportedLanguages: List<String> = emptyList()
) {
    val downloadUrl: String
        get() = if (isBuiltIn || repoId.isBlank() || filename.isBlank()) {
            ""
        } else {
            "https://huggingface.co/$repoId/resolve/main/$filename"
        }

    val adrenoGpuUrl: String?
        get() = if (isBuiltIn || repoId.isBlank() || adrenoGpuFilename.isNullOrBlank()) {
            null
        } else {
            "https://huggingface.co/$repoId/resolve/main/$adrenoGpuFilename"
        }

    val totalDownloadBytes: Long
        get() = if (isBuiltIn) 0L else sizeBytes + additionalFiles.sumOf { it.sizeBytes }

    val allArtifactFiles: List<ModelArtifactFile>
        get() = if (isBuiltIn || filename.isBlank()) {
            emptyList()
        } else {
            buildList {
                add(
                    ModelArtifactFile(
                        filename = filename,
                        sizeBytes = sizeBytes,
                        localFilename = localFilename
                    )
                )
                addAll(additionalFiles)
            }
        }

    fun artifactDownloadUrl(file: ModelArtifactFile): String {
        return if (isBuiltIn || repoId.isBlank() || file.filename.isBlank()) {
            ""
        } else {
            "https://huggingface.co/$repoId/resolve/main/${file.filename}"
        }
    }
}

object LocalModelCatalog {
    const val DEFAULT_OCR_ID = "rapid_ocr"
    const val DEFAULT_LLM_ID = "qwen3-0.6b"
    const val DEFAULT_ASR_ID = "tinyasr-en-es-it-pt"
    const val ASR_LANGUAGE_AUTO = "auto"
    const val DEFAULT_CACHE_HEADROOM_BYTES = 512L * 1024L * 1024L
    private const val LITE_OCR_CACHE_HEADROOM_BYTES = 128L * 1024L * 1024L
    private const val ASR_CACHE_HEADROOM_BYTES = 64L * 1024L * 1024L
    private const val TINYASR_REPO_ID = "TelegramMessenger/TinyASR"

    const val TINYASR_VAD_LOCAL_FILENAME = "silero_vad.onnx"
    const val TINYASR_PARA_LOCAL_FILENAME = "tinypar.tpar"
    const val TINYASR_LID_LOCAL_FILENAME = "tinylid.bin"

    private val tinyAsrVadArtifact = ModelArtifactFile(
        filename = "models/silero_vad.onnx.gz",
        sizeBytes = 1_936_861L,
        localFilename = TINYASR_VAD_LOCAL_FILENAME,
        isShared = true
    )
    private val tinyAsrParaArtifact = ModelArtifactFile(
        filename = "models/tinypar.tpar.gz",
        sizeBytes = 714_826L,
        localFilename = TINYASR_PARA_LOCAL_FILENAME,
        isShared = true
    )
    private val tinyAsrLidArtifact = ModelArtifactFile(
        filename = "models/tinylid.bin.gz",
        sizeBytes = 3_877_996L,
        localFilename = TINYASR_LID_LOCAL_FILENAME,
        isShared = true
    )

    private fun tinyAsrSpec(
        packId: String,
        displayName: String,
        gzFilename: String,
        gzSizeBytes: Long,
        langCodes: List<String>,
        langNames: List<String>,
        isDefault: Boolean = false,
        isBestInTier: Boolean = false
    ): LocalModelSpec {
        val localName = gzFilename.removeSuffix(".gz")
        val helpers = buildList {
            add(tinyAsrVadArtifact)
            add(tinyAsrParaArtifact)
            if (langCodes.size > 1) add(tinyAsrLidArtifact)
        }
        return LocalModelSpec(
            id = "tinyasr-$packId",
            displayName = displayName,
            role = LocalModelRole.ASR_ENGINE,
            tier = LocalModelTier.LITE,
            repoId = TINYASR_REPO_ID,
            filename = "models/$gzFilename",
            sizeBytes = gzSizeBytes,
            localFilename = localName,
            additionalFiles = helpers,
            chips = buildList {
                add("ASR")
                add("INT4")
                add(if (langCodes.size == 1) "1 Language" else "${langCodes.size} Languages")
                if (langCodes.size > 1) add("Auto-LID")
            },
            description = "TinyASR by Telegram, fully local. Languages: ${langNames.joinToString(", ")}.",
            isDefault = isDefault,
            isBestInTier = isBestInTier,
            extraCacheHeadroomBytes = ASR_CACHE_HEADROOM_BYTES,
            recommendedMinRamGb = 2,
            supportedLanguageCodes = langCodes,
            supportedLanguages = langNames
        )
    }

    val ocrModels: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = DEFAULT_OCR_ID,
            displayName = "RapidOCR (Built-In)",
            role = LocalModelRole.OCR_ENGINE,
            tier = LocalModelTier.LITE,
            repoId = "",
            filename = "",
            sizeBytes = 0L,
            chips = listOf("OCR", "Built-In"),
            description = "Zero LLM load, instant on-device text recognition.",
            isBuiltIn = true,
            isDefault = true,
            recommendedMinRamGb = 2
        ),
        LocalModelSpec(
            id = "pp-ocrv5-litert",
            displayName = "PP-OCRv5-LiteRT",
            role = LocalModelRole.OCR_ENGINE,
            tier = LocalModelTier.LITE,
            repoId = "litert-community/PP-OCRv5-LiteRT",
            filename = "ppocr_det_fp16.tflite",
            sizeBytes = 10_094_464L,
            additionalFiles = listOf(
                ModelArtifactFile(
                    filename = "ppocr_rec_fp16.tflite",
                    sizeBytes = 17_173_552L
                ),
                ModelArtifactFile(
                    filename = "ppocrv5_dict.txt",
                    sizeBytes = 74_012L
                )
            ),
            chips = listOf("OCR", "Core LiteRT", "GPU"),
            description = "Optional native .tflite OCR upgrade with GPU acceleration (det + rec + dict).",
            extraCacheHeadroomBytes = LITE_OCR_CACHE_HEADROOM_BYTES,
            recommendedMinRamGb = 2
        ),
        LocalModelSpec(
            id = "lfm2.5-vl-450m-extract",
            displayName = "LFM2.5-VL-450M-Extract",
            role = LocalModelRole.OCR_ENGINE,
            tier = LocalModelTier.LITE,
            repoId = "litert-community/LFM2.5-VL-450M-Extract",
            filename = "LFM2.5-VL-450M-Extract_int8_ekv2048.litertlm",
            sizeBytes = 479_805_440L,
            chips = listOf("OCR", "Multimodal", "JSON"),
            description = "Structured OCR and JSON extraction vision-language model.",
            isLfm25Vl = true,
            isMultimodal = true,
            recommendedMinRamGb = 4
        )
    )

    val liteLlms: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "lfm2.5-vl-450m",
            displayName = "LFM2.5-VL-450M",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.LITE,
            repoId = "litert-community/LFM2.5-VL-450M",
            filename = "LFM2.5-VL-450M_int4_fixB_v0200.litertlm",
            sizeBytes = 416_989_184L,
            chips = listOf("Multimodal", "Vision"),
            description = "Patched fixB multimodal Liquid model for image and text summaries.",
            isLfm25Vl = true,
            isMultimodal = true,
            isBestInTier = true,
            recommendedMinRamGb = 4
        ),
        LocalModelSpec(
            id = "gemma-3-1b-it",
            displayName = "Gemma 3 1B IT",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.LITE,
            repoId = "litert-community/Gemma3-1B-IT",
            filename = "Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm",
            sizeBytes = 584_417_280L,
            chips = listOf("Text Only"),
            description = "Balanced 1B instruction model (locked to GPU/CPU; requires HF token).",
            requiresHfToken = true,
            isBestInTier = true,
            disableNpu = true,
            recommendedMinRamGb = 4
        ),
        LocalModelSpec(
            id = DEFAULT_LLM_ID,
            displayName = "Qwen3-0.6B",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.LITE,
            repoId = "litert-community/Qwen3-0.6B",
            filename = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            sizeBytes = 343_490_560L,
            chips = listOf("Text Only"),
            description = "Default low-RAM model with fast structured summarization.",
            isDefault = true,
            isBestInTier = false,
            enableThinkingDefault = false,
            recommendedMinRamGb = 4
        ),
        LocalModelSpec(
            id = "smolvlm2-500m",
            displayName = "SmolVLM2-500M",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.LITE,
            repoId = "litert-community/SmolVLM2-500M",
            filename = "SmolVLM2-500M.litertlm",
            sizeBytes = 363_085_824L,
            chips = listOf("Multimodal", "Vision"),
            description = "Optional compact multimodal vision-language model.",
            isMultimodal = true,
            isBestInTier = false,
            recommendedMinRamGb = 4
        )
    )

    val standardLlms: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "gemma-4-e2b-it",
            displayName = "Gemma 4 E2B IT",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.STANDARD,
            repoId = "litert-community/gemma-4-E2B-it-litert-lm",
            filename = "gemma-4-E2B-it.litertlm",
            sizeBytes = 2_481_831_936L,
            chips = listOf("Omnimodal", "Vision"),
            description = "Default Standard-tier omnimodal Gemma 4 E2B (text, vision, audio).",
            isDefault = true,
            isGemma4 = true,
            isMultimodal = true,
            recommendedMinRamGb = 8
        ),
        LocalModelSpec(
            id = "qwen3-1.7b",
            displayName = "Qwen3-1.7B",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.STANDARD,
            repoId = "litert-community/Qwen3-1.7B",
            filename = "Qwen3_1.7B.litertlm",
            sizeBytes = 1_754_890_240L,
            adrenoGpuFilename = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            adrenoGpuSizeBytes = 977_184_032L,
            chips = listOf("Text Only"),
            description = "Universal INT8 CPU+GPU build (Adreno GPU INT4 variant supported).",
            recommendedMinRamGb = 8
        ),
        LocalModelSpec(
            id = "lfm2.5-vl-3b",
            displayName = "LFM2.5-VL-3B",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.STANDARD,
            repoId = "litert-community/LFM2.5-VL-3B",
            filename = "LFM2.5-VL-3B_int4_fixB_v0200.litertlm",
            sizeBytes = 2_371_600_384L,
            chips = listOf("Multimodal", "OCR", "Vision"),
            description = "Patched fixB multimodal model for UI/screen OCR and grounding.",
            isLfm25Vl = true,
            isMultimodal = true,
            recommendedMinRamGb = 8
        ),
        LocalModelSpec(
            id = "smolvlm2-2.2b",
            displayName = "SmolVLM2-2.2B",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.STANDARD,
            repoId = "litert-community/SmolVLM2-2.2B",
            filename = "SmolVLM2-2.2B.litertlm",
            sizeBytes = 1_511_391_232L,
            chips = listOf("Multimodal", "Vision"),
            description = "Optional mid-size multimodal model for image and text tasks.",
            isMultimodal = true,
            recommendedMinRamGb = 8
        )
    )

    val advancedLlms: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "gemma-4-e4b-it",
            displayName = "Gemma 4 E4B IT",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.ADVANCED,
            repoId = "litert-community/gemma-4-E4B-it-litert-lm",
            filename = "gemma-4-E4B-it.litertlm",
            sizeBytes = 3_486_040_064L,
            chips = listOf("Omnimodal", "Vision"),
            description = "Default Advanced-tier omnimodal Gemma 4 E4B for 12 GB+ devices.",
            isDefault = true,
            isGemma4 = true,
            isMultimodal = true,
            recommendedMinRamGb = 12
        ),
        LocalModelSpec(
            id = "qwen3-4b-instruct-2507",
            displayName = "Qwen3-4B-Instruct-2507",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.ADVANCED,
            repoId = "litert-community/Qwen3-4B-Instruct-2507",
            filename = "qwen3_4b_instruct_2507_mixed_int4.litertlm",
            sizeBytes = 2_659_057_664L,
            chips = listOf("Text Only"),
            description = "Direct chat and JSON instruction model (mixed INT4).",
            recommendedMinRamGb = 12
        ),
        LocalModelSpec(
            id = "qwen3-4b-thinking-2507",
            displayName = "Qwen3-4B-Thinking-2507",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.ADVANCED,
            repoId = "litert-community/Qwen3-4B-Thinking-2507",
            filename = "model.litertlm",
            localFilename = "Qwen3-4B-Thinking-2507.litertlm",
            sizeBytes = 2_477_211_648L,
            chips = listOf("Text Only", "Reasoning"),
            description = "Optional deep chain-of-thought reasoner (requires maxTokens >= 2048).",
            isThinkingModel = true,
            minMaxTokens = 2048,
            recommendedMinRamGb = 12
        ),
        LocalModelSpec(
            id = "internvl3.5-4b",
            displayName = "InternVL3.5-4B",
            role = LocalModelRole.MAIN_LLM,
            tier = LocalModelTier.ADVANCED,
            repoId = "litert-community/InternVL3_5-4B",
            filename = "model.litertlm",
            localFilename = "InternVL3_5-4B.litertlm",
            sizeBytes = 2_995_159_040L,
            chips = listOf("Multimodal", "OCR", "Vision"),
            description = "Optional vision specialist for high-accuracy OCR and GUI grounding.",
            isMultimodal = true,
            recommendedMinRamGb = 12
        )
    )

    val llmModels: List<LocalModelSpec> = liteLlms + standardLlms + advancedLlms

    val asrModels: List<LocalModelSpec> = listOf(
        tinyAsrSpec(
            packId = "en-es-it-pt",
            displayName = "TinyASR · English, Spanish, Italian, Portuguese",
            gzFilename = "en-es-it-pt.tzf.gz",
            gzSizeBytes = 32_201_841L,
            langCodes = listOf("en", "es", "it", "pt"),
            langNames = listOf("English", "Spanish", "Italian", "Portuguese"),
            isDefault = true,
            isBestInTier = true
        ),
        tinyAsrSpec(
            packId = "en-ru-uk",
            displayName = "TinyASR · English, Russian, Ukrainian",
            gzFilename = "en-ru-uk.tzf.gz",
            gzSizeBytes = 33_400_935L,
            langCodes = listOf("en", "ru", "uk"),
            langNames = listOf("English", "Russian", "Ukrainian"),
            isBestInTier = true
        ),
        tinyAsrSpec(
            packId = "hi-mr-ur",
            displayName = "TinyASR · Hindi, Marathi, Urdu",
            gzFilename = "hi-mr-ur.tzf.gz",
            gzSizeBytes = 31_845_582L,
            langCodes = listOf("hi", "hi-Deva", "mr", "mr-Deva", "ur"),
            langNames = listOf("Hindi", "Hindi (Devanagari)", "Marathi", "Marathi (Devanagari)", "Urdu")
        ),
        tinyAsrSpec(
            packId = "fr-de",
            displayName = "TinyASR · French, German",
            gzFilename = "fr-de.tzf.gz",
            gzSizeBytes = 32_274_593L,
            langCodes = listOf("fr", "de"),
            langNames = listOf("French", "German")
        ),
        tinyAsrSpec(
            packId = "ar",
            displayName = "TinyASR · Arabic (All Dialects)",
            gzFilename = "ar.tzf.gz",
            gzSizeBytes = 31_288_180L,
            langCodes = listOf(
                "ar", "ar-EG", "ar-Levantine", "ar-Gulf", "ar-IQ", "ar-MA",
                "ar-DZ", "ar-TN", "ar-LY", "ar-SD", "ar-YE", "ar-MR"
            ),
            langNames = listOf(
                "Arabic (Standard)", "Arabic (Egyptian)", "Arabic (Levantine)", "Arabic (Gulf)",
                "Arabic (Iraqi)", "Arabic (Moroccan)", "Arabic (Algerian)", "Arabic (Tunisian)",
                "Arabic (Libyan)", "Arabic (Sudanese)", "Arabic (Yemeni)", "Arabic (Mauritanian)"
            )
        ),
        tinyAsrSpec(
            packId = "zh",
            displayName = "TinyASR · Chinese (Simplified & Traditional)",
            gzFilename = "zh.tzf.gz",
            gzSizeBytes = 37_248_428L,
            langCodes = listOf("zh-Hans", "zh-Hant"),
            langNames = listOf("Chinese (Simplified)", "Chinese (Traditional)")
        ),
        tinyAsrSpec(
            packId = "ja",
            displayName = "TinyASR · Japanese",
            gzFilename = "ja.tzf.gz",
            gzSizeBytes = 38_764_152L,
            langCodes = listOf("ja", "ja-Hira", "ja-Kana"),
            langNames = listOf("Japanese (Kanji + Kana)", "Japanese (Hiragana)", "Japanese (Katakana)")
        ),
        tinyAsrSpec(
            packId = "ko",
            displayName = "TinyASR · Korean",
            gzFilename = "ko.tzf.gz",
            gzSizeBytes = 37_771_646L,
            langCodes = listOf("ko"),
            langNames = listOf("Korean")
        ),
        tinyAsrSpec(
            packId = "yue",
            displayName = "TinyASR · Cantonese",
            gzFilename = "yue.tzf.gz",
            gzSizeBytes = 39_728_127L,
            langCodes = listOf("yue"),
            langNames = listOf("Cantonese")
        ),
        tinyAsrSpec(
            packId = "bn",
            displayName = "TinyASR · Bengali",
            gzFilename = "bn.tzf.gz",
            gzSizeBytes = 35_834_382L,
            langCodes = listOf("bn"),
            langNames = listOf("Bengali")
        ),
        tinyAsrSpec(
            packId = "gu-bn-pa-si-or-as",
            displayName = "TinyASR · Gujarati, Bengali, Punjabi, Sinhala, Odia, Assamese",
            gzFilename = "gu-bn-pa-si-or-as.tzf.gz",
            gzSizeBytes = 38_290_793L,
            langCodes = listOf("gu", "bn", "pa", "si", "or", "as"),
            langNames = listOf("Gujarati", "Bengali", "Punjabi", "Sinhala", "Odia", "Assamese")
        ),
        tinyAsrSpec(
            packId = "ta-te-kn-ml",
            displayName = "TinyASR · Tamil, Telugu, Kannada, Malayalam",
            gzFilename = "ta-te-kn-ml.tzf.gz",
            gzSizeBytes = 38_749_394L,
            langCodes = listOf("ta", "te", "kn", "ml"),
            langNames = listOf("Tamil", "Telugu", "Kannada", "Malayalam")
        ),
        tinyAsrSpec(
            packId = "nl-sv-no-da-is-af",
            displayName = "TinyASR · Dutch, Swedish, Norwegian, Danish, Icelandic, Afrikaans",
            gzFilename = "nl-sv-no-da-is-af.tzf.gz",
            gzSizeBytes = 38_278_216L,
            langCodes = listOf("nl", "sv", "no-Bokmål", "no-Nynorsk", "da", "is", "af"),
            langNames = listOf("Dutch", "Swedish", "Norwegian (Bokmål)", "Norwegian (Nynorsk)", "Danish", "Icelandic", "Afrikaans")
        ),
        tinyAsrSpec(
            packId = "pl-cs-sk",
            displayName = "TinyASR · Polish, Czech, Slovak",
            gzFilename = "pl-cs-sk.tzf.gz",
            gzSizeBytes = 31_813_763L,
            langCodes = listOf("pl", "cs", "sk"),
            langNames = listOf("Polish", "Czech", "Slovak")
        ),
        tinyAsrSpec(
            packId = "bg-sr-hr-bs-sl-mk",
            displayName = "TinyASR · Bulgarian, Serbian, Croatian, Bosnian, Slovenian, Macedonian",
            gzFilename = "bg-sr-hr-bs-sl-mk.tzf.gz",
            gzSizeBytes = 36_792_910L,
            langCodes = listOf("bg", "sr", "sr_latn", "hr", "bs", "sl", "mk"),
            langNames = listOf("Bulgarian", "Serbian (Cyrillic)", "Serbian (Latin)", "Croatian", "Bosnian", "Slovenian", "Macedonian")
        ),
        tinyAsrSpec(
            packId = "tr-az",
            displayName = "TinyASR · Turkish, Azerbaijani",
            gzFilename = "tr-az.tzf.gz",
            gzSizeBytes = 31_313_496L,
            langCodes = listOf("tr", "az"),
            langNames = listOf("Turkish", "Azerbaijani")
        ),
        tinyAsrSpec(
            packId = "id-ms",
            displayName = "TinyASR · Indonesian, Malay",
            gzFilename = "id-ms.tzf.gz",
            gzSizeBytes = 31_307_736L,
            langCodes = listOf("id", "ms"),
            langNames = listOf("Indonesian", "Malay")
        ),
        tinyAsrSpec(
            packId = "vi",
            displayName = "TinyASR · Vietnamese",
            gzFilename = "vi.tzf.gz",
            gzSizeBytes = 36_794_068L,
            langCodes = listOf("vi"),
            langNames = listOf("Vietnamese")
        ),
        tinyAsrSpec(
            packId = "th-lo",
            displayName = "TinyASR · Thai, Lao",
            gzFilename = "th-lo.tzf.gz",
            gzSizeBytes = 36_804_870L,
            langCodes = listOf("th", "lo"),
            langNames = listOf("Thai", "Lao")
        ),
        tinyAsrSpec(
            packId = "fa",
            displayName = "TinyASR · Persian",
            gzFilename = "fa.tzf.gz",
            gzSizeBytes = 35_815_690L,
            langCodes = listOf("fa"),
            langNames = listOf("Persian")
        ),
        tinyAsrSpec(
            packId = "en-fa",
            displayName = "TinyASR · English, Persian",
            gzFilename = "en-fa.tzf.gz",
            gzSizeBytes = 30_111_631L,
            langCodes = listOf("en", "fa"),
            langNames = listOf("English", "Persian")
        ),
        tinyAsrSpec(
            packId = "he",
            displayName = "TinyASR · Hebrew",
            gzFilename = "he.tzf.gz",
            gzSizeBytes = 37_799_563L,
            langCodes = listOf("he"),
            langNames = listOf("Hebrew")
        ),
        tinyAsrSpec(
            packId = "el",
            displayName = "TinyASR · Greek",
            gzFilename = "el.tzf.gz",
            gzSizeBytes = 35_845_004L,
            langCodes = listOf("el"),
            langNames = listOf("Greek")
        ),
        tinyAsrSpec(
            packId = "hu-fi-et",
            displayName = "TinyASR · Hungarian, Finnish, Estonian",
            gzFilename = "hu-fi-et.tzf.gz",
            gzSizeBytes = 37_774_766L,
            langCodes = listOf("hu", "fi", "et"),
            langNames = listOf("Hungarian", "Finnish", "Estonian")
        ),
        tinyAsrSpec(
            packId = "ro-sq",
            displayName = "TinyASR · Romanian, Albanian",
            gzFilename = "ro-sq.tzf.gz",
            gzSizeBytes = 36_809_390L,
            langCodes = listOf("ro", "sq"),
            langNames = listOf("Romanian", "Albanian")
        ),
        tinyAsrSpec(
            packId = "lt-lv",
            displayName = "TinyASR · Lithuanian, Latvian",
            gzFilename = "lt-lv.tzf.gz",
            gzSizeBytes = 36_807_639L,
            langCodes = listOf("lt", "lv"),
            langNames = listOf("Lithuanian", "Latvian")
        ),
        tinyAsrSpec(
            packId = "be",
            displayName = "TinyASR · Belarusian",
            gzFilename = "be.tzf.gz",
            gzSizeBytes = 36_771_925L,
            langCodes = listOf("be"),
            langNames = listOf("Belarusian")
        ),
        tinyAsrSpec(
            packId = "ka-hy",
            displayName = "TinyASR · Georgian, Armenian",
            gzFilename = "ka-hy.tzf.gz",
            gzSizeBytes = 36_813_389L,
            langCodes = listOf("ka", "hy"),
            langNames = listOf("Georgian", "Armenian")
        ),
        tinyAsrSpec(
            packId = "kk-ky",
            displayName = "TinyASR · Kazakh, Kyrgyz",
            gzFilename = "kk-ky.tzf.gz",
            gzSizeBytes = 37_766_858L,
            langCodes = listOf("kk", "ky"),
            langNames = listOf("Kazakh", "Kyrgyz")
        ),
        tinyAsrSpec(
            packId = "uz",
            displayName = "TinyASR · Uzbek (Latin, Cyrillic, English)",
            gzFilename = "uz.tzf.gz",
            gzSizeBytes = 34_192_838L,
            langCodes = listOf("en", "uz-Latn", "uz-Latin-Russian", "uz-Cyrl"),
            langNames = listOf("English", "Uzbek (Latin)", "Uzbek (Mixed)", "Uzbek (Cyrillic)")
        ),
        tinyAsrSpec(
            packId = "tg",
            displayName = "TinyASR · Tajik",
            gzFilename = "tg.tzf.gz",
            gzSizeBytes = 36_742_394L,
            langCodes = listOf("tg"),
            langNames = listOf("Tajik")
        ),
        tinyAsrSpec(
            packId = "tk",
            displayName = "TinyASR · Turkmen",
            gzFilename = "tk.tzf.gz",
            gzSizeBytes = 36_778_359L,
            langCodes = listOf("tk"),
            langNames = listOf("Turkmen")
        ),
        tinyAsrSpec(
            packId = "tt-ba",
            displayName = "TinyASR · Tatar, Bashkir",
            gzFilename = "tt-ba.tzf.gz",
            gzSizeBytes = 37_754_681L,
            langCodes = listOf("tt", "ba"),
            langNames = listOf("Tatar", "Bashkir")
        ),
        tinyAsrSpec(
            packId = "ku",
            displayName = "TinyASR · Kurdish (Kurmanji & Sorani)",
            gzFilename = "ku.tzf.gz",
            gzSizeBytes = 36_787_158L,
            langCodes = listOf("ku-Kurmanji", "ku-Sorani"),
            langNames = listOf("Kurdish (Kurmanji)", "Kurdish (Sorani)")
        ),
        tinyAsrSpec(
            packId = "am",
            displayName = "TinyASR · Amharic",
            gzFilename = "am.tzf.gz",
            gzSizeBytes = 36_730_123L,
            langCodes = listOf("am"),
            langNames = listOf("Amharic")
        ),
        tinyAsrSpec(
            packId = "mn",
            displayName = "TinyASR · Mongolian",
            gzFilename = "mn.tzf.gz",
            gzSizeBytes = 36_715_471L,
            langCodes = listOf("mn"),
            langNames = listOf("Mongolian")
        ),
        tinyAsrSpec(
            packId = "my",
            displayName = "TinyASR · Burmese",
            gzFilename = "my.tzf.gz",
            gzSizeBytes = 35_838_550L,
            langCodes = listOf("my"),
            langNames = listOf("Burmese")
        ),
        tinyAsrSpec(
            packId = "en-km",
            displayName = "TinyASR · English, Khmer",
            gzFilename = "en-km.tzf.gz",
            gzSizeBytes = 30_127_841L,
            langCodes = listOf("en", "km"),
            langNames = listOf("English", "Khmer")
        )
    )

    val allModels: List<LocalModelSpec> = ocrModels + llmModels + asrModels

    fun findById(id: String): LocalModelSpec? = allModels.firstOrNull { it.id == id }

    fun findOcrById(id: String): LocalModelSpec {
        return ocrModels.firstOrNull { it.id == id }
            ?: ocrModels.firstOrNull { it.id == DEFAULT_OCR_ID }
            ?: ocrModels.first()
    }

    fun findLlmById(id: String): LocalModelSpec {
        return llmModels.firstOrNull { it.id == id }
            ?: llmModels.firstOrNull { it.id == DEFAULT_LLM_ID }
            ?: llmModels.first()
    }

    fun findAsrById(id: String): LocalModelSpec {
        return asrModels.firstOrNull { it.id == id }
            ?: asrModels.firstOrNull { it.id == DEFAULT_ASR_ID }
            ?: asrModels.first()
    }

    fun llmsByTier(tier: LocalModelTier?): List<LocalModelSpec> {
        return when (tier) {
            null -> llmModels
            LocalModelTier.LITE -> liteLlms
            LocalModelTier.STANDARD -> standardLlms
            LocalModelTier.ADVANCED -> advancedLlms
        }
    }
}
