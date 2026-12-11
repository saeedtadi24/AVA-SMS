package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BankFinanceSummary
import com.example.model.BankTransactionItem
import com.example.model.BlockedRuleItem
import com.example.model.ConversationThread
import com.example.model.ExpiredOtpMessage
import com.example.util.JalaliCalendar
import com.example.util.LocalAppStrings
import com.example.util.OfflineSmsAnalyzer
import com.example.util.PhoneNumberUtilsExt
import com.example.util.smartFeatureStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineToolsHubSheet(
    starredCount: Int,
    blockedCount: Int,
    onOpenCategories: () -> Unit,
    onOpenBankInsights: () -> Unit,
    onOpenOtpCleaner: () -> Unit,
    onOpenSpamBlocker: () -> Unit,
    onOpenStarred: () -> Unit,
    onExportOfflineBackup: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val appStrings = LocalAppStrings.current
    val fStrings = remember(appStrings.isPersian) { smartFeatureStrings(appStrings.isPersian) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = fStrings.offlineToolsTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = fStrings.offlineToolsSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(2.dp))

            ToolHubActionCard(
                title = fStrings.manageCategoriesTitle,
                subtitle = fStrings.manageCategoriesSubtitle,
                icon = Icons.Filled.Category,
                tint = MaterialTheme.colorScheme.primary,
                onClick = onOpenCategories,
                testTag = "tool_hub_categories"
            )
            ToolHubActionCard(
                title = fStrings.bankInsightsTitle,
                subtitle = fStrings.bankInsightsSubtitle,
                icon = Icons.Filled.AccountBalanceWallet,
                tint = MaterialTheme.colorScheme.secondary,
                onClick = onOpenBankInsights,
                testTag = "tool_hub_bank_insights"
            )
            ToolHubActionCard(
                title = fStrings.otpCleanerTitle,
                subtitle = fStrings.otpCleanerSubtitle,
                icon = Icons.Filled.CleaningServices,
                tint = MaterialTheme.colorScheme.tertiary,
                onClick = onOpenOtpCleaner,
                testTag = "tool_hub_otp_cleaner"
            )
            ToolHubActionCard(
                title = fStrings.spamBlockerTitle,
                subtitle = fStrings.spamBlockerSubtitle,
                icon = Icons.Filled.Shield,
                tint = MaterialTheme.colorScheme.error,
                badgeCount = blockedCount,
                isPersian = appStrings.isPersian,
                onClick = onOpenSpamBlocker,
                testTag = "tool_hub_spam_blocker"
            )
            ToolHubActionCard(
                title = appStrings.starredMessagesTitle,
                subtitle = appStrings.starredMessagesEmptySubtitle,
                icon = Icons.Filled.Star,
                tint = MaterialTheme.colorScheme.tertiary,
                badgeCount = starredCount,
                isPersian = appStrings.isPersian,
                onClick = onOpenStarred,
                testTag = "tool_hub_starred"
            )
            ToolHubActionCard(
                title = fStrings.offlineBackupTitle,
                subtitle = fStrings.offlineBackupSubtitle,
                icon = Icons.Filled.Download,
                tint = MaterialTheme.colorScheme.primary,
                onClick = onExportOfflineBackup,
                testTag = "tool_hub_offline_backup"
            )
        }
    }
}

@Composable
private fun ToolHubActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    badgeCount: Int = 0,
    isPersian: Boolean = true,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.15f))
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badgeCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tint.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = PhoneNumberUtilsExt.localizeDigits(badgeCount.toString(), isPersian),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tint,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpamBlockerSheet(
    blockedRules: List<BlockedRuleItem>,
    blockedThreads: List<ConversationThread>,
    onAddRule: (value: String, isKeyword: Boolean) -> Unit,
    onRemoveRule: (Long) -> Unit,
    onOpenBlockedThread: (ConversationThread) -> Unit,
    onDismiss: () -> Unit
) {
    val appStrings = LocalAppStrings.current
    val fStrings = remember(appStrings.isPersian) { smartFeatureStrings(appStrings.isPersian) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isKeywordMode by remember { mutableStateOf(false) }
    var inputValue by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = fStrings.spamBlockerTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = fStrings.spamBlockerSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !isKeywordMode,
                    onClick = { isKeywordMode = false },
                    label = { Text(fStrings.blockByNumberTab) }
                )
                FilterChip(
                    selected = isKeywordMode,
                    onClick = { isKeywordMode = true },
                    label = { Text(fStrings.blockByKeywordTab) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { inputValue = it },
                    placeholder = {
                        Text(if (isKeywordMode) fStrings.blockKeywordHint else fStrings.blockNumberHint)
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("spam_rule_input")
                )
                Button(
                    onClick = {
                        if (inputValue.isNotBlank()) {
                            onAddRule(inputValue.trim(), isKeywordMode)
                            inputValue = ""
                        }
                    },
                    enabled = inputValue.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.testTag("add_spam_rule_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = fStrings.addBlockRuleButton)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            if (blockedRules.isEmpty() && blockedThreads.isEmpty()) {
                EmptyStateView(
                    title = fStrings.noBlockedRulesTitle,
                    subtitle = fStrings.noBlockedRulesSubtitle,
                    icon = Icons.Filled.Shield
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (blockedRules.isNotEmpty()) {
                        item(key = "rules_header") {
                            Text(
                                text = fStrings.blockedRulesSection,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(blockedRules, key = { "rule_${it.id}" }) { rule ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Block,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(
                                                text = rule.value,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (rule.isKeyword) fStrings.blockByKeywordTab else fStrings.blockByNumberTab,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRemoveRule(rule.id) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = appStrings.delete,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (blockedThreads.isNotEmpty()) {
                        item(key = "blocked_threads_header") {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = fStrings.blockedThreadsSection,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(blockedThreads, key = { "blocked_thread_${it.threadId}" }) { thread ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenBlockedThread(thread) }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = thread.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = thread.snippet.replace('\n', ' '),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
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
fun ExpiredOtpCleanerSheet(
    expiredOtps: List<ExpiredOtpMessage>,
    isScanning: Boolean,
    isDefaultSmsApp: Boolean,
    onScan: (olderThanHours: Int) -> Unit,
    onCleanAll: (messageIds: List<Long>, olderThanHours: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val appStrings = LocalAppStrings.current
    val fStrings = remember(appStrings.isPersian) { smartFeatureStrings(appStrings.isPersian) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedHours by remember { mutableIntStateOf(24) }

    LaunchedEffect(selectedHours) {
        onScan(selectedHours)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = fStrings.otpCleanerTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = fStrings.otpCleanerSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedHours == 24,
                    onClick = { selectedHours = 24 },
                    label = { Text(fStrings.otpOlder24h) }
                )
                FilterChip(
                    selected = selectedHours == 168,
                    onClick = { selectedHours = 168 },
                    label = { Text(fStrings.otpOlder7d) }
                )
                FilterChip(
                    selected = selectedHours == 720,
                    onClick = { selectedHours = 720 },
                    label = { Text(fStrings.otpOlder30d) }
                )
            }

            if (!isDefaultSmsApp) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = fStrings.otpDefaultSmsHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (isScanning) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (expiredOtps.isEmpty()) {
                EmptyStateView(
                    title = fStrings.otpNoneFoundTitle,
                    subtitle = fStrings.otpNoneFoundSubtitle,
                    icon = Icons.Filled.Key
                )
            } else {
                val countLoc = PhoneNumberUtilsExt.localizeDigits(expiredOtps.size.toString(), appStrings.isPersian)
                Text(
                    text = String.format(fStrings.otpScanSummaryFormat, countLoc),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(expiredOtps, key = { it.messageId }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(
                                        text = item.otpCode,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.body.replace('\n', ' '),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = JalaliCalendar.formatConversationTime(item.dateMillis, appStrings.isPersian),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { onCleanAll(expiredOtps.map { it.messageId }, selectedHours) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clean_expired_otps_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(String.format(fStrings.otpCleanAllButton, countLoc))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankInsightsSheet(
    summary: BankFinanceSummary,
    isLoading: Boolean,
    onLoadPeriod: (daysBack: Int) -> Unit,
    onOpenTransaction: (BankTransactionItem) -> Unit,
    onDismiss: () -> Unit
) {
    val appStrings = LocalAppStrings.current
    val fStrings = remember(appStrings.isPersian) { smartFeatureStrings(appStrings.isPersian) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedDays by remember { mutableIntStateOf(30) }

    LaunchedEffect(selectedDays) {
        onLoadPeriod(selectedDays)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = fStrings.bankInsightsTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = fStrings.bankInsightsSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedDays == 7,
                    onClick = { selectedDays = 7 },
                    label = { Text(fStrings.bankPeriod7d) }
                )
                FilterChip(
                    selected = selectedDays == 30,
                    onClick = { selectedDays = 30 },
                    label = { Text(fStrings.bankPeriod30d) }
                )
                FilterChip(
                    selected = selectedDays == 90,
                    onClick = { selectedDays = 90 },
                    label = { Text(fStrings.bankPeriod90d) }
                )
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (summary.transactions.isEmpty()) {
                EmptyStateView(
                    title = fStrings.bankNoDataTitle,
                    subtitle = fStrings.bankNoDataSubtitle,
                    icon = Icons.Filled.AccountBalanceWallet
                )
            } else {
                // Summary metrics row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FinanceMetricTile(
                        label = fStrings.bankTotalDeposits,
                        value = OfflineSmsAnalyzer.formatTomanAmount(summary.totalDepositsToman, appStrings.isPersian),
                        unit = fStrings.bankTomanUnit,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    FinanceMetricTile(
                        label = fStrings.bankTotalWithdrawals,
                        value = OfflineSmsAnalyzer.formatTomanAmount(summary.totalWithdrawalsToman, appStrings.isPersian),
                        unit = fStrings.bankTomanUnit,
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (summary.latestBalancesByBank.isNotEmpty()) {
                    Text(
                        text = fStrings.bankLatestBalances,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(summary.latestBalancesByBank.entries.toList(), key = { it.key }) { (bank, bal) ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        text = bank,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${OfflineSmsAnalyzer.formatTomanAmount(bal, appStrings.isPersian)} ${fStrings.bankTomanUnit}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = fStrings.bankRecentTransactions,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(summary.transactions, key = { it.messageId }) { tx ->
                        val tint = if (tx.isDeposit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenTransaction(tx) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = 0.14f))
                                ) {
                                    Icon(
                                        imageVector = if (tx.isDeposit) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tx.bankName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = JalaliCalendar.formatFullDateTime(tx.dateMillis, appStrings.isPersian),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val prefix = if (tx.isDeposit) "+" else "-"
                                    Text(
                                        text = "$prefix${OfflineSmsAnalyzer.formatTomanAmount(tx.amountToman, appStrings.isPersian)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tint
                                    )
                                    Text(
                                        text = fStrings.bankTomanUnit,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinanceMetricTile(
    label: String,
    value: String,
    unit: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.78f)
            )
        }
    }
}
