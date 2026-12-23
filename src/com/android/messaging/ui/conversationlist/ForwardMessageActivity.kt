/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversationlist

import android.os.Bundle
import com.android.messaging.R
import com.android.messaging.datamodel.data.MessageData
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.UIIntents

class ForwardMessageActivity : BaseBugleActivity() {
    private var conversations: ConversationListController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        val draft =
            intent.getParcelableExtra(
                UIIntents.UI_INTENT_EXTRA_DRAFT_DATA,
                MessageData::class.java,
            )
        val controller = ConversationListController(this, archived = false)
        conversations = controller
        setScreen {
            PickConversationScreen(
                getString(R.string.forward_message_activity_title),
                controller,
                onBack = ::finish,
                onPick = {
                    UIIntents.get().launchConversationActivity(this, it.conversationId, draft)
                },
                onNewConversation = {
                    UIIntents.get().launchCreateNewConversationActivity(this, draft)
                },
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        conversations?.close()
    }
}
