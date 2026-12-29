package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.CategoryAlertMode
import com.example.model.ConversationThread
import com.example.model.CustomCategoryRule
import com.example.model.InboxSearchFilter
import com.example.model.SimInfo
import com.example.model.SmsCategory
import com.example.model.SwipeRowAction
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.example.ui.components.CategoryBadge
import com.example.ui.components.ContactAvatar
import com.example.ui.components.DefaultSmsPromptBanner
import com.example.ui.components.EmptyStateView
import com.example.ui.components.PermissionOnboardingCard
import com.example.ui.components.SimPillBadge
import com.example.ui.components.categoryAccentColor
import com.example.ui.components.categoryRuleIcon
import com.example.ui.components.resolveCategoryRuleLabel
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmsReactionParser
import com.example.util.smartFeatureStrings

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
    listState: LazyListState = rememberLazyListState(),
    categoryRules: List<CustomCategoryRule> = emptyList(),
    selectedCategoryKey: String = selectedCategory.name,
    unreadCountsByKey: Map<String, Int> = emptyMap(),
    draftThreadsCount: Int = 0,
    activeSearchFilters: Set<InboxSearchFilter> = emptySet(),
    onCategorySelected: (SmsCategory) -> Unit = {},
    onCategoryKeySelected: (String) -> Unit = { key ->
        runCatching { SmsCategory.valueOf(key) }.getOrNull()?.let(onCategorySelected)
    },
    onSearchQueryChange: (String) -> Unit,
    onToggleSearchFilter: (InboxSearchFilter) -> Unit = {},
    onClearSearchFilters: () -> Unit = {},
    onThreadClick: (ConversationThread) -> Unit,
    onThreadLongClick: (ConversationThread) -> Unit,
    swipeRightAction: SwipeRowAction = SwipeRowAction.ARCHIVE,
    swipeLeftAction: SwipeRowAction = SwipeRowAction.DELETE,
    onSwipeArchive: (ConversationThread) -> Unit,
    onSwipeDelete: (ConversationThread) -> Unit = {},
    onSwipePin: (ConversationThread) -> Unit = {},
    onSwipeToggleRead: (ConversationThread) -> Unit = {},
    onNewMessageClick: () -> Unit,
    onSetDefaultSmsClick: () -> Unit,
    onGrantPermissionsClick: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleSelectAll: () -> Unit = {},
    onBatchPin: () -> Unit,
    onBatchArchive: () -> Unit,
    onBatchMarkRead: () -> Unit,
    onBatchDelete: () -> Unit,
    onOpenStarred: () -> Unit = {},
    onOpenOfflineTools: () -> Unit = onOpenStarred,
    onOpenCategoryManager: () -> Unit = {},
    onOpenSettings: () -> Unit,
    archivedCount: Int = 0,
    latestArchivedSender: String = "",
    highlightedThreadId: Long? = null,
    onOpenArchived: () -> Unit = {},
    trashCount: Int = 0,
    onOpenTrash: () -> Unit = {},
    lockedConversationKeys: Set<String> = emptySet(),
    onBatchToggleLock: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val focusManager = LocalFocusManager.current
    var isSearchFocused by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var pendingSwipeDeleteThread by remember { mutableStateOf<ConversationThread?>(null) }
    val inSelectionMode = selectedThreadIds.isNotEmpty()
    val simsById = remember(activeSims) { activeSims.associateBy { it.subscriptionId } }
    val rulesById = remember(categoryRules) { categoryRules.associateBy { it.id } }
    val totalUnreadCount = unreadCountsByKey[SmsCategory.ALL.name] ?: unreadCounts[SmsCategory.ALL] ?: 0
    val showSearchTags = isSearchFocused || searchQuery.isNotEmpty() || activeSearchFilters.isNotEmpty()
    val showArchivedFolderRow = archivedCount > 0 &&
        searchQuery.isBlank() &&
        activeSearchFilters.isEmpty() &&
        selectedCategoryKey == SmsCategory.ALL.name
    val showTrashFolderRow = trashCount > 0 &&
        searchQuery.isBlank() &&
        activeSearchFilters.isEmpty() &&
        selectedCategoryKey == SmsCategory.ALL.name

    androidx.activity.compose.BackHandler(
        enabled = inSelectionMode || isSearchFocused || searchQuery.isNotEmpty() || activeSearchFilters.isNotEmpty()
    ) {
        when {
            inSelectionMode -> onClearSelection()
            searchQuery.isNotEmpty() || activeSearchFilters.isNotEmpty() || isSearchFocused -> {
                if (searchQuery.isNotEmpty()) onSearchQueryChange("")
                if (activeSearchFilters.isNotEmpty()) onClearSearchFilters()
                isSearchFocused = false
                focusManager.clearFocus()
            }
        }
    }

    LaunchedEffect(highlightedThreadId, threads) {
        val targetId = highlightedThreadId ?: return@LaunchedEffect
        val pinned = threads.filter { it.isPinned }
        val regular = threads.filter { !it.isPinned }
        val pinIdx = pinned.indexOfFirst { it.threadId == targetId }
        val regIdx = regular.indexOfFirst { it.threadId == targetId }
        val headerOffset = (if (!isDefaultSmsApp) 1 else 0) +
            (if (showArchivedFolderRow) 1 else 0) +
            (if (showTrashFolderRow) 1 else 0)
        val itemIndex = when {
            pinIdx >= 0 -> headerOffset + 1 + pinIdx
            regIdx >= 0 -> headerOffset + (if (pinned.isNotEmpty()) pinned.size + 2 else 0) + regIdx
            else -> -1
        }
        if (itemIndex >= 0) {
            runCatching { listState.animateScrollToItem(itemIndex) }
        }
    }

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
                        val allVisibleSelected = threads.isNotEmpty() &&
                            threads.all { it.threadId in selectedThreadIds }
                        IconButton(
                            onClick = onToggleSelectAll,
                            modifier = Modifier.testTag("inbox_select_all_button")
                        ) {
                            Icon(
                                imageVector = if (allVisibleSelected) Icons.Filled.Deselect
                                else Icons.Filled.SelectAll,
                                contentDescription = if (allVisibleSelected) {
                                    if (strings.isPersian) "لغو انتخاب همه" else "Deselect all"
                                } else {
                                    if (strings.isPersian) "انتخاب همه" else "Select all"
                                },
                                tint = if (allVisibleSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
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
                            onClick = onBatchToggleLock,
                            modifier = Modifier.testTag("batch_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = if (strings.isPersian) "قفل / باز کردن گفتگو" else "Lock / Unlock chat"
                            )
                        }
                        IconButton(
                            onClick = onBatchArchive,
                            modifier = Modifier.testTag("batch_archive_button")
                        ) {
                            Icon(Icons.Filled.Archive, contentDescription = strings.archive)
                        }
                        IconButton(
                            onClick = { showBatchDeleteConfirm = true },
                            modifier = Modifier.testTag("batch_delete_button")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.delete)
                        }
                    }
                )
            } else {
                InboxSearchHeader(
                    searchQuery = searchQuery,
                    isSearchFocused = isSearchFocused,
                    hasActiveFilters = activeSearchFilters.isNotEmpty(),
                    onSearchFocusChange = { isSearchFocused = it },
                    onSearchQueryChange = onSearchQueryChange,
                    onCloseSearch = {
                        onSearchQueryChange("")
                        onClearSearchFilters()
                        focusManager.clearFocus()
                        isSearchFocused = false
                    },
                    onOpenOfflineTools = onOpenOfflineTools,
                    onOpenSettings = onOpenSettings
                )
            }

            if (!hasReadSmsPermission) {
                PermissionOnboardingCard(
                    onGrantPermissions = onGrantPermissionsClick,
                    modifier = Modifier.weight(1f)
                )
            } else {
                // Expandable Search Tags: ONLY Unread & Drafts, revealed cleanly when tapping Search
                AnimatedVisibility(
                    visible = !inSelectionMode && showSearchTags,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    SearchFilterTagsRow(
                        activeFilters = activeSearchFilters,
                        totalUnreadCount = totalUnreadCount,
                        draftThreadsCount = draftThreadsCount,
                        onToggleFilter = onToggleSearchFilter,
                        onClearFilters = onClearSearchFilters
                    )
                }

                // Customizable Category Quick-Access Bar
                CategoryFilterRow(
                    selectedCategoryKey = selectedCategoryKey,
                    categoryRules = categoryRules,
                    unreadCountsByKey = unreadCountsByKey,
                    fallbackUnreadCounts = unreadCounts,
                    onCategoryKeySelected = onCategoryKeySelected,
                    onOpenCategoryManager = onOpenCategoryManager
                )

                LazyColumn(
                    state = listState,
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

                    if (showArchivedFolderRow) {
                        item(key = "archived_folder_row") {
                            ArchivedFolderBannerRow(
                                archivedCount = archivedCount,
                                latestSender = latestArchivedSender,
                                onClick = onOpenArchived,
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (showTrashFolderRow) {
                        item(key = "trash_folder_row") {
                            TrashFolderBannerRow(
                                trashCount = trashCount,
                                onClick = onOpenTrash,
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (threads.isEmpty()) {
                        if (isInitialLoading &&
                            searchQuery.isBlank() &&
                            selectedCategoryKey == SmsCategory.ALL.name &&
                            activeSearchFilters.isEmpty()
                        ) {
                            items(7, key = { "skeleton_$it" }) {
                                InboxSkeletonRow()
                            }
                        } else {
                            item(key = "empty_state") {
                                if (searchQuery.isNotBlank() || activeSearchFilters.isNotEmpty()) {
                                    EmptyStateView(
                                        title = strings.noSearchResults,
                                        subtitle = searchQuery.ifBlank { fStrings.clearFilters },
                                        icon = Icons.Filled.Search
                                    )
                                } else if (selectedCategoryKey != SmsCategory.ALL.name) {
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
                                    customRule = thread.customCategoryId?.let { rulesById[it] },
                                    isSelected = thread.threadId in selectedThreadIds,
                                    isActivePane = thread.threadId == activeThreadId,
                                    isHighlighted = thread.threadId == highlightedThreadId,
                                    isLocked = PhoneNumberUtilsExt.matchKey(thread.address) in lockedConversationKeys,
                                    swipeEnabled = !inSelectionMode,
                                    swipeRightAction = swipeRightAction,
                                    swipeLeftAction = swipeLeftAction,
                                    onClick = { onThreadClick(thread) },
                                    onLongClick = { onThreadLongClick(thread) },
                                    onExecuteSwipeAction = { action ->
                                        when (action) {
                                            SwipeRowAction.ARCHIVE -> onSwipeArchive(thread)
                                            SwipeRowAction.DELETE -> pendingSwipeDeleteThread = thread
                                            SwipeRowAction.PIN -> onSwipePin(thread)
                                            SwipeRowAction.MARK_READ -> onSwipeToggleRead(thread)
                                            SwipeRowAction.NONE -> Unit
                                        }
                                    },
                                    modifier = Modifier.animateItem()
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
                                customRule = thread.customCategoryId?.let { rulesById[it] },
                                isSelected = thread.threadId in selectedThreadIds,
                                isActivePane = thread.threadId == activeThreadId,
                                isHighlighted = thread.threadId == highlightedThreadId,
                                isLocked = PhoneNumberUtilsExt.matchKey(thread.address) in lockedConversationKeys,
                                swipeEnabled = !inSelectionMode,
                                swipeRightAction = swipeRightAction,
                                swipeLeftAction = swipeLeftAction,
                                onClick = { onThreadClick(thread) },
                                onLongClick = { onThreadLongClick(thread) },
                                onExecuteSwipeAction = { action ->
                                    when (action) {
                                        SwipeRowAction.ARCHIVE -> onSwipeArchive(thread)
                                        SwipeRowAction.DELETE -> pendingSwipeDeleteThread = thread
                                        SwipeRowAction.PIN -> onSwipePin(thread)
                                        SwipeRowAction.MARK_READ -> onSwipeToggleRead(thread)
                                        SwipeRowAction.NONE -> Unit
                                    }
                                },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBatchDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text(strings.deleteThreadTitle) },
            text = { Text(strings.deleteThreadMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBatchDeleteConfirm = false
                        onBatchDelete()
                    },
                    modifier = Modifier.testTag("confirm_batch_delete_button")
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    pendingSwipeDeleteThread?.let { threadToDelete ->
        AlertDialog(
            onDismissRequest = { pendingSwipeDeleteThread = null },
            title = { Text(strings.deleteThreadTitle) },
            text = { Text("${threadToDelete.displayName}\n${strings.deleteThreadMessage}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSwipeDeleteThread = null
                        onSwipeDelete(threadToDelete)
                    },
                    modifier = Modifier.testTag("confirm_swipe_delete_button")
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSwipeDeleteThread = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun InboxSearchHeader(
    searchQuery: String,
    isSearchFocused: Boolean,
    hasActiveFilters: Boolean,
    onSearchFocusChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onOpenOfflineTools: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val focusRequester = remember { FocusRequester() }
    val showClearAction = searchQuery.isNotEmpty() || isSearchFocused || hasActiveFilters

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .clip(RoundedCornerShape(26.dp))
                .clickable { focusRequester.requestFocus() },
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (isSearchFocused || hasActiveFilters) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            } else {
                null
            },
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = if (isSearchFocused || hasActiveFilters) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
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
                            .focusRequester(focusRequester)
                            .onFocusChanged { state -> onSearchFocusChange(state.isFocused) }
                            .testTag("inbox_search_input")
                    )
                }
                AnimatedVisibility(visible = showClearAction, enter = fadeIn(), exit = fadeOut()) {
                    IconButton(
                        onClick = {
                            if (searchQuery.isNotEmpty()) {
                                onSearchQueryChange("")
                            } else {
                                onCloseSearch()
                            }
                        },
                        modifier = Modifier
                            .size(34.dp)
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
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
            modifier = Modifier.size(48.dp)
        ) {
            IconButton(
                onClick = onOpenOfflineTools,
                modifier = Modifier.testTag("inbox_offline_tools_shortcut")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = fStrings.offlineToolsTitle,
                    tint = MaterialTheme.colorScheme.primary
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
private fun SearchFilterTagsRow(
    activeFilters: Set<InboxSearchFilter>,
    totalUnreadCount: Int,
    draftThreadsCount: Int,
    onToggleFilter: (InboxSearchFilter) -> Unit,
    onClearFilters: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }

    val tags = remember(fStrings) {
        listOf(
            Triple(InboxSearchFilter.UNREAD, fStrings.filterUnread, Icons.Filled.MarkChatUnread),
            Triple(InboxSearchFilter.HAS_DRAFT, fStrings.filterDraft, Icons.Filled.Drafts)
        )
    }

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_filter_tags_row"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tags, key = { it.first.name }) { (filter, label, icon) ->
            val selected = filter in activeFilters
            val count = when (filter) {
                InboxSearchFilter.UNREAD -> totalUnreadCount
                InboxSearchFilter.HAS_DRAFT -> draftThreadsCount
                else -> 0
            }
            val countSuffix = if (count > 0) {
                " (${PhoneNumberUtilsExt.localizeDigits(if (count > 99) "99+" else count.toString(), strings.isPersian)})"
            } else {
                ""
            }
            InputChip(
                selected = selected,
                onClick = { onToggleFilter(filter) },
                modifier = Modifier.testTag("search_filter_tag_${filter.name.lowercase()}"),
                shape = RoundedCornerShape(12.dp),
                colors = InputChipDefaults.inputChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                ),
                leadingIcon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = "$label$countSuffix",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            )
        }

        if (activeFilters.isNotEmpty()) {
            item(key = "clear_search_filters") {
                InputChip(
                    selected = false,
                    onClick = onClearFilters,
                    modifier = Modifier.testTag("clear_search_filters_chip"),
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = fStrings.clearFilters,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun CategoryFilterRow(
    selectedCategoryKey: String,
    categoryRules: List<CustomCategoryRule>,
    unreadCountsByKey: Map<String, Int>,
    fallbackUnreadCounts: Map<SmsCategory, Int>,
    onCategoryKeySelected: (String) -> Unit,
    onOpenCategoryManager: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val visibleRules = remember(categoryRules) {
        categoryRules.filter { it.showInQuickBar }.sortedBy { it.sortOrder }
    }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // "All" tab
        item(key = SmsCategory.ALL.name) {
            val allUnread = unreadCountsByKey[SmsCategory.ALL.name] ?: fallbackUnreadCounts[SmsCategory.ALL] ?: 0
            val isSelected = selectedCategoryKey == SmsCategory.ALL.name
            CategoryTabChip(
                label = strings.categoryLabel(SmsCategory.ALL),
                unread = allUnread,
                isSelected = isSelected,
                alertMode = CategoryAlertMode.NORMAL,
                iconKey = null,
                isPersian = strings.isPersian,
                testTag = "category_chip_all",
                onClick = { onCategoryKeySelected(SmsCategory.ALL.name) }
            )
        }

        if (visibleRules.isNotEmpty()) {
            items(visibleRules, key = { it.id }) { rule ->
                val unread = unreadCountsByKey[rule.id] ?: 0
                val isSelected = selectedCategoryKey == rule.id
                CategoryTabChip(
                    label = resolveCategoryRuleLabel(rule, strings),
                    unread = unread,
                    isSelected = isSelected,
                    alertMode = rule.alertMode,
                    iconKey = if (!rule.isBuiltIn) rule.iconKey else null,
                    isPersian = strings.isPersian,
                    testTag = "category_chip_${rule.id.lowercase()}",
                    onClick = { onCategoryKeySelected(rule.id) }
                )
            }
        } else {
            items(SmsCategory.entries.filter { it != SmsCategory.ALL }, key = { it.name }) { category ->
                val unread = fallbackUnreadCounts[category] ?: 0
                val isSelected = selectedCategoryKey == category.name
                CategoryTabChip(
                    label = strings.categoryLabel(category),
                    unread = unread,
                    isSelected = isSelected,
                    alertMode = CategoryAlertMode.NORMAL,
                    iconKey = null,
                    isPersian = strings.isPersian,
                    testTag = "category_chip_${category.name.lowercase()}",
                    onClick = { onCategoryKeySelected(category.name) }
                )
            }
        }

        // Customize Categories & Alert Rules chip
        item(key = "manage_categories_chip") {
            FilterChip(
                selected = false,
                onClick = onOpenCategoryManager,
                modifier = Modifier.testTag("inbox_manage_categories_chip"),
                shape = RoundedCornerShape(14.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = fStrings.manageCategoriesTitle,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = fStrings.addCustomCategory,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            )
        }
    }
}

@Composable
private fun CategoryTabChip(
    label: String,
    unread: Int,
    isSelected: Boolean,
    alertMode: CategoryAlertMode,
    iconKey: String?,
    isPersian: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        modifier = Modifier.testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        leadingIcon = if (iconKey != null) {
            {
                Icon(
                    imageVector = categoryRuleIcon(iconKey),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        },
        label = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge
                )
                if (alertMode == CategoryAlertMode.ALARM) {
                    Icon(
                        imageVector = Icons.Filled.Alarm,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp)
                    )
                } else if (alertMode == CategoryAlertMode.MUTE) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (unread > 0) {
                    val badgeText = PhoneNumberUtilsExt.localizeDigits(
                        if (unread > 99) "99+" else unread.toString(),
                        isPersian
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

@Composable
private fun ArchivedFolderBannerRow(
    archivedCount: Int,
    latestSender: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val countText = PhoneNumberUtilsExt.localizeDigits(archivedCount.toString(), strings.isPersian)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("inbox_archived_folder_row")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Archive,
                    contentDescription = fStrings.inboxArchivedRowTitle,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fStrings.inboxArchivedRowTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (latestSender.isNotBlank()) {
                    Text(
                        text = String.format(fStrings.inboxArchivedRowSubtitleFormat, latestSender),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiary
            ) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TrashFolderBannerRow(
    trashCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPersian = LocalAppStrings.current.isPersian
    val countText = PhoneNumberUtilsExt.localizeDigits(trashCount.toString(), isPersian)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.22f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("inbox_trash_folder_row")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoDelete,
                    contentDescription = if (isPersian) "سطل زباله" else "Trash",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPersian) "سطل زباله" else "Trash",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isPersian) "پیام‌های حذف‌شده تا پاک‌سازی خودکار قابل بازیابی‌اند"
                    else "Deleted messages can be restored before auto-removal",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.error
            ) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun SwipeableConversationRow(
    thread: ConversationThread,
    simInfo: SimInfo?,
    customRule: CustomCategoryRule?,
    isSelected: Boolean,
    isActivePane: Boolean,
    isHighlighted: Boolean = false,
    isLocked: Boolean = false,
    swipeEnabled: Boolean,
    swipeRightAction: SwipeRowAction,
    swipeLeftAction: SwipeRowAction,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onExecuteSwipeAction: (SwipeRowAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val latestRightAction by rememberUpdatedState(swipeRightAction)
    val latestLeftAction by rememberUpdatedState(swipeLeftAction)
    val latestExecute by rememberUpdatedState(onExecuteSwipeAction)
    val latestSwipeEnabled by rememberUpdatedState(swipeEnabled)

    val offsetX = remember(thread.threadId) { Animatable(0f) }
    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var hasCrossedThreshold by remember { mutableStateOf(false) }

    LaunchedEffect(thread.threadId, thread.isArchived, swipeEnabled) {
        if (offsetX.value != 0f) {
            offsetX.snapTo(0f)
        }
        hasCrossedThreshold = false
    }

    val currentOffset = offsetX.value
    val activeAction = when {
        currentOffset > 4f -> swipeRightAction
        currentOffset < -4f -> swipeLeftAction
        else -> SwipeRowAction.NONE
    }
    val triggerThresholdPx = (rowWidthPx * 0.33f).coerceAtLeast(110f)
    val progress = if (triggerThresholdPx > 0f) {
        (abs(currentOffset) / triggerThresholdPx).coerceIn(0f, 1f)
    } else 0f
    val isArmed = activeAction != SwipeRowAction.NONE && abs(currentOffset) >= triggerThresholdPx

    val baseContainerColor = when (activeAction) {
        SwipeRowAction.ARCHIVE -> MaterialTheme.colorScheme.tertiaryContainer
        SwipeRowAction.DELETE -> MaterialTheme.colorScheme.errorContainer
        SwipeRowAction.PIN -> MaterialTheme.colorScheme.primaryContainer
        SwipeRowAction.MARK_READ -> MaterialTheme.colorScheme.secondaryContainer
        SwipeRowAction.NONE -> MaterialTheme.colorScheme.surface
    }
    val armedContainerColor = when (activeAction) {
        SwipeRowAction.ARCHIVE -> MaterialTheme.colorScheme.tertiary
        SwipeRowAction.DELETE -> MaterialTheme.colorScheme.error
        SwipeRowAction.PIN -> MaterialTheme.colorScheme.primary
        SwipeRowAction.MARK_READ -> MaterialTheme.colorScheme.secondary
        SwipeRowAction.NONE -> MaterialTheme.colorScheme.surface
    }
    val baseContentColor = when (activeAction) {
        SwipeRowAction.ARCHIVE -> MaterialTheme.colorScheme.onTertiaryContainer
        SwipeRowAction.DELETE -> MaterialTheme.colorScheme.onErrorContainer
        SwipeRowAction.PIN -> MaterialTheme.colorScheme.onPrimaryContainer
        SwipeRowAction.MARK_READ -> MaterialTheme.colorScheme.onSecondaryContainer
        SwipeRowAction.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val armedContentColor = when (activeAction) {
        SwipeRowAction.ARCHIVE -> MaterialTheme.colorScheme.onTertiary
        SwipeRowAction.DELETE -> MaterialTheme.colorScheme.onError
        SwipeRowAction.PIN -> MaterialTheme.colorScheme.onPrimary
        SwipeRowAction.MARK_READ -> MaterialTheme.colorScheme.onSecondary
        SwipeRowAction.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val animatedBg by animateColorAsState(
        targetValue = if (isArmed) armedContainerColor else baseContainerColor,
        animationSpec = tween(durationMillis = 150),
        label = "swipe_bg_color"
    )
    val animatedFg by animateColorAsState(
        targetValue = if (isArmed) armedContentColor else baseContentColor,
        animationSpec = tween(durationMillis = 150),
        label = "swipe_fg_color"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isArmed) 1.18f else 0.92f + (progress * 0.12f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "swipe_icon_scale"
    )

    val actionIcon = when (activeAction) {
        SwipeRowAction.ARCHIVE -> Icons.Filled.Archive
        SwipeRowAction.DELETE -> Icons.Filled.Delete
        SwipeRowAction.PIN -> if (thread.isPinned) Icons.Outlined.PushPin else Icons.Filled.PushPin
        SwipeRowAction.MARK_READ -> if (thread.unreadCount > 0) Icons.Filled.MarkChatRead else Icons.Filled.MarkChatUnread
        SwipeRowAction.NONE -> null
    }
    val actionLabel = when (activeAction) {
        SwipeRowAction.ARCHIVE -> fStrings.swipeArchiveLabel
        SwipeRowAction.DELETE -> fStrings.swipeDeleteLabel
        SwipeRowAction.PIN -> if (thread.isPinned) fStrings.swipeUnpinLabel else fStrings.swipePinLabel
        SwipeRowAction.MARK_READ -> if (thread.unreadCount > 0) fStrings.swipeMarkReadLabel else fStrings.swipeMarkUnreadLabel
        SwipeRowAction.NONE -> ""
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { rowWidthPx = it.width.toFloat() }
            .pointerInput(thread.threadId) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        hasCrossedThreshold = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        if (!latestSwipeEnabled) return@detectHorizontalDragGestures
                        val canSwipeRight = latestRightAction != SwipeRowAction.NONE
                        val canSwipeLeft = latestLeftAction != SwipeRowAction.NONE
                        if (!canSwipeRight && !canSwipeLeft) return@detectHorizontalDragGestures

                        val width = if (rowWidthPx > 0f) rowWidthPx else size.width.toFloat()
                        val threshold = (width * 0.33f).coerceAtLeast(110f)
                        val maxExtent = (width * 0.50f).coerceAtLeast(threshold + 44f)

                        val minBound = if (canSwipeLeft) -maxExtent else 0f
                        val maxBound = if (canSwipeRight) maxExtent else 0f
                        val isPullingBeyondThreshold =
                            abs(offsetX.value) >= threshold && (offsetX.value * dragAmount) > 0f
                        val dampedDelta = if (isPullingBeyondThreshold) dragAmount * 0.4f else dragAmount
                        val nextOffset = (offsetX.value + dampedDelta).coerceIn(minBound, maxBound)

                        if (nextOffset != 0f || offsetX.value != 0f) {
                            change.consume()
                            val nowCrossed = abs(nextOffset) >= threshold
                            if (nowCrossed && !hasCrossedThreshold) {
                                hasCrossedThreshold = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else if (!nowCrossed && hasCrossedThreshold) {
                                hasCrossedThreshold = false
                            }
                            scope.launch {
                                offsetX.snapTo(nextOffset)
                            }
                        }
                    },
                    onDragEnd = {
                        val finalOffset = offsetX.value
                        val width = if (rowWidthPx > 0f) rowWidthPx else size.width.toFloat()
                        val threshold = (width * 0.33f).coerceAtLeast(110f)
                        val committedAction = when {
                            finalOffset >= threshold && latestRightAction != SwipeRowAction.NONE -> latestRightAction
                            finalOffset <= -threshold && latestLeftAction != SwipeRowAction.NONE -> latestLeftAction
                            else -> SwipeRowAction.NONE
                        }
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
                        if (committedAction != SwipeRowAction.NONE) {
                            latestExecute(committedAction)
                        }
                    },
                    onDragCancel = {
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
                    }
                )
            }
    ) {
        // Revealed backdrop with clear icon + bold action label directly underneath
        if (activeAction != SwipeRowAction.NONE && abs(currentOffset) > 6f) {
            val isRevealingLeft = currentOffset > 0f
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(animatedBg)
                    .padding(horizontal = 18.dp)
                    .testTag("swipe_backdrop_${thread.threadId}"),
                contentAlignment = if (isRevealingLeft) {
                    AbsoluteAlignment.CenterLeft
                } else {
                    AbsoluteAlignment.CenterRight
                }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    if (actionIcon != null) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = actionLabel,
                            tint = animatedFg,
                            modifier = Modifier
                                .size(24.dp)
                                .scale(iconScale)
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = animatedFg,
                        maxLines = 1
                    )
                    Text(
                        text = if (isArmed) fStrings.swipeReleaseHint else fStrings.swipeContinueHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = animatedFg.copy(alpha = if (isArmed) 0.95f else 0.72f),
                        maxLines = 1
                    )
                }

                // Bottom progress indicator toward the 48% trigger threshold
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

        // Foreground conversation row sliding in physical coordinates matching finger direction (LTR & RTL)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .absoluteOffset { IntOffset(offsetX.value.roundToInt(), 0) }
        ) {
            ConversationRowItem(
                thread = thread,
                simInfo = simInfo,
                customRule = customRule,
                isSelected = isSelected,
                isActivePane = isActivePane,
                isHighlighted = isHighlighted,
                isLocked = isLocked,
                onClick = onClick,
                onLongClick = onLongClick
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationRowItem(
    thread: ConversationThread,
    simInfo: SimInfo?,
    isSelected: Boolean,
    isActivePane: Boolean = false,
    isHighlighted: Boolean = false,
    isLocked: Boolean = false,
    customRule: CustomCategoryRule? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val hasUnread = thread.unreadCount > 0
    val targetContainerColor = when {
        isHighlighted -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isActivePane -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        hasUnread -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
        else -> MaterialTheme.colorScheme.surface
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = 300),
        label = "row_container_color"
    )
    val rowBorder = when {
        isHighlighted -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.tertiary)
        hasUnread && !isSelected && !isActivePane -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
        else -> null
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isLocked) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = if (strings.isPersian) "گفتگوی قفل‌شده" else "Locked chat",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(end = 5.dp)
                                    .size(16.dp)
                            )
                        }
                        Text(
                            text = thread.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                    val hasDraft = !isLocked && thread.draftText.isNotBlank()
                    val snippetAnnotated = buildAnnotatedString {
                        when {
                            isLocked -> {
                                withStyle(
                                    SpanStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                ) {
                                    append(
                                        if (strings.isPersian) "گفتگوی قفل‌شده • لمس برای مشاهده با اثر انگشت"
                                        else "Locked chat • Tap to unlock"
                                    )
                                }
                            }
                            hasDraft -> {
                                withStyle(
                                    SpanStyle(
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                ) {
                                    append("${strings.draftLabel}: ")
                                }
                                append(thread.draftText.replace('\n', ' '))
                            }
                            else -> {
                                append(
                                    SmsReactionParser.formatSnippetPreview(
                                        snippet = thread.snippet,
                                        isPersian = strings.isPersian
                                    )
                                )
                            }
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

                if (customRule != null || thread.effectiveCategory != SmsCategory.PERSONAL || simInfo != null) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (customRule != null) {
                            val accent = categoryAccentColor(customRule.colorIndex)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accent.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = categoryRuleIcon(customRule.iconKey),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = resolveCategoryRuleLabel(customRule, strings),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (customRule.alertMode == CategoryAlertMode.ALARM) {
                                        Icon(
                                            imageVector = Icons.Filled.Alarm,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        } else if (thread.effectiveCategory != SmsCategory.PERSONAL) {
                            CategoryBadge(category = thread.effectiveCategory)
                        }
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
