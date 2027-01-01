package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.model.DeliveryStatus
import com.example.model.MessageReaction
import com.example.model.SmsMessage
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.ReactionKind

/**
 * Apple iOS Messages-style floating Tapback Cloud Bar with two downward thought-bubble
 * tail dots pointing toward the spotlighted message bubble.
 * Shows the 6 iconic Apple Tapbacks immediately plus a '+' button for extra emojis.
 */
@Composable
fun AppleTapbackCloudBar(
    activeMyEmoji: String?,
    isIncomingBubble: Boolean,
    onSelectReaction: (ReactionKind) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val normalizedActive = activeMyEmoji?.let { ReactionKind.normalizeEmoji(it) }
    val activeIsExtra = normalizedActive != null && ReactionKind.extraTapbacks.any {
        ReactionKind.normalizeEmoji(it.emoji) == normalizedActive
    }
    var showExtraRow by remember { mutableStateOf(activeIsExtra) }

    val cloudColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.97f)
    val cloudBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val tailAlign = if (isIncomingBubble) Alignment.Start else Alignment.End

    Column(
        horizontalAlignment = tailAlign,
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = cloudColor,
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, cloudBorder),
            modifier = Modifier.testTag("apple_tapback_reaction_bar")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    ReactionKind.quickTapbacks.forEach { kind ->
                        TapbackEmojiButton(
                            kind = kind,
                            isSelected = normalizedActive != null &&
                                normalizedActive == ReactionKind.normalizeEmoji(kind.emoji),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelectReaction(kind)
                            }
                        )
                    }
                    // Compact '+' button to expand extra iOS 18 Tapback emojis
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showExtraRow = !showExtraRow
                            }
                            .testTag("reaction_expand_more_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showExtraRow) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                        ) {
                            Icon(
                                imageVector = if (showExtraRow) Icons.Filled.Close else Icons.Filled.Add,
                                contentDescription = if (showExtraRow) "Close extra reactions" else "More reactions",
                                tint = if (showExtraRow) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showExtraRow,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        ReactionKind.extraTapbacks.forEach { kind ->
                            TapbackEmojiButton(
                                kind = kind,
                                isSelected = normalizedActive != null &&
                                    normalizedActive == ReactionKind.normalizeEmoji(kind.emoji),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSelectReaction(kind)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Apple Messages signature two downward thought-bubble tail dots
        Column(
            horizontalAlignment = tailAlign,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .offset(y = (-3).dp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(cloudColor)
                    .border(0.8.dp, cloudBorder, CircleShape)
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 5.dp)
                    .offset(y = (-1).dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(cloudColor)
                    .border(0.8.dp, cloudBorder, CircleShape)
            )
        }
    }
}

@Composable
private fun TapbackEmojiButton(
    kind: ReactionKind,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val itemScale by animateFloatAsState(
        targetValue = if (isSelected) 1.16f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tapback_item_scale_${kind.name}"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics {
                contentDescription = kind.emoji
                role = Role.Button
            }
            .clickable(onClick = onClick)
            .testTag("reaction_pick_${kind.name.lowercase()}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .scale(itemScale)
                .clip(CircleShape)
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else Color.Transparent
                )
        ) {
            Text(
                text = kind.emoji,
                fontSize = 22.sp
            )
        }
    }
}

/**
 * Iconic Apple iOS Messages Tapback thought-bubble badge pinned onto the upper-outer corner
 * of a message bubble, complete with the two signature trailing tail dots and cutout halo.
 */
@Composable
fun MessageReactionBadgesRow(
    reactions: List<MessageReaction>,
    isIncoming: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (reactions.isEmpty()) return
    val strings = LocalAppStrings.current
    val surfaceHalo = MaterialTheme.colorScheme.surface

    val popScale = remember { Animatable(0.65f) }
    val reactionKey = remember(reactions) {
        reactions.joinToString("|") { "${it.emoji}:${it.count}:${it.isFromMe}" }
    }
    LaunchedEffect(reactionKey) {
        popScale.snapTo(0.72f)
        popScale.animateTo(
            targetValue = 1.0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    Row(
        modifier = modifier.scale(popScale.value),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        reactions.forEachIndexed { index, reaction ->
            val bgColor = if (reaction.isFromMe) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            }
            val fgColor = if (reaction.isFromMe) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            val showTail = (isIncoming && index == 0) || (!isIncoming && index == reactions.lastIndex)

            Box(modifier = Modifier.padding(bottom = 3.dp)) {
                // Apple Tapback two tiny trailing tail dots curving into the bubble corner
                if (showTail) {
                    val tailAlign = if (isIncoming) Alignment.BottomStart else Alignment.BottomEnd
                    Box(
                        modifier = Modifier
                            .align(tailAlign)
                            .offset(
                                x = if (isIncoming) 2.dp else (-2).dp,
                                y = 2.dp
                            )
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(bgColor)
                            .border(1.5.dp, surfaceHalo, CircleShape)
                            .zIndex(1f)
                    )
                    Box(
                        modifier = Modifier
                            .align(tailAlign)
                            .offset(
                                x = if (isIncoming) (-2).dp else 2.dp,
                                y = 6.dp
                            )
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(bgColor)
                            .border(1.dp, surfaceHalo, CircleShape)
                            .zIndex(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = bgColor,
                    border = BorderStroke(2.dp, surfaceHalo),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onClick)
                        .testTag("message_reaction_badge_${if (isIncoming) "in" else "out"}")
                        .zIndex(2f)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (reaction.count > 1) 8.dp else 7.dp,
                            vertical = 3.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = reaction.emoji,
                            fontSize = 14.sp
                        )
                        if (reaction.count > 1) {
                            Text(
                                text = PhoneNumberUtilsExt.localizeDigits(
                                    reaction.count.toString(),
                                    strings.isPersian
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = fgColor
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen Apple iOS Messages-style Tapback Spotlight Overlay.
 * Floats the Apple Tapback Cloud Bar directly above the spotlighted message bubble
 * and a sleek translucent iOS action menu directly below it over the blurred chat backdrop.
 */
@Composable
fun AppleTapbackSpotlightOverlay(
    message: SmsMessage,
    reactions: List<MessageReaction>,
    activeMyEmoji: String?,
    textScale: Float,
    showActionsMenu: Boolean,
    isSpeakingSelected: Boolean,
    isStarred: Boolean,
    onSelectReaction: (ReactionKind) -> Unit,
    onRetrySend: () -> Unit,
    onToggleSpeak: () -> Unit,
    onToggleStar: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit = {},
    onShowDetails: () -> Unit = {},
    onSelectText: () -> Unit = {},
    onSelectMultiple: () -> Unit = {},
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isIncoming = message.isIncoming
    val entryScale = remember { Animatable(0.88f) }
    LaunchedEffect(message.id) {
        entryScale.animateTo(
            targetValue = 1.0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val bubbleShape = if (isIncoming) {
        RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
    }
    val bubbleColor = if (isIncoming) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.primary
    }
    val textColor = if (isIncoming) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onPrimary
    }
    val baseBodyStyle = MaterialTheme.typography.bodyLarge
    val scaledBodyStyle = remember(baseBodyStyle, textScale) {
        baseBodyStyle.copy(
            fontSize = baseBodyStyle.fontSize * textScale,
            lineHeight = baseBodyStyle.lineHeight * textScale
        )
    }
    val alignHorizontal = if (isIncoming) Alignment.Start else Alignment.End

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = alignHorizontal,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(entryScale.value)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                // 1. Apple Tapback Cloud Bar floating directly above the message bubble
                AppleTapbackCloudBar(
                    activeMyEmoji = activeMyEmoji,
                    isIncomingBubble = isIncoming,
                    onSelectReaction = onSelectReaction
                )

                // 2. Spotlighted actual message bubble lifted from the chat
                Box(
                    modifier = Modifier.padding(top = if (reactions.isNotEmpty()) 6.dp else 0.dp)
                ) {
                    Surface(
                        shape = bubbleShape,
                        color = bubbleColor,
                        shadowElevation = 12.dp,
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .widthIn(max = 310.dp)
                            .padding(
                                end = if (reactions.isNotEmpty() && isIncoming) 8.dp else 0.dp,
                                start = if (reactions.isNotEmpty() && !isIncoming) 8.dp else 0.dp
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            SelectionContainer(
                                modifier = Modifier
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = message.body,
                                    style = scaledBodyStyle,
                                    color = textColor
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = JalaliCalendar.formatFullDateTime(message.dateMillis, strings.isPersian),
                                style = MaterialTheme.typography.labelSmall,
                                color = textColor.copy(alpha = 0.72f),
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }

                    if (reactions.isNotEmpty()) {
                        MessageReactionBadgesRow(
                            reactions = reactions,
                            isIncoming = isIncoming,
                            onClick = {},
                            modifier = Modifier
                                .align(if (isIncoming) Alignment.TopEnd else Alignment.TopStart)
                                .offset(y = (-12).dp)
                                .zIndex(3f)
                        )
                    }
                }

                // 3. Sleek iOS translucent action menu floating directly below the spotlighted bubble
                if (showActionsMenu) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                        tonalElevation = 8.dp,
                        shadowElevation = 10.dp,
                        border = BorderStroke(
                            width = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .widthIn(min = 220.dp, max = 270.dp)
                            .heightIn(max = 360.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            if (!message.isIncoming && message.deliveryStatus == DeliveryStatus.FAILED) {
                                SpotlightActionRow(
                                    label = strings.retrySend,
                                    icon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Send,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    labelColor = MaterialTheme.colorScheme.primary,
                                    onClick = onRetrySend
                                )
                                SpotlightHairlineDivider()
                            }

                            SpotlightActionRow(
                                label = strings.copyText,
                                icon = {
                                    Icon(
                                        Icons.Filled.ContentCopy,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = onCopy
                            )
                            SpotlightHairlineDivider()

                            if (message.body.isNotBlank()) {
                                SpotlightActionRow(
                                    label = if (strings.isPersian) "بازارسال" else "Forward",
                                    icon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Forward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = onForward,
                                    modifier = Modifier.testTag("message_dialog_forward_action")
                                )
                                SpotlightHairlineDivider()
                            }

                            SpotlightActionRow(
                                label = if (strings.isPersian) "جزئیات پیامک" else "Message details",
                                icon = {
                                    Icon(
                                        Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = onShowDetails,
                                modifier = Modifier.testTag("message_dialog_details_action")
                            )
                            SpotlightHairlineDivider()

                            SpotlightActionRow(
                                label = if (strings.isPersian) "انتخاب متن (جزئی یا کامل)" else "Select Text",
                                icon = {
                                    Icon(
                                        Icons.Filled.SelectAll,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = onSelectText,
                                modifier = Modifier.testTag("message_dialog_select_text_action")
                            )
                            SpotlightHairlineDivider()

                            SpotlightActionRow(
                                label = if (strings.isPersian) "انتخاب چندتایی پیام‌ها" else "Select messages",
                                icon = {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = onSelectMultiple,
                                modifier = Modifier.testTag("message_dialog_select_multiple_action")
                            )
                            SpotlightHairlineDivider()

                            SpotlightActionRow(
                                label = if (isSpeakingSelected) strings.ttsStopSpeaking else strings.ttsSpeakMessage,
                                icon = {
                                    Icon(
                                        imageVector = if (isSpeakingSelected) Icons.Filled.Stop
                                        else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                labelColor = MaterialTheme.colorScheme.primary,
                                onClick = onToggleSpeak,
                                modifier = Modifier.testTag("message_dialog_tts_action")
                            )
                            SpotlightHairlineDivider()

                            SpotlightActionRow(
                                label = if (isStarred) strings.unstarMessage else strings.starMessage,
                                icon = {
                                    Icon(
                                        imageVector = if (isStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = onToggleStar,
                                modifier = Modifier.testTag("message_dialog_star_action")
                            )
                            SpotlightHairlineDivider()

                            SpotlightActionRow(
                                label = strings.deleteMessageTitle,
                                icon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                labelColor = MaterialTheme.colorScheme.error,
                                onClick = onDelete
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightHairlineDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}

@Composable
private fun SpotlightActionRow(
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = labelColor
        )
        icon()
    }
}
