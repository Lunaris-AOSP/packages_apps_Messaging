/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.android.messaging.ui.conversationlist

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.data.ConversationListItemData
import com.android.messaging.ui.common.BarItem
import com.android.messaging.ui.common.ConfirmDialog
import com.android.messaging.ui.common.CursorList
import com.android.messaging.ui.common.EmptyState
import com.android.messaging.ui.common.ExpressiveTile
import com.android.messaging.ui.common.FloatingBar
import com.android.messaging.ui.common.LoadingState
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.MenuAction
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.rememberAnimatedGroupedShape

interface ConversationListActions {
    fun open(item: ConversationListItemData)

    fun openConversation(conversationId: String, messagePosition: Int = -1)

    fun startConversation()

    fun openPreview(item: ConversationListItemData, uri: Uri, isImage: Boolean)

    fun openSettings()

    fun openBlocked()

    fun setRead(items: Collection<ConversationListItemData>, read: Boolean)

    fun markAllAsRead()

    fun setPinned(items: Collection<ConversationListItemData>, pinned: Boolean)

    fun setArchived(items: Collection<ConversationListItemData>, archived: Boolean)

    fun canDelete(): Boolean

    fun delete(items: Collection<ConversationListItemData>)

    fun addContact(item: ConversationListItemData)

    fun block(item: ConversationListItemData)

    val swipeRightDeletes: Boolean
}

@Composable
fun ConversationListScreen(
    inbox: ConversationListController,
    archive: ConversationListController,
    snackbar: SnackbarHostState,
    actions: ConversationListActions,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(SearchResults()) }
    var searching by remember { mutableStateOf(false) }
    val active = if (tab == 0) inbox else archive
    val selecting = active.selection.isNotEmpty()
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf<ConversationListItemData?>(null) }
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val inboxList = rememberLazyListState()
    val archiveList = rememberLazyListState()

    LaunchedEffect(searchOpen, searchQuery) {
        if (!searchOpen || searchQuery.isBlank()) {
            searchResults = SearchResults()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(150)
        searchResults = searchMessages(searchQuery)
        searching = false
    }

    BackHandler(searchOpen) {
        searchOpen = false
        searchQuery = ""
    }
    BackHandler(tab != 0 && !selecting && !searchOpen) { tab = 0 }
    BackHandler(selecting) { active.selection.clear() }
    TrackNewestConversation(inbox, inboxList, visible = tab == 0 && !searchOpen)

    val topBarMode =
        when {
            selecting -> 2
            searchOpen -> 1
            else -> 0
        }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            AnimatedContent(
                topBarMode,
                transitionSpec = {
                    fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                },
                label = "top bar",
            ) { mode ->
                when (mode) {
                    2 ->
                        SelectionBar(
                            active,
                            actions,
                            onDelete = { if (actions.canDelete()) confirmDelete = true },
                            onBlock = { confirmBlock = it },
                        )
                    1 ->
                        SearchTopBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onClose = {
                                searchOpen = false
                                searchQuery = ""
                            },
                        )
                    else ->
                        HomeBar(
                            tab,
                            inbox.hasBlocked,
                            hasUnread = tab == 0 && inbox.hasUnread,
                            actions,
                            onSearch = { searchOpen = true },
                        )
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                !selecting && !searchOpen,
                enter =
                    fadeIn(motion.fastEffectsSpec()) +
                        slideInVertically(motion.defaultSpatialSpec()) { it / 2 },
                exit =
                    fadeOut(motion.fastEffectsSpec()) +
                        slideOutVertically(motion.fastSpatialSpec()) { it / 2 },
            ) {
                HomeNavigation(tab, onTab = { tab = it }, onCompose = actions::startConversation)
            }
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        if (searchOpen) {
            Box(
                Modifier.fillMaxSize()
                    .padding(
                        start = padding.calculateStartPadding(direction),
                        top = padding.calculateTopPadding(),
                        end = padding.calculateEndPadding(direction),
                    )
                    .consumeWindowInsets(padding),
                contentAlignment = Alignment.TopCenter,
            ) {
                SearchResultsView(
                    query = searchQuery,
                    results = searchResults,
                    searching = searching,
                    bottomPadding = padding.calculateBottomPadding(),
                    onOpenConversation = { id -> actions.openConversation(id) },
                    onOpenMessage = { match ->
                        scope.launch {
                            val position =
                                findMessagePosition(match.conversationId, match.timestamp)
                            actions.openConversation(match.conversationId, position)
                        }
                    },
                )
            }
        } else {
            AnimatedContent(
                tab,
                Modifier.fillMaxSize()
                    .padding(
                        start = padding.calculateStartPadding(direction),
                        top = padding.calculateTopPadding(),
                        end = padding.calculateEndPadding(direction),
                    )
                    .consumeWindowInsets(padding),
                transitionSpec = {
                    val side = if (targetState > initialState) 1 else -1
                    val spatial = motion.defaultSpatialSpec<IntOffset>()
                    (fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(spatial) { side * it / 8 }) togetherWith
                        (fadeOut(motion.fastEffectsSpec()) +
                            slideOutHorizontally(spatial) { -side * it / 8 })
                },
                contentAlignment = Alignment.TopCenter,
                label = "conversations",
            ) { page ->
                val controller = if (page == 0) inbox else archive
                ConversationList(
                    conversations = controller.conversations,
                    state = if (page == 0) inboxList else archiveList,
                    bottomPadding = padding.calculateBottomPadding(),
                    empty = {
                        when {
                            controller.syncing ->
                                LoadingState(
                                    label = stringResource(R.string.conversation_list_first_sync_text)
                                )
                            page == 0 ->
                                EmptyState(
                                    MessagingSymbol.Chat,
                                    stringResource(R.string.conversation_list_empty_text),
                                )
                            else ->
                                EmptyState(
                                    MessagingSymbol.Archive,
                                    stringResource(R.string.archived_conversation_list_empty_text),
                                )
                        }
                    },
                ) { item, first, last ->
                    val isSelecting = controller.selection.isNotEmpty()
                    val selected = item.conversationId in controller.selection
                    val swipe = page == 0 && !isSelecting
                    val archiveAction =
                        SwipeAction(MessagingSymbol.Archive, R.string.action_archive, false) {
                            actions.setArchived(listOf(item), true)
                            true
                        }
                    ConversationRow(
                        item,
                        shape = rememberAnimatedGroupedShape(first, last, selected),
                        selected = selected,
                        selecting = isSelecting,
                        onClick = {
                            if (isSelecting) controller.toggleSelection(item) else actions.open(item)
                        },
                        onLongClick = { controller.toggleSelection(item) },
                        onPreview = { uri, isImage -> actions.openPreview(item, uri, isImage) },
                        swipeLeft = archiveAction.takeIf { swipe },
                        swipeRight =
                            when {
                                !swipe -> null
                                actions.swipeRightDeletes ->
                                    SwipeAction(MessagingSymbol.Delete, R.string.action_delete, true) {
                                        actions.canDelete().also { if (it) actions.delete(listOf(item)) }
                                    }
                                else -> archiveAction
                            },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        val items = active.selection.values.toList()
        ConfirmDialog(
            title =
                pluralStringResource(
                    R.plurals.delete_conversations_confirmation_dialog_title,
                    items.size,
                ),
            confirm = stringResource(R.string.delete_conversation_confirmation_button),
            dismiss = stringResource(R.string.delete_conversation_decline_button),
            symbol = MessagingSymbol.Delete,
            destructive = true,
            onConfirm = {
                actions.delete(items)
                active.selection.clear()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    confirmBlock?.let { item ->
        BlockDialog(
            item.otherParticipantNormalizedDestination.orEmpty(),
            onConfirm = {
                actions.block(item)
                active.selection.clear()
            },
            onDismiss = { confirmBlock = null },
        )
    }
}

@Composable
fun BlockDialog(destination: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = stringResource(R.string.block_confirmation_title, destination),
        message = stringResource(R.string.block_confirmation_message),
        confirm = stringResource(android.R.string.ok),
        symbol = MessagingSymbol.Block,
        destructive = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
private fun TrackNewestConversation(
    inbox: ConversationListController,
    list: LazyListState,
    visible: Boolean,
) {
    val atTop by remember(list) { derivedStateOf { !list.canScrollBackward } }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(atTop, visible, focused) {
        if (!atTop || !visible) inbox.setNewestVisible(false)
        else if (focused) inbox.setNewestVisible(true)
    }
}

@Composable
private fun HomeBar(
    tab: Int,
    hasBlocked: Boolean,
    hasUnread: Boolean,
    actions: ConversationListActions,
    onSearch: () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    BarFrame(Modifier.padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnimatedContent(
                if (tab == 0) R.string.notification_channel_messages_title
                else R.string.archived_activity_title,
                transitionSpec = {
                    fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                },
                label = "page title",
            ) {
                Text(
                    stringResource(it),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.displaySmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        IconButton(onSearch, shapes = IconButtonDefaults.shapes()) {
            Symbol(
                MessagingSymbol.Search,
                stringResource(R.string.search_messages_content_description),
            )
        }
        if (hasUnread) {
            IconButton(
                {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    actions.markAllAsRead()
                },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Symbol(
                    MessagingSymbol.Delivered,
                    stringResource(R.string.action_mark_all_as_read),
                )
            }
        }
        if (hasBlocked) {
            IconButton(actions::openBlocked, shapes = IconButtonDefaults.shapes()) {
                Symbol(MessagingSymbol.Block, stringResource(R.string.blocked_contacts_title))
            }
        }
        FilledTonalIconButton(actions::openSettings, shapes = IconButtonDefaults.shapes()) {
            Symbol(MessagingSymbol.Settings, stringResource(R.string.action_settings))
        }
    }
}

@Composable
private fun SelectionBar(
    controller: ConversationListController,
    actions: ConversationListActions,
    onDelete: () -> Unit,
    onBlock: (ConversationListItemData) -> Unit,
) {
    val items = controller.selection.values.toList()
    val single = items.singleOrNull()
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    BarFrame(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 64.dp)) {
        FilledTonalIconButton(
            { controller.selection.clear() },
            shapes = IconButtonDefaults.shapes(),
        ) {
            Symbol(MessagingSymbol.Close, stringResource(android.R.string.cancel))
        }
        Text(
            stringResource(R.string.attachment_chooser_selection, items.size),
            Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.titleLargeEmphasized,
        )
        val shouldMarkRead = items.any { !it.isRead && !it.showDraft }
        IconButton(
            {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                actions.setRead(items, shouldMarkRead)
                controller.selection.clear()
            },
            shapes = IconButtonDefaults.shapes(),
        ) {
            Symbol(
                if (shouldMarkRead) MessagingSymbol.Delivered else MessagingSymbol.MarkUnread,
                stringResource(
                    if (shouldMarkRead) R.string.action_mark_as_read
                    else R.string.action_mark_as_unread
                ),
            )
        }
        if (items.none { it.isArchived }) {
            val shouldPin = items.any { !it.isPinned }
            IconButton(
                {
                    actions.setPinned(items, shouldPin)
                    controller.selection.clear()
                },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Symbol(
                    if (shouldPin) MessagingSymbol.Pin else MessagingSymbol.Unpin,
                    stringResource(if (shouldPin) R.string.action_pin else R.string.action_unpin),
                )
            }
        }
        if (items.any { !it.isArchived }) {
            IconButton(
                {
                    actions.setArchived(items, true)
                    controller.selection.clear()
                },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Symbol(MessagingSymbol.Archive, stringResource(R.string.action_archive))
            }
        }
        if (items.any { it.isArchived }) {
            IconButton(
                {
                    actions.setArchived(items, false)
                    controller.selection.clear()
                },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Symbol(MessagingSymbol.Unarchive, stringResource(R.string.action_unarchive))
            }
        }
        IconButton(onDelete, shapes = IconButtonDefaults.shapes()) {
            Symbol(MessagingSymbol.Delete, stringResource(R.string.action_delete))
        }
        val canAdd =
            single != null && !single.isGroup && single.participantLookupKey.isNullOrEmpty()
        val canBlock =
            single?.otherParticipantNormalizedDestination != null &&
                !controller.isBlocked(single.otherParticipantNormalizedDestination)
        if (single != null && (canAdd || canBlock)) {
            Box {
                IconButton({ menu = true }, shapes = IconButtonDefaults.shapes()) {
                    Symbol(MessagingSymbol.More, stringResource(R.string.more_options))
                }
                DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.large) {
                    if (canAdd) {
                        MenuAction(
                            MessagingSymbol.PersonAdd,
                            stringResource(R.string.action_add_contact),
                        ) {
                            menu = false
                            controller.selection.clear()
                            actions.addContact(single)
                        }
                    }
                    if (canBlock) {
                        MenuAction(MessagingSymbol.Block, stringResource(R.string.action_block)) {
                            menu = false
                            onBlock(single)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarFrame(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().then(modifier),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun HomeNavigation(tab: Int, onTab: (Int) -> Unit, onCompose: () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface)))
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                )
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingBar(
                listOf(
                    BarItem(
                        MessagingSymbol.Chat,
                        stringResource(R.string.notification_channel_messages_title),
                    ),
                    BarItem(
                        MessagingSymbol.Archive,
                        stringResource(R.string.archived_activity_title),
                    ),
                ),
                tab,
                onTab,
                Modifier.weight(1f, fill = false),
            )
            ExpressiveTile(
                onCompose,
                Modifier.size(60.dp),
                restingRadius = 20.dp,
                pressedRadius = 14.dp,
                shadowElevation = 4.dp,
                contentPadding = PaddingValues(0.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Symbol(
                    MessagingSymbol.Add,
                    stringResource(R.string.start_new_conversation),
                    Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
fun ConversationList(
    conversations: CursorList<ConversationListItemData>?,
    state: LazyListState,
    bottomPadding: Dp,
    empty: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    row:
        @Composable
        LazyItemScope.(
            ConversationListItemData, first: Boolean, last: Boolean,
        ) -> Unit,
) {
    if (conversations == null) {
        LoadingState()
        return
    }
    if (conversations.size == 0) {
        empty()
        return
    }
    remember(conversations) {
        Snapshot.withoutReadObservation {
            if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) {
                state.requestScrollToItem(0)
            }
        }
    }
    LazyColumn(
        modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
        state = state,
        contentPadding =
            PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(
            conversations.size,
            key = conversations::idAt,
        ) { index ->
            conversations[index]?.let { row(it, index == 0, index == conversations.size - 1) }
        }
    }
}
