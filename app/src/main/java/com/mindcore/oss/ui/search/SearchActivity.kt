package com.mindcore.oss.ui.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mindcore.oss.data.CapturedMemoryStore
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.data.db.ScreenshotEntity
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.settings.CustomCategoryItem
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.ModelAttributionPrefs
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.MemoryFeedCard
import com.mindcore.oss.ui.compose.components.MindCoreChip
import com.mindcore.oss.ui.compose.components.MindCoreFilterChip
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreSearchBar
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.screens.settings.categoryIconForKey
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.MindCoreTheme
import com.mindcore.oss.ui.detail.MemoryDetailActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class SearchActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val lifecycleOwner = LocalLifecycleOwner.current
            var themeMode by remember {
                mutableStateOf(UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(this)))
            }
            var dynamicThemeEnabled by remember {
                mutableStateOf(ThemePreferences.isMaterialYouEnabled(this))
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        themeMode = UiThemeMode.fromThemeMode(
                            ThemePreferences.getThemeMode(this@SearchActivity)
                        )
                        dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(
                            this@SearchActivity
                        )
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            MindCoreTheme(
                themeMode = themeMode,
                dynamicThemeEnabled = dynamicThemeEnabled
            ) {
                SearchScreen(
                    onBackClick = { finish() },
                    onOpenMemory = { memoryId ->
                        startActivity(
                            Intent(this, MemoryDetailActivity::class.java)
                                .putExtra(MemoryDetailActivity.EXTRA_MEMORY_ID, memoryId)
                        )
                    }
                )
            }
        }
    }
}

private enum class DateFilterPreset(val label: String) {
    ALL("Any time"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7 days"),
    LAST_30_DAYS("Last 30 days"),
    THIS_YEAR("This year"),
    CUSTOM("Custom range")
}

private enum class AiModelFilter(val label: String) {
    ALL("All"),
    LOCAL("Local"),
    CLOUD("Cloud")
}

private data class SearchFilterState(
    val datePreset: DateFilterPreset = DateFilterPreset.ALL,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null,
    val selectedCategorySlugs: Set<String> = emptySet(),
    val aiModelFilter: AiModelFilter = AiModelFilter.ALL
) {
    val hasDateFilter: Boolean
        get() = datePreset != DateFilterPreset.ALL &&
            (datePreset != DateFilterPreset.CUSTOM || customStartMillis != null || customEndMillis != null)

    val hasAnyFilter: Boolean
        get() = hasDateFilter || selectedCategorySlugs.isNotEmpty() || aiModelFilter != AiModelFilter.ALL

    val activeCount: Int
        get() = (if (hasDateFilter) 1 else 0) +
            selectedCategorySlugs.size +
            (if (aiModelFilter != AiModelFilter.ALL) 1 else 0)

    fun dateChipLabel(): String {
        if (datePreset == DateFilterPreset.CUSTOM) {
            val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
            val start = customStartMillis?.let { fmt.format(Date(it)) }
            val end = customEndMillis?.let { fmt.format(Date(it)) }
            return when {
                start != null && end != null && start != end -> "$start – $end"
                start != null -> start
                end != null -> "Until $end"
                else -> datePreset.label
            }
        }
        return datePreset.label
    }
}

private data class SearchCandidate(
    val memory: MemoryItem,
    val capturedAt: Long,
    val categoryKeys: Set<String>,
    val isCloud: Boolean,
    val isAudio: Boolean
)

private fun buildCategoryKeys(rawCategory: String): Set<String> {
    val keys = LinkedHashSet<String>()
    val clean = rawCategory.trim()
    if (clean.isNotEmpty()) {
        keys.add(clean.lowercase(Locale.US))
        val rawSlug = CustomCategoryPrefs.toSlug(clean)
        if (rawSlug.isNotEmpty()) keys.add(rawSlug)
        val displayLabel = CustomCategoryPrefs.displayLabel(clean)
        keys.add(displayLabel.lowercase(Locale.US))
        val labelSlug = CustomCategoryPrefs.toSlug(displayLabel)
        if (labelSlug.isNotEmpty()) keys.add(labelSlug)
    }
    return keys
}

private fun ScreenshotEntity.toSearchCandidate(context: Context): SearchCandidate {
    val memory = toMemoryItem()
    val attribution = ModelAttributionPrefs.getModelAttribution(context, this)
    val isAudio = isAudioMemo()
    return SearchCandidate(
        memory = memory,
        capturedAt = capturedAt,
        categoryKeys = buildCategoryKeys(category),
        isCloud = attribution.isCloud,
        isAudio = isAudio
    )
}

private fun MemoryItem.toLegacySearchCandidate(): SearchCandidate {
    val timestampMs = id.removePrefix("cap_").toLongOrNull() ?: 0L
    val isAudio = audioPath != null ||
        imagePaths.firstOrNull()?.let { ScreenshotEntity.isAudioPath(it) } == true
    return SearchCandidate(
        memory = this,
        capturedAt = timestampMs,
        categoryKeys = buildCategoryKeys(categoryTag),
        isCloud = false,
        isAudio = isAudio
    )
}

private fun SearchCandidate.matchesFilters(filters: SearchFilterState): Boolean {
    if (filters.hasDateFilter) {
        if (capturedAt <= 0L) return false
        val cal = Calendar.getInstance()
        val now = System.currentTimeMillis()
        when (filters.datePreset) {
            DateFilterPreset.ALL -> Unit
            DateFilterPreset.TODAY -> {
                cal.timeInMillis = now
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (capturedAt < cal.timeInMillis) return false
            }
            DateFilterPreset.LAST_7_DAYS -> {
                cal.timeInMillis = now
                cal.add(Calendar.DAY_OF_YEAR, -6)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (capturedAt < cal.timeInMillis) return false
            }
            DateFilterPreset.LAST_30_DAYS -> {
                cal.timeInMillis = now
                cal.add(Calendar.DAY_OF_YEAR, -29)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (capturedAt < cal.timeInMillis) return false
            }
            DateFilterPreset.THIS_YEAR -> {
                cal.timeInMillis = now
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (capturedAt < cal.timeInMillis) return false
            }
            DateFilterPreset.CUSTOM -> {
                filters.customStartMillis?.let { start ->
                    if (capturedAt < start) return false
                }
                filters.customEndMillis?.let { end ->
                    if (capturedAt > end) return false
                }
            }
        }
    }

    if (filters.selectedCategorySlugs.isNotEmpty()) {
        val matchesCategory = filters.selectedCategorySlugs.any { selectedSlug ->
            val targetKeys = buildCategoryKeys(selectedSlug)
            categoryKeys.any { it in targetKeys }
        }
        if (!matchesCategory) return false
    }

    when (filters.aiModelFilter) {
        AiModelFilter.ALL -> Unit
        AiModelFilter.LOCAL -> if (isCloud) return false
        AiModelFilter.CLOUD -> if (!isCloud) return false
    }

    return true
}

private fun localMillisToUtcDateMillis(localMillis: Long): Long {
    val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            localCal.get(Calendar.YEAR),
            localCal.get(Calendar.MONTH),
            localCal.get(Calendar.DAY_OF_MONTH)
        )
    }.timeInMillis
}

private fun utcDateMillisToLocalStartOfDay(utcMillis: Long): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcMillis
    }
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun utcDateMillisToLocalEndOfDay(utcMillis: Long): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcMillis
    }
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis
}

private fun loadQueryCandidates(context: Context, rawQuery: String): List<SearchCandidate> {
    val trimmed = rawQuery.trim()
    val repo = MindCoreRepository.getInstance(context)
    val dbEntities = if (trimmed.isEmpty()) {
        repo.getAllScreenshots()
    } else {
        repo.searchScreenshots(trimmed)
    }.filter { File(it.filePath).exists() }

    val dbCandidates = dbEntities.map { it.toSearchCandidate(context) }
    val dbPaths = dbCandidates.mapNotNull { it.memory.imagePaths.firstOrNull() }.toSet()

    val legacyMatches = CapturedMemoryStore.loadCaptures(context)
        .filter { it.imagePaths.firstOrNull() !in dbPaths }
        .filter {
            trimmed.isEmpty() ||
                it.title.contains(trimmed, ignoreCase = true) ||
                it.summary.contains(trimmed, ignoreCase = true) ||
                it.originalContent.contains(trimmed, ignoreCase = true) ||
                it.tags.any { tag -> tag.contains(trimmed, ignoreCase = true) }
        }
        .map { it.toLegacySearchCandidate() }

    return dbCandidates + legacyMatches
}

private fun loadFilterCategories(context: Context): List<CustomCategoryItem> {
    val configured = (
        CustomCategoryPrefs.getActiveBuiltInCategories(context) +
            CustomCategoryPrefs.getCustomCategoryItems(context)
        )
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<CustomCategoryItem>()
    configured.forEach { item ->
        val norm = CustomCategoryPrefs.toSlug(item.slug).ifEmpty { item.name.lowercase(Locale.US) }
        if (seen.add(norm)) {
            result.add(item)
        }
    }
    // Include any categories present in saved memories that might not be in the active list
    runCatching {
        MindCoreRepository.getInstance(context).getAllScreenshots()
            .filter { File(it.filePath).exists() }
            .forEach { entity ->
                val raw = entity.category.trim()
                if (raw.isEmpty()) return@forEach
                val norm = CustomCategoryPrefs.toSlug(raw).ifEmpty { raw.lowercase(Locale.US) }
                if (seen.add(norm)) {
                    val meta = CustomCategoryPrefs.getCategoryMeta(context, raw)
                    result.add(
                        meta ?: CustomCategoryItem(
                            slug = norm,
                            name = CustomCategoryPrefs.displayLabel(raw)
                        )
                    )
                }
            }
    }
    return result
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SearchScreen(
    onBackClick: () -> Unit,
    onOpenMemory: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var query by rememberSaveable { mutableStateOf("") }
    var activeFilters by remember { mutableStateOf(SearchFilterState()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }

    var baseCandidates by remember { mutableStateOf<List<SearchCandidate>>(emptyList()) }
    var availableCategories by remember { mutableStateOf<List<CustomCategoryItem>>(emptyList()) }
    var results by remember { mutableStateOf<List<SearchCandidate>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    val quickTerms = remember { listOf("exam", "ticket", "reminder", "finance", "note") }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(context, refreshKey) {
        availableCategories = withContext(Dispatchers.IO) {
            loadFilterCategories(context)
        }
    }

    LaunchedEffect(query, refreshKey) {
        val trimmed = query.trim()
        isSearching = true
        baseCandidates = withContext(Dispatchers.IO) {
            loadQueryCandidates(context, trimmed)
        }
        isSearching = false
    }

    LaunchedEffect(query, baseCandidates, activeFilters) {
        results = if (query.isBlank() && !activeFilters.hasAnyFilter) {
            emptyList()
        } else {
            baseCandidates.filter { it.matchesFilters(activeFilters) }
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hasQueryOrFilters = query.isNotBlank() || activeFilters.hasAnyFilter
    val filterButtonInteraction = remember { MutableInteractionSource() }
    val filterActive = activeFilters.hasAnyFilter

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MindCoreTopAppBar(
                title = "Search",
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MindCoreSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Search text, tickets, notes",
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    onClick = { showFilterSheet = true },
                    interactionSource = filterButtonInteraction,
                    modifier = Modifier
                        .size(56.dp)
                        .expressivePressScale(filterButtonInteraction, pressedScale = 0.94f),
                    shape = CircleShape,
                    color = if (filterActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (filterActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.FilterList,
                            contentDescription = "Filter search results",
                            modifier = Modifier.size(22.dp)
                        )
                        if (activeFilters.activeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 8.dp, end = 8.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = activeFilters.activeCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (activeFilters.hasAnyFilter) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeFilters.hasDateFilter) {
                        ActiveFilterBadgeChip(
                            label = activeFilters.dateChipLabel(),
                            icon = MindCoreIcons.DateRange,
                            onRemove = {
                                activeFilters = activeFilters.copy(
                                    datePreset = DateFilterPreset.ALL,
                                    customStartMillis = null,
                                    customEndMillis = null
                                )
                            }
                        )
                    }
                    if (activeFilters.aiModelFilter != AiModelFilter.ALL) {
                        ActiveFilterBadgeChip(
                            label = "${activeFilters.aiModelFilter.label} AI",
                            icon = if (activeFilters.aiModelFilter == AiModelFilter.CLOUD) {
                                MindCoreIcons.Cloud
                            } else {
                                MindCoreIcons.Smartphone
                            },
                            onRemove = {
                                activeFilters = activeFilters.copy(aiModelFilter = AiModelFilter.ALL)
                            }
                        )
                    }
                    activeFilters.selectedCategorySlugs.forEach { slug ->
                        val catItem = availableCategories.firstOrNull { it.slug == slug }
                        val catLabel = catItem?.name ?: CustomCategoryPrefs.displayLabel(slug)
                        ActiveFilterBadgeChip(
                            label = if (!catItem?.emoji.isNullOrBlank()) {
                                "${catItem!!.emoji} $catLabel"
                            } else {
                                catLabel
                            },
                            icon = if (catItem?.emoji.isNullOrBlank()) {
                                categoryIconForKey(catItem?.iconKey)
                            } else {
                                null
                            },
                            onRemove = {
                                activeFilters = activeFilters.copy(
                                    selectedCategorySlugs = activeFilters.selectedCategorySlugs - slug
                                )
                            }
                        )
                    }
                    if (activeFilters.activeCount >= 2) {
                        TextButton(
                            onClick = { activeFilters = SearchFilterState() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "Clear all",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            if (!hasQueryOrFilters) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Quick searches",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickTerms.forEach { term ->
                            MindCoreFilterChip(
                                label = term,
                                selected = false,
                                onClick = { query = term }
                            )
                        }
                    }
                }
            } else if (!isSearching && results.isEmpty()) {
                EmptyStateCard(
                    icon = MindCoreIcons.Search,
                    title = "No matching memories",
                    subtitle = if (activeFilters.hasAnyFilter) {
                        "Try adjusting your keywords or clearing some filters."
                    } else {
                        "Try searching with a different keyword or tag."
                    },
                    actionLabel = if (activeFilters.hasAnyFilter) "Clear filters" else null,
                    onActionClick = if (activeFilters.hasAnyFilter) {
                        { activeFilters = SearchFilterState() }
                    } else {
                        null
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = navBarBottom + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = results,
                        key = { "search_${it.memory.id}" },
                        contentType = { "memory_card" }
                    ) { candidate ->
                        val memory = candidate.memory
                        MemoryFeedCard(
                            title = memory.title,
                            summary = memory.summary.replace(Regex("\\s+"), " ").trim(),
                            imagePath = if (candidate.isAudio) null else memory.imagePaths.firstOrNull(),
                            onClick = { onOpenMemory(memory.id) },
                            bottomStartContent = {
                                MindCoreChip(
                                    label = if (candidate.isCloud) "Cloud" else "Local",
                                    leadingIcon = if (candidate.isCloud) {
                                        MindCoreIcons.Cloud
                                    } else {
                                        MindCoreIcons.Smartphone
                                    },
                                    containerColor = if (candidate.isCloud) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    contentColor = if (candidate.isCloud) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        SearchFilterBottomSheet(
            initialFilters = activeFilters,
            categories = availableCategories,
            candidates = baseCandidates,
            onDismiss = { showFilterSheet = false },
            onApply = { applied ->
                activeFilters = applied
                showFilterSheet = false
            }
        )
    }
}

@Composable
private fun ActiveFilterBadgeChip(
    label: String,
    icon: ImageVector?,
    onRemove: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .height(32.dp)
            .clip(MindCoreShapeTokens.Pill)
            .expressivePressScale(interactionSource, pressedScale = 0.96f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onRemove
            ),
        shape = MindCoreShapeTokens.Pill,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                MindCoreIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            MindCoreIcon(
                imageVector = MindCoreIcons.Close,
                contentDescription = "Remove filter",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
private fun SearchFilterBottomSheet(
    initialFilters: SearchFilterState,
    categories: List<CustomCategoryItem>,
    candidates: List<SearchCandidate>,
    onDismiss: () -> Unit,
    onApply: (SearchFilterState) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialFilters) { mutableStateOf(initialFilters) }
    var showDateRangeDialog by remember { mutableStateOf(false) }

    val matchingCount = remember(candidates, draft) {
        candidates.count { it.matchesFilters(draft) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Filters",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = { draft = SearchFilterState() },
                    enabled = draft.hasAnyFilter
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLargeEmphasized
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // ── Date ────────────────────────────────────────────────────────
                FilterSection(
                    title = "Date",
                    icon = MindCoreIcons.DateRange
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DateFilterPreset.entries.forEach { preset ->
                            val isSelected = draft.datePreset == preset
                            val chipLabel = if (preset == DateFilterPreset.CUSTOM && draft.datePreset == DateFilterPreset.CUSTOM) {
                                draft.dateChipLabel()
                            } else {
                                preset.label
                            }
                            MindCoreFilterChip(
                                label = chipLabel,
                                selected = isSelected,
                                leadingIcon = if (preset == DateFilterPreset.CUSTOM) MindCoreIcons.CalendarToday else null,
                                onClick = {
                                    if (preset == DateFilterPreset.CUSTOM) {
                                        showDateRangeDialog = true
                                    } else {
                                        draft = draft.copy(
                                            datePreset = preset,
                                            customStartMillis = null,
                                            customEndMillis = null
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // ── AI Model (Local / Cloud) ────────────────────────────────────
                FilterSection(
                    title = "AI Model",
                    icon = MindCoreIcons.AutoAwesome
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiModelFilter.entries.forEach { model ->
                            val icon = when (model) {
                                AiModelFilter.ALL -> null
                                AiModelFilter.LOCAL -> MindCoreIcons.Smartphone
                                AiModelFilter.CLOUD -> MindCoreIcons.Cloud
                            }
                            MindCoreFilterChip(
                                label = model.label,
                                selected = draft.aiModelFilter == model,
                                leadingIcon = icon,
                                onClick = { draft = draft.copy(aiModelFilter = model) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // ── Categories ──────────────────────────────────────────────────
                FilterSection(
                    title = "Categories",
                    icon = MindCoreIcons.Label
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { category ->
                            val isSelected = category.slug in draft.selectedCategorySlugs
                            val chipLabel = if (!category.emoji.isNullOrBlank()) {
                                "${category.emoji} ${category.name}"
                            } else {
                                category.name
                            }
                            val chipIcon = if (category.emoji.isNullOrBlank()) {
                                categoryIconForKey(category.iconKey)
                            } else {
                                null
                            }
                            MindCoreFilterChip(
                                label = chipLabel,
                                selected = isSelected,
                                leadingIcon = chipIcon,
                                onClick = {
                                    val updated = if (isSelected) {
                                        draft.selectedCategorySlugs - category.slug
                                    } else {
                                        draft.selectedCategorySlugs + category.slug
                                    }
                                    draft = draft.copy(selectedCategorySlugs = updated)
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Footer actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = CircleShape
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelLargeEmphasized
                    )
                }
                Button(
                    onClick = { onApply(draft) },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp),
                    shape = CircleShape
                ) {
                    Text(
                        text = if (matchingCount == 1) "Show 1 result" else "Show $matchingCount results",
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showDateRangeDialog) {
        val dateRangeState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = draft.customStartMillis?.let(::localMillisToUtcDateMillis),
            initialSelectedEndDateMillis = draft.customEndMillis?.let(::localMillisToUtcDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangeDialog = false },
            shape = MindCoreShapeTokens.Dialog,
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = dateRangeState.selectedStartDateMillis
                            ?.let(::utcDateMillisToLocalStartOfDay)
                        val end = dateRangeState.selectedEndDateMillis
                            ?.let(::utcDateMillisToLocalEndOfDay)
                            ?: start?.let { utcDateMillisToLocalEndOfDay(dateRangeState.selectedStartDateMillis!!) }
                        if (start != null || end != null) {
                            draft = draft.copy(
                                datePreset = DateFilterPreset.CUSTOM,
                                customStartMillis = start,
                                customEndMillis = end
                            )
                        }
                        showDateRangeDialog = false
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DateRangePicker(
                state = dateRangeState,
                title = {
                    Text(
                        text = "Select date range",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 12.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FilterSection(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MindCoreIcon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        content()
    }
}
