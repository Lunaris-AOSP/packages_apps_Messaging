/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.messaging.Factory
import com.android.messaging.R
import com.android.messaging.ui.common.Emblem
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.theme.MessagingTheme
import com.android.messaging.util.OsUtil

class PermissionCheckActivity : ComponentActivity() {
    private var requestedAt = 0L

    private var needsSettings by mutableStateOf(false)

    private val permissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (
                !redirectIfGranted() &&
                    SystemClock.elapsedRealtime() - requestedAt < AUTOMATED_RESULT_THRESHOLD_MILLIS
            ) {
                needsSettings = true
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (redirectIfGranted()) return
        setContent { MessagingTheme { Content() } }
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing) redirectIfGranted()
    }

    private fun request() {
        requestedAt = SystemClock.elapsedRealtime()
        permissions.launch(OsUtil.getMissingRequiredPermissions())
    }

    private fun redirectIfGranted(): Boolean {
        if (!OsUtil.hasRequiredPermissions()) return false
        if (!isFinishing) {
            Factory.get().onRequiredPermissionsAcquired()
            UIIntents.get().launchConversationListActivity(this)
            finish()
        }
        return true
    }

    @Composable
    private fun Content() {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.safeDrawingPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.weight(1f)
                        .widthIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                ) {
                    Emblem(MessagingSymbol.Chat, Modifier.size(144.dp))
                    Text(
                        getString(R.string.app_name),
                        style = MaterialTheme.typography.displaySmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        getString(R.string.required_permissions_promo),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    if (needsSettings) {
                        Text(
                            getString(R.string.enable_permission_procedure),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(::finish) { Text(getString(R.string.exit)) }
                    Spacer(Modifier.weight(1f))
                    Button(
                        if (needsSettings) ::openSettings else ::request,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(getString(if (needsSettings) R.string.settings else R.string.next))
                    }
                }
            }
        }
    }

    private fun openSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            )
        )
    }

    private companion object {
        const val AUTOMATED_RESULT_THRESHOLD_MILLIS = 250L
    }
}
