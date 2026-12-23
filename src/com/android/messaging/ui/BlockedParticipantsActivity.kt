/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui

import android.database.Cursor
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.loader.app.LoaderManager
import com.android.messaging.R
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.data.BlockedParticipantsData
import com.android.messaging.datamodel.data.BlockedParticipantsData.BlockedParticipantsDataListener
import com.android.messaging.datamodel.data.ParticipantListItemData
import com.android.messaging.ui.common.Avatar
import com.android.messaging.ui.common.CursorList
import com.android.messaging.ui.common.ExpressiveScreen
import com.android.messaging.ui.common.GroupRow
import com.android.messaging.ui.common.LoadingState
import com.android.messaging.ui.common.MaxContentWidth
import com.android.messaging.ui.common.plusSides

class BlockedParticipantsActivity : BaseBugleActivity(), BlockedParticipantsDataListener {
    private var participants by mutableStateOf<CursorList<ParticipantListItemData>?>(null)
    private val binding = BindingBase.createBinding<BlockedParticipantsData>(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        binding.bind(DataModel.get().createBlockedParticipantsData(this, this))
        binding.data.init(LoaderManager.getInstance(this), binding)
        setScreen { Content() }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (binding.isBound) binding.unbind()
    }

    override fun onBlockedParticipantsCursorUpdated(cursor: Cursor?) {
        participants =
            CursorList(cursor) { binding.data.createParticipantListItemData(it) }
        if (cursor != null && cursor.count == 0) finish()
    }

    @Composable
    private fun Content() {
        ExpressiveScreen(getString(R.string.blocked_contacts_title), ::finish) { padding ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val rows = participants
                if (rows == null) {
                    LoadingState(Modifier.padding(padding))
                    return@Box
                }
                LazyColumn(
                    Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                    contentPadding = padding.plusSides(16.dp),
                ) {
                    items(rows.size) { index ->
                        val row = rows[index] ?: return@items
                        val unblock = { row.unblock(this@BlockedParticipantsActivity) }
                        GroupRow(
                            title = row.displayName,
                            summary = row.details,
                            first = index == 0,
                            last = index == rows.size - 1,
                            onClick = unblock,
                            leading = { Avatar(row.avatarUri) },
                            trailing = {
                                TextButton(unblock) {
                                    Text(getString(R.string.tap_to_unblock_message))
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
