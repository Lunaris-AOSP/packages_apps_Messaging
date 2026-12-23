/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.contact

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.loader.app.LoaderManager
import com.android.ex.chips.RecipientEntry
import com.android.messaging.R
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.action.ActionMonitor
import com.android.messaging.datamodel.action.GetOrCreateConversationAction
import com.android.messaging.datamodel.action.GetOrCreateConversationAction.GetOrCreateConversationActionListener
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.data.ContactListItemData
import com.android.messaging.datamodel.data.ContactPickerData
import com.android.messaging.datamodel.data.ContactPickerData.ContactPickerDataListener
import com.android.messaging.datamodel.data.ParticipantData
import com.android.messaging.ui.common.CursorList
import com.android.messaging.ui.common.LoaderScope
import com.android.messaging.util.AvatarUriUtil
import com.android.messaging.util.ContactRecipientEntryUtils
import com.android.messaging.util.ContactUtil
import com.android.messaging.util.LogUtil
import com.android.messaging.util.PhoneUtils
import com.android.messaging.util.UiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ContactRow(
    context: Context,
    val entry: RecipientEntry,
    val isWork: Boolean,
    val header: String? = null,
) {
    val participant: ParticipantData = ParticipantData.getFromRecipientEntry(entry)
    val key: String = participant.normalizedDestination ?: entry.destination
    val name: String = ContactRecipientEntryUtils.getDisplayNameForContactList(entry).orEmpty()
    val avatar: Uri = AvatarUriUtil.createAvatarUri(participant)

    val destination: String? =
        if (
            ContactRecipientEntryUtils.isSendToDestinationContact(entry) ||
                ContactRecipientEntryUtils.isAvatarAndNumberOnlyContact(entry)
        )
            null
        else ContactRecipientEntryUtils.formatDestination(entry)

    val type: String? =
        destination?.let {
            Phone.getTypeLabel(context.resources, entry.destinationType, entry.destinationLabel)
                .toString()
        }
}

class SearchResults(val query: String, val personal: List<ContactRow>, val work: List<ContactRow>)

class ContactPickerController(
    private val activity: ComponentActivity,
    state: Bundle?,
    private val onConversation: (String) -> Unit,
) : ContactPickerDataListener, GetOrCreateConversationActionListener {
    var frequent by mutableStateOf<CursorList<ContactRow>?>(null)
        private set

    var all by mutableStateOf<CursorList<ContactRow>?>(null)
        private set

    var query by mutableStateOf(state?.getString(KEY_QUERY).orEmpty())
        private set

    var results by mutableStateOf<SearchResults?>(null)
        private set

    var isGroup by mutableStateOf(state?.getBoolean(KEY_GROUP) == true)
        private set

    val recipients =
        mutableStateListOf<ParticipantData>().apply {
            state
                ?.getParcelableArrayList(KEY_RECIPIENTS, ParticipantData::class.java)
                ?.let(::addAll)
        }

    val hasContactsPermission = ContactUtil.hasReadContactsPermission()

    private val loaders = LoaderScope(activity)
    private val binding = BindingBase.createBinding<ContactPickerData>(this)
    private var monitor: ActionMonitor? = null
    private var searchJob: Job? = null

    init {
        if (hasContactsPermission) {
            binding.bind(DataModel.get().createContactPickerData(activity, this))
            binding.data.init(LoaderManager.getInstance(loaders), binding)
        }
        if (query.isNotEmpty()) search(query)
    }

    fun save(state: Bundle) {
        state.putString(KEY_QUERY, query)
        state.putBoolean(KEY_GROUP, isGroup)
        state.putParcelableArrayList(KEY_RECIPIENTS, ArrayList(recipients))
    }

    fun close() {
        if (binding.isBound) binding.unbind()
        monitor?.unregister()
        monitor = null
        loaders.clear()
    }

    override fun onAllContactsCursorUpdated(data: Cursor?) {
        all = data?.let { cursor -> CursorList(cursor) { bindRow(it, withHeader = true) } }
    }

    override fun onFrequentContactsCursorUpdated(data: Cursor?) {
        frequent = data?.let { cursor -> CursorList(cursor) { bindRow(it, withHeader = false) } }
    }

    override fun onContactCustomColorLoaded(data: ContactPickerData) {}

    private fun bindRow(cursor: Cursor, withHeader: Boolean): ContactRow {
        val letter = if (withHeader) initialOf(cursor) else null
        val header =
            when {
                letter == null -> null
                cursor.isFirst -> letter
                else -> {
                    cursor.moveToPrevious()
                    val previous = initialOf(cursor)
                    cursor.moveToNext()
                    letter.takeIf { it != previous }
                }
            }
        val item = ContactListItemData().apply { bind(cursor, header) }
        return ContactRow(activity, item.recipientEntry, item.isWorkContact, header)
    }

    private fun initialOf(cursor: Cursor): String {
        val first = cursor.getString(ContactUtil.INDEX_SORT_KEY)?.trim()?.firstOrNull()
        return if (first != null && first.isLetter()) first.uppercase() else "#"
    }

    fun updateQuery(value: String) {
        val parts = value.split(',', ';', '\n').map(String::trim)
        if (parts.size > 1) {
            val complete = parts.dropLast(1).filter(String::isNotEmpty)
            val (valid, invalid) = complete.partition(PhoneUtils::isValidSmsMmsDestination)
            if (valid.isNotEmpty()) isGroup = true
            valid.forEach { add(participantOf(it)) }
            if (invalid.isNotEmpty()) {
                UiUtils.showToast(R.plurals.add_invalid_contact_error, invalid.size)
            }
            search(parts.last())
        } else {
            search(value)
        }
    }

    private fun participantOf(destination: String) =
        ParticipantData.getFromRecipientEntry(
            ContactRecipientEntryUtils.constructSendToDestinationEntry(destination)
        )

    private fun search(value: String) {
        query = value
        searchJob?.cancel()
        val text = value.trim()
        if (text.isEmpty()) {
            results = null
            return
        }
        searchJob =
            activity.lifecycleScope.launch {
                delay(SEARCH_DELAY_MILLIS)
                results = withContext(Dispatchers.IO) { find(text) }
            }
    }

    private fun find(text: String): SearchResults {
        val typed =
            if (PhoneUtils.isValidSmsMmsDestination(text))
                listOf(
                    ContactRow(
                        activity,
                        ContactRecipientEntryUtils.constructSendToDestinationEntry(text),
                        isWork = false,
                    )
                )
            else emptyList()
        if (!hasContactsPermission) return SearchResults(text, typed, emptyList())
        return SearchResults(
            text,
            typed +
                read(
                    ContactUtil.filterDestination(activity, text).performSynchronousQuery(),
                    isWork = false,
                ),
            read(
                ContactUtil.filterDestinationEnterprise(activity, text).performSynchronousQuery(),
                isWork = true,
            ),
        )
    }

    private fun read(cursor: Cursor?, isWork: Boolean): List<ContactRow> =
        cursor?.use {
            buildList {
                val seen = HashSet<Long>()
                while (it.moveToNext()) {
                    val first = seen.add(it.getLong(ContactUtil.INDEX_CONTACT_ID))
                    val entry = ContactUtil.createRecipientEntryForPhoneQuery(it, first)
                    add(ContactRow(activity, entry, isWork))
                }
            }
        } ?: emptyList()

    fun isSelected(row: ContactRow) = recipients.any { it.normalizedDestination == row.key }

    fun pick(row: ContactRow) {
        if (!isGroup) {
            open(listOf(row.participant))
            return
        }
        if (!recipients.removeAll { it.normalizedDestination == row.key }) add(row.participant)
        search("")
    }

    fun remove(participant: ParticipantData) {
        recipients.remove(participant)
    }

    private fun add(participant: ParticipantData) {
        if (recipients.any { it.normalizedDestination == participant.normalizedDestination }) return
        if (ContactPickerData.getCanAddMoreParticipants(recipients.size)) recipients += participant
        else UiUtils.showToast(R.string.too_many_participants)
    }

    fun startGroup() {
        isGroup = true
    }

    fun leaveGroup() {
        isGroup = false
        recipients.clear()
    }

    fun submit() {
        val text = query.trim()
        when {
            PhoneUtils.isValidSmsMmsDestination(text) ->
                if (isGroup) {
                    add(participantOf(text))
                    search("")
                } else {
                    open(listOf(participantOf(text)))
                }
            text.isEmpty() -> confirm()
            else -> UiUtils.showToast(R.plurals.add_invalid_contact_error, 1)
        }
    }

    fun confirm() {
        if (recipients.isNotEmpty()) open(recipients.toList())
    }

    private fun open(participants: List<ParticipantData>) {
        if (ContactPickerData.isTooManyParticipants(participants.size)) {
            UiUtils.showToast(R.string.too_many_participants)
        } else if (monitor == null) {
            monitor =
                GetOrCreateConversationAction.getOrCreateConversation(
                    ArrayList(participants),
                    null,
                    this,
                )
        }
    }

    override fun onGetOrCreateConversationSucceeded(
        monitor: ActionMonitor,
        data: Any?,
        conversationId: String,
    ) {
        this.monitor = null
        onConversation(conversationId)
    }

    override fun onGetOrCreateConversationFailed(monitor: ActionMonitor, data: Any?) {
        LogUtil.e(LogUtil.BUGLE_TAG, "onGetOrCreateConversationFailed")
        this.monitor = null
    }

    private companion object {
        const val KEY_QUERY = "contact_query"
        const val KEY_GROUP = "contact_group"
        const val KEY_RECIPIENTS = "contact_recipients"
        const val SEARCH_DELAY_MILLIS = 120L
    }
}
