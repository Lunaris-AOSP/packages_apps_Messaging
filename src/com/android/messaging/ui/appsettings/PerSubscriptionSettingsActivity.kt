/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.appsettings

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.text.BidiFormatter
import androidx.core.text.TextDirectionHeuristicsCompat
import com.android.messaging.R
import com.android.messaging.datamodel.ParticipantRefresh
import com.android.messaging.datamodel.data.ParticipantData
import com.android.messaging.sms.MmsConfig
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.common.GroupRow
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.SectionLabel
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.SymbolBadge
import com.android.messaging.util.BuglePrefs
import com.android.messaging.util.PhoneUtils

class PerSubscriptionSettingsActivity : BaseBugleActivity() {
    private var isDefaultSmsApp by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        val subId =
            intent.getIntExtra(
                UIIntents.UI_INTENT_EXTRA_SUB_ID,
                ParticipantData.DEFAULT_SELF_SUB_ID,
            )
        val title =
            intent
                .getStringExtra(UIIntents.UI_INTENT_EXTRA_PER_SUBSCRIPTION_SETTING_TITLE)
                ?.takeIf { it.isNotEmpty() } ?: getString(R.string.advanced_settings_activity_title)
        setScreen { SettingsScreen(title, ::finish) { Content(subId) } }
    }

    override fun onResume() {
        super.onResume()
        isDefaultSmsApp = PhoneUtils.getDefault().isDefaultSmsApp
    }

    @Composable
    private fun Content(subId: Int) {
        val prefs = remember(subId) { BuglePrefs.getSubscriptionPrefs(subId) }
        val config = remember(subId) { MmsConfig.get(subId) }
        val autoRetrieve =
            rememberBooleanPreference(
                prefs,
                stringResource(R.string.auto_retrieve_mms_pref_key),
                booleanResource(R.bool.auto_retrieve_mms_pref_default),
            )

        SectionLabel(stringResource(R.string.mms_messaging_category_pref_title))
        if (config.groupMmsEnabled) GroupMessaging(prefs)
        PhoneNumber(prefs, subId, first = !config.groupMmsEnabled)
        BooleanPreference(
            autoRetrieve,
            stringResource(R.string.auto_retrieve_mms_pref_title),
            MessagingSymbol.Download,
            first = false,
            last = false,
            summary = stringResource(R.string.auto_retrieve_mms_pref_summary),
            enabled = isDefaultSmsApp,
        )
        BooleanPreference(
            rememberBooleanPreference(
                prefs,
                stringResource(R.string.auto_retrieve_mms_when_roaming_pref_key),
                booleanResource(R.bool.auto_retrieve_mms_when_roaming_pref_default),
            ),
            stringResource(R.string.auto_retrieve_mms_when_roaming_pref_title),
            MessagingSymbol.Sim,
            first = false,
            last = true,
            summary = stringResource(R.string.auto_retrieve_mms_when_roaming_pref_summary),
            enabled = isDefaultSmsApp && autoRetrieve.first,
        )
        if (config.smsDeliveryReportsEnabled) {
            SectionLabel(stringResource(R.string.advanced_category_pref_title))
            BooleanPreference(
                rememberBooleanPreference(
                    prefs,
                    stringResource(R.string.delivery_reports_pref_key),
                    booleanResource(R.bool.delivery_reports_pref_default),
                ),
                stringResource(R.string.delivery_reports_pref_title),
                MessagingSymbol.Delivered,
                first = true,
                last = true,
                summary = stringResource(R.string.delivery_reports_pref_summary),
                enabled = isDefaultSmsApp,
            )
        }
    }

    @Composable
    private fun GroupMessaging(prefs: BuglePrefs) {
        val (enabled, setEnabled) =
            rememberBooleanPreference(
                prefs,
                stringResource(R.string.group_mms_pref_key),
                booleanResource(R.bool.group_mms_pref_default),
            )
        var choosing by rememberSaveable { mutableStateOf(false) }
        val title = stringResource(R.string.group_mms_pref_title)
        GroupRow(
            title = title,
            summary =
                stringResource(
                    if (enabled) R.string.enable_group_mms else R.string.disable_group_mms
                ),
            first = true,
            last = false,
            enabled = isDefaultSmsApp,
            onClick = { choosing = true },
            leading = { SymbolBadge(MessagingSymbol.Group) },
        )
        if (!choosing) return
        AlertDialog(
            onDismissRequest = { choosing = false },
            icon = { Symbol(MessagingSymbol.Group) },
            title = { Text(title) },
            text = {
                Column(
                    Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    listOf(false, true).forEach { option ->
                        Choice(
                            stringResource(
                                if (option) R.string.enable_group_mms
                                else R.string.disable_group_mms
                            ),
                            selected = option == enabled,
                            first = !option,
                        ) {
                            setEnabled(option)
                            choosing = false
                        }
                    }
                }
            },
            confirmButton = {
                TextButton({ choosing = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    @Composable
    private fun Choice(label: String, selected: Boolean, first: Boolean, onClick: () -> Unit) {
        val colors = MaterialTheme.colorScheme
        val top = if (first) 22.dp else 6.dp
        val bottom = if (first) 6.dp else 22.dp
        Surface(
            shape = RoundedCornerShape(top, top, bottom, bottom),
            color = if (selected) colors.primaryContainer else colors.surfaceContainerHighest,
            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .selectable(selected, role = Role.RadioButton, onClick = onClick)
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                if (selected) Symbol(MessagingSymbol.Check)
            }
        }
    }

    @Composable
    private fun PhoneNumber(prefs: BuglePrefs, subId: Int, first: Boolean) {
        val key = stringResource(R.string.mms_phone_number_pref_key)
        val phone = remember(subId) { PhoneUtils.get(subId) }
        val simNumber = remember(subId) { phone.getCanonicalForSelf(false).orEmpty() }
        var number by remember(subId) { mutableStateOf(prefs.getString(key, "").orEmpty()) }
        var edited by rememberSaveable { mutableStateOf<String?>(null) }
        val title = stringResource(R.string.mms_phone_number_pref_title)
        val shown = number.ifEmpty { simNumber }
        GroupRow(
            title = title,
            summary =
                BidiFormatter.getInstance()
                    .unicodeWrap(
                        if (shown.isEmpty())
                            stringResource(R.string.unknown_phone_number_pref_display_value)
                        else phone.formatForDisplay(shown),
                        TextDirectionHeuristicsCompat.LTR,
                    ),
            first = first,
            last = false,
            onClick = { edited = number },
            leading = { SymbolBadge(MessagingSymbol.Call) },
        )
        val text = edited ?: return
        AlertDialog(
            onDismissRequest = { edited = null },
            icon = { Symbol(MessagingSymbol.Call) },
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    text,
                    { edited = it },
                    Modifier.fillMaxWidth(),
                    placeholder = { Text(simNumber) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val isDefault =
                            phone.getCanonicalBySystemLocale(text) ==
                                phone.getCanonicalBySystemLocale(simNumber)
                        number = if (isDefault) "" else text
                        if (number.isEmpty()) prefs.remove(key) else prefs.putString(key, number)
                        ParticipantRefresh.refreshSelfParticipants()
                        edited = null
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton({ edited = null }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}
