/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.attachmentchooser

import android.os.Bundle
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.MessagingContentProvider
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.data.DraftMessageData
import com.android.messaging.datamodel.data.DraftMessageData.DraftMessageDataListener
import com.android.messaging.datamodel.data.MessagePartData
import com.android.messaging.datamodel.media.MessagePartImageRequestDescriptor
import com.android.messaging.datamodel.media.MessagePartVideoThumbnailRequestDescriptor
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.common.AudioPlayer
import com.android.messaging.ui.common.ExpressiveScreen
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.MediaImage
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.plusSides
import com.android.messaging.ui.common.rememberMediaImage
import com.android.messaging.ui.conversation.ContactCard

class AttachmentChooserActivity : BaseBugleActivity(), DraftMessageDataListener {
    private var attachments by mutableStateOf<List<MessagePartData>>(emptyList())
    private val removed = mutableStateListOf<MessagePartData>()
    private val binding = BindingBase.createBinding<DraftMessageData>(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        val id = intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID)
        binding.bind(DataModel.get().createDraftMessageData(id))
        binding.data.addListener(this)
        binding.data.loadFromStorage(binding, null, false)
        setScreen { Content() }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (binding.isBound) binding.unbind()
    }

    override fun onDraftChanged(data: DraftMessageData, changeFlags: Int) {
        if (changeFlags and DraftMessageData.ATTACHMENTS_CHANGED != 0) {
            attachments = data.readOnlyAttachments.toList()
        }
    }

    override fun onDraftAttachmentLimitReached(data: DraftMessageData) {}

    override fun onDraftAttachmentLoadFailed() {}

    private fun confirm() {
        binding.data.removeExistingAttachments(removed.toSet())
        binding.data.saveToStorage(binding)
        setResult(RESULT_OK)
        finish()
    }

    @Composable
    private fun Content() {
        val count = attachments.count { it !in removed }
        ExpressiveScreen(
            getString(R.string.attachment_chooser_selection, count),
            ::finish,
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    text = { Text(getString(R.string.action_confirm_selection)) },
                    icon = { Symbol(MessagingSymbol.Check) },
                    onClick = ::confirm,
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyVerticalGrid(
                    GridCells.Adaptive(160.dp),
                    Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                    contentPadding = padding.plusSides(16.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(attachments, key = { it.contentUri.toString() }) { part ->
                        Attachment(part, part !in removed) {
                            if (!removed.remove(part)) removed += part
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Attachment(part: MessagePartData, selected: Boolean, onToggle: () -> Unit) {
        val colors = MaterialTheme.colorScheme
        val motion = MaterialTheme.motionScheme
        val inset by
            animateDpAsState(if (selected) 10.dp else 0.dp, motion.fastSpatialSpec(), label = "inset")
        val container by
            animateColorAsState(
                if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                motion.fastEffectsSpec(),
                label = "container",
            )
        Box(
            Modifier.aspectRatio(1f)
                .clip(RoundedCornerShape(28.dp))
                .background(container)
                .clickable { if (part.isImage) openPhoto(part) else onToggle() }
                .padding(inset.coerceAtLeast(0.dp))
        ) {
            Box(
                Modifier.fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    part.isAudio -> AudioPlayer(part.contentUri)
                    part.isVCard -> ContactCard(part.contentUri)
                    else -> {
                        val image =
                            rememberMediaImage(
                                remember(part.contentUri) {
                                    if (part.isVideo)
                                        MessagePartVideoThumbnailRequestDescriptor(part)
                                    else
                                        MessagePartImageRequestDescriptor(
                                            part,
                                            IMAGE_PIXELS,
                                            IMAGE_PIXELS,
                                            false,
                                        )
                                }
                            )
                        MediaImage(
                            image,
                            getString(
                                if (part.isVideo) R.string.notification_video
                                else R.string.message_image_content_description
                            ),
                            Modifier.fillMaxSize(),
                        )
                        if (part.isVideo) Symbol(MessagingSymbol.Play)
                    }
                }
            }
            FilledTonalIconToggleButton(
                selected,
                { onToggle() },
                shapes = IconButtonDefaults.toggleableShapes(),
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Symbol(
                    if (selected) MessagingSymbol.Check else MessagingSymbol.Add,
                    getString(R.string.gallery_checkbox_content_description),
                )
            }
        }
    }

    private fun openPhoto(part: MessagePartData) {
        val photos = MessagingContentProvider.buildDraftImagesUri(binding.data.conversationId)
        UIIntents.get().launchFullScreenPhotoViewer(this, part.contentUri, photos)
    }

    private companion object {
        const val IMAGE_PIXELS = 512
    }
}
