/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.conversation

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract.Contacts
import android.support.v7.mms.pdu.ContentType
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.android.messaging.R
import com.android.messaging.datamodel.MediaScratchFileProvider
import com.android.messaging.datamodel.data.MessagePartData
import com.android.messaging.util.BugleGservicesKeys
import com.android.messaging.util.FileUtil
import com.android.messaging.util.ImageUtils
import com.android.messaging.util.LogUtil
import com.android.messaging.util.UiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AttachmentPicker(
    private val activity: ComponentActivity,
    private val conversation: () -> ConversationController?,
) {
    val hasCamera by lazy {
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }

    var recordingDenied by mutableStateOf(false)
        private set

    private var captureUri: Uri? = null
    private var captureVideo = false

    private val photo =
        activity.registerForActivityResult(ActivityResultContracts.TakePicture()) {
            onCaptured(it, ContentType.IMAGE_JPEG)
        }
    private val video =
        activity.registerForActivityResult(ActivityResultContracts.CaptureVideo()) {
            onCaptured(it, ContentType.VIDEO_UNSPECIFIED)
        }
    private val gallery =
        activity.registerForActivityResult(
            ActivityResultContracts.PickMultipleVisualMedia(
                BugleGservicesKeys.MMS_ATTACHMENT_LIMIT_DEFAULT
            )
        ) { uris ->
            uris.forEach(::addPicked)
        }
    private val contact =
        activity.registerForActivityResult(ActivityResultContracts.PickContact()) {
            it?.let(::addContact)
        }
    private val cameraPermission =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) capture(captureVideo)
        }
    private val audioPermission =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            recordingDenied = !it
        }

    fun save(state: Bundle) = state.putParcelable(KEY_CAPTURE_URI, captureUri)

    fun restore(state: Bundle?) {
        captureUri = state?.getParcelable(KEY_CAPTURE_URI, Uri::class.java)
    }

    fun capture(asVideo: Boolean) {
        captureVideo = asVideo
        if (!hasPermission(Manifest.permission.CAMERA)) {
            cameraPermission.launchSafely(Manifest.permission.CAMERA)
            return
        }
        val uri = MediaScratchFileProvider.buildMediaScratchSpaceUri(if (asVideo) "mp4" else "jpg")
        captureUri = uri
        (if (asVideo) video else photo).launchSafely(uri)
    }

    fun pickMedia() = gallery.launchSafely(PickVisualMediaRequest(ImageAndVideo))

    fun pickContact() = contact.launchSafely(null)

    fun requestRecording() {
        recordingDenied = false
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            audioPermission.launchSafely(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun hasPermission(permission: String) =
        activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun <T> ActivityResultLauncher<T>.launchSafely(input: T) {
        try {
            launch(input)
        } catch (e: ActivityNotFoundException) {
            LogUtil.w(LogUtil.BUGLE_TAG, "Couldn't find activity:", e)
            UiUtils.showToastAtBottom(R.string.activity_not_found_message)
        }
    }

    private fun onCaptured(success: Boolean, contentType: String) {
        val uri = captureUri ?: return
        captureUri = null
        if (success) {
            conversation()
                ?.addAttachment(
                    MessagePartData.createMediaMessagePart(
                        contentType,
                        uri,
                        MessagePartData.UNSPECIFIED_SIZE,
                        MessagePartData.UNSPECIFIED_SIZE,
                    )
                )
        } else {
            activity.lifecycleScope.launch(Dispatchers.IO) {
                activity.contentResolver.delete(uri, null, null)
            }
        }
    }

    private fun addPicked(uri: Uri) {
        if (FileUtil.isInPrivateDir(uri)) {
            LogUtil.e(LogUtil.BUGLE_TAG, "Cannot attach private file $uri")
            return
        }
        activity.lifecycleScope.launch {
            val type =
                withContext(Dispatchers.IO) {
                    ImageUtils.getContentType(activity.contentResolver, uri)
                }
            if (type != null) conversation()?.addPendingAttachment(uri, type)
        }
    }

    private fun addContact(uri: Uri) {
        activity.lifecycleScope.launch {
            val key =
                withContext(Dispatchers.IO) {
                    activity.contentResolver
                        .query(uri, arrayOf(Contacts.LOOKUP_KEY), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                } ?: return@launch
            conversation()
                ?.addPendingAttachment(
                    Uri.withAppendedPath(Contacts.CONTENT_VCARD_URI, key),
                    ContentType.TEXT_X_VCARD.lowercase(),
                )
        }
    }

    private companion object {
        const val KEY_CAPTURE_URI = "capture_uri"
    }
}
