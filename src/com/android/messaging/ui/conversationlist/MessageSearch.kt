/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversationlist

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.DatabaseHelper
import com.android.messaging.datamodel.DatabaseHelper.ConversationColumns
import com.android.messaging.datamodel.DatabaseHelper.MessageColumns
import com.android.messaging.datamodel.DatabaseHelper.PartColumns
import com.android.messaging.datamodel.data.MessageData
import com.android.messaging.ui.common.Avatar
import com.android.messaging.ui.common.EmptyState
import com.android.messaging.ui.common.LoadingState
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.SectionLabel
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.groupedShape
import com.android.messaging.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ConversationSearchResult(
    val conversationId: String,
    val name: String,
    val snippet: String,
    val icon: Uri?,
    val timestamp: Long,
    val isArchived: Boolean,
)

data class MessageSearchResult(
    val messageId: Long,
    val conversationId: String,
    val conversationName: String,
    val icon: Uri?,
    val matchedText: String,
    val timestamp: Long,
    val isArchived: Boolean,
)

data class SearchResults(
    val conversations: List<ConversationSearchResult> = emptyList(),
    val messages: List<MessageSearchResult> = emptyList(),
) {
    val isEmpty: Boolean
        get() = conversations.isEmpty() && messages.isEmpty()
}

private fun escapeLike(query: String): String =
    query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

suspend fun searchMessages(rawQuery: String): SearchResults =
    withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return@withContext SearchResults()
        val pattern = "%${escapeLike(trimmed)}%"
        val db = DataModel.get().database

        val conversations = mutableListOf<ConversationSearchResult>()
        val convSql =
            """
            SELECT ${ConversationColumns._ID},
                   ${ConversationColumns.NAME},
                   ${ConversationColumns.SNIPPET_TEXT},
                   ${ConversationColumns.ICON},
                   ${ConversationColumns.SORT_TIMESTAMP},
                   ${ConversationColumns.ARCHIVE_STATUS}
            FROM ${DatabaseHelper.CONVERSATIONS_TABLE}
            WHERE ${ConversationColumns.NAME} LIKE ? ESCAPE '\'
               OR ${ConversationColumns.OTHER_PARTICIPANT_NORMALIZED_DESTINATION} LIKE ? ESCAPE '\'
            ORDER BY ${ConversationColumns.SORT_TIMESTAMP} DESC
            LIMIT 25
            """
                .trimIndent()
        db.rawQuery(convSql, arrayOf(pattern, pattern))?.use { c ->
            while (c.moveToNext()) {
                conversations.add(
                    ConversationSearchResult(
                        conversationId = c.getString(0),
                        name = c.getString(1).orEmpty(),
                        snippet = c.getString(2).orEmpty(),
                        icon = c.getString(3)?.takeIf { it.isNotEmpty() }?.let(Uri::parse),
                        timestamp = c.getLong(4),
                        isArchived = c.getInt(5) != 0,
                    )
                )
            }
        }

        val messages = mutableListOf<MessageSearchResult>()
        val msgSql =
            """
            SELECT m.${MessageColumns._ID},
                   m.${MessageColumns.CONVERSATION_ID},
                   c.${ConversationColumns.NAME},
                   c.${ConversationColumns.ICON},
                   COALESCE(NULLIF(p.${PartColumns.TEXT}, ''), m.${MessageColumns.MMS_SUBJECT}, ''),
                   m.${MessageColumns.RECEIVED_TIMESTAMP},
                   c.${ConversationColumns.ARCHIVE_STATUS}
            FROM ${DatabaseHelper.MESSAGES_TABLE} AS m
            JOIN ${DatabaseHelper.CONVERSATIONS_TABLE} AS c
              ON c.${ConversationColumns._ID} = m.${MessageColumns.CONVERSATION_ID}
            LEFT JOIN ${DatabaseHelper.PARTS_TABLE} AS p
              ON p.${PartColumns.MESSAGE_ID} = m.${MessageColumns._ID}
            WHERE m.${MessageColumns.STATUS} <> ${MessageData.BUGLE_STATUS_OUTGOING_DRAFT}
              AND (p.${PartColumns.TEXT} LIKE ? ESCAPE '\'
                   OR m.${MessageColumns.MMS_SUBJECT} LIKE ? ESCAPE '\')
            GROUP BY m.${MessageColumns._ID}
            ORDER BY m.${MessageColumns.RECEIVED_TIMESTAMP} DESC
            LIMIT 50
            """
                .trimIndent()
        db.rawQuery(msgSql, arrayOf(pattern, pattern))?.use { c ->
            while (c.moveToNext()) {
                messages.add(
                    MessageSearchResult(
                        messageId = c.getLong(0),
                        conversationId = c.getString(1),
                        conversationName = c.getString(2).orEmpty(),
                        icon = c.getString(3)?.takeIf { it.isNotEmpty() }?.let(Uri::parse),
                        matchedText = c.getString(4).orEmpty(),
                        timestamp = c.getLong(5),
                        isArchived = c.getInt(6) != 0,
                    )
                )
            }
        }

        SearchResults(conversations, messages)
    }

suspend fun findMessagePosition(conversationId: String, receivedTimestamp: Long): Int =
    withContext(Dispatchers.IO) {
        val db = DataModel.get().database
        val sql =
            """
            SELECT COUNT(*)
            FROM ${DatabaseHelper.MESSAGES_TABLE}
            WHERE ${MessageColumns.CONVERSATION_ID} = ?
              AND ${MessageColumns.STATUS} <> ${MessageData.BUGLE_STATUS_OUTGOING_DRAFT}
              AND ${MessageColumns.RECEIVED_TIMESTAMP} < ?
            """
                .trimIndent()
        db.rawQuery(sql, arrayOf(conversationId, receivedTimestamp.toString()))?.use { c ->
            if (c.moveToFirst()) c.getInt(0) else -1
        } ?: -1
    }

@Composable
fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }

    Box(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.widthIn(max = MaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClose, shapes = IconButtonDefaults.shapes()) {
                    Symbol(MessagingSymbol.Back, stringResource(R.string.back))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.search_messages_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.bodyLarge.copy(LocalContentColor.current),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton({ onQueryChange("") }, shapes = IconButtonDefaults.shapes()) {
                        Symbol(
                            MessagingSymbol.Close,
                            stringResource(R.string.search_clear_content_description),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SearchResultsView(
    query: String,
    results: SearchResults,
    searching: Boolean,
    bottomPadding: Dp,
    onOpenConversation: (String) -> Unit,
    onOpenMessage: (MessageSearchResult) -> Unit,
) {
    val trimmed = query.trim()
    when {
        trimmed.isEmpty() ->
            EmptyState(MessagingSymbol.Search, stringResource(R.string.search_empty_prompt))
        searching && results.isEmpty -> LoadingState()
        results.isEmpty ->
            EmptyState(
                MessagingSymbol.Search,
                stringResource(R.string.search_no_results, trimmed),
            )
        else -> {
            val highlight = MaterialTheme.colorScheme.primary
            LazyColumn(
                Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = bottomPadding + 24.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (results.conversations.isNotEmpty()) {
                    item(key = "section_conversations") {
                        SectionLabel(stringResource(R.string.search_conversations_section))
                    }
                    itemsIndexed(
                        results.conversations,
                        key = { _, item -> "conv_${item.conversationId}" },
                    ) { index, item ->
                        SearchResultRow(
                            title = highlightedText(item.name, trimmed, highlight),
                            snippet =
                                if (item.snippet.isNotEmpty()) AnnotatedString(item.snippet)
                                else null,
                            icon = item.icon,
                            timestamp = item.timestamp,
                            isArchived = item.isArchived,
                            first = index == 0,
                            last = index == results.conversations.lastIndex,
                            onClick = { onOpenConversation(item.conversationId) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                if (results.messages.isNotEmpty()) {
                    item(key = "section_messages") {
                        SectionLabel(stringResource(R.string.search_messages_section))
                    }
                    itemsIndexed(
                        results.messages,
                        key = { _, item -> "msg_${item.messageId}" },
                    ) { index, item ->
                        SearchResultRow(
                            title = AnnotatedString(item.conversationName),
                            snippet = highlightedSnippet(item.matchedText, trimmed, highlight),
                            icon = item.icon,
                            timestamp = item.timestamp,
                            isArchived = item.isArchived,
                            first = index == 0,
                            last = index == results.messages.lastIndex,
                            onClick = { onOpenMessage(item) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    title: AnnotatedString,
    snippet: AnnotatedString?,
    icon: Uri?,
    timestamp: Long,
    isArchived: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = groupedShape(first, last),
        color = colors.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(icon, size = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isArchived) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ) {
                            Text(
                                stringResource(R.string.archived_activity_title),
                                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    if (timestamp > 0L) {
                        Text(
                            Dates.getConversationTimeString(timestamp).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                if (!snippet.isNullOrEmpty()) {
                    Text(
                        snippet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun highlightedSnippet(
    rawText: String,
    query: String,
    highlightColor: Color,
): AnnotatedString {
    val singleLine = rawText.replace('\n', ' ').trim()
    val firstIndex = singleLine.indexOf(query, ignoreCase = true)
    val windowed =
        if (firstIndex > 28) {
            "…" + singleLine.substring((firstIndex - 20).coerceAtLeast(0))
        } else {
            singleLine
        }
    return highlightedText(windowed, query, highlightColor)
}

private fun highlightedText(
    text: String,
    query: String,
    highlightColor: Color,
): AnnotatedString = buildAnnotatedString {
    append(text)
    if (query.isEmpty()) return@buildAnnotatedString
    var index = text.indexOf(query, ignoreCase = true)
    while (index >= 0) {
        addStyle(
            SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold),
            index,
            index + query.length,
        )
        index = text.indexOf(query, startIndex = index + query.length, ignoreCase = true)
    }
}
