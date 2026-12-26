package com.mindcore.oss.ui.compose.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mindcore.oss.ai.local.LocalModelCatalog
import com.mindcore.oss.ai.local.LocalModelSpec
import com.mindcore.oss.ai.local.LocalModelSupport
import com.mindcore.oss.ai.local.LocalModelTier
import com.mindcore.oss.ai.local.RamCompatibility
import com.mindcore.oss.ai.local.TierCompatibility
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.MindCoreChip
import com.mindcore.oss.ui.compose.components.MindCoreFilterChip
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreInfoBanner
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import java.util.Locale

/**
 * Searchable Material 3 Expressive bottom sheet for selecting the on-device OCR engine.
 * Sections: Built-In (RapidOCR), Native Upgrade · LiteRT (PP-OCRv5-LiteRT),
 * and Multimodal OCR · JSON (LFM2.5-VL-450M-Extract).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OcrEnginePickerSheet(
    models: List<LocalModelSpec>,
    selectedModelId: String,
    downloadedModelIds: Set<String>,
    ramBadges: Map<String, RamCompatibility>,
    deviceRamGb: Double = 0.0,
    onModelSelected: (LocalModelSpec) -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit,
    onDismissRequest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val (builtInModels, nativeLiteRtModels, multimodalOcrModels) = remember(models, query) {
        val needle = query.trim().lowercase()
        val matching = filterSpecs(models, needle)
        val builtIn = matching.filter { it.isBuiltIn }
        val nativeLiteRt = matching.filter { !it.isBuiltIn && !it.isMultimodal }
        val multimodal = matching.filter { !it.isBuiltIn && it.isMultimodal }
        Triple(builtIn, nativeLiteRt, multimodal)
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = MindCoreShapeTokens.SectionContainer,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Select OCR Engine",
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            PickerSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search OCR engines"
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                if (builtInModels.isNotEmpty()) {
                    item(key = "header_builtin", contentType = "header") {
                        PickerSectionHeader(
                            title = "Built-In",
                            subtitle = "Zero download · fastest on-device extraction"
                        )
                    }
                    items(
                        items = builtInModels,
                        key = { it.id },
                        contentType = { "model_card" }
                    ) { spec ->
                        val onClick = remember(spec.id, onModelSelected) {
                            { onModelSelected(spec) }
                        }
                        LocalModelRowCard(
                            spec = spec,
                            isSelected = spec.id == selectedModelId,
                            isDownloaded = true,
                            isLocked = false,
                            lockedReason = null,
                            ramCompatibility = ramBadges[spec.id] ?: RamCompatibility.SMOOTH,
                            onClick = onClick,
                            onDeleteClick = null
                        )
                    }
                }

                if (nativeLiteRtModels.isNotEmpty()) {
                    if (builtInModels.isNotEmpty()) {
                        item(key = "divider_native_ocr", contentType = "divider") {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                    item(key = "header_native_ocr", contentType = "header") {
                        PickerSectionHeader(
                            title = "Native Upgrade · LiteRT",
                            subtitle = "Core LiteRT .tflite GPU pipeline (~27.4 MB)"
                        )
                    }
                    items(
                        items = nativeLiteRtModels,
                        key = { it.id },
                        contentType = { "model_card" }
                    ) { spec ->
                        val isDownloaded = spec.id in downloadedModelIds
                        val onClick = remember(spec.id, onModelSelected) {
                            { onModelSelected(spec) }
                        }
                        val onDelete = remember(spec.id, isDownloaded, onDeleteModel) {
                            if (isDownloaded) ({ onDeleteModel(spec) }) else null
                        }
                        LocalModelRowCard(
                            spec = spec,
                            isSelected = spec.id == selectedModelId,
                            isDownloaded = isDownloaded,
                            isLocked = false,
                            lockedReason = null,
                            ramCompatibility = ramBadges[spec.id] ?: RamCompatibility.SMOOTH,
                            onClick = onClick,
                            onDeleteClick = onDelete
                        )
                    }
                }

                if (multimodalOcrModels.isNotEmpty()) {
                    if (builtInModels.isNotEmpty() || nativeLiteRtModels.isNotEmpty()) {
                        item(key = "divider_multimodal_ocr", contentType = "divider") {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                    item(key = "header_multimodal_ocr", contentType = "header") {
                        PickerSectionHeader(
                            title = "Multimodal OCR · JSON",
                            subtitle = "Structured vision-language extraction (~480 MB)"
                        )
                    }
                    items(
                        items = multimodalOcrModels,
                        key = { it.id },
                        contentType = { "model_card" }
                    ) { spec ->
                        val isDownloaded = spec.id in downloadedModelIds
                        val isLocked = deviceRamGb > 0.0 && deviceRamGb < spec.recommendedMinRamGb - 0.5
                        val onClick = remember(spec.id, onModelSelected) {
                            { onModelSelected(spec) }
                        }
                        val onDelete = remember(spec.id, isDownloaded, onDeleteModel) {
                            if (isDownloaded) ({ onDeleteModel(spec) }) else null
                        }
                        LocalModelRowCard(
                            spec = spec,
                            isSelected = spec.id == selectedModelId,
                            isDownloaded = isDownloaded,
                            isLocked = isLocked,
                            lockedReason = if (isLocked) "Requires ${spec.recommendedMinRamGb} GB+ RAM" else null,
                            ramCompatibility = ramBadges[spec.id] ?: RamCompatibility.SMOOTH,
                            onClick = onClick,
                            onDeleteClick = onDelete
                        )
                    }
                }

                if (builtInModels.isEmpty() && nativeLiteRtModels.isEmpty() && multimodalOcrModels.isEmpty()) {
                    item(key = "empty_ocr", contentType = "empty") {
                        EmptyStateCard(
                            icon = MindCoreIcons.Search,
                            title = "No matching OCR engines",
                            subtitle = "Try a different search term.",
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Categorized searchable bottom sheet for selecting the main on-device LiteRT-LM model.
 * Groups models cleanly into RAM-gated tiers: Lite (4 GB), Standard (8 GB), and Advanced (12 GB+).
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun CategorizedLocalModelPickerSheet(
    models: List<LocalModelSpec>,
    initialTierFilter: LocalModelTier?,
    selectedModelId: String,
    downloadedModelIds: Set<String>,
    ramBadges: Map<String, RamCompatibility>,
    tierCompatibility: Map<LocalModelTier, TierCompatibility>,
    deviceRamGb: Double,
    onTierFilterChanged: (LocalModelTier?) -> Unit,
    onModelSelected: (LocalModelSpec) -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit,
    onDismissRequest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var activeTier by remember(initialTierFilter) { mutableStateOf(initialTierFilter) }

    val liteModels = remember(models) { models.filter { it.tier == LocalModelTier.LITE } }
    val standardModels = remember(models) { models.filter { it.tier == LocalModelTier.STANDARD } }
    val advancedModels = remember(models) { models.filter { it.tier == LocalModelTier.ADVANCED } }

    val needle = remember(query) { query.trim().lowercase() }

    val filteredLite = remember(liteModels, needle, activeTier) {
        if (activeTier != null && activeTier != LocalModelTier.LITE) emptyList()
        else filterSpecs(liteModels, needle)
    }
    val filteredStandard = remember(standardModels, needle, activeTier) {
        if (activeTier != null && activeTier != LocalModelTier.STANDARD) emptyList()
        else filterSpecs(standardModels, needle)
    }
    val filteredAdvanced = remember(advancedModels, needle, activeTier) {
        if (activeTier != null && activeTier != LocalModelTier.ADVANCED) emptyList()
        else filterSpecs(advancedModels, needle)
    }

    val ramBannerText = remember(deviceRamGb) {
        val recTier = LocalModelSupport.recommendedTier(deviceRamGb)
        val ramLabel = if (deviceRamGb > 0.0) {
            String.format(Locale.US, "%.1f GB", deviceRamGb)
        } else {
            "Unknown"
        }
        when (recTier) {
            LocalModelTier.LITE ->
                "Device RAM: $ramLabel · Lite tier recommended (Standard & Advanced gated for stability)."
            LocalModelTier.STANDARD ->
                "Device RAM: $ramLabel · Lite & Standard tiers available (Advanced requires 12 GB+)."
            LocalModelTier.ADVANCED ->
                "Device RAM: $ramLabel · All model tiers unlocked on this device."
        }
    }

    val hasAnyResults = filteredLite.isNotEmpty() ||
        filteredStandard.isNotEmpty() ||
        filteredAdvanced.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = MindCoreShapeTokens.SectionContainer,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Select Local Model",
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            MindCoreInfoBanner(
                text = ramBannerText,
                icon = MindCoreIcons.Smartphone,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )

            PickerSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search local models…"
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MindCoreFilterChip(
                    label = "All",
                    selected = activeTier == null,
                    onClick = {
                        activeTier = null
                        onTierFilterChanged(null)
                    }
                )
                LocalModelTier.entries.forEach { tier ->
                    MindCoreFilterChip(
                        label = tier.label,
                        selected = activeTier == tier,
                        onClick = {
                            activeTier = tier
                            onTierFilterChanged(tier)
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                val tierGroups = listOf(
                    Triple(
                        LocalModelTier.LITE,
                        filteredLite,
                        "Lite Tier · 4 GB" to "Under 1 GB · max 2048 tokens"
                    ),
                    Triple(
                        LocalModelTier.STANDARD,
                        filteredStandard,
                        "Standard Tier · 8 GB" to "Balanced quality · max 4096 tokens"
                    ),
                    Triple(
                        LocalModelTier.ADVANCED,
                        filteredAdvanced,
                        "Advanced Tier · 12 GB+" to "Flagship reasoning & vision · max 4096 tokens"
                    )
                ).filter { it.second.isNotEmpty() }

                tierGroups.forEachIndexed { groupIdx, (tier, specs, labels) ->
                    val compatibility = tierCompatibility[tier]
                        ?: LocalModelSupport.tierCompatibility(tier, deviceRamGb)
                    val isTierLocked = compatibility == TierCompatibility.LOCKED
                    val lockedReason = when (tier) {
                        LocalModelTier.LITE -> null
                        LocalModelTier.STANDARD -> "Requires 6 GB+ RAM"
                        LocalModelTier.ADVANCED -> "Requires 12 GB+ RAM"
                    }

                    if (groupIdx > 0) {
                        item(key = "divider_${tier.name}", contentType = "divider") {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }

                    item(key = "header_${tier.name}", contentType = "header") {
                        TierSectionHeader(
                            title = labels.first,
                            subtitle = labels.second,
                            compatibility = compatibility,
                            lockedReason = lockedReason
                        )
                    }

                    items(
                        items = specs,
                        key = { it.id },
                        contentType = { "model_card" }
                    ) { spec ->
                        val isDownloaded = spec.id in downloadedModelIds
                        val onClick = remember(spec.id, onModelSelected) {
                            { onModelSelected(spec) }
                        }
                        val onDelete = remember(spec.id, isDownloaded, onDeleteModel) {
                            if (isDownloaded) ({ onDeleteModel(spec) }) else null
                        }
                        LocalModelRowCard(
                            spec = spec,
                            isSelected = spec.id == selectedModelId,
                            isDownloaded = isDownloaded,
                            isLocked = isTierLocked && !isDownloaded,
                            lockedReason = if (isTierLocked) lockedReason else null,
                            ramCompatibility = ramBadges[spec.id] ?: RamCompatibility.SMOOTH,
                            onClick = onClick,
                            onDeleteClick = onDelete
                        )
                    }
                }

                if (!hasAnyResults) {
                    item(key = "empty_local", contentType = "empty") {
                        EmptyStateCard(
                            icon = MindCoreIcons.Search,
                            title = "No matching local models",
                            subtitle = "Try clearing the tier filter or search query.",
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerSectionHeader(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TierSectionHeader(
    title: String,
    subtitle: String,
    compatibility: TierCompatibility,
    lockedReason: String?
) {
    val colorScheme = MaterialTheme.colorScheme
    val (badgeLabel, badgeBg, badgeFg, badgeIcon) = when (compatibility) {
        TierCompatibility.SUPPORTED -> Quad(
            "Supported",
            colorScheme.secondaryContainer,
            colorScheme.onSecondaryContainer,
            MindCoreIcons.Check
        )
        TierCompatibility.WARNING -> Quad(
            compatibility.label,
            colorScheme.tertiaryContainer,
            colorScheme.onTertiaryContainer,
            MindCoreIcons.Warning
        )
        TierCompatibility.LOCKED -> Quad(
            lockedReason ?: "Locked",
            colorScheme.errorContainer,
            colorScheme.onErrorContainer,
            MindCoreIcons.Lock
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (compatibility == TierCompatibility.LOCKED) {
                    colorScheme.onSurfaceVariant
                } else {
                    colorScheme.primary
                }
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        MindCoreChip(
            label = badgeLabel,
            leadingIcon = badgeIcon,
            onClick = null,
            containerColor = badgeBg,
            contentColor = badgeFg
        )
    }
}

@Composable
private fun PickerSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        leadingIcon = {
            MindCoreIcon(
                imageVector = MindCoreIcons.Search,
                contentDescription = null
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Close,
                        contentDescription = "Clear search"
                    )
                }
            }
        } else null,
        singleLine = true,
        shape = MindCoreShapeTokens.Pill,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalModelRowCard(
    spec: LocalModelSpec,
    isSelected: Boolean,
    isDownloaded: Boolean,
    isLocked: Boolean,
    lockedReason: String?,
    ramCompatibility: RamCompatibility,
    onClick: () -> Unit,
    onDeleteClick: (() -> Unit)?
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = when {
        isSelected -> colorScheme.primaryContainer
        isLocked -> colorScheme.surfaceContainerLow
        else -> colorScheme.surfaceContainer
    }
    val contentColor = when {
        isSelected -> colorScheme.onPrimaryContainer
        isLocked -> colorScheme.onSurfaceVariant
        else -> colorScheme.onSurface
    }
    val strokeBorder = if (isSelected) {
        BorderStroke(1.5.dp, colorScheme.primary)
    } else {
        BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = if (isLocked) 0.35f else 0.6f))
    }

    val sizeLabel = remember(spec) {
        if (spec.isBuiltIn) {
            "Built-in · 0 MB"
        } else {
            val total = spec.totalDownloadBytes
            val headroomNote = if (spec.extraCacheHeadroomBytes > LocalModelCatalog.DEFAULT_CACHE_HEADROOM_BYTES) {
                " (+${LocalModelSupport.formatBytes(spec.extraCacheHeadroomBytes)} cache)"
            } else {
                ""
            }
            "${LocalModelSupport.formatBytes(total)}$headroomNote"
        }
    }

    Surface(
        shape = MindCoreShapeTokens.Box,
        color = containerColor,
        contentColor = contentColor,
        border = strokeBorder,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isLocked) 0.72f else 1f)
            .clip(MindCoreShapeTokens.Box)
            .clickable(enabled = !isLocked, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = spec.displayName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isSelected) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Check,
                                contentDescription = "Selected",
                                tint = colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else if (isLocked) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Lock,
                                contentDescription = lockedReason ?: "Locked",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Text(
                        text = "$sizeLabel · ${spec.recommendedMinRamGb} GB+ RAM",
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor.copy(alpha = 0.8f)
                    )
                }

                if (onDeleteClick != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = onDeleteClick) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Delete,
                            contentDescription = "Delete ${spec.displayName} and clear cache",
                            tint = colorScheme.error
                        )
                    }
                }
            }

            if (spec.description.isNotBlank()) {
                Text(
                    text = spec.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.85f)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (spec.isBestInTier) {
                    MindCoreChip(
                        label = "Best in Tier",
                        leadingIcon = MindCoreIcons.AutoAwesome,
                        onClick = null,
                        containerColor = if (isSelected) {
                            colorScheme.primary
                        } else {
                            colorScheme.primaryContainer
                        },
                        contentColor = if (isSelected) {
                            colorScheme.onPrimary
                        } else {
                            colorScheme.onPrimaryContainer
                        }
                    )
                }

                if (spec.isDefault) {
                    MindCoreChip(
                        label = "Default",
                        onClick = null,
                        containerColor = colorScheme.primary.copy(alpha = 0.16f),
                        contentColor = colorScheme.primary
                    )
                }

                spec.chips.forEach { label ->
                    MindCoreChip(
                        label = label,
                        onClick = null,
                        containerColor = colorScheme.secondaryContainer,
                        contentColor = colorScheme.onSecondaryContainer
                    )
                }

                if (spec.requiresHfToken) {
                    MindCoreChip(
                        label = "HF Token",
                        leadingIcon = MindCoreIcons.Warning,
                        onClick = null,
                        containerColor = colorScheme.tertiaryContainer,
                        contentColor = colorScheme.onTertiaryContainer
                    )
                }

                if (isDownloaded && !spec.isBuiltIn) {
                    MindCoreChip(
                        label = "Downloaded",
                        leadingIcon = MindCoreIcons.Check,
                        onClick = null,
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    )
                }

                if (isLocked && !lockedReason.isNullOrBlank()) {
                    MindCoreChip(
                        label = lockedReason,
                        leadingIcon = MindCoreIcons.Lock,
                        onClick = null,
                        containerColor = colorScheme.errorContainer,
                        contentColor = colorScheme.onErrorContainer
                    )
                } else if (!spec.isBuiltIn) {
                    val (ramBg, ramFg) = when (ramCompatibility) {
                        RamCompatibility.SMOOTH ->
                            colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
                        RamCompatibility.TIGHT_RAM ->
                            colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
                        RamCompatibility.HIGH_RAM ->
                            colorScheme.errorContainer to colorScheme.onErrorContainer
                    }
                    MindCoreChip(
                        label = ramCompatibility.label,
                        onClick = null,
                        containerColor = ramBg,
                        contentColor = ramFg
                    )
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

private fun filterSpecs(specs: List<LocalModelSpec>, needleLowercase: String): List<LocalModelSpec> {
    if (needleLowercase.isEmpty()) return specs
    return specs.filter { spec ->
        spec.displayName.lowercase().contains(needleLowercase) ||
            spec.description.lowercase().contains(needleLowercase) ||
            spec.filename.lowercase().contains(needleLowercase) ||
            spec.chips.any { it.lowercase().contains(needleLowercase) }
    }
}
