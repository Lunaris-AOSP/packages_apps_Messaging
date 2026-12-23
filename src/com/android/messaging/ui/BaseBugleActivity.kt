/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import com.android.messaging.ui.theme.MessagingTheme
import com.android.messaging.util.BugleActivityUtil
import com.android.messaging.util.UiUtils

abstract class BaseBugleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        UiUtils.redirectToPermissionCheckIfNeeded(this)
    }

    override fun onResume() {
        super.onResume()
        BugleActivityUtil.onActivityResume(this, this)
    }

    protected fun setScreen(content: @Composable () -> Unit) {
        setContent { MessagingTheme(content) }
    }
}
