/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.common

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.messaging.datamodel.media.AvatarRequestDescriptor
import com.android.messaging.util.AvatarUriUtil
import com.android.messaging.util.ContactUtil
import com.android.messaging.util.UriUtil

private class AvatarFace(val photo: Uri?, val letter: String?, val seed: Int)

private fun resolveFace(uri: Uri?): AvatarFace {
    if (uri == null) return AvatarFace(null, null, 0)
    if (UriUtil.isLocalResourceUri(uri)) return AvatarFace(uri, null, uri.hashCode())
    if (!AvatarUriUtil.isAvatarUri(uri)) return AvatarFace(null, null, uri.hashCode())
    if (AvatarUriUtil.getAvatarType(uri) == AvatarUriUtil.TYPE_LOCAL_RESOURCE_URI) {
        val fallback = resolveFace(AvatarUriUtil.getFallbackUri(uri))
        return AvatarFace(uri, fallback.letter, fallback.seed)
    }
    val letter = AvatarUriUtil.getName(uri)?.firstOrNull()?.uppercase()
    return AvatarFace(null, letter, AvatarUriUtil.getIdentifier(uri)?.hashCode() ?: 0)
}

@Composable
fun Avatar(
    uri: Uri?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    onClick: (() -> Unit)? = null,
) {
    val group =
        remember(uri) {
            if (
                uri != null &&
                    AvatarUriUtil.isAvatarUri(uri) &&
                    AvatarUriUtil.getAvatarType(uri) == AvatarUriUtil.TYPE_GROUP_URI
            )
                AvatarUriUtil.getGroupParticipantUris(uri).take(2).map(Uri::parse)
            else null
        }
    if (group == null) {
        AvatarTile(uri, size, modifier, onClick)
        return
    }
    Box(
        modifier.size(size).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        val memberSize = size * 0.66f
        AvatarTile(group.getOrNull(1), memberSize, Modifier.align(Alignment.TopEnd))
        AvatarTile(group.firstOrNull(), memberSize, Modifier.align(Alignment.BottomStart))
    }
}

@Composable
private fun AvatarTile(
    uri: Uri?,
    size: Dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val face = remember(uri) { resolveFace(uri) }
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val image =
        rememberMediaImage(
            remember(face, pixels) {
                face.photo?.let { AvatarRequestDescriptor(it, pixels, pixels, false) }
            }
        )
    val colors = MaterialTheme.colorScheme
    val (container, foreground) =
        when ((face.seed and Int.MAX_VALUE) % 3) {
            0 -> colors.primaryContainer to colors.onPrimaryContainer
            1 -> colors.secondaryContainer to colors.onSecondaryContainer
            else -> colors.tertiaryContainer to colors.onTertiaryContainer
        }
    Surface(
        modifier.size(size),
        shape = RoundedCornerShape(size * 0.375f),
        color = container,
        contentColor = foreground,
    ) {
        MediaImage(
            image,
            null,
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        ) {
            Box(
                Modifier.fillMaxSize().clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                if (face.letter != null) {
                    val textSize = with(LocalDensity.current) { (size * 0.44f).toSp() }
                    Text(
                        face.letter,
                        style =
                            MaterialTheme.typography.titleLargeEmphasized.copy(
                                fontSize = textSize,
                                lineHeight = textSize,
                                letterSpacing = 0.sp,
                            ),
                    )
                } else {
                    Symbol(MessagingSymbol.Person, modifier = Modifier.size(size * 0.5f))
                }
            }
        }
    }
}

@Composable
fun ContactAvatar(
    uri: Uri?,
    contactId: Long,
    lookupKey: String?,
    destination: String?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    val view = LocalView.current
    val labelled =
        modifier.semantics(mergeDescendants = true) {
            destination?.let { contentDescription = it }
            role = Role.Button
        }
    Avatar(uri, labelled, size) {
        ContactUtil.showOrAddContact(view, contactId, lookupKey, uri, destination)
    }
}
