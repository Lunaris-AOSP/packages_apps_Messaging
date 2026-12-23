/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.common

import android.content.Context
import android.graphics.Color as PlatformColor
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.theme.MessagingTheme
import com.android.messaging.util.AccessibilityUtil

object ExpressiveDialogs {
    @JvmStatic
    fun showAddContact(context: Context, avatarUri: Uri?, destination: String) {
        show(context) { dialog ->
            Avatar(avatarUri, size = 72.dp)
            Text(
                stringResource(R.string.add_contact_confirmation_dialog_title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
                textAlign = TextAlign.Center,
            )
            val spoken =
                AccessibilityUtil.getVocalizedPhoneNumber(
                    LocalContext.current.resources,
                    destination,
                )
            Text(
                destination,
                Modifier.semantics { contentDescription = spoken },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(dialog::dismiss) { Text(stringResource(android.R.string.cancel)) }
                Button(
                    onClick = {
                        dialog.dismiss()
                        UIIntents.get().launchAddContactActivity(context, destination)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.add_contact_confirmation))
                }
            }
        }
    }

    @JvmStatic
    fun showBlocking(context: Context, message: Int, button: Int, onAcknowledged: Runnable) {
        show(context, cancelable = false) {
            Emblem(MessagingSymbol.Block, Modifier.size(72.dp))
            Text(
                stringResource(message),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onAcknowledged::run,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(button))
            }
        }
    }

    private fun show(
        context: Context,
        cancelable: Boolean = true,
        content: @Composable ColumnScope.(ComponentDialog) -> Unit,
    ) {
        val dialog = ComponentDialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(cancelable)
        dialog.setContentView(
            ComposeView(dialog.context).apply {
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                )
                setContent {
                    MessagingTheme {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column(
                                Modifier.fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                content(dialog)
                            }
                        }
                    }
                }
            }
        )
        val metrics = context.resources.displayMetrics
        val width =
            minOf(
                metrics.widthPixels - (48 * metrics.density).toInt(),
                (560 * metrics.density).toInt(),
            )
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(PlatformColor.TRANSPARENT))
            setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }
}
