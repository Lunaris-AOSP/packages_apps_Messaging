/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.data.MessagePartData
import com.android.messaging.datamodel.data.PendingAttachmentData
import com.android.messaging.datamodel.data.SubscriptionListData.SubscriptionListEntry
import com.android.messaging.datamodel.media.MessagePartImageRequestDescriptor
import com.android.messaging.datamodel.media.MessagePartVideoThumbnailRequestDescriptor
import com.android.messaging.sms.MmsConfig
import com.android.messaging.ui.common.AudioPlayer
import com.android.messaging.ui.common.ExpressiveTile
import com.android.messaging.ui.common.MediaImage
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.rememberMediaImage
import com.android.messaging.util.AccessibilityUtil

private enum class Panel {
    None,
    Attachments,
    Audio,
}

@Composable
fun Composer(
    controller: ConversationController,
    picker: AttachmentPicker,
    sims: List<SubscriptionListEntry>,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val draft = controller.draftInfo
    var panel by rememberSaveable { mutableStateOf(Panel.None) }
    val subjectFocus = remember { FocusRequester() }
    var focusSubject by remember { mutableStateOf(false) }
    val hasContent =
        controller.text.text.isNotBlank() ||
            controller.subject.isNotBlank() ||
            draft.attachments.isNotEmpty()

    BackHandler(panel != Panel.None) {
        panel = if (panel == Panel.Audio) Panel.Attachments else Panel.None
    }
    AnnounceAttachments(draft.attachments.size)

    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Surface(
                Modifier.weight(1f).animateContentSize(motion.fastSpatialSpec()),
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainerHigh,
            ) {
                Column {
                    AnimatedVisibility(
                        controller.subjectVisible,
                        enter =
                            fadeIn(motion.fastEffectsSpec()) +
                                expandVertically(motion.fastSpatialSpec()),
                        exit =
                            fadeOut(motion.fastEffectsSpec()) +
                                shrinkVertically(motion.fastSpatialSpec()),
                    ) {
                        Column {
                            SubjectField(controller, subjectFocus)
                            LaunchedEffect(focusSubject) {
                                if (focusSubject) subjectFocus.requestFocus()
                                focusSubject = false
                            }
                        }
                    }
                    AttachmentStrip(controller, draft)
                    Row(verticalAlignment = Alignment.Bottom) {
                        PanelButton(open = panel != Panel.None) {
                            if (panel == Panel.None) {
                                focusManager.clearFocus()
                                panel = Panel.Attachments
                            } else {
                                panel = Panel.None
                            }
                        }
                        MessageField(controller, draft, Modifier.weight(1f)) { panel = Panel.None }
                        if (sims.isNotEmpty()) {
                            SimButton(sims, draft.sim, controller::selectSim)
                        }
                    }
                }
            }
            SendButton(controller, draft, hasContent)
        }
        AnimatedVisibility(
            panel != Panel.None,
            enter = fadeIn(motion.fastEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
            exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
        ) {
            if (panel == Panel.Audio) {
                AudioRecorderPanel(
                    { MmsConfig.get(controller.conversationSelfSubId).maxMessageSize },
                    onRecorded = {
                        controller.addAttachment(it)
                        panel = Panel.None
                    },
                )
            } else {
                AttachmentPanel(
                    picker,
                    onAudio = {
                        picker.requestRecording()
                        panel = Panel.Audio
                    },
                    onSubject = {
                        controller.showSubject()
                        focusSubject = true
                        panel = Panel.None
                    },
                )
            }
        }
        LaunchedEffect(panel, picker.recordingDenied) {
            if (panel == Panel.Audio && picker.recordingDenied) panel = Panel.Attachments
        }
    }
}

@Composable
private fun AnnounceAttachments(count: Int) {
    val view = LocalView.current
    val announcement =
        pluralStringResource(R.plurals.attachment_changed_accessibility_announcement, count, count)
    var known by remember { mutableStateOf(count) }
    LaunchedEffect(count) {
        if (count != known) {
            AccessibilityUtil.announceForAccessibilityCompat(view, null, announcement)
        }
        known = count
    }
}

@Composable
private fun PanelButton(open: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val rotation by
        animateFloatAsState(
            if (open) 45f else 0f,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "panel button",
        )
    IconButton(
        {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        modifier = Modifier.padding(4.dp),
        shapes = IconButtonDefaults.shapes(),
    ) {
        Symbol(
            MessagingSymbol.Add,
            stringResource(R.string.attachMediaButtonContentDescription),
            Modifier.size(24.dp).graphicsLayer { rotationZ = rotation },
        )
    }
}

@Composable
private fun SubjectField(controller: ConversationController, focus: FocusRequester) {
    Row(
        Modifier.padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Field(
            hint = stringResource(R.string.compose_message_view_subject_hint_text),
            empty = controller.subject.isEmpty(),
            Modifier.weight(1f),
        ) {
            BasicTextField(
                controller.subject,
                controller::updateSubject,
                Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                textStyle =
                    MaterialTheme.typography.titleMediumEmphasized.copy(LocalContentColor.current),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            )
        }
        IconButton(controller::removeSubject, shapes = IconButtonDefaults.shapes()) {
            Symbol(
                MessagingSymbol.Close,
                stringResource(R.string.delete_subject_content_description),
                Modifier.size(20.dp),
            )
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun Field(
    hint: String,
    empty: Boolean,
    modifier: Modifier = Modifier,
    field: @Composable () -> Unit,
) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        if (empty) {
            Text(
                hint,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        field()
    }
}

@Composable
private fun MessageField(
    controller: ConversationController,
    draft: DraftInfo,
    modifier: Modifier,
    onFocused: () -> Unit,
) {
    val hint = messageHint(draft.attachments)
    Field(
        hint,
        controller.text.text.isEmpty(),
        modifier.heightIn(min = 56.dp).padding(vertical = 16.dp),
    ) {
        BasicTextField(
            controller.text,
            controller::updateText,
            Modifier.fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onFocused() }
                .semantics { if (controller.text.text.isEmpty()) contentDescription = hint },
            maxLines = 6,
            textStyle = MaterialTheme.typography.bodyLarge.copy(LocalContentColor.current),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
    }
}

@Composable
private fun messageHint(attachments: List<MessagePartData>): String {
    if (attachments.isEmpty()) return stringResource(R.string.compose_message_view_hint_text)
    val hint =
        when {
            attachments.all { it.isImage } -> R.plurals.compose_message_view_hint_text_photo
            attachments.all { it.isAudio } -> R.plurals.compose_message_view_hint_text_audio
            attachments.all { it.isVideo } -> R.plurals.compose_message_view_hint_text_video
            attachments.all { it.isVCard } -> R.plurals.compose_message_view_hint_text_vcard
            else -> R.plurals.compose_message_view_hint_text_attachments
        }
    return pluralStringResource(hint, attachments.size)
}

@Composable
private fun SimButton(
    sims: List<SubscriptionListEntry>,
    selected: SubscriptionListEntry?,
    onSelect: (SubscriptionListEntry) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(4.dp)) {
        IconButton({ open = true }, shapes = IconButtonDefaults.shapes()) {
            Box {
                Symbol(
                    MessagingSymbol.Sim,
                    if (selected == null)
                        stringResource(R.string.sim_selector_button_content_description)
                    else
                        stringResource(
                            R.string.sim_selector_button_content_description_with_selection,
                            selected.displayName,
                        ),
                )
                if (selected != null) {
                    Box(
                        Modifier.align(Alignment.BottomEnd)
                            .size(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(selected.displayColor))
                    )
                }
            }
        }
        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large) {
            for (sim in sims) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(sim.displayName, style = MaterialTheme.typography.bodyLarge)
                            sim.displayDestination?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    leadingIcon = {
                        Box(
                            Modifier.size(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(sim.displayColor))
                        )
                    },
                    trailingIcon =
                        if (sim.selfParticipantId == selected?.selfParticipantId) {
                            { Symbol(MessagingSymbol.Check) }
                        } else null,
                    onClick = {
                        open = false
                        onSelect(sim)
                    },
                )
            }
        }
    }
}

@Composable
private fun SendButton(controller: ConversationController, draft: DraftInfo, enabled: Boolean) {
    val haptic = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme
    val cost = draft.counter ?: controller.attachmentSize
    val scale by
        animateFloatAsState(
            if (enabled) 1f else 0.92f,
            motion.fastSpatialSpec(),
            label = "send button scale",
        )
    val cornerRadius by
        animateDpAsState(
            if (enabled) 20.dp else 28.dp,
            motion.fastSpatialSpec(),
            label = "send button corner",
        )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedVisibility(cost != null || (draft.isMms && enabled)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                cost?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (draft.isMms && enabled) {
                    Text(
                        stringResource(R.string.mms_text),
                        Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.labelSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        FilledIconButton(
            {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                controller.send()
            },
            shape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp)),
            modifier =
                Modifier.size(56.dp).graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            enabled = enabled,
        ) {
            Symbol(MessagingSymbol.Send, stringResource(R.string.sendButtonContentDescription))
        }
    }
}

@Composable
private fun AttachmentStrip(controller: ConversationController, draft: DraftInfo) {
    val parts = draft.attachments + draft.pending
    if (parts.isEmpty()) return
    LazyRow(
        Modifier.padding(top = 12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(parts, key = { it.contentUri.toString() }) { part ->
            AttachmentTile(controller, part, Modifier.animateItem())
        }
    }
}

@Composable
private fun AttachmentTile(
    controller: ConversationController,
    part: MessagePartData,
    modifier: Modifier,
) {
    val height = 96.dp
    Box(
        modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .combinedClickable(
                onLongClick = controller::chooseAttachments,
                onClick = {
                    if (part.isImage && part !is PendingAttachmentData) {
                        controller.openPhoto(part.contentUri, true)
                    }
                },
            )
    ) {
        when {
            part is PendingAttachmentData ->
                Box(Modifier.size(height), contentAlignment = Alignment.Center) {
                    LoadingIndicator(Modifier.size(40.dp))
                }
            part.isImage || part.isVideo -> {
                val pixels = with(LocalDensity.current) { height.roundToPx() }
                val image =
                    rememberMediaImage(
                        remember(part.contentUri, pixels) {
                            if (part.isImage)
                                MessagePartImageRequestDescriptor(part, pixels, pixels, false)
                            else MessagePartVideoThumbnailRequestDescriptor(part)
                        }
                    )
                Box(Modifier.size(height), contentAlignment = Alignment.Center) {
                    MediaImage(
                        image,
                        stringResource(
                            if (part.isImage) R.string.message_image_content_description
                            else R.string.notification_video
                        ),
                        Modifier.fillMaxSize(),
                    )
                    if (part.isVideo) Symbol(MessagingSymbol.Play)
                }
            }
            part.isAudio ->
                AudioPlayer(part.contentUri, Modifier.padding(top = 24.dp, end = 24.dp))
            part.isVCard ->
                ContactCard(part.contentUri, Modifier.padding(top = 12.dp, end = 24.dp))
        }
        FilledTonalIconButton(
            { controller.removeAttachment(part) },
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp),
        ) {
            Symbol(
                MessagingSymbol.Close,
                pluralStringResource(R.plurals.attachment_preview_close_content_description, 1),
                Modifier.size(16.dp),
            )
        }
    }
}

private class AttachmentChoice(
    val symbol: MessagingSymbol,
    val label: Int,
    val onClick: () -> Unit,
)

@Composable
private fun AttachmentPanel(
    picker: AttachmentPicker,
    onAudio: () -> Unit,
    onSubject: () -> Unit,
) {
    val choices = buildList {
        if (picker.hasCamera) {
            add(AttachmentChoice(MessagingSymbol.Camera, R.string.attachment_camera) {
                picker.capture(asVideo = false)
            })
            add(AttachmentChoice(MessagingSymbol.Video, R.string.notification_video) {
                picker.capture(asVideo = true)
            })
        }
        add(AttachmentChoice(MessagingSymbol.Image, R.string.attachment_gallery, picker::pickMedia))
        add(AttachmentChoice(MessagingSymbol.Mic, R.string.notification_audio, onAudio))
        add(AttachmentChoice(MessagingSymbol.Person, R.string.notification_vcard, picker::pickContact))
        add(
            AttachmentChoice(
                MessagingSymbol.Subject,
                R.string.compose_message_view_subject_hint_text,
                onSubject,
            )
        )
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (row in choices.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (choice in row) {
                    ExpressiveTile(
                        choice.onClick,
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Symbol(choice.symbol)
                            Text(
                                stringResource(choice.label),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}
