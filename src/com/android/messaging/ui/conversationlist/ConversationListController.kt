/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversationlist

import android.database.Cursor
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.loader.app.LoaderManager
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.data.ConversationListData
import com.android.messaging.datamodel.data.ConversationListData.ConversationListDataListener
import com.android.messaging.datamodel.data.ConversationListItemData
import com.android.messaging.ui.common.CursorList
import com.android.messaging.ui.common.LoaderScope

class ConversationListController(
    activity: ComponentActivity,
    private val archived: Boolean,
) : ConversationListDataListener {
    var conversations by mutableStateOf<CursorList<ConversationListItemData>?>(null)
        private set

    var syncing by mutableStateOf(false)
        private set

    var hasBlocked by mutableStateOf(false)
        private set

    var hasUnread by mutableStateOf(false)
        private set

    val selection = mutableStateMapOf<String, ConversationListItemData>()

    private var cursor: Cursor? = null
    private val loaders = LoaderScope(activity)
    private val binding = BindingBase.createBinding<ConversationListData>(this)

    init {
        binding.bind(DataModel.get().createConversationListData(activity, this, archived))
        binding.data.init(LoaderManager.getInstance(loaders), binding)
    }

    override fun onConversationListCursorUpdated(data: ConversationListData, cursor: Cursor?) {
        this.cursor = cursor
        refresh()
        syncing = !data.hasFirstSyncCompleted
    }

    fun refresh() {
        val rows = cursor?.takeUnless { it.isClosed } ?: return
        conversations = CursorList(rows) { ConversationListItemData().apply { bind(it) } }
        hasUnread = !archived && hasUnreadRows(rows)
    }

    private fun hasUnreadRows(rows: Cursor): Boolean {
        val readIndex = rows.getColumnIndex("read")
        val draftIndex = rows.getColumnIndex("show_draft")
        if (readIndex < 0) return false
        val savedPosition = rows.position
        var found = false
        if (rows.moveToFirst()) {
            do {
                val isDraft = draftIndex >= 0 && rows.getInt(draftIndex) == 1
                if (!isDraft && rows.getInt(readIndex) == 0) {
                    found = true
                    break
                }
            } while (rows.moveToNext())
        }
        rows.moveToPosition(savedPosition)
        return found
    }

    override fun setBlockedParticipantsAvailable(blockedAvailable: Boolean) {
        hasBlocked = blockedAvailable
    }

    fun isBlocked(destination: String?) = destination in binding.data.blockedParticipants

    fun setNewestVisible(visible: Boolean) {
        if (binding.isBound) binding.data.setScrolledToNewestConversation(visible)
    }

    fun toggleSelection(item: ConversationListItemData) {
        if (selection.remove(item.conversationId) == null) selection[item.conversationId] = item
    }

    fun close() {
        binding.unbind()
        loaders.clear()
    }
}
