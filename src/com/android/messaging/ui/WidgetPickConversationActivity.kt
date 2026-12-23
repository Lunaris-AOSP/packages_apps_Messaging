/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import com.android.messaging.Factory
import com.android.messaging.R
import com.android.messaging.ui.conversationlist.ConversationListController
import com.android.messaging.ui.conversationlist.PickConversationScreen
import com.android.messaging.widget.WidgetConversationProvider

class WidgetPickConversationActivity : BaseBugleActivity() {
    private var conversations: ConversationListController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val widgetId =
            intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID,
            )
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) finish()
        if (isFinishing) return

        val controller = ConversationListController(this, archived = false)
        conversations = controller
        setScreen {
            PickConversationScreen(
                getString(R.string.share_intent_activity_label),
                controller,
                onBack = ::finish,
                onPick = { pick(widgetId, it.conversationId) },
                onNewConversation = null,
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        conversations?.close()
    }

    private fun pick(widgetId: Int, conversationId: String) {
        Factory.get().widgetPrefs.putString(keyOf(widgetId), conversationId)
        WidgetConversationProvider.rebuildWidget(this, widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }

    companion object {
        private fun keyOf(widgetId: Int) = UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID + widgetId

        @JvmStatic
        fun getConversationIdPref(widgetId: Int): String? =
            Factory.get().widgetPrefs.getString(keyOf(widgetId), null)

        @JvmStatic
        fun deleteConversationIdPref(widgetId: Int) =
            Factory.get().widgetPrefs.remove(keyOf(widgetId))
    }
}
