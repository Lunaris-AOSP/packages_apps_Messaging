/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversationlist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.data.ConversationListItemData
import com.android.messaging.ui.common.EmptyState
import com.android.messaging.ui.common.ExpressiveScreen
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.groupedShape

@Composable
fun PickConversationScreen(
    title: String,
    controller: ConversationListController,
    onBack: () -> Unit,
    onPick: (ConversationListItemData) -> Unit,
    onNewConversation: (() -> Unit)?,
) {
    ExpressiveScreen(
        title,
        onBack,
        floatingActionButton = {
            if (onNewConversation != null) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(R.string.share_new_message)) },
                    icon = { Symbol(MessagingSymbol.Add) },
                    onClick = onNewConversation,
                )
            }
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        Box(
            Modifier.fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            ConversationList(
                controller.conversations,
                rememberLazyListState(),
                bottomPadding = padding.calculateBottomPadding() + FabClearance,
                empty = {
                    EmptyState(
                        MessagingSymbol.Chat,
                        stringResource(R.string.conversation_list_empty_text),
                    )
                },
            ) { item, first, last ->
                ConversationRow(item, groupedShape(first, last), onClick = { onPick(item) })
            }
        }
    }
}

private val FabClearance = 72.dp
