/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversationlist

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.support.v7.mms.pdu.ContentType
import com.android.messaging.R
import com.android.messaging.datamodel.data.MessageData
import com.android.messaging.datamodel.data.PendingAttachmentData
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.UIIntents
import com.android.messaging.util.FileUtil
import com.android.messaging.util.LogUtil
import com.android.messaging.util.MediaMetadataRetrieverWrapper
import com.android.messaging.util.UriUtil
import java.io.IOException

class ShareIntentActivity : BaseBugleActivity() {
    private var conversations: ConversationListController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        if (forwardToRecipient()) return

        val draft = createDraft()
        val controller = ConversationListController(this, archived = false)
        conversations = controller
        setScreen {
            PickConversationScreen(
                getString(R.string.share_intent_activity_label),
                controller,
                onBack = ::finish,
                onPick = {
                    UIIntents.get().launchConversationActivity(this, it.conversationId, draft)
                    finish()
                },
                onNewConversation = {
                    UIIntents.get().launchCreateNewConversationActivity(this, draft)
                    finish()
                },
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        conversations?.close()
    }

    private fun forwardToRecipient(): Boolean {
        val hasRecipient =
            !intent.getStringExtra("address").isNullOrEmpty() ||
                !intent.getStringExtra(Intent.EXTRA_EMAIL).isNullOrEmpty()
        if (intent.action != Intent.ACTION_SEND || !hasRecipient) return false
        startActivity(
            UIIntents.get().getLaunchConversationActivityIntent(this).apply {
                putExtras(this@ShareIntentActivity.intent)
                action = Intent.ACTION_SENDTO
                setDataAndType(
                    this@ShareIntentActivity.intent.data,
                    this@ShareIntentActivity.intent.type,
                )
            }
        )
        finish()
        return true
    }

    private fun createDraft(): MessageData? {
        val subject =
            intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: intent.getStringExtra(Intent.EXTRA_TITLE)
        return when (intent.action) {
            Intent.ACTION_SEND ->
                createDraft(
                    listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)),
                    intent.getStringExtra(Intent.EXTRA_TEXT).takeIf {
                        intent.type == ContentType.TEXT_PLAIN
                    },
                    subject,
                )
            Intent.ACTION_SEND_MULTIPLE ->
                createDraft(
                    intent
                        .getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                        .orEmpty(),
                    null,
                    subject,
                )
            else -> {
                LogUtil.e(TAG, "Unsupported action type for sharing: ${intent.action}")
                null
            }
        }
    }

    private fun createDraft(uris: List<Uri>, sharedText: String?, subject: String?): MessageData? {
        val texts = mutableListOf<String>()
        sharedText?.let(texts::add)
        val media = LinkedHashMap<Uri, String>()
        for (uri in uris) {
            if (UriUtil.isFileUri(uri)) {
                LogUtil.i(TAG, "Ignoring attachment from file URI which are no longer supported.")
                continue
            }
            val type = findContentType(uri)
            when {
                type == ContentType.TEXT_PLAIN -> if (sharedText == null) readText(uri)?.let(texts::add)
                type == null || !PendingAttachmentData.isSupportedMediaType(type) ->
                    LogUtil.e(TAG, "Unsupported shared content type for $uri: $type")
                FileUtil.isInPrivateDir(uri) -> LogUtil.e(TAG, "Cannot send private file $uri")
                else -> media[uri] = type
            }
        }
        if (texts.isEmpty() && media.isEmpty()) return null
        return MessageData.createSharedMessage(
                texts.joinToString("\n").takeIf { it.isNotEmpty() },
                subject,
            )
            .apply {
                for ((uri, type) in media) {
                    addPart(PendingAttachmentData.createPendingAttachmentData(type, uri))
                }
            }
    }

    private fun readText(uri: Uri): String? =
        try {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }?.trimEnd('\n')
        } catch (e: IOException) {
            LogUtil.w(TAG, "Can not read contentUri", e)
            null
        }

    private fun findContentType(uri: Uri): String? {
        contentResolver.getType(uri)?.let { return it }
        val retriever = MediaMetadataRetrieverWrapper()
        try {
            retriever.setDataSource(uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let {
                return it
            }
        } catch (e: IOException) {
            LogUtil.i(TAG, "Could not determine type of $uri", e)
        } finally {
            retriever.release()
        }
        return intent.type
    }

    private companion object {
        const val TAG = LogUtil.BUGLE_TAG
    }
}
