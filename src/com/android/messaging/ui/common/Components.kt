/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.android.messaging.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.messaging.R

val GroupOuterRadius = 24.dp
val GroupInnerRadius = 6.dp

val MaxContentWidth = 840.dp

fun groupedShape(first: Boolean, last: Boolean): RoundedCornerShape {
    val top = if (first) GroupOuterRadius else GroupInnerRadius
    val bottom = if (last) GroupOuterRadius else GroupInnerRadius
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
fun rememberAnimatedGroupedShape(first: Boolean, last: Boolean, detached: Boolean): Shape {
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val top by
        animateDpAsState(
            if (first || detached) GroupOuterRadius else GroupInnerRadius,
            spec,
            label = "group top",
        )
    val bottom by
        animateDpAsState(
            if (last || detached) GroupOuterRadius else GroupInnerRadius,
            spec,
            label = "group bottom",
        )
    val safeTop = top.coerceAtLeast(0.dp)
    val safeBottom = bottom.coerceAtLeast(0.dp)
    return RoundedCornerShape(safeTop, safeTop, safeBottom, safeBottom)
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun Emblem(symbol: MessagingSymbol, modifier: Modifier = Modifier) {
    Surface(
        modifier,
        shape = MaterialShapes.Cookie9Sided.toShape(),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Symbol(symbol, modifier = Modifier.fillMaxSize(0.44f))
        }
    }
}

@Composable
fun EmptyState(symbol: MessagingSymbol, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Emblem(symbol, Modifier.size(96.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier, label: String? = null) {
    Column(
        modifier.fillMaxWidth().padding(56.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LoadingIndicator(Modifier.size(64.dp))
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalIconButton(onBack, shapes = IconButtonDefaults.shapes(), modifier = modifier) {
        Symbol(MessagingSymbol.Back, stringResource(R.string.back))
    }
}

@Composable
fun ExpressiveScreen(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
        floatingActionButton = floatingActionButton,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(
                    Modifier.fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 20.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BackButton(onBack)
                        Box(Modifier.weight(1f))
                        actions()
                    }
                    Text(
                        title,
                        Modifier.padding(start = 4.dp, top = 12.dp, bottom = 16.dp).semantics {
                            heading()
                        },
                        style = MaterialTheme.typography.headlineLargeEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        content = content,
    )
}

@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, pressedScale: Float = 0.96f): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            if (pressed) pressedScale else 1f,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "press scale",
        )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun ExpressiveTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    restingRadius: Dp = 28.dp,
    pressedRadius: Dp = 16.dp,
    shadowElevation: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val radius by
        animateDpAsState(
            if (pressed) pressedRadius else restingRadius,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "tile corner",
        )
    Surface(
        modifier.pressScale(interaction).alpha(if (enabled) 1f else 0.38f),
        shape = RoundedCornerShape(radius.coerceAtLeast(0.dp)),
        color = color,
        contentColor = contentColor,
        shadowElevation = shadowElevation,
    ) {
        Row(
            Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 56.dp)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClick()
                    },
                )
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

class BarItem(val symbol: MessagingSymbol, val label: String)

@Composable
fun FloatingBar(
    items: List<BarItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.widthIn(max = 320.dp),
        shape = CircleShape,
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f)),
        shadowElevation = 3.dp,
    ) {
        Row(
            Modifier.padding(5.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val active = selected == index
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val radius by
                    animateDpAsState(
                        if (pressed) 16.dp else 28.dp,
                        motion.fastSpatialSpec(),
                        label = "nav corner",
                    )
                val weight by
                    animateFloatAsState(
                        if (active) 2.1f else 1f,
                        motion.defaultSpatialSpec(),
                        label = "nav width",
                    )
                val container by
                    animateColorAsState(
                        if (active) colors.primaryContainer
                        else colors.primaryContainer.copy(alpha = 0f),
                        motion.fastEffectsSpec(),
                        label = "nav color",
                    )
                Row(
                    Modifier.weight(weight.coerceAtLeast(0.1f))
                        .heightIn(min = 50.dp)
                        .pressScale(interaction, 0.94f)
                        .clip(RoundedCornerShape(radius.coerceAtLeast(0.dp)))
                        .background(container)
                        .selectable(
                            selected = active,
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            role = Role.Tab,
                            onClick = {
                                if (!active) {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onSelect(index)
                                }
                            },
                        )
                        .semantics { contentDescription = item.label }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompositionLocalProvider(
                        LocalContentColor provides
                            if (active) colors.onPrimaryContainer else colors.onSurfaceVariant
                    ) {
                        Symbol(item.symbol, modifier = Modifier.size(22.dp))
                        AnimatedVisibility(
                            active,
                            enter =
                                fadeIn(motion.fastEffectsSpec()) +
                                    expandHorizontally(motion.defaultSpatialSpec()),
                            exit =
                                fadeOut(motion.fastEffectsSpec()) +
                                    shrinkHorizontally(motion.fastSpatialSpec()),
                        ) {
                            Text(
                                item.label,
                                Modifier.padding(start = 8.dp).clearAndSetSemantics {},
                                style = MaterialTheme.typography.labelLargeEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SymbolBadge(symbol: MessagingSymbol, modifier: Modifier = Modifier) {
    Surface(
        modifier.size(44.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) { Symbol(symbol) }
    }
}

@Composable
fun GroupRow(
    title: String,
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier.fillMaxWidth().padding(bottom = if (last) 0.dp else 2.dp),
        shape = groupedShape(first, last),
        color =
            if (selected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .then(
                    if (onClick == null && onLongClick == null) Modifier
                    else
                        Modifier.combinedClickable(
                            enabled = enabled,
                            role = Role.Button,
                            onLongClick = onLongClick,
                            onClick = onClick ?: {},
                        )
                )
                .semantics { if (selected) this.selected = true }
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .alpha(if (enabled) 1f else 0.38f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
                if (!summary.isNullOrEmpty()) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    symbol: MessagingSymbol,
    first: Boolean,
    last: Boolean,
    summary: String? = null,
    enabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        Modifier.fillMaxWidth().padding(bottom = if (last) 0.dp else 2.dp),
        shape = groupedShape(first, last),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = {
                        haptic.performHapticFeedback(
                            if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                        )
                        onChange(it)
                    },
                )
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .alpha(if (enabled) 1f else 0.38f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SymbolBadge(symbol)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
                if (summary != null) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent =
                    if (checked) {
                        {
                            Symbol(
                                MessagingSymbol.Check,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        }
                    } else null,
            )
        }
    }
}

@Composable
fun MenuAction(symbol: MessagingSymbol, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Symbol(symbol) },
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    symbol: MessagingSymbol,
    message: String? = null,
    dismiss: String = stringResource(android.R.string.cancel),
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Symbol(symbol) },
        title = { Text(title, textAlign = TextAlign.Center) },
        text = message?.let { { Text(it) } },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                shapes = ButtonDefaults.shapes(),
                colors =
                    if (destructive)
                        ButtonDefaults.buttonColors(
                            containerColor = colors.errorContainer,
                            contentColor = colors.onErrorContainer,
                        )
                    else ButtonDefaults.buttonColors(),
            ) {
                Text(confirm)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(dismiss) } },
    )
}
