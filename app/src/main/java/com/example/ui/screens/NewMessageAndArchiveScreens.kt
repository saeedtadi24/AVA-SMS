package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ConversationThread
import com.example.model.DeviceContact
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.ui.components.ContactAvatar
import com.example.ui.components.EmptyStateView
import com.example.ui.viewmodel.PendingSharedContent
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.smartFeatureStrings
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(
    contacts: List<DeviceContact>,
    onBack: () -> Unit,
    onSelectRecipient: (address: String, displayName: String?) -> Unit,
    sharedContent: PendingSharedContent? = null,
    recentThreads: List<ConversationThread> = emptyList(),
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    BackHandler(onBack = onBack)

    var query by rememberSaveable { mutableStateOf("") }
    val filteredRecent = remember(recentThreads, query) {
        val trimmed = query.trim()
        val sendable = recentThreads.filter { PhoneNumberUtilsExt.isSendableSmsAddress(it.address) }
        if (trimmed.isEmpty()) {
            sendable.take(8)
        } else {
            sendable.filter {
                it.displayName.contains(trimmed, ignoreCase = true) ||
                    it.address.contains(trimmed, ignoreCase = true)
            }.take(8)
        }
    }
    val filteredContacts = remember(contacts, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            contacts
        } else {
            contacts.filter {
                it.name.contains(trimmed, ignoreCase = true) ||
                    it.phoneNumber.contains(trimmed, ignoreCase = true) ||
                    it.normalizedNumber.contains(trimmed, ignoreCase = true)
            }
        }
    }

    val cleanManual = query.trim()
    val looksLikeNumber = cleanManual.length >= 3 && cleanManual.any { it.isDigit() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("new_message_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back
                        )
                    }
                },
                title = {
                    Text(
                        text = when {
                            sharedContent?.isForward == true -> if (strings.isPersian) "بازارسال پیامک" else "Forward message"
                            sharedContent != null -> fStrings.shareToTitle
                            else -> strings.newMessage
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (sharedContent != null && !sharedContent.isEmpty) {
                val isForward = sharedContent.isForward
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp)
                        .testTag("shared_content_preview_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isForward) Icons.AutoMirrored.Filled.Send else Icons.Filled.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isForward) {
                                    if (strings.isPersian) "متن پیامک برای بازارسال" else "Message to forward"
                                } else {
                                    fStrings.shareContentPreviewTitle
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            if (sharedContent.imageUris.isNotEmpty()) {
                                val countLabel = PhoneNumberUtilsExt.localizeDigits(
                                    sharedContent.imageUris.size.toString(),
                                    strings.isPersian
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = String.format(fStrings.shareImagesCountFormat, countLabel),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (sharedContent.imageUris.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(sharedContent.imageUris.distinct(), key = { it }) { uriStr ->
                                    AsyncImage(
                                        model = uriStr,
                                        contentDescription = fStrings.shareContentPreviewTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    )
                                }
                            }
                        }

                        if (sharedContent.text.isNotBlank()) {
                            Text(
                                text = sharedContent.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(strings.recipientHint) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = strings.clearSearch)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("new_message_recipient_input")
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                if (looksLikeNumber) {
                    item(key = "direct_number_action") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectRecipient(cleanManual, null) }
                                .testTag("start_direct_chat_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PersonAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Column {
                                    Text(
                                        text = "${strings.startChat} $cleanManual",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                if (sharedContent != null && filteredRecent.isNotEmpty()) {
                    item(key = "recent_chats_header") {
                        Text(
                            text = fStrings.shareRecentChatsHeader,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }

                    items(filteredRecent, key = { "recent_${it.threadId}_${it.address}" }) { thread ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectRecipient(thread.address, thread.displayName) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("share_recent_thread_${thread.threadId}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ContactAvatar(
                                displayName = thread.displayName,
                                address = thread.address,
                                photoUri = thread.photoUri,
                                category = thread.effectiveCategory,
                                size = 46.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = thread.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = PhoneNumberUtilsExt.localizeDigits(thread.address, strings.isPersian),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (filteredContacts.isNotEmpty()) {
                    item(key = "contacts_header") {
                        Text(
                            text = strings.contactsHeader,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }

                    items(filteredContacts, key = { "${it.id}_${it.normalizedNumber}" }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectRecipient(contact.phoneNumber, contact.name) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("contact_item_${contact.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ContactAvatar(
                                displayName = contact.name,
                                address = contact.phoneNumber,
                                photoUri = contact.photoUri,
                                category = SmsCategory.PERSONAL,
                                size = 46.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = contact.phoneNumber,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedScreen(
    archivedThreads: List<ConversationThread>,
    activeSims: List<SimInfo>,
    lockedConversationKeys: Set<String> = emptySet(),
    onThreadClick: (ConversationThread) -> Unit,
    onUnarchive: (ConversationThread) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val simsById = remember(activeSims) { activeSims.associateBy { it.subscriptionId } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.archived,
                            style = MaterialTheme.typography.headlineSmall
                        )
                        if (archivedThreads.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = PhoneNumberUtilsExt.localizeDigits(
                                        archivedThreads.size.toString(),
                                        strings.isPersian
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (archivedThreads.isEmpty()) {
            EmptyStateView(
                title = strings.emptyArchiveTitle,
                subtitle = strings.emptyArchiveSubtitle,
                icon = Icons.Outlined.Archive,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .testTag("archived_thread_list"),
                contentPadding = PaddingValues(
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                    top = 4.dp
                )
            ) {
                items(archivedThreads, key = { "arch_${it.threadId}" }) { thread ->
                    SwipeableArchivedRow(
                        thread = thread,
                        simInfo = if (activeSims.size > 1) simsById[thread.lastSubscriptionId] else null,
                        isLocked = PhoneNumberUtilsExt.matchKey(thread.address) in lockedConversationKeys,
                        restoreLabel = fStrings.swipeUnarchiveLabel,
                        onClick = { onThreadClick(thread) },
                        onUnarchive = { onUnarchive(thread) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeableArchivedRow(
    thread: ConversationThread,
    simInfo: SimInfo?,
    isLocked: Boolean = false,
    restoreLabel: String,
    onClick: () -> Unit,
    onUnarchive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestUnarchive by rememberUpdatedState(onUnarchive)

    val offsetX = remember(thread.threadId) { Animatable(0f) }
    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var hasCrossedThreshold by remember { mutableStateOf(false) }

    LaunchedEffect(thread.threadId, thread.isArchived) {
        if (offsetX.value != 0f) offsetX.snapTo(0f)
        hasCrossedThreshold = false
    }

    val currentOffset = offsetX.value
    val thresholdPx = (rowWidthPx * 0.33f).coerceAtLeast(110f)
    val progress = if (thresholdPx > 0f) (abs(currentOffset) / thresholdPx).coerceIn(0f, 1f) else 0f
    val isArmed = abs(currentOffset) >= thresholdPx

    val animatedBg by animateColorAsState(
        targetValue = if (isArmed) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = tween(150),
        label = "arch_swipe_bg"
    )
    val animatedFg by animateColorAsState(
        targetValue = if (isArmed) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = tween(150),
        label = "arch_swipe_fg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isArmed) 1.18f else 0.92f + (progress * 0.12f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "arch_swipe_scale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { rowWidthPx = it.width.toFloat() }
            .pointerInput(thread.threadId) {
                detectHorizontalDragGestures(
                    onDragStart = { hasCrossedThreshold = false },
                    onHorizontalDrag = { change, dragAmount ->
                        val width = if (rowWidthPx > 0f) rowWidthPx else size.width.toFloat()
                        val threshold = (width * 0.33f).coerceAtLeast(110f)
                        val maxExtent = (width * 0.50f).coerceAtLeast(threshold + 44f)
                        val isPullingPast = abs(offsetX.value) >= threshold && (offsetX.value * dragAmount) > 0f
                        val next = (offsetX.value + if (isPullingPast) dragAmount * 0.4f else dragAmount)
                            .coerceIn(-maxExtent, maxExtent)
                        if (next != 0f || offsetX.value != 0f) {
                            change.consume()
                            val crossed = abs(next) >= threshold
                            if (crossed && !hasCrossedThreshold) {
                                hasCrossedThreshold = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else if (!crossed && hasCrossedThreshold) {
                                hasCrossedThreshold = false
                            }
                            scope.launch { offsetX.snapTo(next) }
                        }
                    },
                    onDragEnd = {
                        val finalOffset = offsetX.value
                        val width = if (rowWidthPx > 0f) rowWidthPx else size.width.toFloat()
                        val threshold = (width * 0.33f).coerceAtLeast(110f)
                        val shouldRestore = abs(finalOffset) >= threshold
                        hasCrossedThreshold = false
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                        if (shouldRestore) {
                            latestUnarchive()
                        }
                    },
                    onDragCancel = {
                        hasCrossedThreshold = false
                        scope.launch {
                            offsetX.animateTo(0f)
                        }
                    }
                )
            }
    ) {
        if (abs(currentOffset) > 6f) {
            val isRevealingLeft = currentOffset > 0f
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(animatedBg)
                    .padding(horizontal = 18.dp),
                contentAlignment = if (isRevealingLeft) {
                    AbsoluteAlignment.CenterLeft
                } else {
                    AbsoluteAlignment.CenterRight
                }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Unarchive,
                        contentDescription = restoreLabel,
                        tint = animatedFg,
                        modifier = Modifier
                            .size(24.dp)
                            .scale(iconScale)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = restoreLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = animatedFg
                    )
                    Text(
                        text = if (isArmed) fStrings.swipeReleaseHint else fStrings.swipeContinueHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = animatedFg.copy(alpha = if (isArmed) 0.95f else 0.72f)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(animatedFg.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(if (isRevealingLeft) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(animatedFg.copy(alpha = if (isArmed) 0.95f else 0.65f))
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .absoluteOffset { IntOffset(offsetX.value.roundToInt(), 0) }
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ConversationRowItem(
                    thread = thread,
                    simInfo = simInfo,
                    isSelected = false,
                    isLocked = isLocked,
                    onClick = onClick,
                    onLongClick = onUnarchive
                )
            }
            FilledTonalButton(
                onClick = onUnarchive,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("unarchive_button_${thread.threadId}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Unarchive,
                    contentDescription = strings.unarchive,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = restoreLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
