/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.android.messaging.ui.contact

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.data.ParticipantData
import com.android.messaging.ui.common.Avatar
import com.android.messaging.ui.common.CursorList
import com.android.messaging.ui.common.EmptyState
import com.android.messaging.ui.common.ExpressiveScreen
import com.android.messaging.ui.common.GroupRow
import com.android.messaging.ui.common.LoadingState
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.SectionLabel
import com.android.messaging.ui.common.Symbol
import com.android.messaging.util.AvatarUriUtil

@Composable
fun ContactPickerScreen(controller: ContactPickerController, onBack: () -> Unit) {
    BackHandler(controller.isGroup) { controller.leaveGroup() }
    ExpressiveScreen(
        stringResource(R.string.start_new_conversation),
        onBack,
        actions = {
            if (!controller.isGroup) {
                IconButton(controller::startGroup, shapes = IconButtonDefaults.shapes()) {
                    Symbol(
                        MessagingSymbol.GroupAdd,
                        stringResource(R.string.add_more_participants_button_content_description),
                    )
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(controller.recipients.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(R.string.next)) },
                    icon = { Symbol(MessagingSymbol.Check) },
                    onClick = controller::confirm,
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
            Column(Modifier.widthIn(max = MaxContentWidth)) {
                RecipientField(
                    controller,
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
                Contacts(controller, padding.calculateBottomPadding() + 96.dp)
            }
        }
    }
}

@Composable
private fun RecipientField(controller: ContactPickerController, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    var keypad by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            FlowRow(
                Modifier.weight(1f)
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                for (participant in controller.recipients) {
                    key(participant.normalizedDestination) {
                        RecipientChip(participant) { controller.remove(participant) }
                    }
                }
                Box(
                    Modifier.weight(1f).widthIn(min = 120.dp).heightIn(min = 48.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val hint = stringResource(R.string.contact_list_empty_text)
                    if (controller.query.isEmpty() && controller.recipients.isEmpty()) {
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        controller.query,
                        controller::updateQuery,
                        Modifier.fillMaxWidth().focusRequester(focus).semantics {
                            if (controller.query.isEmpty()) contentDescription = hint
                        },
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.bodyLarge.copy(LocalContentColor.current),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions =
                            KeyboardOptions(
                                autoCorrectEnabled = false,
                                keyboardType = if (keypad) KeyboardType.Phone else KeyboardType.Text,
                                imeAction = ImeAction.Done,
                            ),
                        keyboardActions = KeyboardActions(onDone = { controller.submit() }),
                    )
                }
            }
            if (controller.query.isEmpty()) {
                IconButton(
                    {
                        keypad = !keypad
                        focus.requestFocus()
                    },
                    modifier = Modifier.padding(4.dp),
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Symbol(
                        if (keypad) MessagingSymbol.Keyboard else MessagingSymbol.Keypad,
                        stringResource(
                            R.string.numeric_text_keyboard_toggle_button_content_description
                        ),
                    )
                }
            } else {
                IconButton(
                    { controller.updateQuery("") },
                    modifier = Modifier.padding(4.dp),
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Symbol(
                        MessagingSymbol.Close,
                        stringResource(R.string.chips_text_delete_button_content_description),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipientChip(participant: ParticipantData, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = {
            Text(
                participant.getDisplayName(true).orEmpty(),
                Modifier.widthIn(max = 180.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        shape = CircleShape,
        avatar = {
            Avatar(
                remember(participant) { AvatarUriUtil.createAvatarUri(participant) },
                size = InputChipDefaults.AvatarSize,
            )
        },
        trailingIcon = {
            Symbol(
                MessagingSymbol.Close,
                stringResource(R.string.chips_delete_content_description),
                Modifier.size(18.dp),
            )
        },
    )
}

@Composable
private fun Contacts(
    controller: ContactPickerController,
    bottomPadding: Dp,
) {
    val results = controller.results
    val frequent = controller.frequent
    val all = controller.all
    val frequentLabel = stringResource(R.string.contact_picker_frequents_tab_title)
    val allLabel = stringResource(R.string.contact_picker_all_contacts_tab_title)
    val workLabel = stringResource(R.string.work_directory_display_name)
    when {
        results != null -> {}
        !controller.hasContactsPermission || (all != null && all.size == 0) -> {
            EmptyState(MessagingSymbol.Person, stringResource(R.string.contact_list_empty_text))
            return
        }
        all == null -> {
            LoadingState()
            return
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding),
    ) {
        if (results != null) {
            contacts("personal", results.personal, controller)
            if (results.work.isNotEmpty()) {
                item(key = "work label") { SectionLabel(workLabel) }
                contacts("work", results.work, controller)
            }
        } else {
            if (frequent != null && frequent.size > 0) {
                item(key = "frequent label") { SectionLabel(frequentLabel) }
                contacts("frequent", frequent, controller)
            }
            item(key = "all label") { SectionLabel(allLabel) }
            all?.let { contacts("all", it, controller) }
        }
    }
}

private fun LazyListScope.contacts(
    section: String,
    rows: List<ContactRow>,
    controller: ContactPickerController,
) {
    items(rows.size, key = { "$section $it ${rows[it].key}" }) {
        Contact(rows[it], it == 0, it == rows.size - 1, controller)
    }
}

private fun LazyListScope.contacts(
    section: String,
    rows: CursorList<ContactRow>,
    controller: ContactPickerController,
) {
    items(rows.size, key = { "$section $it" }) { index ->
        val row = rows[index] ?: return@items
        val last = index == rows.size - 1 || rows[index + 1]?.header != null
        Column {
            row.header?.let { SectionLabel(it) }
            Contact(row, index == 0 || row.header != null, last, controller)
        }
    }
}

@Composable
private fun Contact(
    row: ContactRow,
    first: Boolean,
    last: Boolean,
    controller: ContactPickerController,
) {
    val selected = controller.isSelected(row)
    GroupRow(
        title = row.name,
        first = first,
        last = last,
        summary =
            row.destination?.let { if (row.type.isNullOrEmpty()) it else it + " · " + row.type },
        onClick = { controller.pick(row) },
        selected = selected,
        leading = { Avatar(row.avatar) },
        trailing =
            when {
                selected -> {
                    { Symbol(MessagingSymbol.Check) }
                }
                row.isWork -> {
                    { Symbol(MessagingSymbol.Work, modifier = Modifier.size(20.dp)) }
                }
                else -> null
            },
    )
}
