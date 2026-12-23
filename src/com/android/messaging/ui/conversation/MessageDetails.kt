/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversation

import android.content.Context
import android.support.v7.mms.pdu.PduHeaders
import android.text.format.Formatter
import com.android.messaging.R
import com.android.messaging.datamodel.data.ConversationMessageData
import com.android.messaging.datamodel.data.ConversationParticipantsData
import com.android.messaging.datamodel.data.ParticipantData
import com.android.messaging.sms.MmsUtils
import com.android.messaging.util.Dates
import com.android.messaging.util.PhoneUtils

class MessageDetail(val label: String, val value: String)

fun messageDetails(
    context: Context,
    data: ConversationMessageData,
    participants: ConversationParticipantsData,
    self: ParticipantData?,
): List<MessageDetail> = buildList {
    val resources = context.resources
    fun add(label: Int, value: String?) {
        if (!value.isNullOrEmpty()) add(MessageDetail(resources.getString(label).trim(), value))
    }

    add(
        R.string.message_type_label,
        resources.getString(if (data.isSms) R.string.text_message else R.string.multimedia_message),
    )
    val sender = data.senderNormalizedDestination
    add(
        R.string.from_label,
        if (sender.isNullOrEmpty() && !data.isSms)
            resources.getString(R.string.hidden_sender_address)
        else sender,
    )
    add(R.string.to_address_label, recipients(data, participants))
    if (data.isSms && data.isIncoming && data.sentTimeStamp != MmsUtils.INVALID_TIMESTAMP) {
        add(R.string.sent_label, Dates.getMessageDetailsTimeString(data.sentTimeStamp).toString())
    }
    val received = Dates.getMessageDetailsTimeString(data.receivedTimeStamp).toString()
    if (data.isIncoming) add(R.string.received_label, received)
    else if (data.isSendComplete) add(R.string.sent_label, received)
    if (!data.isSms) {
        add(R.string.subject_label, MmsUtils.cleanseMmsSubject(resources, data.mmsSubject))
        add(
            R.string.priority_label,
            resources.getString(
                when (data.smsPriority) {
                    PduHeaders.PRIORITY_HIGH -> R.string.priority_high
                    PduHeaders.PRIORITY_LOW -> R.string.priority_low
                    else -> R.string.priority_normal
                }
            ),
        )
        if (data.smsMessageSize > 0) {
            add(
                R.string.message_size_label,
                Formatter.formatFileSize(context, data.smsMessageSize.toLong()),
            )
        }
    }
    if (
        self != null &&
            self.isActiveSubscription &&
            !self.isDefaultSelf &&
            PhoneUtils.getDefault().activeSubscriptionCount > 1
    ) {
        add(
            R.string.sim_label,
            self.subscriptionName?.takeIf { it.isNotEmpty() }
                ?: resources.getString(R.string.sim_slot_identifier, self.displaySlotId.toString()),
        )
    }
}

private fun recipients(
    data: ConversationMessageData,
    participants: ConversationParticipantsData,
): String =
    participants
        .asSequence()
        .filter { it.id != data.participantId }
        .filter { !it.isSelf || (data.isIncoming && it.id == data.selfParticipantId) }
        .mapNotNull { it.normalizedDestination?.takeIf(String::isNotEmpty) }
        .joinToString(", ")
