/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.common

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.messaging.R
import com.android.messaging.util.LogUtil
import com.android.messaging.util.UiUtils
import java.io.IOException

private class AudioClip(private val context: Context, private val uri: Uri) : RememberObserver {
    var playing by mutableStateOf(false)
        private set

    var position by mutableIntStateOf(0)
        private set

    var duration by mutableIntStateOf(0)
        private set

    private var player: MediaPlayer? = null
    private var prepared = false
    private var playWhenPrepared = false

    override fun onRemembered() = prepare()

    override fun onForgotten() = release()

    override fun onAbandoned() {}

    private fun prepare() {
        val player =
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
                )
                setOnPreparedListener {
                    this@AudioClip.duration = it.duration
                    prepared = true
                    if (playWhenPrepared) toggle()
                }
                setOnCompletionListener {
                    playing = false
                    position = 0
                }
                setOnErrorListener { _, what, extra ->
                    onError("what=$what, extra=$extra", null)
                    true
                }
            }
        this.player = player
        try {
            player.setDataSource(context, uri)
            player.prepareAsync()
        } catch (e: IOException) {
            onError("cannot open clip", e)
        } catch (e: SecurityException) {
            onError("cannot read clip", e)
        }
    }

    private fun onError(reason: String, cause: Exception?) {
        LogUtil.e(LogUtil.BUGLE_TAG, "audio replay failed, $reason", cause)
        if (playing || playWhenPrepared) {
            UiUtils.showToastAtBottom(R.string.audio_recording_replay_failed)
        }
        release()
    }

    fun toggle() {
        val player = player
        if (player == null) {
            playWhenPrepared = true
            prepare()
        } else if (!prepared) {
            playWhenPrepared = !playWhenPrepared
        } else if (playing) {
            player.pause()
            playing = false
        } else {
            playWhenPrepared = false
            player.start()
            playing = true
        }
    }

    fun updatePosition() {
        player?.let { if (playing) position = it.currentPosition }
    }

    private fun release() {
        player?.release()
        player = null
        prepared = false
        playWhenPrepared = false
        playing = false
        position = 0
    }
}

@Composable
fun AudioPlayer(
    uri: Uri,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    onAccent: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val context = LocalContext.current.applicationContext
    val haptic = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme
    val clip = remember(uri) { AudioClip(context, uri) }
    val buttonRadius by
        animateDpAsState(
            if (clip.playing) 12.dp else 24.dp,
            motion.fastSpatialSpec(),
            label = "audio button shape",
        )
    val seconds by
        remember(clip) {
            derivedStateOf {
                val started = clip.playing || clip.position > 0
                (if (started) clip.position else clip.duration) / 1000L
            }
        }
    if (clip.playing) {
        LaunchedEffect(clip) { while (true) withFrameMillis { clip.updatePosition() } }
    }
    Row(
        modifier.padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledIconButton(
            {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                clip.toggle()
            },
            shape = RoundedCornerShape(buttonRadius.coerceAtLeast(0.dp)),
            colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = accent,
                    contentColor = onAccent,
                ),
        ) {
            AnimatedContent(
                clip.playing,
                transitionSpec = {
                    (fadeIn(motion.fastEffectsSpec()) +
                        scaleIn(motion.fastSpatialSpec(), initialScale = 0.65f)) togetherWith
                        (fadeOut(motion.fastEffectsSpec()) +
                            scaleOut(motion.fastSpatialSpec(), targetScale = 0.65f))
                },
                label = "play pause icon",
            ) { playing ->
                if (playing)
                    Symbol(
                        MessagingSymbol.Pause,
                        stringResource(R.string.audio_pause_content_description),
                    )
                else
                    Symbol(
                        MessagingSymbol.Play,
                        stringResource(R.string.audio_play_content_description),
                    )
            }
        }
        LinearWavyProgressIndicator(
            progress = {
                if (clip.duration > 0) (clip.position.toFloat() / clip.duration).coerceIn(0f, 1f)
                else 0f
            },
            modifier = Modifier.width(112.dp),
            color = accent,
            trackColor = accent.copy(alpha = 0.24f),
        )
        Text(
            DateUtils.formatElapsedTime(seconds),
            Modifier.padding(end = 8.dp),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = LocalContentColor.current,
        )
    }
}
