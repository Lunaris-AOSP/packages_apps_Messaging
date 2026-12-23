/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversation

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.support.v7.mms.pdu.ContentType
import com.android.messaging.R
import com.android.messaging.datamodel.data.MessagePartData
import com.android.messaging.util.UiUtils
import com.android.messaging.util.UriUtil
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object SaveAttachments {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun save(context: Context, attachments: List<MessagePartData>) =
        save(context, attachments.map { it.contentUri to it.contentType })

    @JvmName("saveUris")
    fun save(context: Context, attachments: List<Pair<Uri, String>>) {
        if (attachments.isEmpty()) return
        val app = context.applicationContext
        scope.launch {
            val saved = withContext(Dispatchers.IO) { attachments.count { persist(app, it) } }
            UiUtils.showToastAtBottom(describe(app, attachments, attachments.size - saved))
        }
    }

    private fun persist(context: Context, attachment: Pair<Uri, String>): Boolean {
        val (uri, type) = attachment
        val media = isVisual(type)
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.MIME_TYPE, type)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    if (media)
                        Environment.DIRECTORY_PICTURES +
                            File.separator +
                            context.getString(R.string.app_name)
                    else Environment.DIRECTORY_DOWNLOADS,
                )
            }
        val collection =
            when {
                ContentType.isVideoType(type) -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                media -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
        val target = context.contentResolver.insert(collection, values) ?: return false
        UriUtil.persistContent(context, uri, target)
        return true
    }

    private fun isVisual(type: String) =
        ContentType.isImageType(type) || ContentType.isVideoType(type)

    private fun describe(
        context: Context,
        attachments: List<Pair<Uri, String>>,
        failed: Int,
    ): String {
        val resources = context.resources
        if (failed > 0) {
            return resources.getQuantityString(R.plurals.attachment_save_error, failed, failed)
        }
        val types = attachments.map { it.second }
        val message =
            when {
                types.none(::isVisual) -> R.plurals.attachments_saved_to_downloads
                !types.all(::isVisual) -> R.plurals.attachments_saved
                types.all(ContentType::isImageType) -> R.plurals.photos_saved_to_album
                types.all(ContentType::isVideoType) -> R.plurals.videos_saved_to_album
                else -> R.plurals.attachments_saved_to_album
            }
        return resources.getQuantityString(
            message,
            types.size,
            types.size,
            context.getString(R.string.app_name),
        )
    }
}
