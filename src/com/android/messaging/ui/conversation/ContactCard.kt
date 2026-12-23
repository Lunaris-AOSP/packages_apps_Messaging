/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversation

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.data.PersonItemData
import com.android.messaging.datamodel.data.PersonItemData.PersonItemDataListener
import com.android.messaging.datamodel.data.VCardContactItemData
import com.android.messaging.datamodel.media.VCardResourceEntry
import com.android.messaging.ui.common.Avatar

class ContactCardState(context: Context, uri: Uri) : RememberObserver, PersonItemDataListener {
    var name by mutableStateOf<String?>(null)
        private set

    var details by mutableStateOf<String?>(null)
        private set

    var avatar by mutableStateOf<Uri?>(null)
        private set

    var entries by mutableStateOf<List<VCardResourceEntry>>(emptyList())
        private set

    var failed by mutableStateOf(false)
        private set

    private val data = DataModel.get().createVCardContactItemData(context, uri)
    private val binding = BindingBase.createBinding<VCardContactItemData>(this)

    override fun onRemembered() {
        binding.bind(data)
        data.setListener(this)
        update()
    }

    override fun onForgotten() = binding.unbind()

    override fun onAbandoned() {}

    override fun onPersonDataUpdated(data: PersonItemData) = update()

    override fun onPersonDataFailed(data: PersonItemData, exception: Exception?) {
        failed = true
        update()
    }

    private fun update() {
        name = data.displayName
        details = data.details
        avatar = data.avatarUri
        entries = data.vCardResource?.vCards.orEmpty()
    }
}

@Composable
fun rememberContactCard(uri: Uri): ContactCardState {
    val context = LocalContext.current
    return remember(uri) { ContactCardState(context, uri) }
}

@Composable
fun ContactCard(uri: Uri, modifier: Modifier = Modifier) {
    val card = rememberContactCard(uri)
    Row(
        modifier.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(card.avatar, size = 40.dp)
        Column(Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
            card.name?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            card.details?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
