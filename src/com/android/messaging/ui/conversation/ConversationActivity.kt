/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversation

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.support.v7.mms.pdu.ContentType
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.messaging.datamodel.MessagingContentProvider
import com.android.messaging.datamodel.data.MessageData
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.attachmentchooser.AttachmentChooserActivity
import com.android.messaging.ui.common.DefaultSmsPrompt
import com.android.messaging.ui.contact.ContactPickerController
import com.android.messaging.ui.contact.ContactPickerScreen
import com.android.messaging.ui.conversationlist.ConversationListActivity
import com.android.messaging.ui.conversationsettings.PeopleAndOptionsActivity

open class ConversationActivity : BaseBugleActivity() {
    private val snackbar = SnackbarHostState()
    private val prompt = DefaultSmsPrompt(this, snackbar)
    private var conversation by mutableStateOf<ConversationController?>(null)
    private var contactPicker: ContactPickerController? = null
    private val attachments = AttachmentPicker(this) { conversation }

    private val attachmentChooser =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) conversation?.reloadDraft()
        }
    private val peopleAndOptions =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == PeopleAndOptionsActivity.RESULT_FINISH_CONVERSATION) finish()
        }

    private var resumed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        if (
            savedInstanceState == null &&
                intent.getBooleanExtra(UIIntents.UI_INTENT_EXTRA_GOTO_CONVERSATION_LIST, false)
        ) {
            finish()
            startActivity(
                Intent(this, ConversationListActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            return
        }
        attachments.restore(savedInstanceState)

        val id =
            savedInstanceState?.getString(KEY_CONVERSATION_ID)
                ?: intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID)
        val picker =
            if (id != null) null
            else ContactPickerController(this, savedInstanceState, ::openConversation)
        contactPicker = picker
        if (id != null) openConversation(id)
        if (savedInstanceState == null) openRequestedAttachment(id)

        setScreen { Content(picker) }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun Content(picker: ContactPickerController?) {
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            conversation,
            transitionSpec = {
                (fadeIn(motion.defaultEffectsSpec()) +
                    slideInHorizontally(motion.defaultSpatialSpec()) { it / 8 }) togetherWith
                    fadeOut(motion.fastEffectsSpec())
            },
            label = "conversation",
        ) { current ->
            if (current != null) {
                ConversationScreen(
                    current,
                    attachments,
                    snackbar,
                    onBack = ::finishAfterTransition,
                    onPeople = {
                        peopleAndOptions.launch(
                            UIIntents.get()
                                .getPeopleAndOptionsIntent(this@ConversationActivity, current.conversationId)
                        )
                    },
                )
            } else if (picker != null) {
                ContactPickerScreen(picker, onBack = ::finishAfterTransition)
            }
        }
    }

    private fun openConversation(id: String) {
        val draft =
            intent.getParcelableExtra(UIIntents.UI_INTENT_EXTRA_DRAFT_DATA, MessageData::class.java)
        val position = intent.getIntExtra(UIIntents.UI_INTENT_EXTRA_MESSAGE_POSITION, -1)
        intent.removeExtra(UIIntents.UI_INTENT_EXTRA_DRAFT_DATA)
        intent.removeExtra(UIIntents.UI_INTENT_EXTRA_MESSAGE_POSITION)
        val controller =
            ConversationController(
                this,
                id,
                draft,
                position,
                prompt,
                onClose = ::finishAfterTransition,
                onChooseAttachments = {
                    attachmentChooser.launch(
                        Intent(this, AttachmentChooserActivity::class.java)
                            .putExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID, id)
                    )
                },
            )
        conversation = controller
        if (resumed) controller.onResume(hasWindowFocus())
    }

    private fun openRequestedAttachment(id: String?) {
        val uri =
            intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_ATTACHMENT_URI)?.let(Uri::parse)
                ?: return
        val type = intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_ATTACHMENT_TYPE)
        if (ContentType.isImageType(type)) {
            val photos = MessagingContentProvider.buildConversationImagesUri(id)
            UIIntents.get().launchFullScreenPhotoViewer(this, uri, photos)
        } else if (ContentType.isVideoType(type)) {
            UIIntents.get().launchFullScreenVideoViewer(this, uri)
        }
    }

    override fun onRestart() {
        super.onRestart()
        conversation?.onRestart()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        conversation?.onResume(hasWindowFocus())
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        conversation?.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        conversation?.onFocusChanged(hasFocus)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        conversation?.let { outState.putString(KEY_CONVERSATION_ID, it.conversationId) }
        if (conversation == null) contactPicker?.save(outState)
        attachments.save(outState)
    }

    override fun onDestroy() {
        super.onDestroy()
        contactPicker?.close()
        conversation?.onDestroy()
    }

    private companion object {
        const val KEY_CONVERSATION_ID = "conversation_id"
    }
}
