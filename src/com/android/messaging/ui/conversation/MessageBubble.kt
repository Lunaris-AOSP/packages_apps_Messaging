/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversation

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.PersistableBundle
import android.text.SpannableString
import android.text.format.DateUtils
import android.text.format.Formatter
import android.text.style.URLSpan
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.data.ConversationMessageData
import com.android.messaging.datamodel.data.MessageData
import com.android.messaging.datamodel.data.MessagePartData
import com.android.messaging.datamodel.data.SubscriptionListData.SubscriptionListEntry
import com.android.messaging.datamodel.media.ImageRequestDescriptor
import com.android.messaging.datamodel.media.MessagePartImageRequestDescriptor
import com.android.messaging.datamodel.media.MessagePartVideoThumbnailRequestDescriptor
import com.android.messaging.datamodel.media.UriImageRequestDescriptor
import com.android.messaging.sms.MmsUtils
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.common.AudioPlayer
import com.android.messaging.ui.common.ContactAvatar
import com.android.messaging.ui.common.MediaImage
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.rememberMediaImage
import com.android.messaging.util.AvatarUriUtil
import com.android.messaging.util.LinkifyHelper
import com.android.messaging.util.OsUtil
import com.android.messaging.util.OtpDetector
import com.android.messaging.util.PhoneUtils
import com.android.messaging.util.YouTubeUtil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val BubbleRadius = 22.dp
private val BubbleClusteredRadius = 6.dp
private val AvatarSize = 36.dp
private const val MAX_COLLAGE_IMAGES = 4

class MessageActions(
    val onClick: () -> Unit,
    val onLongClick: (MessagePartData?) -> Unit,
    val onOpen: (MessagePartData) -> Unit,
)

private class Link(val start: Int, val end: Int, val url: String)

private class LinkedText(val text: String, val links: List<Link>) {
    val youTube: Pair<String, String>? =
        links
            .mapNotNull { link -> YouTubeUtil.getYoutubePreviewImageLink(link.url)?.let { it to link.url } }
            .singleOrNull()
}

private fun findLinks(text: String): LinkedText {
    val spannable = SpannableString(text)
    LinkifyHelper.addLinks(spannable)
    return LinkedText(
        text,
        spannable.getSpans(0, text.length, URLSpan::class.java).map {
            Link(spannable.getSpanStart(it), spannable.getSpanEnd(it), it.url)
        },
    )
}

private fun downloadState(message: ConversationMessageData, selected: Boolean): Pair<Int, Int>? {
    val downloading = R.string.message_title_downloading to R.string.message_status_downloading
    val action =
        if (selected) R.string.message_status_download_action else R.string.message_status_download
    return when (message.status) {
        MessageData.BUGLE_STATUS_INCOMING_AUTO_DOWNLOADING,
        MessageData.BUGLE_STATUS_INCOMING_MANUAL_DOWNLOADING,
        MessageData.BUGLE_STATUS_INCOMING_RETRYING_AUTO_DOWNLOAD,
        MessageData.BUGLE_STATUS_INCOMING_RETRYING_MANUAL_DOWNLOAD -> downloading
        MessageData.BUGLE_STATUS_INCOMING_YET_TO_MANUAL_DOWNLOAD ->
            R.string.message_title_manual_download to action
        MessageData.BUGLE_STATUS_INCOMING_EXPIRED_OR_NOT_AVAILABLE ->
            R.string.message_title_download_failed to R.string.message_status_download_error
        MessageData.BUGLE_STATUS_INCOMING_DOWNLOAD_FAILED ->
            R.string.message_title_download_failed to action
        else -> null
    }?.takeIf { it === downloading || !OsUtil.isSecondaryUser() }
}

private fun hasFailed(message: ConversationMessageData) =
    message.hasIncomingErrorStatus() ||
        message.status == MessageData.BUGLE_STATUS_OUTGOING_FAILED_EMERGENCY_NUMBER ||
        (message.status == MessageData.BUGLE_STATUS_OUTGOING_FAILED &&
            PhoneUtils.getDefault().isDefaultSmsApp)

private fun statusText(
    context: Context,
    message: ConversationMessageData,
    selected: Boolean,
): String? {
    val resource =
        downloadState(message, selected)?.second
            ?: when (message.status) {
                MessageData.BUGLE_STATUS_OUTGOING_YET_TO_SEND,
                MessageData.BUGLE_STATUS_OUTGOING_SENDING -> R.string.message_status_sending
                MessageData.BUGLE_STATUS_OUTGOING_RESENDING,
                MessageData.BUGLE_STATUS_OUTGOING_AWAITING_RETRY ->
                    R.string.message_status_send_retrying
                MessageData.BUGLE_STATUS_OUTGOING_FAILED_EMERGENCY_NUMBER ->
                    R.string.message_status_send_failed_emergency_number
                MessageData.BUGLE_STATUS_OUTGOING_FAILED ->
                    when {
                        !hasFailed(message) -> null
                        selected -> R.string.message_status_resend
                        else ->
                            MmsUtils.mapRawStatusToErrorResourceId(
                                message.status,
                                message.rawTelephonyStatus,
                            )
                    }
                else -> null
            }
    return when {
        resource != null -> context.getString(resource)
        message.canClusterWithNextMessage -> null
        else -> message.formattedReceivedTimeStamp
    }
}

private fun describe(
    context: Context,
    message: ConversationMessageData,
    text: LinkedText?,
    subject: String?,
    sim: String?,
    status: String?,
    download: Pair<Int, Int>?,
): String {
    val hasLinks = !text?.links.isNullOrEmpty()
    val plain = text != null && !hasLinks
    return listOfNotNull(
            if (message.isIncoming)
                context.getString(
                    if (plain) R.string.incoming_text_sender_content_description
                    else R.string.incoming_sender_content_description,
                    message.senderDisplayName,
                )
            else
                context.getString(
                    if (plain) R.string.outgoing_text_sender_content_description
                    else R.string.outgoing_sender_content_description
                ),
            subject,
            text?.text,
            download?.let { context.getString(it.first) + ", " + mmsInfo(context, message) },
            status,
            sim,
            if (message.status == MessageData.BUGLE_STATUS_OUTGOING_DELIVERED)
                context.getString(R.string.delivered_status_content_description)
            else null,
        )
        .joinToString(context.getString(R.string.enumeration_comma))
}

private fun mmsInfo(context: Context, message: ConversationMessageData) =
    context.getString(
        R.string.mms_info,
        Formatter.formatFileSize(context, message.smsMessageSize.toLong()),
        DateUtils.formatDateTime(
            context,
            message.mmsExpiry,
            DateUtils.FORMAT_SHOW_DATE or
                DateUtils.FORMAT_SHOW_TIME or
                DateUtils.FORMAT_NUMERIC_DATE or
                DateUtils.FORMAT_NO_YEAR,
        ),
    )

@Composable
fun MessageRow(
    message: ConversationMessageData,
    oneOnOne: Boolean,
    sim: SubscriptionListEntry?,
    selected: Boolean,
    actions: MessageActions,
    modifier: Modifier = Modifier,
    textScale: Float = 1f,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val incoming = message.isIncoming
    val selectionScale by
        animateFloatAsState(
            if (selected) 0.97f else 1f,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "bubble selection scale",
        )
    val text =
        remember(message) { message.text?.takeIf { it.isNotEmpty() }?.let(::findLinks) }
    val subject =
        remember(message) {
            MmsUtils.cleanseMmsSubject(context.resources, message.mmsSubject)?.takeIf {
                it.isNotEmpty()
            }
        }
    val download = downloadState(message, selected)
    val status = statusText(context, message, selected)
    val simName =
        sim?.displayName
            ?.takeIf { it.isNotEmpty() && !message.canClusterWithNextMessage }
            ?.let { if (incoming) stringResource(R.string.incoming_sim_name_text, it) else it }
    val description =
        describe(context, message, text, subject, simName, status, download)
    val showAvatar = incoming && !oneOnOne

    Box(
        modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    actions.onLongClick(null)
                },
                onClick = actions.onClick,
            )
            .graphicsLayer {
                scaleX = selectionScale
                scaleY = selectionScale
            }
            .semantics {
                contentDescription = description
                if (selected) this.selected = true
            }
            .padding(top = if (message.canClusterWithPreviousMessage) 2.dp else 10.dp)
    ) {
        Row(
            Modifier.align(if (incoming) Alignment.CenterStart else Alignment.CenterEnd)
                .limitWidth(if (showAvatar) 0.92f else 0.82f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            if (showAvatar) {
                if (message.canClusterWithNextMessage) Spacer(Modifier.width(AvatarSize))
                else
                    ContactAvatar(
                        remember(message) {
                            AvatarUriUtil.createAvatarUri(
                                message.senderProfilePhotoUri,
                                message.senderFullName,
                                message.senderNormalizedDestination,
                                message.senderContactLookupKey,
                            )
                        },
                        message.senderContactId,
                        message.senderContactLookupKey,
                        message.senderNormalizedDestination,
                        size = AvatarSize,
                    )
            }
            Column(
                horizontalAlignment = if (incoming) Alignment.Start else Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (showAvatar && !message.canClusterWithPreviousMessage) {
                    Text(
                        message.senderDisplayName.orEmpty(),
                        Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            .clearAndSetSemantics {},
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                MessageContent(message, text, subject, download, selected, actions, textScale)
                val otpCode =
                    remember(message.isIncoming, text) {
                        if (message.isIncoming) OtpDetector.extractOtpCode(text?.text) else null
                    }
                if (otpCode != null) {
                    CopyOtpChip(otpCode)
                }
                MessageMetadata(message, status, simName, sim)
            }
        }
    }
}

private fun Modifier.limitWidth(fraction: Float) = layout { measurable, constraints ->
    val limit = (constraints.maxWidth * fraction).roundToInt().coerceAtMost(480.dp.roundToPx())
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = limit))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
private fun CopyOtpChip(otpCode: String) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    var copyTick by remember(otpCode) { mutableIntStateOf(0) }
    var copied by remember(otpCode) { mutableStateOf(false) }

    LaunchedEffect(copyTick) {
        if (copyTick == 0) return@LaunchedEffect
        copied = true
        delay(1600)
        copied = false
    }

    val container by
        animateColorAsState(
            if (copied) colors.primaryContainer else colors.secondaryContainer,
            motion.fastEffectsSpec(),
            label = "otp chip color",
        )
    val content by
        animateColorAsState(
            if (copied) colors.onPrimaryContainer else colors.onSecondaryContainer,
            motion.fastEffectsSpec(),
            label = "otp chip content",
        )

    Surface(
        onClick = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            if (clipboard != null) {
                val clip = ClipData.newPlainText("OTP", otpCode)
                clip.description.extras =
                    PersistableBundle().apply {
                        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
                clipboard.setPrimaryClip(clip)
            }
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            copyTick++
        },
        modifier = Modifier.padding(top = 4.dp),
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        AnimatedContent(
            copied,
            transitionSpec = {
                (fadeIn(motion.fastEffectsSpec()) +
                    scaleIn(motion.fastSpatialSpec(), initialScale = 0.85f)) togetherWith
                    (fadeOut(motion.fastEffectsSpec()) +
                        scaleOut(motion.fastSpatialSpec(), targetScale = 0.85f))
            },
            label = "otp chip state",
        ) { isCopied ->
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Symbol(
                    if (isCopied) MessagingSymbol.Check else MessagingSymbol.Copy,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    if (isCopied) stringResource(R.string.otp_copied_label)
                    else stringResource(R.string.action_copy_otp, otpCode),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
        }
    }
}

@Composable
private fun MessageMetadata(
    message: ConversationMessageData,
    status: String?,
    simName: String?,
    sim: SubscriptionListEntry?,
) {
    val delivered = message.status == MessageData.BUGLE_STATUS_OUTGOING_DELIVERED
    if (status == null && simName == null && !delivered) return
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelSmall
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 2.dp).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (status != null) {
            Text(
                status,
                Modifier.weight(1f, fill = false),
                style = style,
                color = if (hasFailed(message)) colors.error else colors.onSurfaceVariant,
            )
        }
        if (simName != null && sim != null) {
            Box(Modifier.size(6.dp).background(Color(sim.displayColor), CircleShape))
            Text(simName, style = style, color = colors.onSurfaceVariant)
        }
        if (delivered) Symbol(MessagingSymbol.Delivered, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun MessageContent(
    message: ConversationMessageData,
    text: LinkedText?,
    subject: String?,
    download: Pair<Int, Int>?,
    selected: Boolean,
    actions: MessageActions,
    textScale: Float,
) {
    val colors = MaterialTheme.colorScheme
    val container by
        animateColorAsState(
            when {
                selected -> colors.tertiaryContainer
                message.hasIncomingErrorStatus() -> colors.errorContainer
                message.isIncoming -> colors.surfaceContainerHigh
                else -> colors.primaryContainer
            },
            MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "bubble color",
        )
    val foreground =
        when {
            selected -> colors.onTertiaryContainer
            message.hasIncomingErrorStatus() -> colors.onErrorContainer
            message.isIncoming -> colors.onSurface
            else -> colors.onPrimaryContainer
        }
    val attachments = message.attachments
    val images = attachments.filter { it.isImage }
    val others = attachments.filterNot { it.isImage }
    val preview = text?.youTube?.takeIf { images.isEmpty() }
    val hasText = text != null || subject != null || download != null
    val blocks = (if (images.isNotEmpty() || preview != null) 1 else 0) + others.size + if (hasText) 1 else 0
    var index = 0
    fun nextShape(): Shape {
        val first = index == 0 && !message.canClusterWithPreviousMessage
        val last = index == blocks - 1 && !message.canClusterWithNextMessage
        index++
        val top = if (first) BubbleRadius else BubbleClusteredRadius
        val bottom = if (last) BubbleRadius else BubbleClusteredRadius
        return if (message.isIncoming) RoundedCornerShape(top, BubbleRadius, BubbleRadius, bottom)
        else RoundedCornerShape(BubbleRadius, top, bottom, BubbleRadius)
    }

    if (images.isNotEmpty()) {
        ImageCollage(images, nextShape(), selected, actions)
    } else if (preview != null) {
        val context = LocalContext.current
        val (thumbnail, url) = preview
        Thumbnail(
            remember(thumbnail) {
                UriImageRequestDescriptor(
                    Uri.parse(thumbnail),
                    THUMBNAIL_PIXELS,
                    MessagePartData.UNSPECIFIED_SIZE,
                    true,
                    true,
                    false,
                    0,
                    0,
                )
            },
            stringResource(R.string.video_thumbnail_view_play_button_content_description),
            16f / 9f,
            nextShape(),
            playable = true,
            onClick = { UIIntents.get().launchBrowserForUrl(context, url) },
            onLongClick = { actions.onLongClick(null) },
        )
    }
    for (part in others) {
        when {
            part.isVideo ->
                Thumbnail(
                    remember(part.contentUri) { MessagePartVideoThumbnailRequestDescriptor(part) },
                    stringResource(R.string.video_thumbnail_view_play_button_content_description),
                    aspectRatioOf(part, 16f / 9f),
                    nextShape(),
                    playable = true,
                    onClick = { actions.onOpen(part) },
                    onLongClick = { actions.onLongClick(part) },
                )
            part.isAudio ->
                Surface(
                    Modifier.combinedClickable(
                        interactionSource = null,
                        indication = null,
                        onLongClick = { actions.onLongClick(part) },
                        onClick = actions.onClick,
                    ),
                    shape = nextShape(),
                    color = container,
                    contentColor = foreground,
                ) {
                    AudioPlayer(part.contentUri, accent = foreground, onAccent = container)
                }
            part.isVCard ->
                Surface(shape = nextShape(), color = container, contentColor = foreground) {
                    ContactCard(
                        part.contentUri,
                        Modifier.combinedClickable(
                            onLongClick = { actions.onLongClick(part) },
                            onClick = { actions.onOpen(part) },
                        ),
                    )
                }
        }
    }
    if (hasText) {
        Surface(shape = nextShape(), color = container, contentColor = foreground) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (download != null) {
                    Text(
                        stringResource(download.first),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                    )
                    Text(
                        mmsInfo(LocalContext.current, message),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (subject != null) {
                    val subjectStyle = MaterialTheme.typography.titleSmallEmphasized
                    Text(
                        stringResource(R.string.conversation_message_view_subject_text) + subject,
                        style =
                            if (textScale == 1f) subjectStyle
                            else
                                subjectStyle.copy(
                                    fontSize = subjectStyle.fontSize * textScale,
                                    lineHeight = subjectStyle.lineHeight * textScale,
                                ),
                    )
                }
                if (text != null) {
                    if (selected) SelectionContainer { MessageText(text, textScale) }
                    else MessageText(text, textScale)
                }
            }
        }
    }
}

@Composable
private fun MessageText(text: LinkedText, textScale: Float) {
    val context = LocalContext.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val baseStyle = MaterialTheme.typography.bodyLarge
    val textStyle =
        if (textScale == 1f) baseStyle
        else
            baseStyle.copy(
                fontSize = baseStyle.fontSize * textScale,
                lineHeight = baseStyle.lineHeight * textScale,
            )
    val styled =
        remember(text) {
            if (text.links.isEmpty()) AnnotatedString(text.text)
            else
                buildAnnotatedString {
                    append(text.text)
                    for (link in text.links) {
                        addStyle(
                            SpanStyle(textDecoration = TextDecoration.Underline),
                            link.start,
                            link.end,
                        )
                    }
                }
        }
    fun open(link: Link) = UIIntents.get().launchBrowserForUrl(context, link.url)
    Text(
        styled,
        if (text.links.isEmpty()) Modifier
        else
            Modifier.semantics {
                    customActions =
                        text.links.map { link ->
                            CustomAccessibilityAction(text.text.substring(link.start, link.end)) {
                                open(link)
                                true
                            }
                        }
                }
                .pointerInput(text) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val result = layout ?: return@awaitEachGesture
                        val offset = result.getOffsetForPosition(down.position)
                        val link =
                            text.links.firstOrNull { offset in it.start until it.end }
                                ?: return@awaitEachGesture
                        val line = result.getLineForOffset(offset)
                        if (down.position.x > result.getLineRight(line)) return@awaitEachGesture
                        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                        if (up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) {
                            up.consume()
                            open(link)
                        }
                    }
                },
        style = textStyle,
        onTextLayout = { layout = it },
    )
}

private const val THUMBNAIL_PIXELS = 720

private fun aspectRatioOf(part: MessagePartData, fallback: Float) =
    if (part.width > 0 && part.height > 0)
        (part.width.toFloat() / part.height).coerceIn(0.5f, 2.2f)
    else fallback

@Composable
private fun Thumbnail(
    descriptor: ImageRequestDescriptor,
    description: String,
    ratio: Float,
    shape: Shape,
    modifier: Modifier = Modifier.width(260.dp).heightIn(max = 360.dp),
    playable: Boolean = false,
    selected: Boolean = false,
    overlay: String? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val image = rememberMediaImage(descriptor)
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .then(if (ratio > 0f) Modifier.aspectRatio(ratio) else Modifier)
            .clip(shape)
            .background(colors.surfaceContainerHighest)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        MediaImage(image, null, Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Symbol(
                    when {
                        image.failed -> MessagingSymbol.Error
                        playable -> MessagingSymbol.Video
                        else -> MessagingSymbol.Image
                    },
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        if (playable) {
            Surface(
                Modifier.size(56.dp),
                shape = CircleShape,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) { Symbol(MessagingSymbol.Play) }
            }
        }
        if (overlay != null) {
            Box(
                Modifier.fillMaxSize().background(colors.scrim.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    overlay,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = Color.White,
                )
            }
        }
        if (selected) {
            Box(Modifier.fillMaxSize().background(colors.tertiary.copy(alpha = 0.35f)))
        }
    }
}

@Composable
private fun ImageCollage(
    images: List<MessagePartData>,
    shape: Shape,
    selected: Boolean,
    actions: MessageActions,
) {
    val shown = images.take(MAX_COLLAGE_IMAGES)
    val description = stringResource(R.string.message_image_content_description)
    if (shown.size == 1) {
        val part = shown[0]
        Thumbnail(
            rememberPartImage(part, 260.dp),
            description,
            aspectRatioOf(part, 4f / 3f),
            shape,
            selected = selected,
            onClick = { actions.onOpen(part) },
            onLongClick = { actions.onLongClick(part) },
        )
        return
    }
    Column(
        Modifier.width(280.dp).clip(shape),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val rows =
            if (shown.size == 3) listOf(shown.take(1), shown.drop(1)) else shown.chunked(2)
        for (row in rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (part in row) {
                    val hidden = images.size - shown.size
                    Thumbnail(
                        rememberPartImage(part, if (row.size == 1) 280.dp else 140.dp),
                        description,
                        if (row.size == 1) 2f else 1f,
                        RoundedCornerShape(BubbleClusteredRadius),
                        Modifier.weight(1f),
                        selected = selected,
                        overlay =
                            if (hidden > 0 && part === shown.last())
                                stringResource(R.string.attachment_more_items, hidden)
                            else null,
                        onClick = { actions.onOpen(part) },
                        onLongClick = { actions.onLongClick(part) },
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberPartImage(
    part: MessagePartData,
    width: Dp,
): ImageRequestDescriptor {
    val pixels = with(LocalDensity.current) { width.roundToPx() }
    return remember(part.contentUri, pixels) {
        MessagePartImageRequestDescriptor(part, pixels, MessagePartData.UNSPECIFIED_SIZE, false)
    }
}

@Composable
fun DayLabel(time: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val label =
        remember(time) {
            val now = System.currentTimeMillis()
            if (now - time < 2 * DateUtils.DAY_IN_MILLIS)
                DateUtils.getRelativeTimeSpanString(time, now, DateUtils.DAY_IN_MILLIS).toString()
            else
                DateUtils.formatDateTime(
                    context,
                    time,
                    DateUtils.FORMAT_SHOW_DATE or
                        DateUtils.FORMAT_SHOW_WEEKDAY or
                        DateUtils.FORMAT_ABBREV_ALL,
                )
        }
    Text(
        label,
        modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelMediumEmphasized,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
