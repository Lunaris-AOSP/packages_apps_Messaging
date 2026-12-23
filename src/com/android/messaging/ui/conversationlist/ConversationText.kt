/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversationlist

import android.content.res.Resources
import android.net.Uri
import android.support.v7.mms.pdu.ContentType
import com.android.messaging.R
import com.android.messaging.datamodel.data.ConversationListItemData
import com.android.messaging.datamodel.data.MessageData
import com.android.messaging.sms.MmsUtils

internal val ConversationListItemData.previewType: String?
    get() = if (showDraft) draftPreviewContentType else previewContentType

internal val ConversationListItemData.preview: Uri?
    get() = if (showDraft) draftPreviewUri else previewUri

internal fun ConversationListItemData.snippet(resources: Resources): String {
    val text = if (showDraft) draftSnippetText else snippetText
    if (!text.isNullOrEmpty()) return text
    val type = previewType
    return when {
        type == null -> ""
        ContentType.isAudioType(type) ->
            resources.getString(R.string.conversation_list_snippet_audio_clip)
        ContentType.isImageType(type) ->
            resources.getString(R.string.conversation_list_snippet_picture)
        ContentType.isVideoType(type) ->
            resources.getString(R.string.conversation_list_snippet_video)
        ContentType.isVCardType(type) ->
            resources.getString(R.string.conversation_list_snippet_vcard)
        else -> ""
    }
}

internal fun ConversationListItemData.subjectLine(resources: Resources): String? =
    (if (showDraft) draftSubject else MmsUtils.cleanseMmsSubject(resources, subject))?.takeIf {
        it.isNotEmpty()
    }

internal val ConversationListItemData.isDraft: Boolean
    get() =
        showDraft ||
            messageStatus == MessageData.BUGLE_STATUS_OUTGOING_DRAFT ||
            messageStatus == MessageData.BUGLE_STATUS_UNKNOWN

internal fun ConversationListItemData.failureText(resources: Resources): String =
    resources.getString(
        if (isMessageTypeOutgoing)
            MmsUtils.mapRawStatusToErrorResourceId(messageStatus, messageRawTelephonyStatus)
        else R.string.message_status_download_failed
    )

object ConversationDescriptions {
    @JvmStatic
    fun describe(resources: Resources, data: ConversationListItemData): String {
        val outgoing = data.isMessageTypeOutgoing || data.showDraft
        val failed = data.isFailedStatus
        val prefix =
            when {
                !outgoing && data.isGroup ->
                    if (failed) R.string.group_incoming_failed_message_prefix
                    else R.string.group_incoming_successful_message_prefix
                !outgoing ->
                    if (failed) R.string.one_on_one_incoming_failed_message_prefix
                    else R.string.one_on_one_incoming_successful_message_prefix
                data.isGroup ->
                    when {
                        data.showDraft -> R.string.group_outgoing_draft_message_prefix
                        data.isSendRequested -> R.string.group_outgoing_sending_message_prefix
                        failed -> R.string.group_outgoing_failed_message_prefix
                        else -> R.string.group_outgoing_successful_message_prefix
                    }
                else ->
                    when {
                        data.showDraft -> R.string.one_on_one_outgoing_draft_message_prefix
                        data.isSendRequested -> R.string.one_on_one_outgoing_sending_message_prefix
                        failed -> R.string.one_on_one_outgoing_failed_message_prefix
                        else -> R.string.one_on_one_outgoing_successful_message_prefix
                    }
            }
        val description =
            resources.getString(
                prefix,
                if (outgoing) data.name else data.snippetSenderName,
                (if (data.showDraft) data.draftSnippetText else data.snippetText).orEmpty(),
                data.formattedTimestamp,
                data.name,
            )
        return if (data.showDraft && failed)
            description + " " + resources.getString(R.string.failed_message_content_description)
        else description
    }
}
