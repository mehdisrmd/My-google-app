package com.example.ui.keywords

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.blocklist.AdultBlocklistParser
import com.example.data.blocklist.BlocklistSource
import com.example.data.blocklist.BlocklistSources
import com.example.data.model.AppUsageLimit
import com.example.data.model.BlockIncident
import com.example.data.model.BlockedCategory
import com.example.data.model.BlockedKeyword
import com.example.data.preferences.ShieldPreferences
import com.example.ui.history.IncidentHistoryScreen
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.AppStrings.tr
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTextPrimary
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianTextSecondary
import com.example.util.DelayedDisableGate
import java.text.DateFormat
import java.util.Date

/**
 * #61 (batch 5): one repository's update state in the Adult Block
 * card — IDLE normally, UPDATING while its own download runs (the row
 * shows a spinner), FAILED after a failed update (the row turns red
 * until a later update succeeds).
 */
enum class SourceUpdateUiState { IDLE, UPDATING, FAILED }


/** #94 (batch 8): gate keys — one independent timer per custom rule. */
fun ruleGateKeyForKeyword(id: Long, dateAdded: Long): String = "kw:$id:$dateAdded"
fun ruleGateKeyForSite(domain: String): String = "site:$domain"

/**
 * #94 (batch 8): the countdown / window line shown under a custom
 * rule while its disable/delete gate is pending.
 */
@Composable
private fun RuleGateNotice(
    state: DelayedDisableGate.State,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state is DelayedDisableGate.State.Idle) return
    val text = when (state) {
        is DelayedDisableGate.State.Waiting -> tr(
            "Disable/delete unlocks in " +
                DelayedDisableGate.formatRemaining(state.remainingMs, AppStrings.isFa) +
                " — then you have 15 minutes to do it.",
            "غیرفعال/حذف کردن " +
                DelayedDisableGate.formatRemaining(state.remainingMs, AppStrings.isFa) +
                " دیگر باز می‌شود — بعد از آن ۱۵ دقیقه فرصت دارید."
        )
        is DelayedDisableGate.State.WindowOpen -> tr(
            "You can disable/delete this now — window closes in " +
                DelayedDisableGate.formatRemaining(state.remainingMs, AppStrings.isFa) + ".",
            "حالا می‌توانید این را غیرفعال/حذف کنید — فرصت " +
                DelayedDisableGate.formatRemaining(state.remainingMs, AppStrings.isFa) +
                " دیگر تمام می‌شود."
        )
        DelayedDisableGate.State.Expired -> tr(
            "The 15-minute window passed unused, so the 15-minute wait is back. Tap disable/delete to start it again.",
            "فرصت ۱۵ دقیقه‌ای بدون استفاده گذشت، پس انتظار ۱۵ دقیقه‌ای برگشت. برای شروع دوباره روی غیرفعال/حذف بزنید."
        )
        DelayedDisableGate.State.Idle -> ""
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AmberWarning.copy(alpha = 0.15f),
        border = androidx.compose.foundation.BorderStroke(1.dp, AmberWarning),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = AmberWarning,
                modifier = Modifier.weight(1f)
            )
            if (state is DelayedDisableGate.State.Waiting ||
                state is DelayedDisableGate.State.WindowOpen
            ) {
                TextButton(onClick = onCancel) {
                    Text(
                        text = tr("Cancel", "لغو"),
                        color = AmberWarning,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun KeywordManagerScreen(
    keywords: List<BlockedKeyword>,
    onToggleKeyword: (BlockedKeyword) -> Unit,
    onDeleteKeyword: (Long) -> Unit,
    onAddKeyword: (text: String, isDomain: Boolean) -> Unit,
    adultBlockEnabled: Boolean,
    onToggleAdultBlock: (Boolean) -> Unit,
    blocklistDomainCount: Int,
    blocklistLastUpdatedMs: Long,
    isBlocklistUpdating: Boolean,
    onUpdateBlocklistNow: () -> Unit,
    userBlocklistDomains: List<String> = emptyList(),
    onAddUserBlocklistDomain: (String) -> Unit = {},
    onRemoveUserBlocklistDomain: (String) -> Unit = {},
    blocklistSources: List<BlocklistSource> = BlocklistSources.SOURCES,
    onRemoveBlocklistSource: (BlocklistSource) -> Unit = {},
    onAddBlocklistSource: (BlocklistSource) -> Unit = {},
    onRestoreDefaultBlocklistSources: () -> Unit = {},
    // #61 (batch 5): per-repo update controls + merged-list search.
    sourceUpdateStates: Map<String, SourceUpdateUiState> = emptyMap(),
    onUpdateBlocklistSource: (BlocklistSource) -> Unit = {},
    onSearchBlocklistDomains: suspend (String) -> List<String> = { emptyList() },
    // #94 (batch 8): per-rule delayed disable/delete gate state.
    preferences: ShieldPreferences? = null,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    // #94 (batch 8): per-item 15m wait -> 15m window gate for
    // disabling/deleting custom rules. A 1s ticker keeps every row's
    // countdown fresh; request timestamps are persisted in prefs.
    val gateContext = LocalContext.current
    val effectivePrefs = remember(gateContext, preferences) {
        preferences ?: ShieldPreferences(gateContext)
    }
    val ruleGateRequests by effectivePrefs.ruleDisableRequests
        .collectAsStateWithLifecycle()
    var gateNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            gateNowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    fun gateStateFor(key: String): DelayedDisableGate.State =
        DelayedDisableGate.ruleState(ruleGateRequests[key] ?: 0L, gateNowMs)
    // Returns true when the action may run now (window open). Idle /
    // expired starts that item's own 15-minute wait; waiting is a no-op
    // (the row notice shows the countdown).
    fun attemptGatedAction(key: String): Boolean {
        return when (gateStateFor(key)) {
            is DelayedDisableGate.State.WindowOpen -> {
                effectivePrefs.clearRuleDisableRequest(key)
                true
            }
            DelayedDisableGate.State.Idle,
            DelayedDisableGate.State.Expired -> {
                effectivePrefs.requestRuleDisable(key)
                false
            }
            is DelayedDisableGate.State.Waiting -> false
        }
    }

    // Multi-select state for the Custom Blacklist (#15). Selection is a
    // set of keyword ids; all transitions go through KeywordSelection so the
    // math stays unit-testable.
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    fun exitSelectionMode() {
        isSelectionMode = false
        selectedIds = emptySet()
    }

    // Drop ids whose rows disappeared (deleted elsewhere / list reloaded) so
    // the toolbar count never points at ghosts.
    LaunchedEffect(keywords) {
        selectedIds = KeywordSelection.retainExisting(selectedIds, keywords.map { it.id })
    }

    // #12: the Adult Preset tab is gone. Only the user's own custom rules
    // live in this list now; adult sites are covered by the toggle card
    // above and its downloadable domain list.
    val filteredList = remember(keywords, searchQuery) {
        val customOnly = keywords.filter {
            it.category == BlockedCategory.CUSTOM_KEYWORD ||
                it.category == BlockedCategory.CUSTOM_DOMAIN
        }

        if (searchQuery.isBlank()) {
            customOnly
        } else {
            customOnly.filter { it.text.contains(searchQuery.trim(), ignoreCase = true) }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // #68 (batch 6): the whole page is ONE LazyColumn. It used to be
        // a fixed Column holding the (very tall) Adult Block card, the
        // Block Log card, the search field and a weight(1f) list: the
        // card alone is taller than the screen, so everything below it
        // — the "Sites you added yourself" rows at the card's bottom
        // and the entire custom-words list — was pushed off-screen and
        // could never be seen, even though the entries were stored
        // correctly all along. As lazy items in a single scrolling
        // list, every section is reachable and every added word/site
        // is visible.
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 20.dp,
                vertical = 12.dp
            )
        ) {
            item {
                Text(
                    text = "Blocked Content Rules",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = ObsidianTextPrimary
                )
                Text(
                    text = "Manage your custom words & domains that trigger immediate screen lockdown",
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianTextSecondary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                )
            }

            // Adult Site Blocking card (#12/#13): the single toggle that
            // replaced the Adult Preset, with the downloadable list's
            // status and a manual update action. The list also refreshes
            // itself weekly in the background.
            item {
                AdultBlockCard(
                    adultBlockEnabled = adultBlockEnabled,
                    onToggleAdultBlock = onToggleAdultBlock,
                    blocklistDomainCount = blocklistDomainCount,
                    blocklistLastUpdatedMs = blocklistLastUpdatedMs,
                    isBlocklistUpdating = isBlocklistUpdating,
                    onUpdateBlocklistNow = onUpdateBlocklistNow,
                    userBlocklistDomains = userBlocklistDomains,
                    onAddUserBlocklistDomain = onAddUserBlocklistDomain,
                    onRemoveUserBlocklistDomain = onRemoveUserBlocklistDomain,
                    blocklistSources = blocklistSources,
                    onRemoveBlocklistSource = onRemoveBlocklistSource,
                    onAddBlocklistSource = onAddBlocklistSource,
                    onRestoreDefaultBlocklistSources = onRestoreDefaultBlocklistSources,
                    sourceUpdateStates = sourceUpdateStates,
                    onUpdateBlocklistSource = onUpdateBlocklistSource,
                    onSearchBlocklistDomains = onSearchBlocklistDomains,
                    ruleGateRequests = ruleGateRequests,
                    gateNowMs = gateNowMs,
                    onAttemptRemoveUserDomain = { domain ->
                        if (attemptGatedAction(ruleGateKeyForSite(domain))) {
                            onRemoveUserBlocklistDomain(domain)
                        }
                    },
                    onCancelRuleGate = { key ->
                        effectivePrefs.cancelRuleDisableRequest(key)
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }

            // Search Field
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search rules...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = ObsidianTextSecondary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = ObsidianTextSecondary
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rules_search_field"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = ObsidianTextPrimary,
                        unfocusedTextColor = ObsidianTextPrimary
                    )
                )
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }

            // Multi-select toolbar (#15): visible only while selecting
            // custom rules. Delete applies to every selected id at once.
            if (isSelectionMode) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_selection_toolbar"),
                        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, CrimsonPrimary)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { exitSelectionMode() },
                                modifier = Modifier.testTag("custom_selection_cancel_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel selection",
                                    tint = ObsidianTextSecondary
                                )
                            }
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ObsidianTextPrimary
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    selectedIds = KeywordSelection.selectAll(
                                        selectedIds,
                                        filteredList.map { it.id }
                                    )
                                },
                                modifier = Modifier.testTag("custom_selection_select_all_button")
                            ) {
                                Text(text = "Select all", color = CrimsonPrimary)
                            }
                            IconButton(
                                onClick = {
                                    // #94: each selected item is gated
                                    // on its OWN timer — only items in
                                    // their window are deleted; the
                                    // rest start their 15-minute wait.
                                    val idsToDelete = selectedIds
                                    exitSelectionMode()
                                    idsToDelete.forEach { id ->
                                        val item = filteredList.firstOrNull { it.id == id }
                                        if (item != null && attemptGatedAction(
                                                ruleGateKeyForKeyword(item.id, item.dateAdded)
                                            )) {
                                            onDeleteKeyword(id)
                                        }
                                    }
                                },
                                enabled = selectedIds.isNotEmpty(),
                                modifier = Modifier.testTag("custom_selection_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete selected",
                                    tint = if (selectedIds.isNotEmpty()) CrimsonPrimary
                                    else ObsidianTextSecondary
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }

            if (filteredList.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = null,
                                tint = ObsidianTextSecondary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (searchQuery.isNotEmpty()) "No matching rules found"
                                else "No custom rules added yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ObsidianTextSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredList, key = { it.id }) { item ->
                    Box(modifier = Modifier.padding(bottom = 8.dp)) {
                        CustomKeywordRow(
                            keyword = item,
                            isSelectionMode = isSelectionMode,
                            isSelected = item.id in selectedIds,
                            gateState = gateStateFor(ruleGateKeyForKeyword(item.id, item.dateAdded)),
                            onCancelGate = {
                                effectivePrefs.cancelRuleDisableRequest(
                                    ruleGateKeyForKeyword(item.id, item.dateAdded)
                                )
                            },
                            onToggle = {
                                // #94: enabling is instant; disabling
                                // waits out the item's own gate.
                                if (!item.isEnabled) {
                                    effectivePrefs.cancelRuleDisableRequest(
                                        ruleGateKeyForKeyword(item.id, item.dateAdded)
                                    )
                                    onToggleKeyword(item)
                                } else if (attemptGatedAction(ruleGateKeyForKeyword(item.id, item.dateAdded))) {
                                    onToggleKeyword(item)
                                }
                            },
                            onDelete = {
                                if (attemptGatedAction(ruleGateKeyForKeyword(item.id, item.dateAdded))) {
                                    onDeleteKeyword(item.id)
                                }
                            },
                            onRowClick = {
                                if (isSelectionMode) {
                                    selectedIds = KeywordSelection.toggle(selectedIds, item.id)
                                }
                            },
                            onRowLongClick = {
                                if (!isSelectionMode) isSelectionMode = true
                                selectedIds = KeywordSelection.toggle(selectedIds, item.id)
                            }
                        )
                    }
                }
            }

            // Room for the FAB, so the last rows can scroll clear of it.
            item { Spacer(modifier = Modifier.height(144.dp)) }
        }

        // FAB to add custom keywords/domains
        FloatingActionButton(
            onClick = { showAddDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp)
                .testTag("add_custom_rule_fab"),
            containerColor = CrimsonPrimary,
            contentColor = Color.White,
            shape = CircleShape
        ) {
            Icon(imageVector = Icons.Default.Add, contentDescription = "Add custom rule")
        }

        if (showAddDialog) {
            AddCustomRuleDialog(
                onDismiss = { showAddDialog = false },
                onAdd = { text, isDomain ->
                    onAddKeyword(text, isDomain)
                    showAddDialog = false
                }
            )
        }
    }
}

/**
 * The "Block all adult sites" card (#12) with the blocklist status and
 * manual update action (#13). It sits exactly where the Adult Preset tab
 * used to live: one toggle instead of preset lists to manage.
 */
@Composable
private fun AdultBlockCard(
    adultBlockEnabled: Boolean,
    onToggleAdultBlock: (Boolean) -> Unit,
    blocklistDomainCount: Int,
    blocklistLastUpdatedMs: Long,
    isBlocklistUpdating: Boolean,
    onUpdateBlocklistNow: () -> Unit,
    userBlocklistDomains: List<String> = emptyList(),
    onAddUserBlocklistDomain: (String) -> Unit = {},
    onRemoveUserBlocklistDomain: (String) -> Unit = {},
    blocklistSources: List<BlocklistSource> = BlocklistSources.SOURCES,
    onRemoveBlocklistSource: (BlocklistSource) -> Unit = {},
    onAddBlocklistSource: (BlocklistSource) -> Unit = {},
    onRestoreDefaultBlocklistSources: () -> Unit = {},
    // #61 (batch 5): per-repo update controls + merged-list search.
    sourceUpdateStates: Map<String, SourceUpdateUiState> = emptyMap(),
    onUpdateBlocklistSource: (BlocklistSource) -> Unit = {},
    onSearchBlocklistDomains: suspend (String) -> List<String> = { emptyList() },
    // #94 (batch 8): per-site delayed-remove gate.
    ruleGateRequests: Map<String, Long> = emptyMap(),
    gateNowMs: Long = 0L,
    onAttemptRemoveUserDomain: (String) -> Unit = {},
    onCancelRuleGate: (String) -> Unit = {}
) {
    val lastUpdatedText = remember(blocklistLastUpdatedMs) {
        if (blocklistLastUpdatedMs > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(blocklistLastUpdatedMs))
        } else {
            null
        }
    }

    val statusText = when {
        isBlocklistUpdating -> tr(
            "Updating the site list…",
            "در حال به‌روزرسانی فهرست سایت‌ها…"
        )
        blocklistDomainCount <= 0 -> tr(
            "The domain list has not been downloaded yet.",
            "فهرست دامنه‌ها هنوز دانلود نشده است."
        )
        lastUpdatedText != null -> tr(
            "$blocklistDomainCount domains · Updated $lastUpdatedText",
            "$blocklistDomainCount دامنه · به‌روزرسانی: $lastUpdatedText"
        )
        else -> tr(
            "$blocklistDomainCount domains (built-in starter list)",
            "$blocklistDomainCount دامنه (فهرست اولیهٔ داخلی)"
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("adult_block_card"),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (adultBlockEnabled) CrimsonPrimary.copy(alpha = 0.55f) else ObsidianBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CrimsonPrimary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = CrimsonPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = tr("Block All Adult Sites", "مسدود کردن همهٔ سایت‌های بزرگسال"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ObsidianTextPrimary
                        )
                        Text(
                            text = tr(
                                "Any adult site is blocked and the browser is sent to the Google homepage.",
                                "هر سایت بزرگسالی مسدود می‌شود و مرورگر به صفحهٔ اصلی گوگل فرستاده می‌شود."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = ObsidianTextSecondary
                        )
                    }
                }

                Switch(
                    checked = adultBlockEnabled,
                    onCheckedChange = { onToggleAdultBlock(it) },
                    modifier = Modifier.testTag("adult_block_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = CrimsonPrimary,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = ObsidianBorder
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianTextSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                TextButton(
                    onClick = onUpdateBlocklistNow,
                    enabled = !isBlocklistUpdating,
                    modifier = Modifier.testTag("adult_blocklist_update_button")
                ) {
                    if (isBlocklistUpdating) {
                        CircularProgressIndicator(
                            color = CrimsonPrimary,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = CrimsonPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        // #61 (batch 5): this is now the UPDATE ALL
                        // action — each repository also has its own
                        // update button below.
                        text = tr("Update all", "به‌روزرسانی همه"),
                        color = CrimsonPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // #38 (batch 2, corrected): the list sources, shown openly.
            // #49 (batch 3): they are also MANAGED here — each repository
            // can be removed, new ones added by list URL, and the two
            // built-in defaults restored. The list lives in preferences;
            // changes take effect on the next update.
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = tr("List repositories", "مخازن فهرست"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = ObsidianTextPrimary
            )
            if (blocklistSources.isEmpty()) {
                Text(
                    text = tr(
                        "No repositories configured. The list now relies on your own sites below and the built-in starter list — add or restore a repository to download a full list again.",
                        "هیچ مخزنی تنظیم نشده است. فهرست حالا به سایت‌های خودتان در پایین و فهرست اولیهٔ داخلی تکیه دارد — برای دانلود دوبارهٔ فهرست کامل، یک مخزن اضافه یا بازیابی کنید."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianTextSecondary,
                    modifier = Modifier.testTag("blocklist_sources_empty_note")
                )
            } else {
                blocklistSources.forEachIndexed { index, source ->
                    // #61 (batch 5): each repository carries its own
                    // update state — spinner while ITS download runs,
                    // red after a failed update until one succeeds.
                    val sourceState = sourceUpdateStates[BlocklistSources.keyFor(source)]
                        ?: SourceUpdateUiState.IDLE
                    val failed = sourceState == SourceUpdateUiState.FAILED
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = source.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (failed) CrimsonPrimary else ObsidianTextPrimary
                            )
                            Text(
                                text = if (failed) {
                                    tr(
                                        "Update failed — the previous list from this repository is still active.",
                                        "به‌روزرسانی ناموفق بود — فهرست قبلی این مخزن همچنان فعال است."
                                    )
                                } else {
                                    source.repositoryUrl
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (failed) CrimsonPrimary else ObsidianTextSecondary
                            )
                        }
                        IconButton(
                            onClick = { onUpdateBlocklistSource(source) },
                            enabled = sourceState != SourceUpdateUiState.UPDATING && !isBlocklistUpdating,
                            modifier = Modifier.testTag("blocklist_source_update_$index")
                        ) {
                            if (sourceState == SourceUpdateUiState.UPDATING) {
                                CircularProgressIndicator(
                                    color = CrimsonPrimary,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = tr("Update this repository", "به‌روزرسانی این مخزن"),
                                    tint = if (failed) CrimsonPrimary else EmeraldShield,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { onRemoveBlocklistSource(source) },
                            modifier = Modifier.testTag("blocklist_source_remove_$index")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = tr("Remove repository", "حذف مخزن"),
                                tint = CrimsonPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            if (blocklistSources != BlocklistSources.SOURCES) {
                TextButton(
                    onClick = onRestoreDefaultBlocklistSources,
                    modifier = Modifier.testTag("blocklist_sources_restore_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("Restore default repositories", "بازیابی مخازن پیش‌فرض"),
                        color = CrimsonPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            var newSourceName by remember { mutableStateOf("") }
            var newSourceUrl by remember { mutableStateOf("") }
            var sourceUrlError by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = newSourceName,
                onValueChange = { newSourceName = it },
                placeholder = {
                    Text(
                        tr("Repository name (optional)", "نام مخزن (اختیاری)"),
                        color = ObsidianTextSecondary
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CrimsonPrimary,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedTextColor = ObsidianTextPrimary,
                    unfocusedTextColor = ObsidianTextPrimary,
                    cursorColor = CrimsonPrimary,
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("blocklist_source_name_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newSourceUrl,
                    onValueChange = {
                        newSourceUrl = it
                        sourceUrlError = false
                    },
                    placeholder = {
                        Text(
                            tr("https://example.com/list.txt", "https://example.com/list.txt"),
                            color = ObsidianTextSecondary
                        )
                    },
                    singleLine = true,
                    isError = sourceUrlError,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = ObsidianTextPrimary,
                        unfocusedTextColor = ObsidianTextPrimary,
                        cursorColor = CrimsonPrimary,
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("blocklist_source_url_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val source = BlocklistSources.sourceFromUserInput(newSourceName, newSourceUrl)
                        if (source == null) {
                            sourceUrlError = true
                        } else {
                            onAddBlocklistSource(source)
                            newSourceName = ""
                            newSourceUrl = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("blocklist_source_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("Add", "افزودن"), fontWeight = FontWeight.Bold)
                }
            }
            if (sourceUrlError) {
                Text(
                    text = tr(
                        "That does not look like a list URL — type the full https:// address of a domain list.",
                        "این شبیه آدرس فهرست نیست — آدرس کامل https:// یک فهرست دامنه را بنویسید."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonPrimary
                )
            }

            // #61 (batch 5): the TOTAL number of filtered domains in
            // the merged list, and a search across the whole merged
            // list (every repository's domains together).
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = tr(
                    "Total filtered domains: $blocklistDomainCount",
                    "مجموع دامنه‌های فیلترشده: $blocklistDomainCount"
                ),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = ObsidianTextPrimary,
                modifier = Modifier.testTag("blocklist_total_domains_count")
            )
            var blocklistSearchQuery by remember { mutableStateOf("") }
            var blocklistSearchResults by remember { mutableStateOf<List<String>>(emptyList()) }
            var blocklistSearchDone by remember { mutableStateOf(false) }
            LaunchedEffect(blocklistSearchQuery) {
                val query = blocklistSearchQuery.trim()
                if (query.length < 2) {
                    blocklistSearchResults = emptyList()
                    blocklistSearchDone = false
                } else {
                    // Small debounce: the merged list is ~224k lines;
                    // the search itself runs off the main thread in
                    // the supplied callback.
                    kotlinx.coroutines.delay(300)
                    blocklistSearchResults = onSearchBlocklistDomains(query)
                    blocklistSearchDone = true
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = blocklistSearchQuery,
                onValueChange = { blocklistSearchQuery = it },
                placeholder = {
                    Text(
                        tr("Search all filtered domains…", "جستجو در همه دامنه‌های فیلترشده…"),
                        color = ObsidianTextSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = ObsidianTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CrimsonPrimary,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedTextColor = ObsidianTextPrimary,
                    unfocusedTextColor = ObsidianTextPrimary,
                    cursorColor = CrimsonPrimary,
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("blocklist_search_input")
            )
            if (blocklistSearchDone) {
                if (blocklistSearchResults.isEmpty()) {
                    Text(
                        text = tr(
                            "No matching domain in the filtered list.",
                            "دامنه‌ای مطابق جستجو در فهرست فیلترشده نیست."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianTextSecondary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .padding(top = 6.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("blocklist_search_results")
                    ) {
                        blocklistSearchResults.forEach { domain ->
                            Text(
                                text = domain,
                                style = MaterialTheme.typography.bodySmall,
                                color = ObsidianTextPrimary,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // #38 (batch 2): the user's own additions to the list. They
            // are merged into the on-disk index immediately, survive
            // updates, and can be removed again here.
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = tr("Sites you added yourself", "سایت‌هایی که خودتان اضافه کردید"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = ObsidianTextPrimary
            )
            if (userBlocklistDomains.isEmpty()) {
                Text(
                    text = tr(
                        "None yet. Add any site below and it will be blocked like the downloaded list.",
                        "هنوز هیچی نیست. هر سایتی را پایین اضافه کنید، مثل فهرست دانلودشده مسدود می‌شود."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianTextSecondary
                )
            } else {
                userBlocklistDomains.sorted().forEach { domain ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = domain,
                                style = MaterialTheme.typography.bodySmall,
                                color = ObsidianTextPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            IconButton(
                                // #94: removing a user-added site waits
                                // out that site's own 15-minute gate.
                                onClick = { onAttemptRemoveUserDomain(domain) },
                                modifier = Modifier.testTag("user_blocklist_remove_$domain")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = tr("Remove", "حذف"),
                                    tint = CrimsonPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        RuleGateNotice(
                            state = DelayedDisableGate.ruleState(
                                ruleGateRequests[ruleGateKeyForSite(domain)] ?: 0L,
                                gateNowMs
                            ),
                            onCancel = { onCancelRuleGate(ruleGateKeyForSite(domain)) },
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
            }

            var newUserDomain by remember { mutableStateOf("") }
            var userDomainError by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newUserDomain,
                    onValueChange = {
                        newUserDomain = it
                        userDomainError = false
                    },
                    placeholder = {
                        Text(
                            tr("example.com", "example.com"),
                            color = ObsidianTextSecondary
                        )
                    },
                    singleLine = true,
                    isError = userDomainError,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = ObsidianTextPrimary,
                        unfocusedTextColor = ObsidianTextPrimary,
                        cursorColor = CrimsonPrimary,
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("user_blocklist_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val normalized = AdultBlocklistParser.normalizeDomain(newUserDomain)
                        if (normalized == null) {
                            userDomainError = true
                        } else {
                            onAddUserBlocklistDomain(normalized)
                            newUserDomain = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("user_blocklist_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("Add", "افزودن"), fontWeight = FontWeight.Bold)
                }
            }
            if (userDomainError) {
                Text(
                    text = tr(
                        "That does not look like a domain — type something like example.com.",
                        "این شبیه دامنه نیست — چیزی مثل example.com بنویسید."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonPrimary
                )
            }
        }
    }
}

/**
 * The Block Log itself (#14): a back row over the incident history, whose
 * rows carry the block screenshots and open full per-record details.
 */
@Composable
fun BlockLogView(
    incidents: List<BlockIncident>,
    streakDays: Int,
    appLimits: List<AppUsageLimit>,
    preferences: ShieldPreferences?,
    usageRefreshTrigger: Long,
    onBack: () -> Unit,
    onDeleteIncidents: (List<BlockIncident>) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("block_log_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = ObsidianTextPrimary
                )
            }
            Text(
                text = tr("Block Log", "گزارش مسدودی‌ها"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ObsidianTextPrimary
            )
        }
        IncidentHistoryScreen(
            incidents = incidents,
            streakDays = streakDays,
            appLimits = appLimits,
            preferences = preferences,
            usageRefreshTrigger = usageRefreshTrigger,
            onClearHistory = onClearHistory,
            onDeleteIncidents = onDeleteIncidents,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * One row of the Custom Blacklist (#15): the regular keyword card wrapped
 * in a swipe-to-dismiss shell. Swiping the row left or right deletes the rule
 * (red delete background is revealed behind the card). While multi-select
 * mode is active the swipe gesture is disabled so taps and long-presses
 * drive selection instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomKeywordRow(
    keyword: BlockedKeyword,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onRowClick: () -> Unit,
    onRowLongClick: () -> Unit,
    // #94 (batch 8): this item's own disable/delete gate state.
    gateState: DelayedDisableGate.State = DelayedDisableGate.State.Idle,
    onCancelGate: () -> Unit = {}
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value -> value != SwipeToDismissBoxValue.Settled }
    )

    // The dismiss only "settles" visually here; the actual removal happens
    // through onDelete, which takes the row out of the list entirely.
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            onDelete()
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
    SwipeToDismissBox(
        state = dismissState,
        // #94: swipe-delete only inside the item's open window; the
        // delete button starts the 15-minute wait otherwise.
        enableDismissFromStartToEnd = !isSelectionMode &&
            gateState is DelayedDisableGate.State.WindowOpen,
        enableDismissFromEndToStart = !isSelectionMode &&
            gateState is DelayedDisableGate.State.WindowOpen,
        modifier = Modifier.testTag("custom_keyword_row_${keyword.id}"),
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CrimsonPrimary)
                    .padding(horizontal = 20.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = ObsidianTextPrimary,
                    modifier = Modifier.align(Alignment.CenterStart)
                )
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = ObsidianTextPrimary,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }
    ) {
        KeywordItemCard(
            keyword = keyword,
            onToggle = onToggle,
            onDelete = onDelete,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            onRowClick = onRowClick,
            onRowLongClick = onRowLongClick
        )
    }
    RuleGateNotice(
        state = gateState,
        onCancel = onCancelGate,
        modifier = Modifier.padding(top = 6.dp)
    )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeywordItemCard(
    keyword: BlockedKeyword,
    onToggle: () -> Unit,
    onDelete: (() -> Unit)?,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onRowClick: (() -> Unit)? = null,
    onRowLongClick: (() -> Unit)? = null
) {
    val isDomain = keyword.category == BlockedCategory.ADULT_DOMAIN ||
            keyword.category == BlockedCategory.CUSTOM_DOMAIN

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onRowClick != null || onRowLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = { onRowClick?.invoke() },
                        onLongClick = { onRowLongClick?.invoke() }
                    )
                } else Modifier
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) CrimsonPrimary.copy(alpha = 0.18f) else ObsidianSurface
        ),
        shape = RoundedCornerShape(12.dp),
        border = if (isSelected) {
            androidx.compose.foundation.BorderStroke(2.dp, CrimsonPrimary)
        } else {
            androidx.compose.foundation.BorderStroke(1.dp, ObsidianBorder)
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onRowClick?.invoke() },
                        colors = CheckboxDefaults.colors(
                            checkedColor = CrimsonPrimary,
                            uncheckedColor = ObsidianTextSecondary,
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier.testTag("keyword_select_checkbox_${keyword.id}")
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isDomain) ObsidianElevated
                            else CrimsonPrimary.copy(alpha = 0.15f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDomain) Icons.Default.Language else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (isDomain) Color(0xFF94A3B8) else CrimsonPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = keyword.text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (keyword.isEnabled) ObsidianTextPrimary else ObsidianTextSecondary
                    )
                    Text(
                        text = when (keyword.category) {
                            BlockedCategory.ADULT_EXPLICIT -> "Adult Word"
                            BlockedCategory.ADULT_DOMAIN -> "Adult Domain"
                            BlockedCategory.CUSTOM_KEYWORD -> "Custom Word"
                            BlockedCategory.CUSTOM_DOMAIN -> "Custom Domain"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ObsidianTextSecondary
                    )
                }
            }

            // In selection mode the per-item actions step aside: the toolbar
            // owns deletion and row taps toggle selection (#15).
            if (!isSelectionMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = CrimsonPrimary.copy(alpha = 0.8f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Switch(
                        checked = keyword.isEnabled,
                        onCheckedChange = { onToggle() },
                        modifier = Modifier.testTag("toggle_${keyword.id}"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = CrimsonPrimary,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = ObsidianBorder
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun AddCustomRuleDialog(
    onDismiss: () -> Unit,
    onAdd: (text: String, isDomain: Boolean) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var isDomain by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = "Add Block Rules (Single or Multi-Word)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ObsidianTextPrimary
            )
        },
        text = {
            val detectedWordsCount = remember(inputText) {
                inputText.split(Regex("[,\\n\\r]+"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .size
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Add single or multiple words in English or Persian (فارسی). Separate multiple words by comma (,) or newlines:",
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianTextSecondary
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = inputText,
                    onValueChange = {
                        inputText = it
                        errorMessage = null
                    },
                    label = { Text(if (isDomain) "Website Domains" else "Words / Phrases") },
                    placeholder = {
                        Text(
                            if (isDomain) "e.g. badsite.com, adultpage.net"
                            else "e.g. trigger1, trigger2, پورن, سکسی"
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    isError = errorMessage != null,
                    supportingText = {
                        if (errorMessage != null) {
                            Text(errorMessage ?: "", color = CrimsonPrimary)
                        } else if (detectedWordsCount > 0) {
                            Text(
                                "$detectedWordsCount item(s) will be added",
                                color = EmeraldShield
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_rule_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = ObsidianCard,
                        focusedTextColor = ObsidianTextPrimary,
                        unfocusedTextColor = ObsidianTextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Rule Type Radio Buttons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = !isDomain,
                        onClick = { isDomain = false },
                        colors = RadioButtonDefaults.colors(selectedColor = CrimsonPrimary)
                    )
                    Text(
                        text = "Keywords / Phrases",
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianTextPrimary,
                        modifier = Modifier.padding(start = 4.dp, end = 12.dp)
                    )

                    RadioButton(
                        selected = isDomain,
                        onClick = { isDomain = true },
                        colors = RadioButtonDefaults.colors(selectedColor = CrimsonPrimary)
                    )
                    Text(
                        text = "Website Domains",
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianTextPrimary,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = inputText.trim()
                    if (trimmed.isEmpty()) {
                        errorMessage = "Please enter one or more words or domains"
                        return@Button
                    }
                    onAdd(trimmed, isDomain)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CrimsonPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("save_custom_rule_button")
            ) {
                Text(text = "Add to Blocklist", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel", color = ObsidianTextSecondary)
            }
        }
    )
}
