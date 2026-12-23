/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.photoviewer

import android.content.Context
import android.content.Intent
import android.graphics.Color as PlatformColor
import android.net.Uri
import android.os.Bundle
import android.support.v7.mms.pdu.ContentType
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.datamodel.ConversationImagePartsView.PhotoViewQuery
import com.android.messaging.datamodel.MediaScratchFileProvider
import com.android.messaging.datamodel.media.UriImageRequestDescriptor
import com.android.messaging.ui.BaseBugleActivity
import com.android.messaging.ui.common.BackButton
import com.android.messaging.ui.common.MediaImage
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.common.rememberMediaImage
import com.android.messaging.ui.conversation.SaveAttachments
import com.android.messaging.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Photo(
    val uri: Uri,
    val contentType: String,
    val sender: String = "",
    val time: String = "",
) {
    val isTemporary = MediaScratchFileProvider.isMediaScratchSpaceUri(uri)
}

class PhotoViewerActivity : BaseBugleActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        enableEdgeToEdge(
            SystemBarStyle.dark(PlatformColor.TRANSPARENT),
            SystemBarStyle.dark(PlatformColor.TRANSPARENT),
        )
        val initial = intent.getParcelableExtra(EXTRA_INITIAL_URI, Uri::class.java)
        val photos = intent.getParcelableExtra(EXTRA_PHOTOS_URI, Uri::class.java)
        if (initial == null || photos == null) {
            finish()
            return
        }
        setScreen { PhotoPager(initial, photos, ::finish) }
    }

    companion object {
        private const val EXTRA_INITIAL_URI = "initial_uri"
        private const val EXTRA_PHOTOS_URI = "photos_uri"

        @JvmStatic
        fun getIntent(context: Context, initialPhoto: Uri, photosUri: Uri): Intent =
            Intent(context, PhotoViewerActivity::class.java)
                .putExtra(EXTRA_INITIAL_URI, initialPhoto)
                .putExtra(EXTRA_PHOTOS_URI, photosUri)
    }
}

private fun loadPhotos(context: Context, photos: Uri): List<Photo> =
    context.contentResolver.query(photos, PhotoViewQuery.PROJECTION, null, null, null)?.use {
        buildList {
            while (it.moveToNext()) {
                val name = it.getString(PhotoViewQuery.INDEX_SENDER_FULL_NAME)
                add(
                    Photo(
                        Uri.parse(it.getString(PhotoViewQuery.INDEX_CONTENT_URI) ?: continue),
                        it.getString(PhotoViewQuery.INDEX_CONTENT_TYPE),
                        if (name.isNullOrEmpty())
                            it.getString(PhotoViewQuery.INDEX_DISPLAY_DESTINATION).orEmpty()
                        else name,
                        Dates.getMessageTimeString(
                                it.getLong(PhotoViewQuery.INDEX_RECEIVED_TIMESTAMP)
                            )
                            .toString(),
                    )
                )
            }
        }
    } ?: emptyList()

@Composable
private fun PhotoPager(initial: Uri, photosUri: Uri, onBack: () -> Unit) {
    val context = LocalContext.current
    val photos by
        produceState(listOf(Photo(initial, ContentType.IMAGE_UNSPECIFIED)), photosUri) {
            val loaded = withContext(Dispatchers.IO) { loadPhotos(context, photosUri) }
            if (loaded.any { it.uri == initial }) value = loaded
        }
    var barsVisible by rememberSaveable { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        key(photos) {
            val pager =
                rememberPagerState(
                    initialPage = photos.indexOfFirst { it.uri == initial }.coerceAtLeast(0)
                ) {
                    photos.size
                }
            HorizontalPager(
                pager,
                Modifier.fillMaxSize(),
                pageSpacing = 16.dp,
                userScrollEnabled = !zoomed,
                key = { it },
            ) { page ->
                ZoomablePhoto(
                    photos[page].uri,
                    active = pager.settledPage == page,
                    onZoomed = { zoomed = it },
                    onTap = { barsVisible = !barsVisible },
                )
            }
            AnimatedVisibility(barsVisible, enter = fadeIn(), exit = fadeOut()) {
                PhotoBar(photos[pager.currentPage.coerceAtMost(photos.size - 1)], onBack)
            }
        }
    }
}

@Composable
private fun PhotoBar(photo: Photo, onBack: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.5f))
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(
                photo.sender,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                photo.time,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
            )
        }
        if (!photo.isTemporary) {
            FilledTonalIconButton(
                { SaveAttachments.save(context, listOf(photo.uri to photo.contentType)) },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Symbol(MessagingSymbol.Save, stringResource(R.string.save))
            }
            FilledTonalIconButton(
                {
                    val share =
                        Intent(Intent.ACTION_SEND)
                            .setType(photo.contentType)
                            .putExtra(Intent.EXTRA_STREAM, photo.uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(
                        Intent.createChooser(share, context.getText(R.string.action_share))
                    )
                },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Symbol(MessagingSymbol.Share, stringResource(R.string.action_share))
            }
        }
    }
}

private const val MAX_SCALE = 8f
private const val DOUBLE_TAP_SCALE = 2.5f
private const val MAX_IMAGE_PIXELS = 2048

private class ZoomState {
    var scale by mutableFloatStateOf(1f)
        private set

    var offset by mutableStateOf(Offset.Zero)
        private set

    var size = IntSize.Zero

    fun transform(centroid: Offset, pan: Offset, zoom: Float) {
        val target = (scale * zoom).coerceIn(1f, MAX_SCALE)
        val moved = centroid + pan - (centroid - offset) * (target / scale)
        val limitX = size.width * (target - 1f) / 2f
        val limitY = size.height * (target - 1f) / 2f
        scale = target
        offset =
            Offset(moved.x.coerceIn(-limitX, limitX), moved.y.coerceIn(-limitY, limitY))
    }

    fun centered(position: Offset) = position - Offset(size.width / 2f, size.height / 2f)

    suspend fun toggle(position: Offset) {
        val centroid = centered(position)
        val target = if (scale > 1f) 1f else DOUBLE_TAP_SCALE
        animate(scale, target, animationSpec = spring(0.9f, 380f)) { value, _ ->
            transform(centroid, Offset.Zero, value / scale)
        }
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }
}

@Composable
private fun ZoomablePhoto(
    uri: Uri,
    active: Boolean,
    onZoomed: (Boolean) -> Unit,
    onTap: () -> Unit,
) {
    val zoom = remember(uri) { ZoomState() }
    val scope = rememberCoroutineScope()
    val image =
        rememberMediaImage(
            remember(uri) { UriImageRequestDescriptor(uri, MAX_IMAGE_PIXELS, MAX_IMAGE_PIXELS) }
        )
    LaunchedEffect(active) { if (!active) zoom.reset() }
    LaunchedEffect(active, zoom.scale > 1f) { if (active) onZoomed(zoom.scale > 1f) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(uri) {
                detectTapGestures(
                    onDoubleTap = { scope.launch { zoom.toggle(it) } },
                    onTap = { onTap() },
                )
            }
            .pointerInput(uri) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    zoom.size = size
                    do {
                        val event = awaitPointerEvent()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        if (centroid.isSpecified && (event.changes.size > 1 || zoom.scale > 1f)) {
                            zoom.transform(
                                zoom.centered(centroid),
                                event.calculatePan(),
                                event.calculateZoom(),
                            )
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        MediaImage(
            image,
            stringResource(R.string.message_image_content_description),
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom.scale
                scaleY = zoom.scale
                translationX = zoom.offset.x
                translationY = zoom.offset.y
            },
            contentScale = ContentScale.Fit,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (image.failed) Symbol(MessagingSymbol.Error, modifier = Modifier.size(48.dp))
                else CircularWavyProgressIndicator()
            }
        }
    }
}
