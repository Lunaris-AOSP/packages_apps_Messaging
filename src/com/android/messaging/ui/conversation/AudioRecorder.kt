/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.conversation

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.SystemClock
import android.support.v7.mms.pdu.ContentType
import android.text.format.DateUtils
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.android.messaging.R
import com.android.messaging.datamodel.data.MessagePartData
import com.android.messaging.ui.common.MessagingSymbol
import com.android.messaging.ui.common.Symbol
import com.android.messaging.ui.mediapicker.LevelTrackingMediaRecorder
import com.android.messaging.util.LogUtil
import com.android.messaging.util.MediaUtil
import com.android.messaging.util.ThreadUtil
import com.android.messaging.util.UiUtils
import java.util.concurrent.Executors

private enum class RecordingState {
    Idle,
    Starting,
    Recording,
    Stopping,
}

private class AudioRecorder(
    private val context: Context,
    private val maxSize: () -> Int,
    private val onRecorded: (Uri) -> Unit,
) : RememberObserver, MediaRecorder.OnErrorListener, MediaRecorder.OnInfoListener {
    var state by mutableStateOf(RecordingState.Idle)
        private set

    var tooShort by mutableStateOf(false)
        private set

    val level: Int
        get() = recorder.levelSource.speechLevel.coerceAtLeast(0)

    private val recorder = LevelTrackingMediaRecorder()
    private var pressedAt = 0L
    private val finish = Runnable { finish() }

    fun press() {
        if (state != RecordingState.Idle) return
        state = RecordingState.Starting
        tooShort = false
        pressedAt = SystemClock.uptimeMillis()
        MediaUtil.get().playSound(context, R.raw.audio_initiate) {
            if (state == RecordingState.Starting) {
                state =
                    if (recorder.startRecording(this, this, maxSize())) RecordingState.Recording
                    else RecordingState.Idle
            }
        }
    }

    fun release() {
        if (SystemClock.uptimeMillis() - pressedAt < MINIMUM_DURATION_MILLIS) {
            tooShort = true
            cancel()
        } else if (state == RecordingState.Recording) {
            state = RecordingState.Stopping
            ThreadUtil.getMainThreadHandler().postDelayed(finish, ENDING_BUFFER_MILLIS)
        } else if (state == RecordingState.Starting) {
            state = RecordingState.Idle
        }
    }

    private fun finish() {
        val uri = stop()
        state = RecordingState.Idle
        MediaUtil.get().playSound(context, R.raw.audio_end, null)
        if (uri != null) onRecorded(uri)
    }

    fun cancel() {
        ThreadUtil.getMainThreadHandler().removeCallbacks(finish)
        state = RecordingState.Idle
        val uri = stop() ?: return
        val resolver = context.applicationContext.contentResolver
        Executors.newSingleThreadExecutor().apply {
            execute { resolver.delete(uri, null, null) }
            shutdown()
        }
    }

    private fun stop(): Uri? = if (recorder.isRecording) recorder.stopRecording() else null

    override fun onError(recorder: MediaRecorder?, what: Int, extra: Int) {
        LogUtil.e(LogUtil.BUGLE_TAG, "Error during audio recording what=$what, extra=$extra")
        UiUtils.showToastAtBottom(R.string.audio_recording_error)
        cancel()
    }

    override fun onInfo(recorder: MediaRecorder?, what: Int, extra: Int) {
        if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) {
            ThreadUtil.getMainThreadHandler().removeCallbacks(finish)
            finish()
        } else {
            onError(recorder, what, extra)
        }
    }

    override fun onRemembered() {}

    override fun onForgotten() = cancel()

    override fun onAbandoned() {}

    private companion object {
        const val MINIMUM_DURATION_MILLIS = 300
        const val ENDING_BUFFER_MILLIS = 500L
    }
}

@Composable
fun AudioRecorderPanel(
    maxSize: () -> Int,
    onRecorded: (MessagePartData) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val currentOnRecorded by rememberUpdatedState(onRecorded)
    val recorder =
        remember(context) {
            AudioRecorder(context, maxSize) {
                currentOnRecorded(
                    MessagePartData.createMediaMessagePart(ContentType.AUDIO_3GPP, it, 0, 0)
                )
            }
        }
    LifecycleResumeEffect(recorder) { onPauseOrDispose { recorder.cancel() } }

    val active =
        recorder.state == RecordingState.Recording || recorder.state == RecordingState.Stopping
    var level by remember { mutableFloatStateOf(0f) }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        level = 0f
        elapsed = 0L
        if (!active) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis {
                level = recorder.level / 100f
                elapsed = it - start
            }
        }
    }
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val halo by animateFloatAsState(1f + level * 0.6f, motion.fastSpatialSpec(), label = "level")
    val radius by
        animateDpAsState(if (active) 28.dp else 48.dp, motion.fastSpatialSpec(), label = "record")
    val description = stringResource(R.string.audio_record_view_content_description)
    Column(
        modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                Modifier.size(96.dp).graphicsLayer {
                    scaleX = halo
                    scaleY = halo
                },
                shape = CircleShape,
                color = colors.primary.copy(alpha = 0.18f),
            ) {}
            Surface(
                Modifier.size(96.dp)
                    .pointerInput(recorder) {
                        awaitEachGesture {
                            awaitFirstDown().consume()
                            haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            recorder.press()
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                            recorder.release()
                        }
                    }
                    .semantics {
                        contentDescription = description
                        onClick {
                            if (recorder.state == RecordingState.Idle) {
                                haptic.performHapticFeedback(
                                    HapticFeedbackType.GestureThresholdActivate
                                )
                                recorder.press()
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                recorder.release()
                            }
                            true
                        }
                    },
                shape = RoundedCornerShape(radius.coerceAtLeast(0.dp)),
                color = if (active) colors.primary else colors.primaryContainer,
                contentColor = if (active) colors.onPrimary else colors.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Symbol(MessagingSymbol.Mic, modifier = Modifier.size(36.dp))
                }
            }
        }
        val type = MaterialTheme.typography
        Text(
            if (active) DateUtils.formatElapsedTime(elapsed / 1000)
            else stringResource(R.string.audio_picker_hint_text),
            style = if (active || recorder.tooShort) type.titleMediumEmphasized else type.bodyLarge,
            color = if (recorder.tooShort) colors.primary else colors.onSurfaceVariant,
        )
    }
}
