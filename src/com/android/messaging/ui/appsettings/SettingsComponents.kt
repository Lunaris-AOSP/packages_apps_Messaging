/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.appsettings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.android.messaging.ui.common.ExpressiveScreen
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.SwitchRow
import com.android.messaging.util.BuglePrefs

@Composable
fun SettingsScreen(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState? = null,
    content: @Composable () -> Unit,
) {
    ExpressiveScreen(title, onBack, snackbar = snackbar) { padding ->
        val direction = LocalLayoutDirection.current
        Box(
            Modifier.fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = MaxContentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = padding.calculateBottomPadding() + 24.dp,
                    )
            ) {
                content()
            }
        }
    }
}

@Composable
fun rememberBooleanPreference(
    prefs: BuglePrefs,
    key: String,
    default: Boolean,
): Pair<Boolean, (Boolean) -> Unit> {
    var value by remember(prefs, key) { mutableStateOf(prefs.getBoolean(key, default)) }
    return value to
        {
            value = it
            prefs.putBoolean(key, it)
        }
}

@Composable
fun BooleanPreference(
    preference: Pair<Boolean, (Boolean) -> Unit>,
    title: String,
    symbol: MessagingSymbol,
    first: Boolean,
    last: Boolean,
    summary: String? = null,
    enabled: Boolean = true,
) = SwitchRow(title, preference.first, preference.second, symbol, first, last, summary, enabled)
