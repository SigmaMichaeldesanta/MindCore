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
    MAIN_LLM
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
    val localFilename: String = filename
)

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
    val recommendedMinRamGb: Int = 4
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
    const val DEFAULT_CACHE_HEADROOM_BYTES = 512L * 1024L * 1024L
    private const val LITE_OCR_CACHE_HEADROOM_BYTES = 128L * 1024L * 1024L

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

    val allModels: List<LocalModelSpec> = ocrModels + llmModels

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

    fun llmsByTier(tier: LocalModelTier?): List<LocalModelSpec> {
        return when (tier) {
            null -> llmModels
            LocalModelTier.LITE -> liteLlms
            LocalModelTier.STANDARD -> standardLlms
            LocalModelTier.ADVANCED -> advancedLlms
        }
    }
}
