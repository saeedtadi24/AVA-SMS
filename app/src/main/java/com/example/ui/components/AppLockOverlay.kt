package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.ConversationThread
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt

/**
 * Full-screen Material 3 privacy shield displayed whenever App Biometric Lock is active.
 * Covers the entire app so zero SMS content, senders, or previews can be seen before authentication.
 */
@Composable
fun AppBiometricLockScreen(
    errorMessage: String? = null,
    deviceNotEnrolled: Boolean = false,
    onUnlockClick: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPersian = LocalAppStrings.current.isPersian

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("app_biometric_lock_screen"),
        color = MaterialTheme.colorScheme.surface
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.widthIn(max = 400.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fingerprint,
                        contentDescription = if (isPersian) "قفل بیومتریک" else "Biometric lock",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = if (isPersian) "AVA SMS قفل است" else "AVA SMS is locked",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (deviceNotEnrolled) {
                        if (isPersian) {
                            "برای باز کردن برنامه، ابتدا اثر انگشت یا رمز قفل صفحه را در تنظیمات گوشی فعال کنید."
                        } else {
                            "Enroll a fingerprint or screen lock in Android Settings to unlock AVA SMS."
                        }
                    } else {
                        if (isPersian) {
                            "برای مشاهده پیامک‌ها و اعلان‌ها، هویت خود را با اثر انگشت یا قفل گوشی تأیید کنید."
                        } else {
                            "Verify with fingerprint, face, or device lock to view your messages."
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                if (deviceNotEnrolled) {
                    Button(
                        onClick = onOpenSecuritySettings,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("app_lock_open_settings_button")
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPersian) "تنظیمات امنیت گوشی" else "Open Security Settings",
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Button(
                        onClick = onUnlockClick,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("app_lock_unlock_button")
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPersian) "باز کردن با اثر انگشت" else "Unlock with Biometrics",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Inline shield displayed inside a conversation pane when a locked chat is selected on split view
 * or awaiting biometric verification.
 */
@Composable
fun LockedConversationPlaceholder(
    displayName: String,
    onUnlockClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPersian = LocalAppStrings.current.isPersian

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp)
            .testTag("locked_conversation_placeholder")
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (isPersian) "گفتگو با «$displayName» قفل است" else "\"$displayName\" is locked",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isPersian) {
                "برای خواندن پیام‌های این گفتگو، اثر انگشت یا قفل گوشی را تأیید کنید."
            } else {
                "Authenticate with biometrics to view messages in this conversation."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onUnlockClick,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("locked_chat_unlock_button")
        ) {
            Icon(Icons.Filled.Fingerprint, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (isPersian) "باز کردن گفتگو" else "Unlock Chat")
        }
    }
}

/**
 * Dialog listing all individually locked conversations with safe per-item or batch unlock.
 */
@Composable
fun ManageLockedConversationsDialog(
    lockedKeys: Set<String>,
    allThreads: List<ConversationThread>,
    onUnlockKey: (String) -> Unit,
    onUnlockAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val isPersian = LocalAppStrings.current.isPersian
    val resolvedItems = lockedKeys.sorted().map { key ->
        val matched = allThreads.firstOrNull { PhoneNumberUtilsExt.matchKey(it.address) == key }
        key to (matched?.displayName ?: key)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                if (isPersian) "گفتگوهای قفل‌شده" else "Locked Conversations",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (resolvedItems.isEmpty()) {
                Text(
                    text = if (isPersian) {
                        "هنوز هیچ گفتگویی به‌صورت جداگانه قفل نشده است. می‌توانید از منوی هر گفتگو یا با انتخاب در لیست، آن را قفل کنید."
                    } else {
                        "No conversations are individually locked yet. Lock any chat from its menu or Inbox selection bar."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 300.dp)
                ) {
                    items(resolvedItems, key = { it.first }) { (key, label) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { onUnlockKey(key) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.LockOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isPersian) "باز کردن" else "Unlock")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (resolvedItems.isNotEmpty()) {
                OutlinedButton(onClick = onUnlockAll) {
                    Text(if (isPersian) "باز کردن همه" else "Unlock All")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isPersian) "بستن" else "Close")
            }
        }
    )
}
