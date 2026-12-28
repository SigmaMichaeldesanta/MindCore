package com.mindcore.oss.settings

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

@Immutable
data class CustomCategoryItem(
    val slug: String,
    val name: String,
    val iconKey: String? = null,
    val emoji: String? = null
)

@Immutable
data class FilterBarItem(
    val key: String,
    val name: String,
    val iconKey: String? = null,
    val emoji: String? = null
)

/**
 * Lightweight plain SharedPreferences store for user-defined memory categories
 * (e.g., "Homework", "Shopping List") with optional icon key or emoji metadata.
 * Zero Keystore / EncryptedSharedPreferences overhead.
 * Automatically migrates/reads legacy plain string JSON arrays seamlessly.
 */
object CustomCategoryPrefs {

    private const val PREFS_NAME = "mindcore_custom_categories"
    private const val KEY_CATEGORIES = "custom_categories_json"
    private const val KEY_DELETED_BUILT_INS = "deleted_built_in_slugs"
    private const val KEY_BUILT_IN_OVERRIDES = "built_in_overrides"
    private const val KEY_FILTER_BAR_ORDER = "filter_bar_order_json"
    private const val KEY_FILTER_BAR_HIDDEN = "filter_bar_hidden_json"

    const val FILTER_KEY_TICKETS = "tickets"
    const val FILTER_KEY_OTHER = "other"

    val AVAILABLE_ICON_KEYS: List<String> = listOf(
        // Core / Organization
        "label",
        "star",
        "bookmark",
        "home",
        "alarm",
        "check",
        "folder",
        // Health & Fitness
        "health",
        "heart",
        "fitness",
        "medication",
        "spa",
        "sleep",
        // Food & Drink
        "food",
        "coffee",
        "grocery",
        "dining",
        "cooking",
        // Shopping & Money
        "shopping",
        "cart",
        "shopping_list",
        "finance",
        "receipt",
        "card",
        "savings",
        // Work & Study
        "work",
        "school",
        "book",
        "science",
        "notes",
        "document",
        "tech",
        // Travel & Places
        "flight",
        "train",
        "car",
        "hotel",
        "place",
        "travel",
        // Media & Life
        "event",
        "concert",
        "music",
        "movie",
        "camera",
        "game",
        "pets",
        "chat",
        "mic"
    )

    val BUILT_IN_CATEGORIES: List<Pair<String, String>> = listOf(
        "event_ticket" to "Ticket",
        "reminder" to "Reminder",
        "event" to "Event",
        "concert" to "Concert",
        "shopping" to "Shopping",
        "shopping_list" to "Shopping List",
        "receipt_finance" to "Finance",
        "bills" to "Bills",
        "article_note" to "Notes",
        "chat_message" to "Chats",
        "code_tech" to "Tech",
        "document_id" to "Documents",
        "health" to "Health",
        "fitness" to "Fitness",
        "food" to "Food",
        "work" to "Work",
        "study" to "Study",
        "travel" to "Travel",
        "other" to "Other"
    )

    private val BUILT_IN_LABEL_MAP: Map<String, String> = buildMap {
        BUILT_IN_CATEGORIES.forEach { (slug, label) ->
            put(slug.lowercase(Locale.US), label)
            put(label.lowercase(Locale.US), label)
        }
        // Common aliases emitted by AI or rule-based extractors
        put("ticket & timing", "Ticket")
        put("reminder & timing", "Reminder")
        put("concert_ticket", "Concert")
        put("ticket", "Ticket")
        put("tickets", "Ticket")
        put("travel_ticket", "Ticket")
        put("flight_ticket", "Ticket")
        put("train_ticket", "Ticket")
        put("bus_ticket", "Ticket")
        put("flight", "Ticket")
        put("note", "Notes")
        put("article", "Notes")
        put("receipt", "Finance")
        put("finance", "Finance")
        put("invoice", "Finance")
        put("chat", "Chats")
        put("message", "Chats")
        put("code", "Tech")
        put("tech", "Tech")
        put("document", "Documents")
        put("id", "Documents")
    }

    private val RESERVED_SLUGS: Set<String> = setOf("all")

    private fun builtInDefaultIconKey(slug: String): String = when (slug) {
        "event_ticket" -> "event"
        "reminder" -> "alarm"
        "event" -> "event"
        "concert" -> "concert"
        "shopping" -> "shopping"
        "shopping_list" -> "shopping_list"
        "receipt_finance" -> "finance"
        "bills" -> "receipt"
        "article_note" -> "notes"
        "chat_message" -> "chat"
        "code_tech" -> "tech"
        "document_id" -> "document"
        "health" -> "health"
        "fitness" -> "fitness"
        "food" -> "food"
        "work" -> "work"
        "study" -> "school"
        "travel" -> "travel"
        else -> "label"
    }

    private fun getDeletedBuiltInSlugs(context: Context): Set<String> {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_DELETED_BUILT_INS, emptySet())
            ?.toSet()
            .orEmpty()
    }

    private fun saveDeletedBuiltInSlugs(context: Context, slugs: Set<String>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_DELETED_BUILT_INS, slugs.toSet())
            .apply()
    }

    private fun getBuiltInOverrides(context: Context): MutableMap<String, CustomCategoryItem> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BUILT_IN_OVERRIDES, null)
            .orEmpty()
        if (raw.isBlank()) return mutableMapOf()
        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, CustomCategoryItem>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val entry = obj.optJSONObject(key) ?: continue
                val name = entry.optString("name").trim()
                if (name.isEmpty()) continue
                val iconKey = entry.optString("iconKey").trim().takeIf {
                    it.isNotEmpty() && !it.equals("null", ignoreCase = true)
                }
                val emoji = entry.optString("emoji").trim().takeIf {
                    it.isNotEmpty() && !it.equals("null", ignoreCase = true)
                }
                result[key] = CustomCategoryItem(
                    slug = key,
                    name = name,
                    iconKey = iconKey,
                    emoji = emoji
                )
            }
            result
        }.getOrDefault(mutableMapOf())
    }

    private fun saveBuiltInOverrides(context: Context, overrides: Map<String, CustomCategoryItem>) {
        val root = JSONObject()
        overrides.forEach { (key, item) ->
            val entry = JSONObject().apply {
                put("slug", key)
                put("name", item.name)
                if (!item.iconKey.isNullOrBlank()) put("iconKey", item.iconKey)
                if (!item.emoji.isNullOrBlank()) put("emoji", item.emoji)
            }
            root.put(key, entry)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BUILT_IN_OVERRIDES, root.toString())
            .apply()
    }

    fun getActiveBuiltInCategories(context: Context): List<CustomCategoryItem> {
        val deleted = getDeletedBuiltInSlugs(context)
        val overrides = getBuiltInOverrides(context)
        return BUILT_IN_CATEGORIES
            .filter { (slug, _) -> slug !in deleted }
            .map { (slug, defaultLabel) ->
                overrides[slug] ?: CustomCategoryItem(
                    slug = slug,
                    name = defaultLabel,
                    iconKey = builtInDefaultIconKey(slug),
                    emoji = null
                )
            }
    }

    fun getCustomCategories(context: Context): List<String> {
        return getCustomCategoryItems(context).map { it.name }
    }

    fun getCustomCategoryItems(context: Context): List<CustomCategoryItem> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CATEGORIES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val seen = LinkedHashSet<String>()
            val result = mutableListOf<CustomCategoryItem>()
            for (i in 0 until array.length()) {
                val entry = array.opt(i) ?: continue
                val item = when (entry) {
                    is JSONObject -> {
                        val name = entry.optString("name").trim()
                        val rawSlug = entry.optString("slug").trim()
                        val slug = rawSlug.ifEmpty { toSlug(name) }
                        val iconKey = entry.optString("iconKey").trim().takeIf {
                            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
                        }
                        val emoji = entry.optString("emoji").trim().takeIf {
                            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
                        }
                        if (name.isNotEmpty() && slug.isNotEmpty()) {
                            CustomCategoryItem(
                                slug = slug,
                                name = name,
                                iconKey = iconKey,
                                emoji = emoji
                            )
                        } else {
                            null
                        }
                    }
                    is String -> {
                        val label = entry.trim()
                        val slug = toSlug(label)
                        if (label.isNotEmpty() && slug.isNotEmpty()) {
                            CustomCategoryItem(slug = slug, name = label)
                        } else {
                            null
                        }
                    }
                    else -> null
                }
                if (item != null && seen.add(item.slug)) {
                    result.add(item)
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    fun addCustomCategory(context: Context, name: String): Boolean {
        return addCustomCategoryItem(context, name = name, iconKey = null, emoji = null)
    }

    fun addCustomCategoryItem(
        context: Context,
        name: String,
        iconKey: String? = null,
        emoji: String? = null
    ): Boolean {
        val cleaned = name.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return false
        val slug = toSlug(cleaned)
        if (slug.isEmpty() || slug in RESERVED_SLUGS) return false

        val cleanIcon = iconKey?.trim()?.takeIf { it.isNotEmpty() }
        val cleanEmoji = emoji?.trim()?.takeIf { it.isNotEmpty() }

        // Reject duplicates against active custom and active built-in categories
        val activeBuiltIns = getActiveBuiltInCategories(context)
        if (activeBuiltIns.any { it.slug == slug || toSlug(it.name) == slug || it.name.equals(cleaned, ignoreCase = true) }) {
            return false
        }

        // If matching a previously deleted built-in, restore it with the requested icon/emoji/name
        val deletedBuiltIns = getDeletedBuiltInSlugs(context)
        val deletedMatchSlug = BUILT_IN_CATEGORIES.firstOrNull { (bSlug, bLabel) ->
            bSlug in deletedBuiltIns && (bSlug == slug || toSlug(bLabel) == slug)
        }?.first
        if (deletedMatchSlug != null) {
            saveDeletedBuiltInSlugs(context, deletedBuiltIns - deletedMatchSlug)
            val overrides = getBuiltInOverrides(context)
            overrides[deletedMatchSlug] = CustomCategoryItem(
                slug = deletedMatchSlug,
                name = cleaned,
                iconKey = cleanIcon ?: builtInDefaultIconKey(deletedMatchSlug),
                emoji = cleanEmoji
            )
            saveBuiltInOverrides(context, overrides)
            return true
        }

        val existing = getCustomCategoryItems(context).toMutableList()
        if (existing.any { it.slug == slug || it.name.equals(cleaned, ignoreCase = true) }) {
            return false
        }
        existing.add(
            CustomCategoryItem(
                slug = slug,
                name = cleaned,
                iconKey = cleanIcon,
                emoji = cleanEmoji
            )
        )
        saveCategoryItems(context, existing)
        return true
    }

    fun updateCustomCategory(
        context: Context,
        oldSlugOrName: String,
        newName: String,
        iconKey: String?,
        emoji: String?
    ): Boolean {
        val targetRaw = oldSlugOrName.trim()
        val targetSlug = toSlug(targetRaw)
        val cleanedName = newName.trim().replace(Regex("\\s+"), " ")
        if (targetRaw.isEmpty() || cleanedName.isEmpty()) return false
        val newSlug = toSlug(cleanedName)
        if (newSlug.isEmpty() || newSlug in RESERVED_SLUGS) return false

        val cleanIcon = iconKey?.trim()?.takeIf { it.isNotEmpty() }
        val cleanEmoji = emoji?.trim()?.takeIf { it.isNotEmpty() }

        val customItems = getCustomCategoryItems(context).toMutableList()
        val customIndex = customItems.indexOfFirst {
            it.slug.equals(targetRaw, ignoreCase = true) ||
                it.name.equals(targetRaw, ignoreCase = true) ||
                (targetSlug.isNotEmpty() && it.slug == targetSlug)
        }
        if (customIndex != -1) {
            val activeBuiltIns = getActiveBuiltInCategories(context)
            val customConflict = customItems.withIndex().any { (i, item) ->
                i != customIndex && (item.slug == newSlug || item.name.equals(cleanedName, ignoreCase = true))
            }
            val builtInConflict = activeBuiltIns.any {
                it.slug == newSlug || toSlug(it.name) == newSlug || it.name.equals(cleanedName, ignoreCase = true)
            }
            if (customConflict || builtInConflict) return false

            val oldSlug = customItems[customIndex].slug
            customItems[customIndex] = CustomCategoryItem(
                slug = newSlug,
                name = cleanedName,
                iconKey = cleanIcon,
                emoji = cleanEmoji
            )
            saveCategoryItems(context, customItems)
            migrateFilterBarKey(context, oldSlug, newSlug)
            return true
        }

        // Otherwise check active built-in categories and persist override
        val activeBuiltIns = getActiveBuiltInCategories(context)
        val builtInTarget = activeBuiltIns.firstOrNull {
            it.slug.equals(targetRaw, ignoreCase = true) ||
                it.name.equals(targetRaw, ignoreCase = true) ||
                (targetSlug.isNotEmpty() && toSlug(it.name) == targetSlug)
        } ?: return false

        val otherBuiltInConflict = activeBuiltIns.any {
            it.slug != builtInTarget.slug &&
                (it.slug == newSlug || toSlug(it.name) == newSlug || it.name.equals(cleanedName, ignoreCase = true))
        }
        val customConflict = customItems.any {
            it.slug == newSlug || it.name.equals(cleanedName, ignoreCase = true)
        }
        if (otherBuiltInConflict || customConflict) return false

        val overrides = getBuiltInOverrides(context)
        overrides[builtInTarget.slug] = CustomCategoryItem(
            slug = builtInTarget.slug,
            name = cleanedName,
            iconKey = cleanIcon,
            emoji = cleanEmoji
        )
        saveBuiltInOverrides(context, overrides)
        return true
    }

    fun removeCustomCategory(context: Context, name: String): Boolean {
        return removeCustomCategories(context, listOf(name)) > 0
    }

    fun removeCustomCategories(context: Context, slugsOrNames: Collection<String>): Int {
        if (slugsOrNames.isEmpty()) return 0
        val targetRaw = slugsOrNames.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
        val targetSlugs = slugsOrNames.map { toSlug(it) }.filter { it.isNotEmpty() }.toSet()
        if (targetRaw.isEmpty() && targetSlugs.isEmpty()) return 0

        var removedCount = 0
        val removedFilterKeys = mutableSetOf<String>()

        // 1. Remove matching custom categories
        val existingCustom = getCustomCategoryItems(context)
        val updatedCustom = existingCustom.filterNot { item ->
            val matches = item.slug.lowercase(Locale.US) in targetRaw ||
                item.name.lowercase(Locale.US) in targetRaw ||
                item.slug in targetSlugs
            if (matches) removedFilterKeys.add(item.slug)
            matches
        }
        val customRemoved = existingCustom.size - updatedCustom.size
        if (customRemoved > 0) {
            saveCategoryItems(context, updatedCustom)
            removedCount += customRemoved
        }

        // 2. Mark matching active built-in categories as deleted
        val deletedBuiltIns = getDeletedBuiltInSlugs(context).toMutableSet()
        val overrides = getBuiltInOverrides(context)
        var builtInRemoved = 0
        BUILT_IN_CATEGORIES.forEach { (slug, defaultLabel) ->
            if (slug in deletedBuiltIns) return@forEach
            val activeName = overrides[slug]?.name ?: defaultLabel
            val matches = slug.lowercase(Locale.US) in targetRaw ||
                defaultLabel.lowercase(Locale.US) in targetRaw ||
                activeName.lowercase(Locale.US) in targetRaw ||
                slug in targetSlugs ||
                toSlug(defaultLabel) in targetSlugs ||
                toSlug(activeName) in targetSlugs
            if (matches) {
                deletedBuiltIns.add(slug)
                removedFilterKeys.add(slug)
                builtInRemoved++
            }
        }
        if (builtInRemoved > 0) {
            saveDeletedBuiltInSlugs(context, deletedBuiltIns)
            removedCount += builtInRemoved
        }
        if (removedFilterKeys.isNotEmpty()) {
            pruneFilterBarKeys(context, removedFilterKeys)
        }

        return removedCount
    }

    fun getCategoryMeta(context: Context, wireOrLabel: String): CustomCategoryItem? {
        val trimmed = wireOrLabel.trim()
        if (trimmed.isEmpty()) return null
        val slug = toSlug(trimmed)
        getCustomCategoryItems(context).firstOrNull { item ->
            item.slug.equals(trimmed, ignoreCase = true) ||
                item.name.equals(trimmed, ignoreCase = true) ||
                (slug.isNotEmpty() && item.slug == slug)
        }?.let { return it }

        return getActiveBuiltInCategories(context).firstOrNull { item ->
            item.slug.equals(trimmed, ignoreCase = true) ||
                item.name.equals(trimmed, ignoreCase = true) ||
                (slug.isNotEmpty() && toSlug(item.name) == slug)
        }
    }

    fun allSelectableCategories(context: Context): List<Pair<String, String>> {
        val builtIns = getActiveBuiltInCategories(context).map { item -> item.slug to item.name }
        val custom = getCustomCategoryItems(context).map { item -> item.slug to item.name }
        return builtIns + custom
    }

    private fun normalizeFilterKey(raw: String): String {
        return when (val slug = toSlug(raw)) {
            "event_ticket", "ticket", "tickets" -> FILTER_KEY_TICKETS
            else -> slug
        }
    }

    private fun filterPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readStoredStringList(context: Context, key: String): List<String>? {
        val raw = filterPrefs(context).getString(key, null) ?: return null
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val value = array.optString(i).trim()
                if (value.isNotEmpty() && value !in result) result.add(value)
            }
            result
        }.getOrNull()
    }

    private fun writeStoredStringList(context: Context, key: String, values: Collection<String>) {
        val array = JSONArray()
        values.forEach { array.put(it) }
        filterPrefs(context).edit().putString(key, array.toString()).apply()
    }

    private fun activeFilterKeys(context: Context): Set<String> = LinkedHashSet<String>().apply {
        add(FILTER_KEY_TICKETS)
        add(FILTER_KEY_OTHER)
        getActiveBuiltInCategories(context).forEach { add(normalizeFilterKey(it.slug)) }
        getCustomCategoryItems(context).forEach { add(normalizeFilterKey(it.slug)) }
    }

    fun filterKeyFor(context: Context, wireOrName: String): String? {
        val trimmed = wireOrName.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.US)
        if (lower == "all") return null
        if (lower == "tickets" || lower == "ticket") return FILTER_KEY_TICKETS
        val meta = getCategoryMeta(context, trimmed)
        if (meta != null) return normalizeFilterKey(meta.slug)
        return normalizeFilterKey(trimmed).takeIf { it.isNotEmpty() && it != "all" }
    }

    private fun resolveFilterBarItem(context: Context, rawKey: String): FilterBarItem? {
        val key = normalizeFilterKey(rawKey)
        if (key.isEmpty()) return null
        if (key == FILTER_KEY_TICKETS) {
            return FilterBarItem(
                key = FILTER_KEY_TICKETS,
                name = "Tickets",
                iconKey = "ticket"
            )
        }
        val meta = getCategoryMeta(context, key) ?: if (key == FILTER_KEY_OTHER) {
            CustomCategoryItem(slug = FILTER_KEY_OTHER, name = "Other", iconKey = "label")
        } else {
            null
        } ?: return null
        return FilterBarItem(
            key = key,
            name = meta.name,
            iconKey = meta.iconKey,
            emoji = meta.emoji
        )
    }

    /**
     * Returns the ordered visible entries for the Home filter bar.
     * "All" is implicit and always rendered first by the UI; entries here are
     * built-in shortcuts (Tickets, Other, plus categories added from the picker)
     * and user-created categories.
     */
    fun getFilterBarItems(context: Context): List<FilterBarItem> {
        val storedOrder = readStoredStringList(context, KEY_FILTER_BAR_ORDER)
        val hidden = readStoredStringList(context, KEY_FILTER_BAR_HIDDEN)
            .orEmpty()
            .map(::normalizeFilterKey)
            .toSet()
        val validKeys = activeFilterKeys(context)
        val keys = if (storedOrder == null) {
            buildList {
                add(FILTER_KEY_TICKETS)
                add(FILTER_KEY_OTHER)
                getCustomCategoryItems(context).forEach { add(normalizeFilterKey(it.slug)) }
            }
        } else {
            val result = storedOrder
                .map(::normalizeFilterKey)
                .filter { it in validKeys }
                .distinct()
                .toMutableList()
            // Newly created custom categories join the bar automatically unless
            // they were explicitly removed.
            getCustomCategoryItems(context).forEach { item ->
                val key = normalizeFilterKey(item.slug)
                if (key !in hidden && key !in result) result.add(key)
            }
            result
        }
        return keys
            .filter { it in validKeys && it !in hidden }
            .distinct()
            .mapNotNull { resolveFilterBarItem(context, it) }
    }

    fun saveFilterBarOrder(context: Context, keys: List<String>) {
        val normalized = keys
            .map(::normalizeFilterKey)
            .filter { it.isNotEmpty() }
            .distinct()
        val hidden = readStoredStringList(context, KEY_FILTER_BAR_HIDDEN)
            .orEmpty()
            .map(::normalizeFilterKey)
            .filter { it !in normalized }
            .toSet()
        writeStoredStringList(context, KEY_FILTER_BAR_ORDER, normalized)
        writeStoredStringList(context, KEY_FILTER_BAR_HIDDEN, hidden)
    }

    fun removeFilterBarItem(context: Context, rawKey: String) {
        val key = normalizeFilterKey(rawKey)
        if (key.isEmpty()) return
        val currentKeys = getFilterBarItems(context)
            .map { it.key }
            .filterNot { it == key }
        val hidden = readStoredStringList(context, KEY_FILTER_BAR_HIDDEN)
            .orEmpty()
            .map(::normalizeFilterKey)
            .toMutableSet()
            .apply { add(key) }
        writeStoredStringList(context, KEY_FILTER_BAR_ORDER, currentKeys)
        writeStoredStringList(context, KEY_FILTER_BAR_HIDDEN, hidden)
    }

    /**
     * Ensures [wireOrName] is present on the Home filter bar (unhiding it if it
     * was previously removed) and returns its resolved item.
     */
    fun ensureFilterBarItem(context: Context, wireOrName: String): FilterBarItem? {
        val key = filterKeyFor(context, wireOrName) ?: return null
        val currentKeys = getFilterBarItems(context).map { it.key }.toMutableList()
        if (key !in currentKeys) currentKeys.add(key)
        val hidden = readStoredStringList(context, KEY_FILTER_BAR_HIDDEN)
            .orEmpty()
            .map(::normalizeFilterKey)
            .filterNot { it == key }
            .toSet()
        writeStoredStringList(context, KEY_FILTER_BAR_ORDER, currentKeys)
        writeStoredStringList(context, KEY_FILTER_BAR_HIDDEN, hidden)
        return resolveFilterBarItem(context, key)
    }

    private fun pruneFilterBarKeys(context: Context, rawKeys: Collection<String>) {
        val targets = rawKeys.map(::normalizeFilterKey).filter { it.isNotEmpty() }.toSet()
        if (targets.isEmpty()) return
        val storedOrder = readStoredStringList(context, KEY_FILTER_BAR_ORDER)
        if (storedOrder != null) {
            val filtered = storedOrder
                .map(::normalizeFilterKey)
                .filterNot { it in targets }
                .distinct()
            writeStoredStringList(context, KEY_FILTER_BAR_ORDER, filtered)
        }
        val hidden = readStoredStringList(context, KEY_FILTER_BAR_HIDDEN)
            .orEmpty()
            .map(::normalizeFilterKey)
            .filterNot { it in targets }
        if (hidden.isNotEmpty() || readStoredStringList(context, KEY_FILTER_BAR_HIDDEN) != null) {
            writeStoredStringList(context, KEY_FILTER_BAR_HIDDEN, hidden)
        }
    }

    private fun migrateFilterBarKey(context: Context, oldRaw: String, newRaw: String) {
        val oldKey = normalizeFilterKey(oldRaw)
        val newKey = normalizeFilterKey(newRaw)
        if (oldKey.isEmpty() || newKey.isEmpty() || oldKey == newKey) return
        val storedOrder = readStoredStringList(context, KEY_FILTER_BAR_ORDER)
        if (storedOrder != null) {
            val migrated = storedOrder
                .map { if (normalizeFilterKey(it) == oldKey) newKey else normalizeFilterKey(it) }
                .distinct()
            writeStoredStringList(context, KEY_FILTER_BAR_ORDER, migrated)
        }
        val hiddenRaw = readStoredStringList(context, KEY_FILTER_BAR_HIDDEN)
        if (hiddenRaw != null) {
            val migrated = hiddenRaw
                .map { if (normalizeFilterKey(it) == oldKey) newKey else normalizeFilterKey(it) }
                .distinct()
            writeStoredStringList(context, KEY_FILTER_BAR_HIDDEN, migrated)
        }
    }

    /**
     * Case/slug/alias-insensitive matching tokens used by Home filters so
     * built-in wire values (e.g. "code_tech") match their labels ("Tech") for
     * both image and voice memo cards.
     */
    fun categoryMatchTokens(context: Context, wireOrName: String): Set<String> {
        val trimmed = wireOrName.trim()
        val out = LinkedHashSet<String>()
        if (trimmed.isEmpty()) return out
        fun addValue(value: String) {
            val clean = value.trim()
            if (clean.isEmpty()) return
            out.add(clean.lowercase(Locale.US))
            val slug = toSlug(clean)
            if (slug.isNotEmpty()) {
                out.add(slug)
                out.add(normalizeFilterKey(slug))
            }
            BUILT_IN_LABEL_MAP[clean.lowercase(Locale.US)]?.let { label ->
                out.add(label.lowercase(Locale.US))
                val labelSlug = toSlug(label)
                if (labelSlug.isNotEmpty()) out.add(labelSlug)
            }
        }
        addValue(trimmed)
        getCategoryMeta(context, trimmed)?.let { meta ->
            addValue(meta.slug)
            addValue(meta.name)
        }
        return out
    }

    fun displayLabel(wireOrLabel: String): String {
        val trimmed = wireOrLabel.trim()
        if (trimmed.isEmpty()) return "Other"
        val lower = trimmed.lowercase(Locale.US)
        BUILT_IN_LABEL_MAP[lower]?.let { return it }
        BUILT_IN_LABEL_MAP[toSlug(trimmed)]?.let { return it }
        return if (trimmed.contains('_') && trimmed == lower) {
            trimmed.split('_')
                .filter { it.isNotEmpty() }
                .joinToString(" ") { word ->
                    word.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                    }
                }
        } else {
            trimmed
        }
    }

    fun toSlug(name: String): String {
        return name.trim()
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
    }

    private fun saveCategoryItems(context: Context, items: List<CustomCategoryItem>) {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("slug", item.slug)
                put("name", item.name)
                if (!item.iconKey.isNullOrBlank()) put("iconKey", item.iconKey)
                if (!item.emoji.isNullOrBlank()) put("emoji", item.emoji)
            }
            array.put(obj)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CATEGORIES, array.toString())
            .apply()
    }
}
