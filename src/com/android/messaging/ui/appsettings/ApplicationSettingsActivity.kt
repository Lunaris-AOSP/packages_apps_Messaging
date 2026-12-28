/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.appsettings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringResource
import com.android.messaging.R
import com.android.messaging.datamodel.action.AutoDeleteOtpAction
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.LicenseActivity
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.common.DefaultSmsPrompt
import com.android.messaging.ui.common.GroupRow
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.SectionLabel
import com.android.messaging.ui.common.SymbolBadge
import com.android.messaging.util.BuglePrefs
import com.android.messaging.util.PhoneUtils

class ApplicationSettingsActivity : BaseBugleActivity() {
    private val snackbar = SnackbarHostState()
    private val defaultSmsPrompt = DefaultSmsPrompt(this, snackbar)
    private var isDefaultSmsApp by mutableStateOf(true)
    private var defaultSmsApp by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        val topLevel = intent.getBooleanExtra(UIIntents.UI_INTENT_EXTRA_TOP_LEVEL_SETTINGS, false)
        val title =
            if (topLevel) R.string.settings_activity_title
            else R.string.general_settings_activity_title
        setScreen {
            SettingsScreen(getString(title), ::finish, snackbar) { Content(topLevel) }
        }
    }

    override fun onResume() {
        super.onResume()
        isDefaultSmsApp = PhoneUtils.getDefault().isDefaultSmsApp
        val label = PhoneUtils.getDefault().defaultSmsAppLabel
        defaultSmsApp =
            if (label.isNullOrEmpty() && isDefaultSmsApp) getString(R.string.app_name)
            else label.orEmpty()
    }

    @Composable
    private fun Content(topLevel: Boolean) {
        val prefs = BuglePrefs.getApplicationPrefs()
        SectionLabel(stringResource(R.string.general_settings_title))
        GroupRow(
            title = stringResource(R.string.sms_enabled_pref_title),
            summary = defaultSmsApp,
            first = true,
            last = false,
            onClick = if (isDefaultSmsApp) null else ({ defaultSmsPrompt.request() }),
            leading = { SymbolBadge(MessagingSymbol.Chat) },
        )
        GroupRow(
            title = stringResource(R.string.notifications_pref_title),
            first = false,
            last = false,
            onClick = {
                startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                )
            },
            leading = { SymbolBadge(MessagingSymbol.Bell) },
        )
        GroupRow(
            title = stringResource(R.string.bubble_settings_pref_title),
            summary = stringResource(R.string.bubble_settings_pref_summary),
            first = false,
            last = false,
            onClick = {
                startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                )
            },
            leading = { SymbolBadge(MessagingSymbol.Bubbles) },
        )
        BooleanPreference(
            rememberBooleanPreference(
                prefs,
                stringResource(R.string.send_sound_pref_key),
                booleanResource(R.bool.send_sound_pref_default),
            ),
            stringResource(R.string.send_sound_pref_title),
            MessagingSymbol.Sound,
            first = false,
            last = false,
        )
        val autoDeleteOtps =
            rememberBooleanPreference(
                prefs,
                stringResource(R.string.auto_delete_otps_key),
                booleanResource(R.bool.auto_delete_otps_default),
            )
        BooleanPreference(
            autoDeleteOtps.first to
                { enabled ->
                    autoDeleteOtps.second(enabled)
                    if (enabled) AutoDeleteOtpAction.cleanupNow()
                },
            stringResource(R.string.auto_delete_otps_pref_title),
            MessagingSymbol.Timer,
            first = false,
            last = false,
            summary = stringResource(R.string.auto_delete_otps_pref_summary),
        )
        BooleanPreference(
            rememberBooleanPreference(
                prefs,
                stringResource(R.string.pinch_zoom_pref_key),
                booleanResource(R.bool.pinch_zoom_pref_default),
            ),
            stringResource(R.string.pinch_zoom_pref_title),
            MessagingSymbol.TextSize,
            first = false,
            last = false,
            summary = stringResource(R.string.pinch_zoom_pref_summary),
        )
        BooleanPreference(
            rememberBooleanPreference(
                prefs,
                stringResource(R.string.fast_photo_send_pref_key),
                booleanResource(R.bool.fast_photo_send_pref_default),
            ),
            stringResource(R.string.fast_photo_send_pref_title),
            MessagingSymbol.FastPhoto,
            first = false,
            last = false,
            summary = stringResource(R.string.fast_photo_send_pref_summary),
        )
        BooleanPreference(
            rememberBooleanPreference(
                prefs,
                stringResource(R.string.swipe_right_deletes_conversation_key),
                booleanResource(R.bool.swipe_right_deletes_conversation_default),
            ),
            stringResource(R.string.swipe_to_delete_conversation_pref_title),
            MessagingSymbol.Delete,
            first = false,
            last = true,
            summary = stringResource(R.string.swipe_to_delete_conversation_pref_summary),
        )
        SectionLabel(stringResource(R.string.advanced_category_pref_title))
        if (topLevel) {
            GroupRow(
                title = stringResource(R.string.advanced_settings_activity_title),
                first = true,
                last = false,
                onClick = { startActivity(UIIntents.get().getAdvancedSettingsIntent(this)) },
                leading = { SymbolBadge(MessagingSymbol.Sim) },
            )
        }
        GroupRow(
            title = stringResource(R.string.menu_license),
            first = !topLevel,
            last = true,
            onClick = { startActivity(Intent(this, LicenseActivity::class.java)) },
            leading = { SymbolBadge(MessagingSymbol.Document) },
        )
    }
}
