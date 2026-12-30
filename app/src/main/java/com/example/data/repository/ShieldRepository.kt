package com.example.data.repository

import com.example.data.blocklog.BlockLogPolicy
import com.example.data.blocklog.ScreenshotStore
import com.example.data.local.DefaultSectionRules
import com.example.data.local.ShieldDao
import com.example.data.model.AppUsageLimit
import com.example.data.model.BlockIncident
import com.example.data.model.BlockedCategory
import com.example.data.model.BlockedKeyword
import com.example.data.model.FocusScheduleSlot
import com.example.data.model.SectionBlockRule
import com.example.data.preferences.ShieldPreferences
import com.example.ui.keywords.ruleGateKeyForKeyword
import com.example.util.DelayedDisableGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class BackupRestoreSummary(
    val success: Boolean,
    val keywordsRestored: Int = 0,
    val appLimitsRestored: Int = 0,
    val sectionRulesRestored: Int = 0,
    val focusSlotsRestored: Int = 0,
    val messageEn: String = "",
    val messageFa: String = ""
)

class ShieldRepository(
    private val dao: ShieldDao,
    val preferences: ShieldPreferences,
    private val screenshotStore: ScreenshotStore? = null,
    // #62 (batch 5): lets a backup restore rebuild the merged
    // blocklist file from the restored user domains / stored sets.
    private val adultBlocklistStore: com.example.data.blocklist.AdultBlocklistStore? = null
) {
    val allKeywords: Flow<List<BlockedKeyword>> = dao.getAllKeywords()
    val allIncidents: Flow<List<BlockIncident>> = dao.getAllIncidents()
    val incidentCount: Flow<Int> = dao.getIncidentCount()

    val allAppUsageLimits: Flow<List<AppUsageLimit>> = dao.getAllAppUsageLimits()
    val allSectionRules: Flow<List<SectionBlockRule>> = dao.getAllSectionRules()
    val allFocusSlots: Flow<List<FocusScheduleSlot>> = dao.getAllFocusSlots()

    init {
        CoroutineScope(Dispatchers.IO).launch {
            removeAdultPresetKeywords()
            removeTelegramSearchSectionRule()
            seedDefaultSectionRulesIfNeeded()
            removePredefinedExampleLimitsIfAny()
        }
    }

    /**
     * #67 (batch 6) upgrade cleanup: the Telegram Search Box section
     * limit was removed at Mehdi's explicit order. Installs made
     * before batch 6 already hold the seeded row in the database, so
     * it is deleted here — scoped by the seeded rule's exact section
     * name, the same pattern as [removeAdultPresetKeywords]. The
     * backup-restore path filters the same name out, so an old backup
     * cannot bring the feature back either.
     */
    suspend fun removeTelegramSearchSectionRule() {
        val existing = dao.getAllSectionRulesSync()
        for (rule in existing) {
            if (rule.sectionName == DefaultSectionRules.REMOVED_TELEGRAM_SEARCH_SECTION_NAME) {
                dao.deleteSectionRuleById(rule.id)
            }
        }
    }

    private suspend fun removePredefinedExampleLimitsIfAny() {
        val all = dao.getEnabledAppUsageLimitsSync()
        for (limit in all) {
            if (limit.lastModifiedTimestamp == 0L) {
                dao.deleteAppUsageLimit(limit.packageName)
            }
        }
    }

    /**
     * #12 upgrade cleanup: the Adult Preset is gone, replaced by the single
     * "block all adult sites" toggle backed by the downloadable #13 domain
     * list. Every row the preset ever seeded (ADULT_EXPLICIT words and
     * ADULT_DOMAIN domains) is deleted, so stale preset entries can never
     * keep matching in the scanner. Custom rows are never touched: the
     * delete is scoped by category, not by text, so a custom rule that
     * happens to share a string with an old preset entry survives.
     */
    suspend fun removeAdultPresetKeywords() {
        dao.deleteKeywordsByCategoryNames(
            listOf(
                BlockedCategory.ADULT_EXPLICIT.name,
                BlockedCategory.ADULT_DOMAIN.name
            )
        )
    }

    suspend fun seedDefaultSectionRulesIfNeeded() {
        if (dao.getSectionRuleCount() == 0) {
            dao.insertSectionRules(DefaultSectionRules.getDefaultRules())
            preferences.consumeSectionRulesOffMigration()
        } else if (preferences.consumeSectionRulesOffMigration()) {
            val existing = dao.getAllSectionRulesSync()
            for (rule in existing) {
                if (rule.isEnabled) {
                    dao.insertSectionRule(rule.copy(isEnabled = false))
                }
            }
        }
    }

    suspend fun resetEntireAppFromScratch() {
        preferences.resetAllPreferencesToFreshScratch()
        dao.clearIncidents()
        dao.clearAllKeywords()
        dao.clearAllAppUsageLimits()
        dao.clearAllSectionRules()
        dao.clearAllFocusSlots()

        seedDefaultSectionRulesIfNeeded()
    }

    /**
     * Exports all user information (Preferences, Clean Streak, Urges Defeated, Personal Pledge,
     * Keywords/Domains, App Usage Limits, Section Block Rules, and Smart Focus Slots) to JSON.
     */
    suspend fun exportFullBackupJson(): String {
        val root = JSONObject()
        // #62 (batch 5): format v2 — the export now covers the WHOLE
        // app: v1 sections (preferences, keywords, app limits,
        // section rules, focus slots) plus the blocklist
        // configuration and the per-app internet rules below, and
        // the v2 preference keys (data caps, guards, uninstall
        // wait). v1 backups remain importable.
        root.put("backupFormatVersion", 2)
        root.put("appName", "usafe")
        root.put("exportedAtEpochMs", System.currentTimeMillis())
        root.put("preferences", preferences.exportPreferencesToJson())

        // #62: blocklist CONFIGURATION (not the downloaded lists
        // themselves — those are re-fetched by an update): the
        // repository sources and the user's own domains.
        val blocklistObj = JSONObject()
        blocklistObj.put(
            "sourcesEncoded",
            com.example.data.blocklist.BlocklistSources.encodeSources(
                preferences.getBlocklistSources()
            )
        )
        val userDomainsArr = JSONArray()
        for (domain in preferences.getUserBlocklistDomains()) {
            userDomainsArr.put(domain)
        }
        blocklistObj.put("userDomains", userDomainsArr)
        blocklistObj.put("lastUpdatedMs", preferences.getAdultBlocklistLastUpdatedMs())
        root.put("blocklist", blocklistObj)

        // #62: the per-app internet rules (#63).
        val perAppArr = JSONArray()
        for (rule in preferences.getPerAppInternetRules()) {
            perAppArr.put(
                JSONObject().apply {
                    put("packageName", rule.packageName)
                    put("blockOnWifi", rule.blockOnWifi)
                    put("blockOnMobile", rule.blockOnMobile)
                    put("dailyCapMb", rule.dailyCapMb)
                }
            )
        }
        root.put("perAppInternetRules", perAppArr)

        val keywordsArr = JSONArray()
        for (kw in dao.getAllKeywordsSync()) {
            keywordsArr.put(
                JSONObject().apply {
                    put("text", kw.text)
                    put("category", kw.category.name)
                    put("isEnabled", kw.isEnabled)
                    put("isRegex", kw.isRegex)
                }
            )
        }
        root.put("keywords", keywordsArr)

        val limitsArr = JSONArray()
        for (limit in dao.getAllAppUsageLimitsSync()) {
            limitsArr.put(
                JSONObject().apply {
                    put("packageName", limit.packageName)
                    put("appName", limit.appName)
                    put("dailyLimitMinutes", limit.dailyLimitMinutes)
                    put("isEnabled", limit.isEnabled)
                    put("lastModifiedTimestamp", limit.lastModifiedTimestamp)
                }
            )
        }
        root.put("appLimits", limitsArr)

        val sectionsArr = JSONArray()
        for (rule in dao.getAllSectionRulesSync()) {
            sectionsArr.put(
                JSONObject().apply {
                    put("targetPackage", rule.targetPackage)
                    put("sectionName", rule.sectionName)
                    put("triggerPattern", rule.triggerPattern)
                    put("viewIdPattern", rule.viewIdPattern)
                    put("isEnabled", rule.isEnabled)
                }
            )
        }
        root.put("sectionRules", sectionsArr)

        val focusArr = JSONArray()
        for (slot in dao.getAllFocusSlotsSync()) {
            focusArr.put(
                JSONObject().apply {
                    put("title", slot.title)
                    put("startHour", slot.startHour)
                    put("startMinute", slot.startMinute)
                    put("endHour", slot.endHour)
                    put("endMinute", slot.endMinute)
                    put("daysOfWeekCsv", slot.daysOfWeekCsv)
                    put("isEnabled", slot.isEnabled)
                }
            )
        }
        root.put("focusSlots", focusArr)

        return root.toString(2)
    }

    /**
     * Restores all user information from a JSON backup string.
     */
    suspend fun importFullBackupJson(rawJson: String): BackupRestoreSummary {
        return try {
            val root = JSONObject(rawJson.trim())
            val prefsObj = root.optJSONObject("preferences")
            if (prefsObj != null) {
                preferences.importPreferencesFromJson(prefsObj)
            }

            var kwCount = 0
            val keywordsArr = root.optJSONArray("keywords")
            if (keywordsArr != null && keywordsArr.length() > 0) {
                val restoredKeywords = mutableListOf<BlockedKeyword>()
                for (i in 0 until keywordsArr.length()) {
                    val item = keywordsArr.optJSONObject(i) ?: continue
                    val text = item.optString("text", "").trim()
                    if (text.isEmpty()) continue
                    val catName = item.optString("category", BlockedCategory.CUSTOM_KEYWORD.name)
                    val category = runCatching { BlockedCategory.valueOf(catName) }
                        .getOrDefault(BlockedCategory.CUSTOM_KEYWORD)
                    // #12: old backups can carry Adult Preset rows. Those
                    // categories no longer exist as rules — the domains are
                    // covered by the downloadable blocklist — so they are
                    // skipped instead of resurrecting the deleted preset.
                    if (category == BlockedCategory.ADULT_EXPLICIT ||
                        category == BlockedCategory.ADULT_DOMAIN
                    ) {
                        continue
                    }
                    restoredKeywords.add(
                        BlockedKeyword(
                            text = text,
                            category = category,
                            isEnabled = item.optBoolean("isEnabled", true),
                            isRegex = item.optBoolean("isRegex", false)
                        )
                    )
                }
                if (restoredKeywords.isNotEmpty()) {
                    dao.clearAllKeywords()
                    dao.insertKeywords(restoredKeywords)
                    kwCount = restoredKeywords.size
                }
            }

            var limitCount = 0
            val limitsArr = root.optJSONArray("appLimits")
            if (limitsArr != null) {
                val restoredLimits = mutableListOf<AppUsageLimit>()
                for (i in 0 until limitsArr.length()) {
                    val item = limitsArr.optJSONObject(i) ?: continue
                    val pkg = item.optString("packageName", "").trim()
                    val name = item.optString("appName", "").trim()
                    if (pkg.isEmpty() || name.isEmpty()) continue
                    restoredLimits.add(
                        AppUsageLimit(
                            packageName = pkg,
                            appName = name,
                            dailyLimitMinutes = item.optInt("dailyLimitMinutes", 30).coerceIn(1, 1440),
                            isEnabled = item.optBoolean("isEnabled", true),
                            lastModifiedTimestamp = item.optLong("lastModifiedTimestamp", System.currentTimeMillis())
                        )
                    )
                }
                dao.clearAllAppUsageLimits()
                if (restoredLimits.isNotEmpty()) {
                    dao.insertAppUsageLimits(restoredLimits)
                    limitCount = restoredLimits.size
                }
            }

            var sectionCount = 0
            val sectionsArr = root.optJSONArray("sectionRules")
            if (sectionsArr != null && sectionsArr.length() > 0) {
                val restoredSections = mutableListOf<SectionBlockRule>()
                for (i in 0 until sectionsArr.length()) {
                    val item = sectionsArr.optJSONObject(i) ?: continue
                    val targetPkg = item.optString("targetPackage", "").trim()
                    val secName = item.optString("sectionName", "").trim()
                    val trig = item.optString("triggerPattern", "").trim()
                    if (targetPkg.isEmpty() || secName.isEmpty() || trig.isEmpty()) continue
                    // #67 (batch 6): the removed Telegram Search rule
                    // must not come back through an old backup.
                    if (secName == DefaultSectionRules.REMOVED_TELEGRAM_SEARCH_SECTION_NAME) continue
                    restoredSections.add(
                        SectionBlockRule(
                            targetPackage = targetPkg,
                            sectionName = secName,
                            triggerPattern = trig,
                            viewIdPattern = item.optString("viewIdPattern", ""),
                            isEnabled = item.optBoolean("isEnabled", true)
                        )
                    )
                }
                if (restoredSections.isNotEmpty()) {
                    dao.clearAllSectionRules()
                    dao.insertSectionRules(restoredSections)
                    sectionCount = restoredSections.size
                }
            }

            var focusCount = 0
            val focusArr = root.optJSONArray("focusSlots")
            if (focusArr != null) {
                val restoredFocus = mutableListOf<FocusScheduleSlot>()
                for (i in 0 until focusArr.length()) {
                    val item = focusArr.optJSONObject(i) ?: continue
                    val title = item.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    restoredFocus.add(
                        FocusScheduleSlot(
                            title = title,
                            startHour = item.optInt("startHour", 9).coerceIn(0, 23),
                            startMinute = item.optInt("startMinute", 0).coerceIn(0, 59),
                            endHour = item.optInt("endHour", 11).coerceIn(0, 23),
                            endMinute = item.optInt("endMinute", 0).coerceIn(0, 59),
                            daysOfWeekCsv = item.optString("daysOfWeekCsv", "1,2,3,4,5,6,7"),
                            isEnabled = item.optBoolean("isEnabled", true)
                        )
                    )
                }
                dao.clearAllFocusSlots()
                if (restoredFocus.isNotEmpty()) {
                    dao.insertFocusSlots(restoredFocus)
                    focusCount = restoredFocus.size
                }
            }

            // #62 (batch 5, format v2 sections; absent in v1 backups,
            // which then leave these untouched): blocklist
            // configuration + per-app internet rules.
            val blocklistObj = root.optJSONObject("blocklist")
            if (blocklistObj != null) {
                val restoredSources = com.example.data.blocklist.BlocklistSources
                    .decodeSources(blocklistObj.optString("sourcesEncoded", ""))
                if (restoredSources != null) {
                    preferences.setBlocklistSources(restoredSources)
                }
                val restoredUserDomains = mutableListOf<String>()
                val userDomainsArr = blocklistObj.optJSONArray("userDomains")
                if (userDomainsArr != null) {
                    for (i in 0 until userDomainsArr.length()) {
                        val domain = userDomainsArr.optString(i, "").trim()
                        if (domain.isNotEmpty()) restoredUserDomains.add(domain)
                    }
                }
                preferences.setUserBlocklistDomains(restoredUserDomains.toSet())
                val store = adultBlocklistStore
                if (store != null) {
                    // Rebuild the merged file from this device's
                    // stored per-repo sets plus the restored user
                    // domains. The exported last-updated time is
                    // restored ONLY when downloaded sets exist here —
                    // on a fresh device the #50 activation gate must
                    // still demand a first real update rather than
                    // trust a timestamp whose lists never arrived.
                    val mergedCount = com.example.data.blocklist.AdultBlocklistUpdater(
                        store, preferences
                    ).rebuildMergedFromStoredSets()
                    val exportedMs = blocklistObj.optLong("lastUpdatedMs", 0L)
                    if (exportedMs > 0L && store.hasAnySourceSets()) {
                        preferences.saveAdultBlocklistUpdate(exportedMs, mergedCount)
                    }
                }
            }
            val perAppArr = root.optJSONArray("perAppInternetRules")
            if (perAppArr != null) {
                val restoredRules = mutableListOf<com.example.util.PerAppInternetRule>()
                for (i in 0 until perAppArr.length()) {
                    val item = perAppArr.optJSONObject(i) ?: continue
                    val pkg = item.optString("packageName", "").trim()
                    if (pkg.isEmpty()) continue
                    restoredRules.add(
                        com.example.util.PerAppInternetRule(
                            packageName = pkg,
                            blockOnWifi = item.optBoolean("blockOnWifi", false),
                            blockOnMobile = item.optBoolean("blockOnMobile", false),
                            dailyCapMb = item.optInt("dailyCapMb", 0).coerceAtLeast(0)
                        )
                    )
                }
                preferences.setPerAppInternetRules(restoredRules)
            }

            BackupRestoreSummary(
                success = true,
                keywordsRestored = kwCount,
                appLimitsRestored = limitCount,
                sectionRulesRestored = sectionCount,
                focusSlotsRestored = focusCount,
                messageEn = "Backup restored! ($kwCount rules, $limitCount app limits, $sectionCount section guards, $focusCount focus slots & streak data)",
                messageFa = "پشتیبان با موفقیت بازیابی شد! ($kwCount قانون، $limitCount محدودیت برنامه، $sectionCount محافظ بخش و اطلاعات روزهای پاک)"
            )
        } catch (e: Exception) {
            BackupRestoreSummary(
                success = false,
                messageEn = "Invalid backup JSON format: ${e.localizedMessage ?: "Parse error"}",
                messageFa = "فرمت فایل پشتیبان نامعتبر است. لطفاً یک فایل یا متن JSON معتبر انتخاب کنید."
            )
        }
    }

    suspend fun getActiveKeywordsSync(): List<BlockedKeyword> {
        return dao.getEnabledKeywordsSync()
    }

    suspend fun getActiveSectionRulesSync(): List<SectionBlockRule> {
        return dao.getEnabledSectionRulesSync()
    }

    suspend fun getActiveAppUsageLimitsSync(): List<AppUsageLimit> {
        return dao.getEnabledAppUsageLimitsSync()
    }

    suspend fun getActiveFocusSlotsSync(): List<FocusScheduleSlot> {
        return dao.getEnabledFocusSlotsSync()
    }

    suspend fun addCustomKeyword(text: String, isDomain: Boolean) {
        val trimmed = text.trim().lowercase()
        if (trimmed.isEmpty()) return
        val category = if (isDomain) BlockedCategory.CUSTOM_DOMAIN else BlockedCategory.CUSTOM_KEYWORD
        val keyword = BlockedKeyword(
            text = trimmed,
            category = category,
            isEnabled = true,
            isRegex = false
        )
        dao.insertKeyword(keyword)
    }

    suspend fun addCustomKeywordsBatch(rawText: String, isDomain: Boolean): Int {
        val tokens = rawText.split(Regex("[,\\n\\r]+"))
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()

        if (tokens.isEmpty()) return 0

        val category = if (isDomain) BlockedCategory.CUSTOM_DOMAIN else BlockedCategory.CUSTOM_KEYWORD
        val entities = tokens.map { token ->
            BlockedKeyword(
                text = token,
                category = category,
                isEnabled = true,
                isRegex = false
            )
        }
        dao.insertKeywords(entities)
        return entities.size
    }

    /**
     * #94 (batch 8): disabling or deleting a CUSTOM rule is gated by
     * that item's own 15-minute wait + 15-minute window (enforced here
     * too, not only in the UI). Enabling/adding stays instant.
     */
    private fun isCustomRuleGateOpen(keyword: BlockedKeyword): Boolean {
        val key = ruleGateKeyForKeyword(keyword.id, keyword.dateAdded)
        val requestAt = preferences.getRuleDisableRequests()[key] ?: 0L
        return DelayedDisableGate.ruleState(
            requestAt, System.currentTimeMillis()
        ) is DelayedDisableGate.State.WindowOpen
    }

    private fun isCustomCategory(category: BlockedCategory): Boolean =
        category == BlockedCategory.CUSTOM_KEYWORD ||
            category == BlockedCategory.CUSTOM_DOMAIN

    suspend fun toggleKeyword(keyword: BlockedKeyword) {
        if (keyword.isEnabled && isCustomCategory(keyword.category) &&
            !isCustomRuleGateOpen(keyword)
        ) return
        if (!keyword.isEnabled) {
            preferences.cancelRuleDisableRequest(ruleGateKeyForKeyword(keyword.id, keyword.dateAdded))
        }
        dao.updateKeyword(keyword.copy(isEnabled = !keyword.isEnabled))
    }

    suspend fun deleteKeyword(id: Long) {
        val existing = dao.getAllKeywordsSync().firstOrNull { it.id == id }
        if (existing != null && isCustomCategory(existing.category) &&
            !isCustomRuleGateOpen(existing)
        ) return
        dao.deleteKeywordById(id)
        if (existing != null) {
            preferences.clearRuleDisableRequest(
                ruleGateKeyForKeyword(existing.id, existing.dateAdded)
            )
        }
    }

    suspend fun saveAppUsageLimit(
        limit: AppUsageLimit,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val existing = dao.getAppUsageLimitByPackage(limit.packageName)
        if (existing != null && existing.isCooldownActive(nowMs)) {
            return false
        }
        val stamped = if (limit.lastModifiedTimestamp > 0L) {
            limit
        } else {
            limit.copy(lastModifiedTimestamp = nowMs)
        }
        dao.insertAppUsageLimit(stamped)
        return true
    }

    suspend fun toggleAppUsageLimit(
        limit: AppUsageLimit,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val existing = dao.getAppUsageLimitByPackage(limit.packageName) ?: limit
        if (existing.isEnabled && existing.isCooldownActive(nowMs)) {
            return false
        }
        dao.updateAppUsageLimit(
            existing.copy(
                isEnabled = !existing.isEnabled,
                lastModifiedTimestamp = nowMs
            )
        )
        return true
    }

    suspend fun deleteAppUsageLimit(
        pkg: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val existing = dao.getAppUsageLimitByPackage(pkg)
        if (existing != null && existing.isCooldownActive(nowMs)) {
            return false
        }
        dao.deleteAppUsageLimit(pkg)
        return true
    }

    suspend fun saveSectionRule(rule: SectionBlockRule) {
        dao.insertSectionRule(rule)
    }

    suspend fun toggleSectionRule(rule: SectionBlockRule) {
        dao.updateSectionRule(rule.copy(isEnabled = !rule.isEnabled))
    }

    suspend fun deleteSectionRule(id: Long) {
        dao.deleteSectionRuleById(id)
    }

    suspend fun saveFocusSlot(slot: FocusScheduleSlot): Long {
        return dao.insertFocusSlot(slot)
    }

    suspend fun updateFocusSlot(slot: FocusScheduleSlot) {
        dao.updateFocusSlot(slot)
    }

    suspend fun toggleFocusSlot(slot: FocusScheduleSlot) {
        dao.updateFocusSlot(slot.copy(isEnabled = !slot.isEnabled))
    }

    suspend fun deleteFocusSlot(id: Long) {
        dao.deleteFocusSlotById(id)
    }

    suspend fun recordIncident(
        matchedWord: String,
        sourceApp: String,
        durationMinutes: Int,
        screenshotPath: String? = null,
        blockReason: String? = null,
        blockedUrl: String? = null
    ) {
        val incident = BlockIncident(
            matchedWord = matchedWord,
            sourceApp = sourceApp,
            lockDurationMinutes = durationMinutes,
            screenshotPath = screenshotPath,
            blockReason = blockReason,
            blockedUrl = blockedUrl
        )
        dao.insertIncident(incident)
        pruneBlockLog()
    }

    /**
     * #14 retention: keeps at most [BlockLogPolicy.MAX_INCIDENTS] block
     * records. Victims are the oldest rows; their screenshot files are
     * deleted with them so private storage cannot grow without bound.
     * Best-effort by design — a prune failure must never fail the block
     * that triggered the insert.
     */
    private suspend fun pruneBlockLog() {
        try {
            val victims = BlockLogPolicy.pruneVictims(dao.getAllIncidentsSync())
            if (victims.isEmpty()) return
            dao.deleteIncidentsByIds(victims.map { it.id })
            victims.forEach { screenshotStore?.delete(it.screenshotPath) }
        } catch (_: Exception) {
            // Retention is housekeeping; ignore and move on.
        }
    }

    /** #14: deletes the given block records AND their screenshot files. */
    suspend fun deleteIncidents(incidents: List<BlockIncident>) {
        if (incidents.isEmpty()) return
        dao.deleteIncidentsByIds(incidents.map { it.id })
        incidents.forEach { screenshotStore?.delete(it.screenshotPath) }
    }

    suspend fun clearHistory() {
        dao.clearIncidents()
        // #14: clearing the log also removes every screenshot file, so no
        // orphaned images of blocked pages linger in private storage.
        screenshotStore?.deleteAll()
    }
}
