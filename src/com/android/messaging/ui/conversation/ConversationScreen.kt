/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.data.ConversationMessageData
import com.android.messaging.ui.common.Avatar
import com.android.messaging.ui.common.BackButton
import com.android.messaging.ui.common.ConfirmDialog
import com.android.messaging.ui.common.ContactAvatar
import com.android.messaging.ui.common.LoadingState
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.MenuAction
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.SymbolBadge
import com.android.messaging.ui.conversationlist.BlockDialog
import com.android.messaging.util.BuglePrefs
import com.android.messaging.util.BuglePrefsKeys
import com.android.messaging.util.PhoneUtils
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val MAX_ANIMATED_ROWS = 15
private const val MIN_TEXT_SCALE = 0.85f
private const val MAX_TEXT_SCALE = 2.0f

@Composable
fun ConversationScreen(
    controller: ConversationController,
    picker: AttachmentPicker,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onPeople: () -> Unit,
) {
    val info = controller.info
    val selected = controller.selected
    val motion = MaterialTheme.motionScheme
    val list = rememberLazyListState()

    BackHandler(selected != null) { controller.select(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            AnimatedContent(
                selected != null,
                transitionSpec = {
                    fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                },
                label = "top bar",
            ) { selecting ->
                if (selecting) selected?.let { SelectionBar(controller, it) }
                else ConversationBar(controller, info, onBack, onPeople)
            }
        },
        bottomBar = {
            Box(
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Composer(
                    controller,
                    picker,
                    info.sims,
                    Modifier.widthIn(max = MaxContentWidth),
                )
            }
        },
    ) { padding ->
        val other = info.other
        val hasMessages = (controller.messages?.size ?: 0) > 0
        val showUnknownBanner =
            !controller.bannerDismissed &&
                hasMessages &&
                info.participantsLoaded &&
                other != null &&
                other.lookupKey.isNullOrEmpty() &&
                !other.isUnknownSender &&
                !other.isBlocked &&
                !other.normalizedDestination.isNullOrEmpty()
        var lastSenderLabel by remember { mutableStateOf("") }
        val currentLabel =
            other?.displayDestination?.takeIf { it.isNotEmpty() }
                ?: other?.normalizedDestination.orEmpty()
        if (currentLabel.isNotEmpty()) lastSenderLabel = currentLabel
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                showUnknownBanner,
                enter =
                    fadeIn(motion.fastEffectsSpec()) + expandVertically(motion.fastSpatialSpec()),
                exit =
                    fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
            ) {
                UnknownSenderBanner(
                    senderLabel = lastSenderLabel,
                    onAddContact = controller::addContact,
                    onBlock = controller::confirmBlockSender,
                    onDismiss = controller::dismissUnknownSenderBanner,
                )
            }
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (controller.messages == null || !info.participantsLoaded) {
                    LoadingState(Modifier.align(Alignment.Center))
                } else {
                    MessageList(controller, info, list)
                }
            }
        }
    }
    ConversationDialogs(controller)
}

private fun isSameDay(first: Long, second: Long): Boolean {
    val calendar = Calendar.getInstance()
    calendar.timeInMillis = first
    val day = calendar[Calendar.DAY_OF_YEAR]
    val year = calendar[Calendar.YEAR]
    calendar.timeInMillis = second
    return day == calendar[Calendar.DAY_OF_YEAR] && year == calendar[Calendar.YEAR]
}

@Composable
private fun MessageList(
    controller: ConversationController,
    info: ConversationInfo,
    list: LazyListState,
) {
    val messages = controller.messages ?: return
    val selected = controller.selected
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { BuglePrefs.getApplicationPrefs() }
    val pinchZoomKey = remember(context) { context.getString(R.string.pinch_zoom_pref_key) }
    val pinchZoomDefault =
        remember(context) { context.resources.getBoolean(R.bool.pinch_zoom_pref_default) }
    var textScale by remember {
        mutableFloatStateOf(
            (prefs.getInt(
                    BuglePrefsKeys.MESSAGE_TEXT_SCALE_PERCENT,
                    BuglePrefsKeys.MESSAGE_TEXT_SCALE_PERCENT_DEFAULT,
                ) / 100f)
                .coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        )
    }
    var showZoomIndicator by remember { mutableStateOf(false) }
    var zoomGeneration by remember { mutableStateOf(0) }
    LaunchedEffect(zoomGeneration) {
        if (zoomGeneration == 0) return@LaunchedEffect
        showZoomIndicator = true
        delay(1200)
        showZoomIndicator = false
    }

    var unseen by remember { mutableStateOf(false) }
    val atBottom by
        remember(list) {
            derivedStateOf {
                list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 200
            }
        }
    LaunchedEffect(atBottom) { if (atBottom) unseen = false }

    LaunchedEffect(controller, list) {
        for (request in controller.scrollRequests) {
            snapshotFlow { list.layoutInfo.totalItemsCount }
                .first { it >= (controller.messages?.size ?: 0) }
            when (request) {
                is ScrollRequest.ToMessage -> list.scrollToItem(request.index)
                is ScrollRequest.NewMessage -> {
                    val follow = list.firstVisibleItemIndex <= 1
                    if (follow || !request.incoming) list.scrollToNewest() else unseen = true
                }
            }
        }
    }

    val pinchModifier =
        Modifier.pointerInput(prefs, pinchZoomKey, pinchZoomDefault) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!prefs.getBoolean(pinchZoomKey, pinchZoomDefault)) return@awaitEachGesture
                var zoomed = false
                var snappedDefault = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressedCount = event.changes.count { it.pressed }
                    if (pressedCount >= 2) {
                        val zoom = event.calculateZoom()
                        if (abs(zoom - 1f) > 0.005f) {
                            val next = (textScale * zoom).coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
                            val nearDefault = abs(next - 1f) < 0.02f
                            if (nearDefault && !snappedDefault) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                snappedDefault = true
                            } else if (!nearDefault) {
                                snappedDefault = false
                            }
                            textScale = next
                            zoomGeneration++
                            zoomed = true
                            event.changes.forEach { it.consume() }
                        }
                    }
                } while (event.changes.any { it.pressed })
                if (zoomed) {
                    val snapped = if (abs(textScale - 1f) < 0.03f) 1f else textScale
                    textScale = snapped
                    prefs.putInt(
                        BuglePrefsKeys.MESSAGE_TEXT_SCALE_PERCENT,
                        (snapped * 100f).roundToInt(),
                    )
                }
            }
        }

    Box(Modifier.fillMaxSize().then(pinchModifier), contentAlignment = Alignment.BottomCenter) {
        LazyColumn(
            Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
            state = list,
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            items(
                messages.size,
                key = { messages.idAt(messages.size - 1 - it) },
            ) { index ->
                val position = messages.size - 1 - index
                val message = messages[position] ?: return@items
                val previous = if (position > 0) messages[position - 1] else null
                val isSelected = message.messageId == selected?.messageId
                if (isSelected) {
                    LaunchedEffect(message) { controller.refreshSelection(message) }
                }
                Column(Modifier.animateItem()) {
                    val startsDay =
                        remember(message, previous) {
                            previous == null ||
                                !isSameDay(previous.receivedTimeStamp, message.receivedTimeStamp)
                        }
                    if (startsDay) DayLabel(message.receivedTimeStamp)
                    MessageRow(
                        message,
                        info.oneOnOne,
                        if (info.sims.isEmpty()) null else controller.simOf(message),
                        isSelected,
                        remember(message) {
                            MessageActions(
                                onClick = { controller.onMessageClick(message) },
                                onLongClick = { controller.select(message, it) },
                                onOpen = { controller.openAttachment(message, it) },
                            )
                        },
                        textScale = textScale,
                    )
                }
            }
        }
        AnimatedVisibility(
            showZoomIndicator,
            Modifier.padding(top = 12.dp).align(Alignment.TopCenter),
            enter =
                fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()),
            exit =
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shadowElevation = 2.dp,
            ) {
                Text(
                    stringResource(
                        R.string.message_text_zoom_indicator,
                        (textScale * 100f).roundToInt(),
                    ),
                    Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
        }
        AnimatedVisibility(
            !atBottom,
            Modifier.padding(16.dp).align(Alignment.BottomEnd),
            enter =
                fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()),
            exit =
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) {
            val label = stringResource(R.string.in_conversation_notify_new_message_text)
            ExtendedFloatingActionButton(
                text = { Text(label) },
                icon = {
                    Symbol(
                        MessagingSymbol.Down,
                        if (unseen) null else stringResource(R.string.scroll_to_newest_message),
                    )
                },
                onClick = { scope.launch { list.scrollToNewest() } },
                expanded = unseen,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

private suspend fun LazyListState.scrollToNewest() {
    if (firstVisibleItemIndex > MAX_ANIMATED_ROWS) scrollToItem(MAX_ANIMATED_ROWS)
    animateScrollToItem(0)
}

@Composable
private fun BarFrame(content: @Composable RowScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .heightIn(min = 56.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun ConversationBar(
    controller: ConversationController,
    info: ConversationInfo,
    onBack: () -> Unit,
    onPeople: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val other = info.other
    val canCall =
        info.phoneNumber != null && remember { PhoneUtils.getDefault().isVoiceCapable }
    BarFrame {
        BackButton(onBack)
        val avatar = Modifier.padding(start = 8.dp, end = 8.dp)
        if (other != null) {
            ContactAvatar(
                info.icon,
                other.contactId,
                other.lookupKey,
                other.normalizedDestination,
                avatar,
                size = 44.dp,
            )
        } else {
            Avatar(info.icon, avatar, size = 44.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                info.name,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLargeEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val number = other?.displayDestination
            if (!number.isNullOrEmpty() && number != info.name) {
                Text(
                    number,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (canCall) {
            FilledTonalIconButton(controller::call, shapes = IconButtonDefaults.shapes()) {
                Symbol(MessagingSymbol.Call, stringResource(R.string.action_call))
            }
        }
        Box {
            IconButton({ menu = true }, shapes = IconButtonDefaults.shapes()) {
                Symbol(MessagingSymbol.More, stringResource(R.string.more_options))
            }
            DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.large) {
                fun act(action: () -> Unit) {
                    menu = false
                    action()
                }
                MenuAction(
                    MessagingSymbol.Group,
                    stringResource(R.string.action_people_and_options),
                    enabled = info.participantsLoaded,
                ) {
                    act(onPeople)
                }
                if (other != null && other.lookupKey.isNullOrEmpty()) {
                    MenuAction(
                        MessagingSymbol.PersonAdd,
                        stringResource(R.string.action_add_contact),
                    ) {
                        act(controller::addContact)
                    }
                }
                if (info.archived) {
                    MenuAction(
                        MessagingSymbol.Unarchive,
                        stringResource(R.string.action_unarchive),
                    ) {
                        act { controller.setArchived(false) }
                    }
                } else {
                    MenuAction(MessagingSymbol.Archive, stringResource(R.string.action_archive)) {
                        act { controller.setArchived(true) }
                    }
                }
                MenuAction(MessagingSymbol.Delete, stringResource(R.string.action_delete)) {
                    act(controller::confirmDelete)
                }
            }
        }
    }
}

@Composable
private fun SelectionBar(controller: ConversationController, message: ConversationMessageData) {
    var menu by remember { mutableStateOf(false) }
    BarFrame {
        FilledTonalIconButton({ controller.select(null) }, shapes = IconButtonDefaults.shapes()) {
            Symbol(MessagingSymbol.Close, stringResource(android.R.string.cancel))
        }
        Spacer(Modifier.weight(1f))
        if (message.showResendMessage) {
            BarAction(MessagingSymbol.Send, R.string.action_send) {
                controller.resend(message.messageId)
                controller.select(null)
            }
        }
        if (message.showDownloadMessage) {
            BarAction(MessagingSymbol.Download, R.string.action_download) {
                controller.download(message.messageId)
                controller.select(null)
            }
        }
        if (message.canCopyMessageToClipboard) {
            BarAction(
                MessagingSymbol.Copy,
                R.string.message_context_menu_copy_text,
                controller::copySelected,
            )
        }
        BarAction(
            MessagingSymbol.Delete,
            R.string.action_delete_message,
            controller::confirmDeleteSelected,
        )
        Box {
            BarAction(MessagingSymbol.More, R.string.more_options) { menu = true }
            DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.large) {
                fun act(action: () -> Unit) {
                    menu = false
                    action()
                }
                if (message.canForwardMessage) {
                    MenuAction(
                        MessagingSymbol.Forward,
                        stringResource(R.string.message_context_menu_forward_message),
                    ) {
                        act(controller::forwardSelected)
                    }
                    MenuAction(MessagingSymbol.Share, stringResource(R.string.action_share)) {
                        act(controller::shareSelected)
                    }
                }
                if (controller.canSaveSelected) {
                    MenuAction(MessagingSymbol.Save, stringResource(R.string.save)) {
                        act(controller::saveSelected)
                    }
                }
                MenuAction(
                    MessagingSymbol.Info,
                    stringResource(R.string.message_context_menu_view_details),
                ) {
                    act { controller.dialog = ConversationDialog.MessageDetails }
                }
            }
        }
    }
}

@Composable
private fun BarAction(symbol: MessagingSymbol, label: Int, onClick: () -> Unit) {
    IconButton(onClick, shapes = IconButtonDefaults.shapes()) {
        Symbol(symbol, stringResource(label))
    }
}

@Composable
private fun ConversationDialogs(controller: ConversationController) {
    val dismiss = { controller.dialog = null }
    when (controller.dialog) {
        null -> {}
        ConversationDialog.DeleteConversation ->
            ConfirmDialog(
                title =
                    pluralStringResource(
                        R.plurals.delete_conversations_confirmation_dialog_title,
                        1,
                    ),
                confirm = stringResource(R.string.delete_conversation_confirmation_button),
                dismiss = stringResource(R.string.delete_conversation_decline_button),
                symbol = MessagingSymbol.Delete,
                destructive = true,
                onConfirm = controller::delete,
                onDismiss = dismiss,
            )
        ConversationDialog.DeleteMessage ->
            ConfirmDialog(
                title = stringResource(R.string.delete_message_confirmation_dialog_title),
                message = stringResource(R.string.delete_message_confirmation_dialog_text),
                confirm = stringResource(R.string.delete_message_confirmation_button),
                symbol = MessagingSymbol.Delete,
                destructive = true,
                onConfirm = controller::deleteSelected,
                onDismiss = dismiss,
            )
        ConversationDialog.BlockSender ->
            BlockDialog(
                controller.info.other?.normalizedDestination.orEmpty(),
                onConfirm = controller::blockSender,
                onDismiss = dismiss,
            )
        ConversationDialog.MessageDetails -> DetailsDialog(controller, dismiss)
        ConversationDialog.SelfPhoneNumber -> PhoneNumberDialog(controller, dismiss)
        ConversationDialog.AttachmentLimit ->
            NoticeDialog(
                stringResource(R.string.mms_attachment_limit_reached),
                stringResource(R.string.attachment_limit_reached_dialog_message_when_composing),
                onConfirm = {},
                dismiss,
            )
        ConversationDialog.MessageTooLarge ->
            NoticeDialog(
                stringResource(R.string.mms_attachment_limit_reached),
                stringResource(R.string.attachment_limit_reached_dialog_message_when_sending),
                onConfirm = controller::chooseAttachments,
                dismiss,
                alternative = stringResource(R.string.attachment_limit_reached_send_anyway),
                onAlternative = { controller.send(checkSize = false) },
            )
        ConversationDialog.TooManyVideos ->
            NoticeDialog(
                stringResource(R.string.mms_attachment_limit_reached),
                stringResource(R.string.video_attachment_limit_exceeded_when_sending),
                onConfirm = controller::chooseAttachments,
                dismiss,
            )
    }
}

@Composable
private fun UnknownSenderBanner(
    senderLabel: String,
    onAddContact: () -> Unit,
    onBlock: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Surface(
        Modifier.widthIn(max = MaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SymbolBadge(MessagingSymbol.PersonAdd)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.unknown_sender_banner_title, senderLabel),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.unknown_sender_banner_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                IconButton(
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onDismiss()
                    },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Symbol(
                        MessagingSymbol.Close,
                        stringResource(R.string.unknown_sender_banner_dismiss),
                        Modifier.size(20.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onAddContact,
                    modifier = Modifier.weight(1f),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Symbol(MessagingSymbol.PersonAdd, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.action_add_contact),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = onBlock,
                    modifier = Modifier.weight(1f),
                    shapes = ButtonDefaults.shapes(),
                    colors =
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.errorContainer,
                            contentColor = colors.onErrorContainer,
                        ),
                ) {
                    Symbol(MessagingSymbol.Block, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.action_block),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    alternative: String? = null,
    onAlternative: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Symbol(MessagingSymbol.Error) },
        title = { Text(title, textAlign = TextAlign.Center) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton =
            alternative?.let {
                {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onAlternative()
                        }
                    ) {
                        Text(it)
                    }
                }
            },
    )
}

@Composable
private fun DetailsDialog(controller: ConversationController, onDismiss: () -> Unit) {
    val message = controller.selected ?: return
    val details = remember(message) { controller.detailsOf(message) }
    val close = {
        onDismiss()
        controller.select(null)
    }
    AlertDialog(
        onDismissRequest = close,
        icon = { Symbol(MessagingSymbol.Info) },
        title = { Text(stringResource(R.string.message_details_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (detail in details) {
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Text(
                            detail.label,
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(detail.value, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(close) { Text(stringResource(android.R.string.ok)) }
        },
    )
}

@Composable
private fun PhoneNumberDialog(controller: ConversationController, onDismiss: () -> Unit) {
    var number by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Symbol(MessagingSymbol.Sim) },
        title = { Text(stringResource(R.string.enter_phone_number_title)) },
        text = {
            Column {
                Text(stringResource(R.string.enter_phone_number_text))
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    number,
                    { number = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.mms_phone_number_pref_title)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    controller.saveSelfPhoneNumber(number)
                },
                shapes = ButtonDefaults.shapes(),
                enabled = number.isNotBlank(),
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
