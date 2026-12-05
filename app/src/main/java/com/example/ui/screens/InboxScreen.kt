package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.model.ConversationThread
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ContactAvatar
import com.example.ui.components.DefaultSmsPromptBanner
import com.example.ui.components.EmptyStateView
import com.example.ui.components.PermissionOnboardingCard
import com.example.ui.components.SimPillBadge
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsReactionParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    threads: List<ConversationThread>,
    activeSims: List<SimInfo>,
    selectedCategory: SmsCategory,
    unreadCounts: Map<SmsCategory, Int>,
    searchQuery: String,
    isDefaultSmsApp: Boolean,
    hasReadSmsPermission: Boolean,
    isInitialLoading: Boolean = false,
    starredCount: Int = 0,
    selectedThreadIds: Set<Long>,
    activeThreadId: Long? = null,
    showFab: Boolean = true,
    onCategorySelected: (SmsCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onThreadClick: (ConversationThread) -> Unit,
    onThreadLongClick: (ConversationThread) -> Unit,
    onSwipeArchive: (ConversationThread) -> Unit,
    onSwipeMarkRead: (ConversationThread) -> Unit,
    onNewMessageClick: () -> Unit,
    onSetDefaultSmsClick: () -> Unit,
    onGrantPermissionsClick: () -> Unit,
    onClearSelection: () -> Unit,
    onBatchPin: () -> Unit,
    onBatchArchive: () -> Unit,
    onBatchMarkRead: () -> Unit,
    onBatchDelete: () -> Unit,
    onOpenStarred: () -> Unit = {},
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val inSelectionMode = selectedThreadIds.isNotEmpty()
    val simsById = remember(activeSims) { activeSims.associateBy { it.subscriptionId } }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        floatingActionButton = {
            if (showFab && hasReadSmsPermission && !inSelectionMode) {
                ExtendedFloatingActionButton(
                    onClick = onNewMessageClick,
                    icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    text = { Text(strings.newMessage) },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("new_message_fab")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            if (inSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onClearSelection,
                            modifier = Modifier.testTag("clear_selection_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                        }
                    },
                    title = {
                        val countStr = PhoneNumberUtilsExt.localizeDigits(
                            selectedThreadIds.size.toString(),
                            strings.isPersian
                        )
                        Text(
                            text = "$countStr ${strings.selectedCountSuffix}",
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = onBatchPin,
                            modifier = Modifier.testTag("batch_pin_button")
                        ) {
                            Icon(Icons.Outlined.PushPin, contentDescription = strings.pin)
                        }
                        IconButton(
                            onClick = onBatchMarkRead,
                            modifier = Modifier.testTag("batch_mark_read_button")
                        ) {
                            Icon(Icons.Filled.MarkChatRead, contentDescription = strings.markAsRead)
                        }
                        IconButton(
                            onClick = onBatchArchive,
                            modifier = Modifier.testTag("batch_archive_button")
                        ) {
                            Icon(Icons.Filled.Archive, contentDescription = strings.archive)
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("batch_delete_button")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.delete)
                        }
                    }
                )
            } else {
                InboxSearchHeader(
                    searchQuery = searchQuery,
                    starredCount = starredCount,
                    onSearchQueryChange = onSearchQueryChange,
                    onOpenStarred = onOpenStarred,
                    onOpenSettings = onOpenSettings
                )
            }

            if (!hasReadSmsPermission) {
                PermissionOnboardingCard(
                    onGrantPermissions = onGrantPermissionsClick,
                    modifier = Modifier.weight(1f)
                )
            } else {
                // Smart Category Filter Bar
                CategoryFilterRow(
                    selectedCategory = selectedCategory,
                    unreadCounts = unreadCounts,
                    onCategorySelected = onCategorySelected
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("inbox_thread_list"),
                    contentPadding = PaddingValues(
                        bottom = innerPadding.calculateBottomPadding() + 92.dp,
                        top = 4.dp
                    )
                ) {
                    if (!isDefaultSmsApp) {
                        item(key = "default_sms_banner") {
                            DefaultSmsPromptBanner(onSetDefaultClick = onSetDefaultSmsClick)
                        }
                    }

                    if (threads.isEmpty()) {
                        if (isInitialLoading && searchQuery.isBlank() && selectedCategory == SmsCategory.ALL) {
                            items(7, key = { "skeleton_$it" }) {
                                InboxSkeletonRow()
                            }
                        } else {
                            item(key = "empty_state") {
                                if (searchQuery.isNotBlank()) {
                                    EmptyStateView(
                                        title = strings.noSearchResults,
                                        subtitle = searchQuery,
                                        icon = Icons.Filled.Search
                                    )
                                } else if (selectedCategory != SmsCategory.ALL) {
                                    EmptyStateView(
                                        title = strings.emptyCategoryTitle,
                                        subtitle = strings.emptyCategorySubtitle,
                                        icon = Icons.Outlined.Inbox
                                    )
                                } else {
                                    EmptyStateView(
                                        title = strings.emptyInboxTitle,
                                        subtitle = strings.emptyInboxSubtitle,
                                        showIllustration = true
                                    )
                                }
                            }
                        }
                    } else {
                        val pinned = threads.filter { it.isPinned }
                        val regular = threads.filter { !it.isPinned }

                        if (pinned.isNotEmpty()) {
                            item(key = "header_pinned") {
                                SectionLabel(text = strings.pinnedSection)
                            }
                            items(pinned, key = { "pin_${it.threadId}" }) { thread ->
                                SwipeableConversationRow(
                                    thread = thread,
                                    simInfo = if (activeSims.size > 1) simsById[thread.lastSubscriptionId] else null,
                                    isSelected = thread.threadId in selectedThreadIds,
                                    isActivePane = thread.threadId == activeThreadId,
                                    onClick = { onThreadClick(thread) },
                                    onLongClick = { onThreadLongClick(thread) },
                                    onSwipeArchive = { onSwipeArchive(thread) },
                                    onSwipeMarkRead = { onSwipeMarkRead(thread) }
                                )
                            }
                            if (regular.isNotEmpty()) {
                                item(key = "header_regular") {
                                    SectionLabel(text = strings.conversationsSection)
                                }
                            }
                        }

                        items(regular, key = { "reg_${it.threadId}" }) { thread ->
                            SwipeableConversationRow(
                                thread = thread,
                                simInfo = if (activeSims.size > 1) simsById[thread.lastSubscriptionId] else null,
                                isSelected = thread.threadId in selectedThreadIds,
                                isActivePane = thread.threadId == activeThreadId,
                                onClick = { onThreadClick(thread) },
                                onLongClick = { onThreadLongClick(thread) },
                                onSwipeArchive = { onSwipeArchive(thread) },
                                onSwipeMarkRead = { onSwipeMarkRead(thread) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.deleteThreadTitle) },
            text = { Text(strings.deleteThreadMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onBatchDelete()
                    },
                    modifier = Modifier.testTag("confirm_batch_delete_button")
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun InboxSearchHeader(
    searchQuery: String,
    starredCount: Int,
    onSearchQueryChange: (String) -> Unit,
    onOpenStarred: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = strings.searchPlaceholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inbox_search_input")
                    )
                }
                AnimatedVisibility(visible = searchQuery.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("clear_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = strings.clearSearch,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = if (starredCount > 0) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(48.dp)
        ) {
            IconButton(
                onClick = onOpenStarred,
                modifier = Modifier.testTag("inbox_starred_shortcut")
            ) {
                Icon(
                    imageVector = if (starredCount > 0) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = strings.starredMessagesTitle,
                    tint = if (starredCount > 0) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(48.dp)
        ) {
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("inbox_settings_shortcut")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = strings.settings,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CategoryFilterRow(
    selectedCategory: SmsCategory,
    unreadCounts: Map<SmsCategory, Int>,
    onCategorySelected: (SmsCategory) -> Unit
) {
    val strings = LocalAppStrings.current
    val categories = SmsCategory.entries

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories, key = { it.name }) { category ->
            val unread = unreadCounts[category] ?: 0
            val isSelected = selectedCategory == category
            FilterChip(
                selected = isSelected,
                onClick = { onCategorySelected(category) },
                modifier = Modifier.testTag("category_chip_${category.name.lowercase()}"),
                shape = RoundedCornerShape(14.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = strings.categoryLabel(category),
                            style = MaterialTheme.typography.labelLarge
                        )
                        if (unread > 0) {
                            val badgeText = PhoneNumberUtilsExt.localizeDigits(
                                if (unread > 99) "99+" else unread.toString(),
                                strings.isPersian
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.secondaryContainer
                                    )
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableConversationRow(
    thread: ConversationThread,
    simInfo: SimInfo?,
    isSelected: Boolean,
    isActivePane: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeArchive: () -> Unit,
    onSwipeMarkRead: () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onSwipeArchive()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onSwipeMarkRead()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    LaunchedEffect(thread.isArchived) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val isStart = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val bg = if (isStart) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
            val iconTint = if (isStart) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = if (isStart) Icons.Filled.Archive else Icons.Filled.MarkChatRead,
                    contentDescription = null,
                    tint = iconTint
                )
            }
        }
    ) {
        ConversationRowItem(
            thread = thread,
            simInfo = simInfo,
            isSelected = isSelected,
            isActivePane = isActivePane,
            onClick = onClick,
            onLongClick = onLongClick
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationRowItem(
    thread: ConversationThread,
    simInfo: SimInfo?,
    isSelected: Boolean,
    isActivePane: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val hasUnread = thread.unreadCount > 0
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isActivePane -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        hasUnread -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
        else -> MaterialTheme.colorScheme.surface
    }
    val rowBorder = if (hasUnread && !isSelected && !isActivePane) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("conversation_row_${thread.threadId}"),
        color = containerColor,
        border = rowBorder,
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ContactAvatar(
                displayName = thread.displayName,
                address = thread.address,
                photoUri = thread.photoUri,
                category = thread.effectiveCategory,
                selected = isSelected,
                size = 50.dp
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = thread.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = JalaliCalendar.formatConversationTime(thread.dateMillis, strings.isPersian),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Medium,
                        color = if (hasUnread) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val hasDraft = thread.draftText.isNotBlank()
                    val snippetAnnotated = buildAnnotatedString {
                        if (hasDraft) {
                            withStyle(
                                SpanStyle(
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            ) {
                                append("${strings.draftLabel}: ")
                            }
                            append(thread.draftText.replace('\n', ' '))
                        } else {
                            append(
                                SmsReactionParser.formatSnippetPreview(
                                    snippet = thread.snippet,
                                    isPersian = strings.isPersian
                                )
                            )
                        }
                    }
                    Text(
                        text = snippetAnnotated,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal,
                        color = if (hasUnread || hasDraft) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        if (thread.hasPendingScheduled) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = strings.scheduled,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (thread.isPinned) {
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = strings.pinnedSection,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        if (hasUnread) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = PhoneNumberUtilsExt.localizeDigits(
                                        thread.unreadCount.toString(),
                                        strings.isPersian
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (thread.effectiveCategory != SmsCategory.PERSONAL || simInfo != null) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryBadge(category = thread.effectiveCategory)
                        if (simInfo != null) {
                            SimPillBadge(simInfo = simInfo, compact = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxSkeletonRow() {
    val placeholderColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(placeholderColor)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(136.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(placeholderColor)
                )
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(11.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(placeholderColor.copy(alpha = 0.45f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(placeholderColor.copy(alpha = 0.5f))
            )
        }
    }
}

