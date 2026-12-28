/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversation

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.lifecycleScope
import androidx.loader.app.LoaderManager
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.android.messaging.R
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.MessagingContentProvider
import com.android.messaging.datamodel.ParticipantRefresh
import com.android.messaging.datamodel.action.UpdateDestinationBlockedAction
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.data.ConversationData
import com.android.messaging.datamodel.data.ConversationData.ConversationDataListener
import com.android.messaging.datamodel.data.ConversationMessageData
import com.android.messaging.datamodel.data.DraftMessageData
import com.android.messaging.datamodel.data.DraftMessageData.CheckDraftForSendTask
import com.android.messaging.datamodel.data.DraftMessageData.DraftMessageDataListener
import com.android.messaging.datamodel.data.DraftMessageData.DraftMessageSubscriptionDataProvider
import com.android.messaging.datamodel.data.MessageData
import com.android.messaging.datamodel.data.MessagePartData
import com.android.messaging.datamodel.data.ParticipantData
import com.android.messaging.datamodel.data.PendingAttachmentData
import com.android.messaging.datamodel.data.SubscriptionListData.SubscriptionListEntry
import com.android.messaging.sms.MmsConfig
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.common.CursorList
import com.android.messaging.ui.common.DefaultSmsPrompt
import com.android.messaging.ui.common.ExpressiveDialogs
import com.android.messaging.ui.common.LoaderScope
import com.android.messaging.util.AvatarUriUtil
import com.android.messaging.util.BuglePrefs
import com.android.messaging.util.BuglePrefsKeys
import com.android.messaging.util.ConversationIdSet
import com.android.messaging.util.LogUtil
import com.android.messaging.util.MediaUtil
import com.android.messaging.util.PhoneUtils
import com.android.messaging.util.TextUtil
import com.android.messaging.util.UiUtils
import com.android.messaging.util.UriUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConversationInfo(
    val name: String,
    val icon: Uri?,
    val archived: Boolean,
    val participantsLoaded: Boolean,
    val other: ParticipantData?,
    val phoneNumber: String?,
    val sims: List<SubscriptionListEntry>,
) {
    val oneOnOne: Boolean
        get() = !participantsLoaded || other != null
}

class DraftInfo(
    val attachments: List<MessagePartData> = emptyList(),
    val pending: List<PendingAttachmentData> = emptyList(),
    val isMms: Boolean = false,
    val counter: String? = null,
    val sim: SubscriptionListEntry? = null,
)

enum class ConversationDialog {
    DeleteConversation,
    DeleteMessage,
    BlockSender,
    MessageDetails,
    SelfPhoneNumber,
    AttachmentLimit,
    MessageTooLarge,
    TooManyVideos,
}

sealed interface ScrollRequest {
    class NewMessage(val incoming: Boolean) : ScrollRequest

    class ToMessage(val index: Int) : ScrollRequest
}

class ConversationController(
    private val activity: ComponentActivity,
    val conversationId: String,
    private var incomingDraft: MessageData?,
    private var initialPosition: Int,
    private val prompt: DefaultSmsPrompt,
    private val onClose: () -> Unit,
    private val onChooseAttachments: () -> Unit,
) : ConversationDataListener, DraftMessageDataListener, DraftMessageSubscriptionDataProvider {
    var messages by mutableStateOf<CursorList<ConversationMessageData>?>(null)
        private set

    var info by
        mutableStateOf(ConversationInfo("", null, false, false, null, null, emptyList()))
        private set

    var text by mutableStateOf(TextFieldValue())
        private set

    var subject by mutableStateOf("")
        private set

    var subjectVisible by mutableStateOf(false)
        private set

    var draftInfo by mutableStateOf(DraftInfo())
        private set

    var attachmentSize by mutableStateOf<String?>(null)
        private set

    var selected by mutableStateOf<ConversationMessageData?>(null)
        private set

    var dialog by mutableStateOf<ConversationDialog?>(null)

    var bannerDismissed by
        mutableStateOf(
            BuglePrefs.getApplicationPrefs()
                .getString(BuglePrefsKeys.DISMISSED_UNKNOWN_SENDER_BANNERS, "")
                .takeIf { it.isNotEmpty() }
                ?.let { ConversationIdSet.createSet(it).contains(conversationId) } == true
        )
        private set

    val scrollRequests = Channel<ScrollRequest>(Channel.UNLIMITED)

    private var selectedAttachment: MessagePartData? = null
    private var cursor: Cursor? = null
    private var clearLocalDraft = false
    private var loadingDraft = false
    private var resumed = false
    private var sizeJob: Job? = null
    private val whenDraftReady = mutableListOf<() -> Unit>()

    private val loaders = LoaderScope(activity)
    private val conversation = BindingBase.createBinding<ConversationData>(this)
    private val draft = BindingBase.createBinding<DraftMessageData>(this)

    private val selfIdReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val id = intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID)
                val selfId = intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_SELF_ID)
                if (id == conversationId) draft.data.setSelfId(selfId, true)
            }
        }

    init {
        conversation.bind(
            DataModel.get().createConversationData(activity, this, conversationId)
        )
        conversation.data.init(LoaderManager.getInstance(loaders), conversation)
        draft.bind(DataModel.get().createDraftMessageData(conversationId))
        draft.data.addListener(this)
        draft.data.setSubscriptionDataProvider(this)
    }

    fun onRestart() = conversation.data.restart(conversation)

    fun onResume(focused: Boolean) {
        resumed = true
        val started = draft.data.loadFromStorage(draft, incomingDraft, clearLocalDraft)
        loadingDraft = loadingDraft || started
        incomingDraft = null
        clearLocalDraft = false
        if (!loadingDraft) draftReady()
        onFocusChanged(focused)
        cursor?.takeUnless { it.isClosed }?.let { messages = bindMessages(it) }
        LocalBroadcastManager.getInstance(activity)
            .registerReceiver(
                selfIdReceiver,
                IntentFilter(UIIntents.CONVERSATION_SELF_ID_CHANGE_BROADCAST_ACTION),
            )
    }

    fun onFocusChanged(focused: Boolean) {
        if (resumed && focused) conversation.data.setFocus()
    }

    fun onPause() {
        resumed = false
        draft.data.saveToStorage(draft)
        conversation.data.unsetFocus()
        LocalBroadcastManager.getInstance(activity).unregisterReceiver(selfIdReceiver)
    }

    fun onDestroy() {
        draft.unbind()
        conversation.unbind()
        loaders.clear()
    }

    override fun onConversationMessagesCursorUpdated(
        data: ConversationData,
        cursor: Cursor?,
        newestMessage: ConversationMessageData?,
        isSync: Boolean,
    ) {
        this.cursor = cursor
        messages = cursor?.let(::bindMessages)
        updateInfo()
        if (cursor == null) return
        if (initialPosition >= 0) {
            val index = cursor.count - 1 - initialPosition
            if (index >= 0) scrollRequests.trySend(ScrollRequest.ToMessage(index))
            initialPosition = -1
        } else if (newestMessage != null && !isSync) {
            if (newestMessage.isIncoming && resumed) playConversationSound(R.raw.message_incoming)
            scrollRequests.trySend(ScrollRequest.NewMessage(newestMessage.isIncoming))
        }
    }

    private fun bindMessages(cursor: Cursor) =
        CursorList(cursor) { ConversationMessageData().apply { bind(it) } }

    override fun onConversationMetadataUpdated(data: ConversationData) = updateInfo()

    override fun onConversationParticipantDataLoaded(data: ConversationData) = updateInfo()

    override fun onSubscriptionListDataLoaded(data: ConversationData) {
        updateInfo()
        updateDraftInfo()
    }

    override fun closeConversation(conversationId: String) {
        if (conversationId == this.conversationId) onClose()
    }

    private fun updateInfo() {
        val data = conversation.data
        info =
            ConversationInfo(
                name = data.conversationName.orEmpty(),
                icon = data.icon?.let(Uri::parse),
                archived = data.isArchived,
                participantsLoaded = data.participantsLoaded,
                other = data.otherParticipant,
                phoneNumber = data.participantPhoneNumber,
                sims =
                    if (data.getSelfParticipantsCountExcludingDefault(true) > 1)
                        data.subscriptionListData.activeSubscriptionEntriesExcludingDefault.toList()
                    else emptyList(),
            )
    }

    fun simOf(message: ConversationMessageData): SubscriptionListEntry? =
        conversation.data.getSubscriptionEntryForSelfParticipant(message.selfParticipantId, true)

    override fun onDraftChanged(data: DraftMessageData, changeFlags: Int) {
        if (changeFlags and DraftMessageData.WIDGET_CHANGED != 0) {
            clearLocalDraft = true
        }
        if (changeFlags and DraftMessageData.MESSAGE_SUBJECT_CHANGED != 0) {
            subject = data.messageSubject.orEmpty()
            if (subject.isNotEmpty()) subjectVisible = true
        }
        if (changeFlags and DraftMessageData.MESSAGE_TEXT_CHANGED != 0) {
            val value = data.messageText.orEmpty()
            if (value != text.text) text = TextFieldValue(value, TextRange(value.length))
        }
        updateDraftInfo()
        if (loadingDraft) {
            loadingDraft = false
            draftReady()
        }
    }

    override fun onDraftAttachmentLimitReached(data: DraftMessageData) {
        dialog = ConversationDialog.AttachmentLimit
    }

    override fun onDraftAttachmentLoadFailed() =
        UiUtils.showToastAtBottom(R.string.attachment_load_failed_dialog_message)

    override fun getConversationSelfSubId(): Int =
        conversation.data.getSelfParticipantById(draft.data.selfId)?.subId
            ?: ParticipantData.DEFAULT_SELF_SUB_ID

    private fun updateDraftInfo() {
        val data = draft.data
        val messageCount = data.numMessagesToBeSent
        val remaining = data.codePointsRemainingInCurrentMessage
        val attachments = data.readOnlyAttachments.toList()
        if (attachments != draftInfo.attachments) measureAttachments(attachments)
        draftInfo =
            DraftInfo(
                attachments,
                data.readOnlyPendingAttachments.toList(),
                data.isMms,
                when {
                    data.isMms -> null
                    messageCount > 1 -> "$remaining / $messageCount"
                    remaining <= COUNTER_THRESHOLD -> remaining.toString()
                    else -> null
                },
                conversation.data.getSubscriptionEntryForSelfParticipant(data.selfId, false),
            )
    }

    private fun measureAttachments(attachments: List<MessagePartData>) {
        sizeJob?.cancel()
        if (attachments.isEmpty()) {
            attachmentSize = null
            return
        }
        sizeJob =
            activity.lifecycleScope.launch {
                val size =
                    withContext(Dispatchers.IO) {
                        attachments.sumOf { part ->
                            part.contentUri?.let(UriUtil::getContentSize) ?: 0L
                        }
                    }
                attachmentSize = Formatter.formatFileSize(activity, size)
            }
    }

    private fun whenDraftReady(action: () -> Unit) {
        if (resumed && !loadingDraft) action() else whenDraftReady += action
    }

    private fun draftReady() {
        val actions = whenDraftReady.toList()
        whenDraftReady.clear()
        actions.forEach { it() }
    }

    fun updateText(value: TextFieldValue) {
        val limit = MmsConfig.get(conversationSelfSubId).maxTextLimit
        val accepted =
            if (value.text.length <= limit) value
            else value.copy(text = value.text.take(limit), composition = null)
        val changed = accepted.text != text.text
        text = accepted
        if (changed) {
            draft.data.messageText = accepted.text
            updateDraftInfo()
        }
    }

    fun updateSubject(value: String) {
        subject = value.take(MmsConfig.get(conversationSelfSubId).maxSubjectLength)
        draft.data.messageSubject = subject
        updateDraftInfo()
    }

    fun showSubject() {
        subjectVisible = true
    }

    fun removeSubject() {
        subjectVisible = false
        updateSubject("")
    }

    fun addAttachment(part: MessagePartData) = whenDraftReady {
        draft.data.addAttachments(listOf(part))
    }

    fun addPendingAttachment(uri: Uri, contentType: String) = whenDraftReady {
        draft.data.addPendingAttachment(
            PendingAttachmentData.createPendingAttachmentData(contentType, uri),
            draft,
        )
    }

    fun removeAttachment(part: MessagePartData) {
        if (part is PendingAttachmentData) draft.data.removePendingAttachment(part)
        else draft.data.removeAttachment(part)
    }

    fun reloadDraft() {
        clearLocalDraft = true
    }

    fun chooseAttachments() = onChooseAttachments()

    fun selectSim(sim: SubscriptionListEntry) {
        val current = draft.data.selfId
        if (current != null && current != sim.selfParticipantId) {
            draft.data.setSelfId(sim.selfParticipantId, true)
        }
    }

    fun send(checkSize: Boolean = true) {
        val data = draft.data
        if (data.isCheckingDraft) {
            LogUtil.w(LogUtil.BUGLE_TAG, "Message can't be sent: still checking draft")
            return
        }
        val hasSim = conversationSelfSubId > 0 || PhoneUtils.getDefault().hasPreferredSmsSim
        if (!UiUtils.isReadyForAction() || !hasSim) {
            prompt.explain(sending = true) { send(checkSize) }
            return
        }
        data.messageText = text.text
        data.messageSubject = subject
        data.checkDraftForAction(
            checkSize,
            conversationSelfSubId,
            { _, result -> onDraftChecked(result) },
            draft,
        )
    }

    private fun onDraftChecked(result: Int) {
        when (result) {
            CheckDraftForSendTask.RESULT_PASSED -> {
                val message = draft.data.prepareMessageForSending(draft)
                if (message != null && message.hasContent()) {
                    playSendSound()
                    deliver(message)
                    subjectVisible = false
                }
            }
            CheckDraftForSendTask.RESULT_HAS_PENDING_ATTACHMENTS ->
                UiUtils.showToastAtBottom(R.string.cant_send_message_while_loading_attachments)
            CheckDraftForSendTask.RESULT_NO_SELF_PHONE_NUMBER_IN_GROUP_MMS ->
                dialog = ConversationDialog.SelfPhoneNumber
            CheckDraftForSendTask.RESULT_MESSAGE_OVER_LIMIT ->
                dialog = ConversationDialog.MessageTooLarge
            CheckDraftForSendTask.RESULT_VIDEO_ATTACHMENT_LIMIT_EXCEEDED ->
                dialog = ConversationDialog.TooManyVideos
            CheckDraftForSendTask.RESULT_SIM_NOT_READY ->
                UiUtils.showToastAtBottom(R.string.cant_send_message_without_active_subscription)
        }
    }

    private fun deliver(message: MessageData) {
        if (!UiUtils.isReadyForAction()) {
            prompt.explain(sending = true) { deliver(message) }
        } else if (hasKnownRecipients()) {
            message.consolidateText()
            conversation.data.sendMessage(conversation, message)
        }
    }

    private fun hasKnownRecipients(): Boolean {
        if (!conversation.data.participantsLoaded) return false
        if (conversation.data.participants.none { it.isUnknownSender }) return true
        UiUtils.showToast(R.string.unknown_sender)
        return false
    }

    private fun playSendSound() = playConversationSound(R.raw.message_sent)

    private fun playConversationSound(resId: Int) {
        val enabled =
            BuglePrefs.getApplicationPrefs()
                .getBoolean(
                    activity.getString(R.string.send_sound_pref_key),
                    activity.resources.getBoolean(R.bool.send_sound_pref_default),
                )
        if (enabled) MediaUtil.get().playSound(activity, resId, null)
    }

    fun saveSelfPhoneNumber(number: String) {
        if (number.isBlank()) return
        BuglePrefs.getSubscriptionPrefs(conversationSelfSubId)
            .putString(activity.getString(R.string.mms_phone_number_pref_key), number)
        ParticipantRefresh.refreshSelfParticipants()
        UiUtils.showToast(R.string.toast_after_setting_default_sms_app_for_message_send)
    }

    fun onMessageClick(message: ConversationMessageData) {
        if (message.messageId == selected?.messageId) {
            select(null)
            return
        }
        val ready = UiUtils.isReadyForAction()
        when {
            message.oneClickResendMessage -> {
                resend(message.messageId)
                select(null)
            }
            message.showResendMessage && ready -> select(message)
            message.showDownloadMessage && ready -> download(message.messageId)
            else -> {
                prompt.explain()
                select(null)
            }
        }
    }

    fun select(message: ConversationMessageData?, attachment: MessagePartData? = null) {
        selected = message
        selectedAttachment = attachment
    }

    fun refreshSelection(message: ConversationMessageData) {
        if (selected == null || selected === message) return
        selected = message
        val attachment = selectedAttachment ?: return
        if (message.attachments.size == 1) selectedAttachment = message.attachments[0]
        else if (attachment !in message.attachments) select(null)
    }

    val canSaveSelected: Boolean
        get() = selected != null && selectedAttachment != null

    fun openAttachment(message: ConversationMessageData, part: MessagePartData) {
        when {
            message.oneClickResendMessage -> onMessageClick(message)
            part.isImage -> openPhoto(part.contentUri, false)
            part.isVideo -> UIIntents.get().launchFullScreenVideoViewer(activity, part.contentUri)
            part.isVCard -> UIIntents.get().launchVCardDetailActivity(activity, part.contentUri)
        }
    }

    fun openPhoto(uri: Uri, inDraft: Boolean) {
        val photos =
            if (inDraft) MessagingContentProvider.buildDraftImagesUri(conversationId)
            else MessagingContentProvider.buildConversationImagesUri(conversationId)
        UIIntents.get().launchFullScreenPhotoViewer(activity, uri, photos)
    }

    fun resend(messageId: String) {
        if (!UiUtils.isReadyForAction()) prompt.explain(sending = true) { resend(messageId) }
        else if (hasKnownRecipients()) conversation.data.resendMessage(conversation, messageId)
    }

    fun download(messageId: String) {
        if (UiUtils.isReadyForAction()) conversation.data.downloadMessage(conversation, messageId)
        else prompt.explain()
    }

    fun copySelected() {
        val message = selected ?: return
        activity
            .getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(null, message.text))
        select(null)
    }

    fun forwardSelected() {
        val message = selected ?: return
        UIIntents.get()
            .launchForwardMessageActivity(
                activity,
                conversation.data.createForwardedMessage(message),
            )
        select(null)
    }

    fun shareSelected() {
        val message = selected ?: return
        val attachment =
            selectedAttachment
                ?: message.attachments.firstOrNull().takeIf { TextUtil.isAllWhitespace(message.text) }
        val intent = Intent(Intent.ACTION_SEND)
        if (attachment == null) {
            intent.putExtra(Intent.EXTRA_TEXT, message.text)
            intent.type = "text/plain"
        } else {
            intent.putExtra(Intent.EXTRA_STREAM, attachment.contentUri)
            intent.type = attachment.contentType
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(
            Intent.createChooser(intent, activity.getText(R.string.action_share))
        )
        select(null)
    }

    fun saveSelected() {
        selected?.let { SaveAttachments.save(activity, it.attachments) }
        select(null)
    }

    fun confirmDeleteSelected() {
        if (UiUtils.isReadyForDeleteAction()) {
            dialog = ConversationDialog.DeleteMessage
        } else {
            prompt.explain()
            select(null)
        }
    }

    fun deleteSelected() {
        selected?.let { conversation.data.deleteMessage(conversation, it.messageId) }
        select(null)
    }

    fun detailsOf(message: ConversationMessageData) =
        messageDetails(
            activity,
            message,
            conversation.data.participants,
            conversation.data.getSelfParticipantById(message.selfParticipantId),
        )

    fun call() {
        val number = info.phoneNumber ?: return
        if (PhoneNumberUtils.isEmergencyNumber(number)) {
            UiUtils.showToast(R.string.disallow_emergency_call)
        } else {
            UIIntents.get().launchPhoneCallActivity(activity, number)
        }
    }

    fun addContact() {
        val other = info.other ?: return
        ExpressiveDialogs.showAddContact(
            activity,
            AvatarUriUtil.createAvatarUri(other),
            other.normalizedDestination,
        )
    }

    fun dismissUnknownSenderBanner() {
        bannerDismissed = true
        val prefs = BuglePrefs.getApplicationPrefs()
        val stored = prefs.getString(BuglePrefsKeys.DISMISSED_UNKNOWN_SENDER_BANNERS, "")
        val dismissed =
            if (stored.isNullOrEmpty()) ConversationIdSet()
            else ConversationIdSet.createSet(stored)
        dismissed.add(conversationId)
        prefs.putString(
            BuglePrefsKeys.DISMISSED_UNKNOWN_SENDER_BANNERS,
            dismissed.getDelimitedString(),
        )
    }

    fun confirmBlockSender() {
        if (info.other?.normalizedDestination != null) {
            dialog = ConversationDialog.BlockSender
        }
    }

    fun blockSender() {
        val destination = info.other?.normalizedDestination ?: return
        UpdateDestinationBlockedAction.updateDestinationBlocked(
            destination,
            true,
            conversationId,
        ) { _, success, _, _ ->
            if (success) {
                UiUtils.showToast(R.string.blocked_toast_message)
                onClose()
            }
        }
    }

    fun setArchived(archived: Boolean) {
        if (archived) {
            conversation.data.archiveConversation(conversation)
            onClose()
        } else {
            conversation.data.unarchiveConversation(conversation)
        }
    }

    fun confirmDelete() {
        if (UiUtils.isReadyForDeleteAction()) dialog = ConversationDialog.DeleteConversation
        else prompt.explain()
    }

    fun delete() {
        conversation.data.deleteConversation(conversation)
        onClose()
    }

    private companion object {
        const val COUNTER_THRESHOLD = 10
    }
}
