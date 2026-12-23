/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.appsettings

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.loader.app.LoaderManager
import com.android.messaging.R
import com.android.messaging.datamodel.DataModel
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.data.SettingsData
import com.android.messaging.datamodel.data.SettingsData.SettingsDataListener
import com.android.messaging.datamodel.data.SettingsData.SettingsItem
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.UIIntents
import com.android.messaging.ui.common.GroupRow
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.SymbolBadge
import com.android.messaging.util.PhoneUtils

class SettingsActivity : BaseBugleActivity(), SettingsDataListener {
    private var items by mutableStateOf<List<SettingsItem>>(emptyList())
    private val binding = BindingBase.createBinding<SettingsData>(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        if (PhoneUtils.getDefault().activeSubscriptionCount <= 1) {
            UIIntents.get().launchApplicationSettingsActivity(this, true)
            finish()
            return
        }
        binding.bind(DataModel.get().createSettingsData(this, this))
        binding.data.init(LoaderManager.getInstance(this), binding)
        setScreen {
            SettingsScreen(getString(R.string.settings_activity_title), ::finish) {
                items.forEachIndexed { index, item ->
                    val general = item.type == SettingsItem.TYPE_GENERAL_SETTINGS
                    GroupRow(
                        title = item.displayName,
                        summary = item.displayDetail,
                        first = index == 0,
                        last = index == items.size - 1,
                        onClick = { open(item) },
                        leading = {
                            SymbolBadge(
                                if (general) MessagingSymbol.Settings else MessagingSymbol.Sim
                            )
                        },
                    )
                }
            }
        }
    }

    private fun open(item: SettingsItem) {
        if (item.type == SettingsItem.TYPE_GENERAL_SETTINGS) {
            UIIntents.get().launchApplicationSettingsActivity(this, false)
        } else {
            UIIntents.get()
                .launchPerSubscriptionSettingsActivity(this, item.subId, item.activityTitle)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (binding.isBound) binding.unbind()
    }

    override fun onSelfParticipantDataLoaded(data: SettingsData) {
        items = data.settingsItems
    }
}
