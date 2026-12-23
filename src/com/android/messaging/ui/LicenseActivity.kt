/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.android.messaging.R
import com.android.messaging.ui.common.ExpressiveScreen
import com.android.messaging.ui.theme.MessagingTheme

class LicenseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MessagingTheme {
                ExpressiveScreen(getString(R.string.menu_license), ::finish) { padding ->
                    AndroidView(
                        factory = { WebView(it).apply { loadUrl(LICENSE_URL) } },
                        modifier = Modifier.fillMaxSize().padding(padding),
                        onRelease = WebView::destroy,
                    )
                }
            }
        }
    }

    private companion object {
        const val LICENSE_URL = "file:///android_asset/licenses.html"
    }
}
