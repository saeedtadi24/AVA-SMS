package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.model.CategoryAlertMode
import com.example.model.ConversationThread
import com.example.model.CustomCategoryRule
import com.example.model.InboxSearchFilter
import com.example.model.SimInfo
import com.example.model.SmsCategory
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
    onSwipeArchive: (ConversationThread) -> Unit,
    onSwipeDelete: (ConversationThread) -> Unit = {},
    onNewMessageClick: () -> Unit,
    onSetDefaultSmsClick: () -> Unit,
    onGrantPermissionsClick: () -> Unit,
    onClearSelection: () -> Unit,
    onBatchPin: () -> Unit,
    onBatchArchive: () -> Unit,
    onBatchMarkRead: () -> Unit,
    onBatchDelete: () -> Unit,
    onOpenStarred: () -> Unit = {},
    onOpenOfflineTools: () -> Unit = onOpenStarred,
    onOpenCategoryManager: () -> Unit = {},
    onOpenSettings: () -> Unit,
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
                                    onClick = { onThreadClick(thread) },
                                    onLongClick = { onThreadLongClick(thread) },
                                    onSwipeArchive = { onSwipeArchive(thread) },
                                    onSwipeDelete = { pendingSwipeDeleteThread = thread }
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
                                onClick = { onThreadClick(thread) },
                                onLongClick = { onThreadLongClick(thread) },
                                onSwipeArchive = { onSwipeArchive(thread) },
                                onSwipeDelete = { pendingSwipeDeleteThread = thread }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableConversationRow(
    thread: ConversationThread,
    simInfo: SimInfo?,
    customRule: CustomCategoryRule?,
    isSelected: Boolean,
    isActivePane: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeArchive: () -> Unit,
    onSwipeDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fStrings = remember(strings.isPersian) { smartFeatureStrings(strings.isPersian) }
    val haptics = LocalHapticFeedback.current
    val latestArchive by rememberUpdatedState(onSwipeArchive)
    val latestDelete by rememberUpdatedState(onSwipeDelete)

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    latestArchive()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    latestDelete()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    LaunchedEffect(thread.threadId, thread.isArchived) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val isArchive = direction == SwipeToDismissBoxValue.StartToEnd
            val bg = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.tertiaryContainer
                SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                SwipeToDismissBoxValue.Settled -> MaterialTheme.colorScheme.surface
            }
            val fg = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.onTertiaryContainer
                SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.onErrorContainer
                SwipeToDismissBoxValue.Settled -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isArchive) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                if (direction != SwipeToDismissBoxValue.Settled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isArchive) {
                            Icon(
                                imageVector = Icons.Filled.Archive,
                                contentDescription = fStrings.swipeArchiveLabel,
                                tint = fg
                            )
                            Text(
                                text = fStrings.swipeArchiveLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = fg
                            )
                        } else {
                            Text(
                                text = fStrings.swipeDeleteLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = fg
                            )
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = fStrings.swipeDeleteLabel,
                                tint = fg
                            )
                        }
                    }
                }
            }
        }
    ) {
        ConversationRowItem(
            thread = thread,
            simInfo = simInfo,
            customRule = customRule,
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
    customRule: CustomCategoryRule? = null,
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
