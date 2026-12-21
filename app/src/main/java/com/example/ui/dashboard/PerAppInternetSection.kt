package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.ShieldPreferences
import com.example.ui.i18n.AppStrings.tr
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTextPrimary
import com.example.ui.theme.ObsidianTextSecondary
import com.example.util.AppPackageResolver
import com.example.util.DataUsageBudget
import com.example.util.PerAppInternetRule
import com.example.util.ResolvedAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// #69 (batch 6): extracted from DashboardScreen so the Per-App
// Internet Access section can live on its own navigation-drawer page
// instead of inside the dashboard's data dropdown.

/**
 * #63 (batch 5): the Per-App Internet Access card. Rules are edited
 * here and enforced by usafe's own VPN firewall (see PerAppFirewall)
 * — but ONLY while the Block VPN guard is on: with the guard off the
 * card is inactive and the firewall does not run. The global daily
 * cap (#43/#46) always takes precedence over these per-app limits.
 */
@Composable
fun PerAppInternetCard(
    preferences: ShieldPreferences,
    vpnGuardEnabled: Boolean
) {
    val rules by preferences.perAppInternetRules.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (vpnGuardEnabled) EmeraldShield.copy(alpha = 0.55f) else ObsidianBorder
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.WifiOff,
                    contentDescription = null,
                    tint = if (vpnGuardEnabled) EmeraldShield else ObsidianTextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = tr("Per-App Internet Access", "دسترسی اینترنت برنامه‌ها"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ObsidianTextPrimary
                    )
                    Text(
                        text = tr(
                            "Block an app on Wi-Fi or mobile data, or give it a daily cap.",
                            "اینترنت یک برنامه را روی وای‌فای یا داده موبایل ببندید، یا برایش سقف روزانه بگذارید."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianTextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (!vpnGuardEnabled) {
                Text(
                    text = tr(
                        "Inactive — this section works only while Block VPN Setup (above) is ON.",
                        "غیرفعال است — این بخش فقط وقتی کار می‌کند که «مسدود کردن تنظیم VPN» (بالا) روشن باشد."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning
                )
            } else {
                Text(
                    text = tr(
                        "The overall daily cap always wins over per-app limits.",
                        "سقف کلی روزانه همیشه بر محدودیت‌های تک‌برنامه‌ای اولویت دارد."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianTextSecondary
                )
            }
            rules.forEach { rule ->
                PerAppRuleRow(
                    rule = rule,
                    enabled = vpnGuardEnabled,
                    onChange = { updated ->
                        preferences.setPerAppInternetRules(
                            rules.map { if (it.packageName == rule.packageName) updated else it }
                        )
                    },
                    onRemove = {
                        preferences.setPerAppInternetRules(rules - rule)
                    }
                )
            }
            if (rules.isEmpty()) {
                Text(
                    text = tr(
                        "No apps added yet.",
                        "هنوز برنامه‌ای اضافه نشده است."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianTextSecondary,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { showPicker = true },
                enabled = vpnGuardEnabled,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("per_app_add_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("Add app", "افزودن برنامه"), fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showPicker) {
        PerAppPickerDialog(
            existingPackages = rules.map { it.packageName }.toSet(),
            onPick = { info ->
                preferences.setPerAppInternetRules(
                    rules + PerAppInternetRule(
                        packageName = info.packageName,
                        blockOnWifi = true,
                        blockOnMobile = true
                    )
                )
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

/** #63: one app's rule row — name, Wi-Fi / mobile block switches, a
 *  daily-cap slider (same 50 MB–20 GB scale as the global caps),
 *  and remove. */
@Composable
private fun PerAppRuleRow(
    rule: PerAppInternetRule,
    enabled: Boolean,
    onChange: (PerAppInternetRule) -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val appLabel = remember(rule.packageName) {
        try {
            val pm = context.packageManager
            pm.getApplicationInfo(rule.packageName, 0).loadLabel(pm).toString()
        } catch (_: Exception) {
            rule.packageName
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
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
                    text = appLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ObsidianTextPrimary
                )
                Text(
                    text = rule.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianTextSecondary
                )
            }
            IconButton(
                onClick = onRemove,
                enabled = enabled,
                modifier = Modifier.testTag("per_app_remove_${rule.packageName}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = tr("Remove", "حذف"),
                    tint = CrimsonPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tr("Block on Wi-Fi", "مسدود روی وای‌فای"),
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianTextPrimary
            )
            Switch(
                checked = rule.blockOnWifi,
                onCheckedChange = { onChange(rule.copy(blockOnWifi = it)) },
                enabled = enabled,
                modifier = Modifier.testTag("per_app_block_wifi_${rule.packageName}"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = EmeraldShield
                )
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tr("Block on mobile data", "مسدود روی داده موبایل"),
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianTextPrimary
            )
            Switch(
                checked = rule.blockOnMobile,
                onCheckedChange = { onChange(rule.copy(blockOnMobile = it)) },
                enabled = enabled,
                modifier = Modifier.testTag("per_app_block_mobile_${rule.packageName}"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = EmeraldShield
                )
            )
        }
        val capStops = DataUsageBudget.SLIDER_CAPS_MB
        var capIndex by remember(rule.packageName, rule.dailyCapMb) {
            mutableStateOf(DataUsageBudget.sliderIndexFor(rule.dailyCapMb).toFloat())
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tr("Daily cap", "سقف روزانه"),
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianTextPrimary
            )
            Text(
                text = if (rule.dailyCapMb <= 0) {
                    tr("No cap", "بدون سقف")
                } else {
                    DataUsageBudget.formatBytes(DataUsageBudget.mbToBytes(rule.dailyCapMb))
                },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (rule.dailyCapMb > 0) EmeraldShield else ObsidianTextSecondary,
                modifier = Modifier.testTag("per_app_cap_label_${rule.packageName}")
            )
        }
        Slider(
            value = capIndex,
            onValueChange = { capIndex = it },
            onValueChangeFinished = {
                onChange(
                    rule.copy(
                        dailyCapMb = DataUsageBudget.capForSliderIndex(capIndex.roundToInt())
                    )
                )
            },
            valueRange = 0f..(capStops.size - 1).toFloat(),
            steps = capStops.size - 2,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = EmeraldShield,
                activeTrackColor = EmeraldShield
            ),
            modifier = Modifier.testTag("per_app_cap_slider_${rule.packageName}")
        )
    }
}

/** #63: pick an installed app to add a rule for. */
@Composable
private fun PerAppPickerDialog(
    existingPackages: Set<String>,
    onPick: (ResolvedAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var installedApps by remember { mutableStateOf<List<ResolvedAppInfo>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            AppPackageResolver.queryInstalledApps(context)
        }
    }
    val visible = installedApps
        .filter { it.isInstalled && it.packageName != context.packageName }
        .filter { it.packageName !in existingPackages }
        .filter {
            query.isBlank() ||
                it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
        .sortedBy { it.appName.lowercase() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = tr("Add app", "افزودن برنامه"),
                color = ObsidianTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            tr("Search apps…", "جستجوی برنامه‌ها…"),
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
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    visible.take(80).forEach { info ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(info) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = info.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ObsidianTextPrimary
                                )
                                Text(
                                    text = info.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ObsidianTextSecondary
                                )
                            }
                        }
                    }
                    if (visible.isEmpty()) {
                        Text(
                            text = tr(
                                "No apps to add.",
                                "برنامه‌ای برای افزودن نیست."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = ObsidianTextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cancel", "لغو"), color = CrimsonPrimary)
            }
        },
        containerColor = ObsidianCard
    )
}

