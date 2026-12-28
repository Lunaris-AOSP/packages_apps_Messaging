/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversationlist

import android.net.Uri
import android.os.Bundle
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.android.messaging.R
import com.android.messaging.datamodel.MessagingContentProvider
import com.android.messaging.datamodel.action.MarkAsReadAction
import com.android.messaging.datamodel.action.MarkConversationReadStatusAction
import com.android.messaging.datamodel.action.UpdateConversationArchiveStatusAction
import com.android.messaging.datamodel.action.UpdateConversationPinnedAction
import com.android.messaging.datamodel.action.UpdateDestinationBlockedAction
import com.android.messaging.datamodel.data.ConversationListItemData
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.common.DefaultSmsPrompt
import com.android.messaging.ui.common.ExpressiveDialogs
import com.android.messaging.util.UiUtils
import kotlinx.coroutines.launch
import org.lineageos.messaging.util.PrefsUtils

class ConversationListActivity : BaseBugleActivity(), ConversationListActions {
    private val snackbar = SnackbarHostState()
    private val defaultSmsPrompt = DefaultSmsPrompt(this, snackbar)
    private var inbox: ConversationListController? = null
    private var archive: ConversationListController? = null

    override var swipeRightDeletes by mutableStateOf(false)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        val inbox = ConversationListController(this, archived = false).also { inbox = it }
        val archive = ConversationListController(this, archived = true).also { archive = it }
        setScreen { ConversationListScreen(inbox, archive, snackbar, this) }
    }

    override fun onResume() {
        super.onResume()
        swipeRightDeletes = PrefsUtils.isSwipeRightToDeleteEnabled()
        inbox?.refresh()
        archive?.refresh()
    }

    override fun onPause() {
        super.onPause()
        inbox?.setNewestVisible(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        inbox?.close()
        archive?.close()
    }

    override fun open(item: ConversationListItemData) =
        UIIntents.get().launchConversationActivity(this, item.conversationId, null)

    override fun openConversation(conversationId: String, messagePosition: Int) {
        val intent = UIIntents.get().getIntentForConversationActivity(this, conversationId, null)
        if (messagePosition >= 0) {
            intent.putExtra(UIIntents.UI_INTENT_EXTRA_MESSAGE_POSITION, messagePosition)
        }
        startActivity(intent)
    }

    override fun startConversation() =
        UIIntents.get().launchCreateNewConversationActivity(this, null)

    override fun openSettings() = UIIntents.get().launchSettingsActivity(this)

    override fun openBlocked() = UIIntents.get().launchBlockedParticipantsActivity(this)

    override fun openPreview(item: ConversationListItemData, uri: Uri, isImage: Boolean) {
        if (!isImage) {
            UIIntents.get().launchFullScreenVideoViewer(this, uri)
            return
        }
        val id = item.conversationId
        val photos =
            if (item.showDraft) MessagingContentProvider.buildDraftImagesUri(id)
            else MessagingContentProvider.buildConversationImagesUri(id)
        UIIntents.get().launchFullScreenPhotoViewer(this, uri, photos)
    }

    override fun setRead(items: Collection<ConversationListItemData>, read: Boolean) {
        val changed =
            items
                .filter { item ->
                    val isUnread = !item.isRead && !item.showDraft
                    if (read) isUnread else !isUnread
                }
                .map { it.conversationId }
                .ifEmpty { items.map { it.conversationId } }
        updateRead(changed, read)
        val message =
            if (read) R.string.marked_read_toast_message else R.string.marked_unread_toast_message
        showUndo(getString(message, changed.size)) { updateRead(changed, !read) }
    }

    override fun markAllAsRead() {
        MarkConversationReadStatusAction.markAllAsRead()
        lifecycleScope.launch {
            snackbar.showSnackbar(getString(R.string.marked_all_read_toast_message))
        }
    }

    private fun updateRead(ids: List<String>, read: Boolean) {
        for (id in ids) {
            if (read) MarkAsReadAction.markAsRead(id)
            else MarkConversationReadStatusAction.markAsUnread(id)
        }
    }

    override fun setPinned(items: Collection<ConversationListItemData>, pinned: Boolean) {
        val ids = items.map { it.conversationId }
        updatePinned(ids, pinned)
        val message = if (pinned) R.string.pinned_toast_message else R.string.unpinned_toast_message
        showUndo(getString(message, ids.size)) { updatePinned(ids, !pinned) }
    }

    private fun updatePinned(ids: List<String>, pinned: Boolean) {
        for (id in ids) {
            if (pinned) UpdateConversationPinnedAction.pinConversation(id)
            else UpdateConversationPinnedAction.unpinConversation(id)
        }
    }

    override fun setArchived(items: Collection<ConversationListItemData>, archived: Boolean) {
        val ids = items.map { it.conversationId }
        updateArchived(ids, archived)
        val message =
            if (archived) R.string.archived_toast_message else R.string.unarchived_toast_message
        showUndo(getString(message, ids.size)) { updateArchived(ids, !archived) }
    }

    private fun updateArchived(ids: List<String>, archived: Boolean) {
        for (id in ids) {
            if (archived) UpdateConversationArchiveStatusAction.archiveConversation(id)
            else UpdateConversationArchiveStatusAction.unarchiveConversation(id)
        }
    }

    override fun canDelete(): Boolean {
        val ready = UiUtils.isReadyForDeleteAction()
        if (!ready) defaultSmsPrompt.explain()
        return ready
    }

    override fun delete(items: Collection<ConversationListItemData>) {
        items.forEach { it.deleteConversation() }
        lifecycleScope.launch { snackbar.showSnackbar(getString(R.string.conversation_deleted)) }
    }

    override fun addContact(item: ConversationListItemData) =
        ExpressiveDialogs.showAddContact(
            this,
            item.icon?.let(Uri::parse),
            item.otherParticipantNormalizedDestination,
        )

    override fun block(item: ConversationListItemData) = setBlocked(item, true)

    private fun setBlocked(item: ConversationListItemData, blocked: Boolean) {
        UpdateDestinationBlockedAction.updateDestinationBlocked(
            item.otherParticipantNormalizedDestination,
            blocked,
            item.conversationId,
        ) { _, success, _, _ ->
            if (!success) return@updateDestinationBlocked
            if (blocked) {
                showUndo(getString(R.string.blocked_toast_message)) { setBlocked(item, false) }
            } else {
                lifecycleScope.launch {
                    snackbar.showSnackbar(getString(R.string.unblocked_toast_message))
                }
            }
        }
    }

    private fun showUndo(message: String, undo: () -> Unit) {
        lifecycleScope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result =
                snackbar.showSnackbar(
                    message,
                    getString(R.string.snack_bar_undo),
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }
}
