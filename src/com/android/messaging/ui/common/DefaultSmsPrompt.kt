/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.common

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.lifecycle.lifecycleScope
import com.android.messaging.R
import com.android.messaging.ui.UIIntents
import com.android.messaging.util.LogUtil
import com.android.messaging.util.PhoneUtils
import com.android.messaging.util.UiUtils
import kotlinx.coroutines.launch

class DefaultSmsPrompt(
    private val activity: ComponentActivity,
    private val snackbar: SnackbarHostState,
) {
    private var retry: (() -> Unit)? = null
    private val launcher =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val action = retry
            retry = null
            if (it.resultCode == Activity.RESULT_OK) {
                if (action != null) action()
                else UiUtils.showToast(R.string.toast_after_setting_default_sms_app)
            }
        }

    fun explain(sending: Boolean = false, action: (() -> Unit)? = null) {
        val phone = PhoneUtils.getDefault()
        when {
            !phone.isSmsCapable -> UiUtils.showToast(R.string.sms_disabled)
            !phone.hasPreferredSmsSim -> UiUtils.showToast(R.string.no_preferred_sim_selected)
            !phone.isDefaultSmsApp ->
                activity.lifecycleScope.launch {
                    val result =
                        snackbar.showSnackbar(
                            activity.getString(
                                if (sending) R.string.requires_default_sms_app_to_send
                                else R.string.requires_default_sms_app
                            ),
                            activity.getString(R.string.requires_default_sms_change_button),
                            duration = SnackbarDuration.Long,
                        )
                    if (result == SnackbarResult.ActionPerformed) request(action)
                }
        }
    }

    fun request(action: (() -> Unit)? = null) {
        retry = action
        try {
            launcher.launch(UIIntents.get().getChangeDefaultSmsAppIntent(activity))
        } catch (e: ActivityNotFoundException) {
            LogUtil.w(LogUtil.BUGLE_TAG, "Couldn't find activity:", e)
            UiUtils.showToastAtBottom(R.string.activity_not_found_message)
        }
    }
}
