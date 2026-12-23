/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversationsettings

import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.database.Cursor
import android.os.Bundle
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.loader.app.LoaderManager
import com.android.messaging.R
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.data.ParticipantData
import com.android.messaging.datamodel.data.ParticipantListItemData
import com.android.messaging.datamodel.data.PeopleAndOptionsData
import com.android.messaging.datamodel.data.PeopleAndOptionsData.PeopleAndOptionsDataListener
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.common.Avatar
import com.android.messaging.ui.common.ConfirmDialog
import com.android.messaging.ui.common.ExpressiveScreen
import com.android.messaging.ui.common.GroupRow
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.SectionLabel
import com.android.messaging.ui.common.SymbolBadge
import com.android.messaging.ui.common.plusSides
import com.android.messaging.ui.conversationlist.BlockDialog
import com.android.messaging.util.ContactUtil
import com.android.messaging.util.NotificationsUtil

class PeopleAndOptionsActivity : BaseBugleActivity(), PeopleAndOptionsDataListener {
    private var participants by mutableStateOf<List<ParticipantData>>(emptyList())
    private val binding = BindingBase.createBinding<PeopleAndOptionsData>(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        val id = intent.getStringExtra(UIIntents.UI_INTENT_EXTRA_CONVERSATION_ID)
        binding.bind(DataModel.get().createPeopleAndOptionsData(id, this, this))
        binding.data.init(LoaderManager.getInstance(this), binding)
        setScreen { Content() }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (binding.isBound) binding.unbind()
    }

    override fun onOptionsCursorUpdated(data: PeopleAndOptionsData, cursor: Cursor?) {}

    override fun onParticipantsListLoaded(
        data: PeopleAndOptionsData,
        participants: List<ParticipantData>,
    ) {
        this.participants = participants.toList()
    }

    @Composable
    private fun Content() {
        val view = LocalView.current
        val other = participants.singleOrNull()
        var confirmBlock by remember { mutableStateOf(false) }
        var copy by remember { mutableStateOf<String?>(null) }
        ExpressiveScreen(getString(R.string.people_and_options_activity_title), ::finish) { padding
            ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                    contentPadding = padding.plusSides(16.dp),
                ) {
                    item { SectionLabel(stringResource(R.string.general_settings_title)) }
                    item {
                        GroupRow(
                            title =
                                stringResource(
                                    R.string.notifications_enabled_conversation_pref_title
                                ),
                            first = true,
                            last = other == null,
                            onClick = ::openNotificationSettings,
                            leading = { SymbolBadge(MessagingSymbol.Bell) },
                        )
                    }
                    if (other != null) {
                        item {
                            GroupRow(
                                title =
                                    stringResource(
                                        if (other.isBlocked) R.string.unblock_contact_title
                                        else R.string.block_contact_title,
                                        other.displayDestination,
                                    ),
                                first = false,
                                last = true,
                                onClick = {
                                    if (other.isBlocked) {
                                        binding.data.setDestinationBlocked(binding, false)
                                    } else {
                                        confirmBlock = true
                                    }
                                },
                                leading = { SymbolBadge(MessagingSymbol.Block) },
                            )
                        }
                    }
                    item { SectionLabel(stringResource(R.string.participant_list_title)) }
                    itemsIndexed(participants, key = { _, it -> it.id }) { index, participant ->
                        val person = remember(participant) { ParticipantListItemData(participant) }
                        GroupRow(
                            title = person.displayName.orEmpty(),
                            summary = person.details,
                            first = index == 0,
                            last = index == participants.size - 1,
                            onClick = {
                                ContactUtil.showOrAddContact(
                                    view,
                                    person.contactId,
                                    person.lookupKey,
                                    person.avatarUri,
                                    person.normalizedDestination,
                                )
                            },
                            onLongClick = { copy = person.details ?: person.displayName },
                            leading = { Avatar(person.avatarUri) },
                        )
                    }
                }
            }
        }
        if (confirmBlock && other != null) {
            BlockDialog(
                other.displayDestination.orEmpty(),
                onConfirm = {
                    binding.data.setDestinationBlocked(binding, true)
                    setResult(RESULT_FINISH_CONVERSATION)
                    finish()
                },
                onDismiss = { confirmBlock = false },
            )
        }
        copy?.let { text ->
            ConfirmDialog(
                title = stringResource(R.string.copy_to_clipboard_dialog_title),
                message = text,
                confirm = stringResource(R.string.copy_to_clipboard),
                symbol = MessagingSymbol.Copy,
                onConfirm = {
                    getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText(null, text))
                },
                onDismiss = { copy = null },
            )
        }
    }

    private fun openNotificationSettings() {
        NotificationsUtil.createNotificationChannelGroup(
            this,
            NotificationsUtil.CONVERSATION_GROUP_NAME,
            R.string.notification_channel_messages_title,
        )
        NotificationsUtil.createNotificationChannel(
            this,
            binding.data.conversationId,
            participants.joinToString(", ") { it.getDisplayName(true).orEmpty() },
            NotificationManager.IMPORTANCE_HIGH,
            NotificationsUtil.CONVERSATION_GROUP_NAME,
        )
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
    }

    companion object {
        const val RESULT_FINISH_CONVERSATION = RESULT_FIRST_USER
    }
}
