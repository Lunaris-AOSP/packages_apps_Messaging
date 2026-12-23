/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.android.messaging.R
import com.android.messaging.datamodel.MediaScratchFileProvider
import com.android.messaging.ui.common.Avatar
import com.android.messaging.ui.common.EmptyState
import com.android.messaging.ui.common.ExpressiveScreen
import com.android.messaging.ui.common.GroupRow
import com.android.messaging.ui.common.LoadingState
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.plusSides
import com.android.messaging.ui.conversation.rememberContactCard
import com.android.messaging.util.UiUtils
import com.android.messaging.util.UriUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VCardDetailActivity : BaseBugleActivity() {
    private var sharedCopy: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        val uri = intent.getParcelableExtra(UIIntents.UI_INTENT_EXTRA_VCARD_URI, Uri::class.java)
        if (uri == null) {
            finish()
            return
        }
        setScreen { Content(uri) }
    }

    @Composable
    private fun Content(uri: Uri) {
        val card = rememberContactCard(uri)
        ExpressiveScreen(
            getString(R.string.vcard_detail_activity_title),
            ::finish,
            floatingActionButton = {
                if (card.entries.isNotEmpty()) {
                    ExtendedFloatingActionButton(
                        text = { Text(getString(R.string.action_add_contact)) },
                        icon = { Symbol(MessagingSymbol.PersonAdd) },
                        onClick = { addToContacts(uri, card.name) },
                    )
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                if (card.failed) {
                    EmptyState(
                        MessagingSymbol.Error,
                        getString(R.string.failed_loading_vcard),
                        Modifier.padding(padding),
                    )
                    return@Box
                }
                if (card.entries.isEmpty()) {
                    LoadingState(Modifier.padding(padding))
                    return@Box
                }
                LazyColumn(
                    Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                    contentPadding = padding.plusSides(16.dp, bottom = 96.dp),
                ) {
                    for (entry in card.entries) {
                        val details = entry.contactInfo.map { it.displayItem }
                        item {
                            GroupRow(
                                title = entry.displayName.orEmpty(),
                                first = true,
                                last = details.isEmpty(),
                                modifier = Modifier.padding(top = 12.dp),
                                leading = { Avatar(entry.avatarUri, size = 56.dp) },
                            )
                        }
                        itemsIndexed(details) { index, detail ->
                            GroupRow(
                                title = detail.displayName.orEmpty(),
                                summary = detail.details,
                                first = false,
                                last = index == details.size - 1,
                                onClick = detail.clickIntent?.let { { open(it) } },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            UiUtils.showToastAtBottom(R.string.activity_not_found_message)
        }
    }

    private fun addToContacts(uri: Uri, name: String?) {
        lifecycleScope.launch {
            val copy =
                sharedCopy
                    ?: withContext(Dispatchers.IO) { UriUtil.persistContentToScratchSpace(uri) }
                    ?: return@launch
            sharedCopy = copy
            MediaScratchFileProvider.addUriToDisplayNameEntry(copy, name)
            UIIntents.get().launchSaveVCardToContactsActivity(this@VCardDetailActivity, copy)
        }
    }
}
