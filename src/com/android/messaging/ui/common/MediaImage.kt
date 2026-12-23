/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.common

import android.content.Context
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.android.messaging.datamodel.binding.BindingBase
import com.android.messaging.datamodel.media.BindableMediaRequest
import com.android.messaging.datamodel.media.ImageRequestDescriptor
import com.android.messaging.datamodel.media.ImageResource
import com.android.messaging.datamodel.media.MediaRequest
import com.android.messaging.datamodel.media.MediaResourceManager
import com.android.messaging.datamodel.media.MediaResourceManager.MediaResourceLoadListener
import kotlin.math.roundToInt

private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

private class DrawablePainter(private val drawable: Drawable) : Painter(), Drawable.Callback {
    private var frame by mutableIntStateOf(0)

    override val intrinsicSize =
        if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0)
            Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
        else Size.Unspecified

    fun start() {
        drawable.callback = this
        (drawable as? Animatable)?.start()
    }

    fun stop() {
        (drawable as? Animatable)?.stop()
        drawable.callback = null
    }

    override fun DrawScope.onDraw() {
        frame
        drawIntoCanvas {
            drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            drawable.draw(it.nativeCanvas)
        }
    }

    override fun invalidateDrawable(who: Drawable) {
        frame++
    }

    override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) {
        mainHandler.postAtTime(what, who, time)
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) {
        mainHandler.removeCallbacks(what, who)
    }
}

@Stable
class MediaImageState
internal constructor(private val context: Context, private val descriptor: ImageRequestDescriptor?) :
    RememberObserver, MediaResourceLoadListener<ImageResource> {
    var painter by mutableStateOf<Painter?>(null)
        private set

    var failed by mutableStateOf(false)
        private set

    private val binding =
        BindingBase.createBinding<BindableMediaRequest<ImageResource>>(this)
    private var resource: ImageResource? = null

    override fun onRemembered() {
        if (descriptor?.key == null) return
        val request = descriptor.buildAsyncMediaRequest(context, this)
        binding.bind(request)
        MediaResourceManager.get().requestMediaResourceAsync(request)
    }

    override fun onForgotten() {
        if (binding.isBound) binding.unbind()
        (painter as? DrawablePainter)?.stop()
        painter = null
        resource?.release()
        resource = null
    }

    override fun onAbandoned() {}

    override fun onMediaResourceLoaded(
        request: MediaRequest<ImageResource>,
        resource: ImageResource,
        cached: Boolean,
    ) {
        val drawable = resource.getDrawable(context.resources)
        if (drawable == null) {
            failed = true
            return
        }
        resource.addRef()
        this.resource = resource
        painter = DrawablePainter(drawable).also { it.start() }
    }

    override fun onMediaResourceLoadError(
        request: MediaRequest<ImageResource>,
        exception: Exception?,
    ) {
        failed = true
    }
}

@Composable
fun rememberMediaImage(descriptor: ImageRequestDescriptor?): MediaImageState {
    val context = LocalContext.current
    return remember(context, descriptor?.key) { MediaImageState(context, descriptor) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MediaImage(
    state: MediaImageState,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: @Composable () -> Unit = {},
) {
    val painter = state.painter
    val alpha =
        animateFloatAsState(
            if (painter != null) 1f else 0f,
            MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "image fade",
        )
    val covered by remember(alpha) { derivedStateOf { alpha.value >= 1f } }
    Box(modifier) {
        if (painter == null || !covered) placeholder()
        if (painter != null) {
            Image(
                painter,
                contentDescription,
                Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value.coerceIn(0f, 1f) },
                contentScale = contentScale,
            )
        }
    }
}
