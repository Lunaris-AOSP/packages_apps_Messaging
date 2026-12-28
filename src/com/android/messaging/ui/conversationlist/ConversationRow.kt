/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversationlist

import android.net.Uri
import android.support.v7.mms.pdu.ContentType
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.data.ConversationListItemData
import com.android.messaging.datamodel.media.MessagePartVideoThumbnailRequestDescriptor
import com.android.messaging.datamodel.media.UriImageRequestDescriptor
import com.android.messaging.ui.common.Avatar
import com.android.messaging.ui.common.ContactAvatar
import com.android.messaging.ui.common.MediaImage
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.rememberMediaImage
import com.android.messaging.ui.common.rememberSwipeState
import com.android.messaging.ui.common.swipeable
import com.android.messaging.util.PhoneUtils
import kotlin.math.abs
import kotlin.math.sign

class SwipeAction(
    val symbol: MessagingSymbol,
    val label: Int,
    val destructive: Boolean,
    val perform: () -> Boolean,
)

@Composable
fun ConversationRow(
    item: ConversationListItemData,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    selecting: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onPreview: ((Uri, isImage: Boolean) -> Unit)? = null,
    swipeRight: SwipeAction? = null,
    swipeLeft: SwipeAction? = null,
) {
    val swipe = rememberSwipeState()
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val resources = LocalContext.current.resources
    val currentRight by rememberUpdatedState(swipeRight)
    val currentLeft by rememberUpdatedState(swipeLeft)
    val container by
        animateColorAsState(
            if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
            motion.fastEffectsSpec(),
            label = "conversation color",
        )
    val description = remember(item) { ConversationDescriptions.describe(resources, item) }
    val actions =
        listOfNotNull(swipeRight, swipeLeft)
            .distinctBy { it.label }
            .map { action ->
                CustomAccessibilityAction(stringResource(action.label)) { action.perform() }
            }
    val width = remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val threshold =
        remember(density) {
            val range = with(density) { 72.dp.toPx()..112.dp.toPx() }
            return@remember { (width.intValue * 0.3f).coerceIn(range) }
        }
    Box(modifier.fillMaxWidth().clip(shape).onSizeChanged { width.intValue = it.width }) {
        val direction by
            remember(swipe, threshold) {
                derivedStateOf { if (swipe.dragging) swipe.direction(threshold()) else 0 }
            }
        val side by remember(swipe) { derivedStateOf { sign(swipe.offset) } }
        LaunchedEffect(direction) {
            if (direction != 0) {
                haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            }
        }
        val revealed =
            when {
                side > 0f -> swipeRight
                side < 0f -> swipeLeft
                else -> null
            }
        if (revealed != null) {
            val scale by
                animateFloatAsState(
                    if (direction != 0) 1.12f else 0.9f,
                    motion.fastSpatialSpec(),
                    label = "swipe feedback",
                )
            Surface(
                Modifier.matchParentSize(),
                shape = shape,
                color = if (revealed.destructive) colors.errorContainer else colors.primaryContainer,
                contentColor =
                    if (revealed.destructive) colors.onErrorContainer
                    else colors.onPrimaryContainer,
            ) {
                Box(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                    Column(
                        Modifier.align(
                                if (side > 0f) AbsoluteAlignment.CenterLeft
                                else AbsoluteAlignment.CenterRight
                            )
                            .graphicsLayer {
                                alpha = (abs(swipe.offset) / threshold()).coerceIn(0f, 1f)
                                scaleX = scale
                                scaleY = scale
                            }
                            .clearAndSetSemantics {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Symbol(revealed.symbol)
                        Text(
                            stringResource(revealed.label),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
        Surface(
            Modifier.fillMaxWidth()
                .swipeable(swipe, threshold, enabled = swipeRight != null) { released, velocity ->
                    val action = if (released > 0) currentRight else currentLeft
                    if (released == 0 || action == null) swipe.settle(velocity = velocity)
                    else
                        swipe.settle(width.intValue.toFloat() * released, velocity) {
                            if (!action.perform()) swipe.settle()
                        }
                }
                .graphicsLayer { translationX = swipe.offset },
            shape = shape,
            color = container,
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .combinedClickable(
                        onLongClick =
                            onLongClick?.let { longClick ->
                                {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    longClick()
                                }
                            },
                        onClick = {
                            if (selecting) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            onClick()
                        },
                    )
                    .semantics {
                        contentDescription = description
                        if (selecting) this.selected = selected
                        customActions = actions
                    }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConversationAvatar(item, selected, selecting || onLongClick == null)
                ConversationSummary(item, Modifier.weight(1f).clearAndSetSemantics {})
                ConversationPreview(item, onPreview.takeUnless { selecting })
            }
        }
    }
}

@Composable
private fun ConversationAvatar(
    item: ConversationListItemData,
    selected: Boolean,
    passive: Boolean,
) {
    val motion = MaterialTheme.motionScheme
    val uri = remember(item) { item.icon?.let(Uri::parse) }
    AnimatedContent(
        selected,
        transitionSpec = {
            (fadeIn(motion.fastEffectsSpec()) +
                scaleIn(motion.fastSpatialSpec(), initialScale = 0.6f)) togetherWith
                (fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), 0.6f))
        },
        label = "selection",
    ) { checked ->
        if (checked) {
            Surface(
                Modifier.size(52.dp),
                shape = MaterialShapes.Cookie9Sided.toShape(),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) { Symbol(MessagingSymbol.Check) }
            }
        } else if (passive || item.isGroup) {
            Avatar(uri, size = 52.dp)
        } else {
            ContactAvatar(
                uri,
                item.participantContactId,
                item.participantLookupKey,
                item.otherParticipantNormalizedDestination,
                size = 52.dp,
            )
        }
    }
}

@Composable
private fun ConversationSummary(item: ConversationListItemData, modifier: Modifier) {
    val resources = LocalContext.current.resources
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val unread = !item.isRead && !item.showDraft
    val failed = item.isFailedStatus && PhoneUtils.getDefault().isDefaultSmsApp
    val style = if (item.showDraft) FontStyle.Italic else FontStyle.Normal
    val snippetColor = if (unread) colors.onSurface else colors.onSurfaceVariant
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    item.name.orEmpty(),
                    Modifier.weight(1f, fill = false),
                    style = if (unread) type.titleMediumEmphasized else type.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.isEnterprise) {
                    Symbol(MessagingSymbol.Work, modifier = Modifier.size(16.dp))
                }
            }
            Text(
                when {
                    item.isDraft ->
                        stringResource(R.string.conversation_list_item_view_draft_message)
                    item.isSendRequested -> stringResource(R.string.message_status_sending)
                    else -> item.formattedTimestamp
                },
                style = if (unread) type.labelMediumEmphasized else type.labelMedium,
                color = if (unread) colors.primary else colors.onSurfaceVariant,
                fontStyle = style,
                maxLines = 1,
            )
        }
        item.subjectLine(resources)?.let {
            Text(
                stringResource(R.string.subject_label) + it,
                style = type.bodyMedium,
                color = snippetColor,
                fontStyle = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (failed && !item.isDraft) {
                Symbol(MessagingSymbol.Error, modifier = Modifier.size(16.dp))
            }
            val snippet = item.snippet(resources)
            Text(
                if (failed && !item.isDraft) item.failureText(resources) else snippet,
                Modifier.weight(1f),
                style = if (unread) type.bodyMediumEmphasized else type.bodyMedium,
                color = if (failed && !item.isDraft) colors.error else snippetColor,
                fontStyle = style,
                maxLines = if (unread) 3 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.isPinned) {
                CompositionLocalProvider(LocalContentColor provides colors.primary) {
                    Symbol(
                        MessagingSymbol.Pin,
                        stringResource(R.string.pinned_conversation_content_description),
                        Modifier.size(16.dp),
                    )
                }
            }
            if (unread) Box(Modifier.size(10.dp).background(colors.primary, CircleShape))
        }
    }
}

@Composable
private fun ConversationPreview(
    item: ConversationListItemData,
    onPreview: ((Uri, isImage: Boolean) -> Unit)?,
) {
    val uri = item.preview ?: return
    val type = item.previewType ?: return
    val isImage = ContentType.isImageType(type)
    if (!isImage && !ContentType.isVideoType(type)) return
    val pixels = with(LocalDensity.current) { 56.dp.roundToPx() }
    val image =
        rememberMediaImage(
            remember(uri, pixels) {
                if (isImage) UriImageRequestDescriptor(uri, pixels, pixels)
                else MessagePartVideoThumbnailRequestDescriptor(uri)
            }
        )
    Box(
        Modifier.size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(
                if (onPreview == null) Modifier
                else Modifier.clickable { onPreview(uri, isImage) }
            ),
        contentAlignment = Alignment.Center,
    ) {
        MediaImage(
            image,
            stringResource(
                if (isImage) R.string.message_image_content_description
                else R.string.video_thumbnail_view_play_button_content_description
            ),
            Modifier.fillMaxSize(),
        )
        if (!isImage) {
            Surface(
                Modifier.size(28.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
            ) {
                Symbol(MessagingSymbol.Play, modifier = Modifier.padding(4.dp))
            }
        }
    }
}
