/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui

import android.content.ContentValues
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Telephony.Sms
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.messaging.R
import com.android.messaging.datamodel.BugleNotifications
import com.android.messaging.datamodel.action.ReceiveSmsMessageAction
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.theme.MessagingTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ClassZeroActivity : ComponentActivity() {
    private val messages = mutableStateListOf<ContentValues>()

    private var autoSaveAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!enqueue(intent)) return
        autoSaveAt =
            savedInstanceState?.getLong(KEY_AUTO_SAVE_AT)
                ?: (SystemClock.uptimeMillis() + AUTO_SAVE_MILLIS)
        setContent {
            MessagingTheme {
                val message = messages.firstOrNull() ?: return@MessagingTheme
                AlertDialog(
                    onDismissRequest = {},
                    icon = { Symbol(MessagingSymbol.Chat) },
                    title = { Text(getString(R.string.class_0_message_activity)) },
                    text = { Text(message.getAsString(Sms.BODY)) },
                    confirmButton = {
                        Button({
                            save(message, read = true)
                            showNext()
                        }) {
                            Text(getString(R.string.save))
                        }
                    },
                    dismissButton = {
                        TextButton(::showNext) { Text(getString(android.R.string.cancel)) }
                    },
                )
            }
        }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { autoSave() } }
    }

    private suspend fun autoSave() {
        while (messages.isNotEmpty()) {
            val remaining = autoSaveAt - SystemClock.uptimeMillis()
            if (remaining > 0) {
                delay(remaining)
            } else {
                save(messages.first(), read = false)
                showNext()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        enqueue(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_AUTO_SAVE_AT, autoSaveAt)
    }

    private fun enqueue(intent: Intent): Boolean {
        val message =
            intent.getParcelableExtra(
                UIIntents.UI_INTENT_EXTRA_MESSAGE_VALUES,
                ContentValues::class.java,
            )
        if (message?.getAsString(Sms.BODY).isNullOrEmpty()) {
            if (messages.isEmpty()) finish()
            return false
        }
        messages += message!!
        BugleNotifications.playClassZeroNotification()
        return true
    }

    private fun showNext() {
        messages.removeAt(0)
        autoSaveAt = SystemClock.uptimeMillis() + AUTO_SAVE_MILLIS
        if (messages.isEmpty()) finish()
    }

    private fun save(message: ContentValues, read: Boolean) {
        message.put(Sms.Inbox.READ, if (read) 1 else 0)
        ReceiveSmsMessageAction(message).start()
    }

    private companion object {
        const val AUTO_SAVE_MILLIS = 5 * 60 * 1000L
        const val KEY_AUTO_SAVE_AT = "timer_fire"
    }
}
