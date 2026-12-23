package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import com.example.util.SmartEntityExtractor
import com.example.util.SmartEntityType
import com.example.util.SmartTextSpan

/**
 * Builds an AnnotatedString with both search match highlights and inline clickable links for
 * web URLs, geo map coordinates, emails, phone numbers, USSD codes, bank cards, Sheba, and OTPs.
 * Works safely on both incoming and outgoing SMS bubbles.
 */
fun buildInteractiveMessageText(
    body: String,
    otpCode: String?,
    searchQuery: String,
    highlightBackground: Color,
    highlightForeground: Color,
    linkColor: Color,
    secondaryEntityColor: Color,
    isIncoming: Boolean,
    onSpanClick: ((SmartTextSpan) -> Unit)? = null
): AnnotatedString {
    val spans = SmartEntityExtractor.extractInlineSpans(body = body, otpCode = otpCode)
    val needle = searchQuery.trim()
    if (spans.isEmpty() && needle.isEmpty()) return AnnotatedString(body)

    return buildAnnotatedString {
        append(body)

        // 1. Inline smart entity styles + optional clickable LinkAnnotation
        spans.forEachIndexed { idx, span ->
            if (span.start < 0 || span.end > body.length || span.start >= span.end) return@forEachIndexed
            val isPrimaryLink = span.type == SmartEntityType.URL ||
                span.type == SmartEntityType.GEO_URI ||
                span.type == SmartEntityType.EMAIL ||
                span.type == SmartEntityType.PHONE_NUMBER ||
                span.type == SmartEntityType.USSD

            val style = SpanStyle(
                color = if (isPrimaryLink) linkColor else secondaryEntityColor,
                fontWeight = if (!isIncoming || !isPrimaryLink) FontWeight.SemiBold else FontWeight.Medium,
                textDecoration = TextDecoration.Underline
            )

            if (onSpanClick != null) {
                addLink(
                    clickable = LinkAnnotation.Clickable(
                        tag = "sms_span_${span.type.name}_$idx",
                        styles = TextLinkStyles(style = style),
                        linkInteractionListener = { onSpanClick(span) }
                    ),
                    start = span.start,
                    end = span.end
                )
            } else {
                addStyle(style = style, start = span.start, end = span.end)
            }
        }

        // 2. Search query highlight drawn on top so matched search terms always stand out
        if (needle.isNotEmpty()) {
            var startIndex = 0
            while (startIndex < body.length) {
                val matchIndex = body.indexOf(needle, startIndex = startIndex, ignoreCase = true)
                if (matchIndex < 0) break
                val endIndex = matchIndex + needle.length
                addStyle(
                    style = SpanStyle(
                        background = highlightBackground,
                        color = highlightForeground,
                        fontWeight = FontWeight.Bold
                    ),
                    start = matchIndex,
                    end = endIndex
                )
                startIndex = endIndex
            }
        }
    }
}

/**
 * Safely opens an external web link (http/https only) or geo map URI without crashing or allowing
 * unsafe schemes such as javascript:, file:, content:, or intent:.
 */
object SmsLinkLauncher {

    fun openWebUrl(context: Context, rawUrl: String, isPersian: Boolean): Boolean {
        val url = rawUrl.trim()
        if (!SmartEntityExtractor.isSafeWebUrl(url)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openGeoUri(context: Context, rawGeo: String, isPersian: Boolean): Boolean {
        val geo = rawGeo.trim()
        if (!SmartEntityExtractor.isSafeGeoUri(geo)) return false
        return runCatching {
            val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse(geo))
            val title = if (isPersian) "باز کردن با برنامه نقشه" else "Open with map app"
            context.startActivity(
                Intent.createChooser(geoIntent, title).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }

    fun dialNumberOrUssd(context: Context, value: String): Boolean {
        val cleaned = value.trim()
        if (cleaned.isEmpty()) return false
        return runCatching {
            val uri = Uri.parse("tel:${Uri.encode(cleaned)}")
            context.startActivity(
                Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }

    fun composeSms(context: Context, phone: String): Boolean {
        val cleaned = phone.trim()
        if (cleaned.isEmpty()) return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleaned)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }

    fun addPhoneToContacts(context: Context, phone: String): Boolean {
        val cleaned = phone.trim()
        if (cleaned.isEmpty()) return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
                    type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
                    putExtra(ContactsContract.Intents.Insert.PHONE, cleaned)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }

    fun sendEmail(context: Context, email: String): Boolean {
        val cleaned = email.trim()
        if (cleaned.isEmpty() || !cleaned.contains('@')) return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(cleaned)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }

    fun shareText(context: Context, text: String, isPersian: Boolean) {
        if (text.isBlank()) return
        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val title = if (isPersian) "اشتراک‌گذاری متن پیامک" else "Share SMS text"
            context.startActivity(
                Intent.createChooser(sendIntent, title).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

/**
 * Compact action sheet dialog shown when tapping an inline phone number or email address
 * inside an incoming or outgoing SMS message bubble.
 */
@Composable
fun SmartEntityActionDialog(
    span: SmartTextSpan,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isPersian = LocalAppStrings.current.isPersian
    val isPhone = span.type == SmartEntityType.PHONE_NUMBER

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .testTag("smart_entity_action_dialog")
        ) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                Text(
                    text = if (isPhone) {
                        PhoneNumberUtilsExt.localizeDigits(span.cleanValue, isPersian)
                    } else {
                        span.cleanValue
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                if (isPhone) {
                    EntityDialogRow(
                        label = if (isPersian) "تماس تلفنی" else "Call",
                        icon = { Icon(Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = {
                            onDismiss()
                            SmsLinkLauncher.dialNumberOrUssd(context, span.cleanValue)
                        }
                    )
                    EntityDialogRow(
                        label = if (isPersian) "ارسال پیامک به این شماره" else "Send SMS",
                        icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = {
                            onDismiss()
                            SmsLinkLauncher.composeSms(context, span.cleanValue)
                        }
                    )
                    EntityDialogRow(
                        label = if (isPersian) "ذخیره در مخاطبین" else "Add to Contacts",
                        icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = {
                            onDismiss()
                            SmsLinkLauncher.addPhoneToContacts(context, span.cleanValue)
                        }
                    )
                } else {
                    EntityDialogRow(
                        label = if (isPersian) "ارسال ایمیل" else "Send Email",
                        icon = { Icon(Icons.Filled.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = {
                            onDismiss()
                            SmsLinkLauncher.sendEmail(context, span.cleanValue)
                        }
                    )
                }

                EntityDialogRow(
                    label = if (isPersian) "کپی" else "Copy",
                    icon = { Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        onCopy(span.cleanValue)
                        onDismiss()
                    }
                )

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(horizontal = 12.dp)
                        .heightIn(min = 48.dp)
                ) {
                    Text(if (isPersian) "بستن" else "Close")
                }
            }
        }
    }
}

@Composable
private fun EntityDialogRow(
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        icon()
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Full-fidelity selectable text modal for both incoming and outgoing SMS messages.
 * Uses a read-only BasicTextField backed by AnnotatedString so native Android drag handles,
 * floating toolbar, RTL/LTR mixed selection, and programmatic "Select All" work reliably
 * on Android 8 through Android 16.
 */
@Composable
fun MessageTextSelectionDialog(
    messageBody: String,
    otpCode: String?,
    isIncoming: Boolean,
    onFeedback: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val strings = LocalAppStrings.current
    val isPersian = strings.isPersian

    val linkColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.tertiary
    val highlightedAnnotated = remember(messageBody, otpCode, linkColor, secondaryColor) {
        buildInteractiveMessageText(
            body = messageBody,
            otpCode = otpCode,
            searchQuery = "",
            highlightBackground = Color.Transparent,
            highlightForeground = Color.Unspecified,
            linkColor = linkColor,
            secondaryEntityColor = secondaryColor,
            isIncoming = true,
            onSpanClick = null
        )
    }

    var fieldValue by remember(messageBody) {
        mutableStateOf(
            TextFieldValue(
                annotatedString = highlightedAnnotated,
                selection = TextRange(0, messageBody.length)
            )
        )
    }

    val hasSelection = !fieldValue.selection.collapsed
    val selectedText = remember(fieldValue.selection, messageBody) {
        if (hasSelection) {
            val start = fieldValue.selection.min.coerceIn(0, messageBody.length)
            val end = fieldValue.selection.max.coerceIn(0, messageBody.length)
            messageBody.substring(start, end)
        } else {
            messageBody
        }
    }
    val direction = if (isPersian && messageBody.any { it in '\u0600'..'\u06FF' }) {
        LayoutDirection.Rtl
    } else if (messageBody.any { it in '\u0600'..'\u06FF' }) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 520.dp)
                .testTag("message_text_selection_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPersian) "انتخاب متن پیامک" else "Select Message Text",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isPersian) {
                                if (isIncoming) "پیام دریافتی • دستگیره‌ها را برای انتخاب بخشی از متن بکشید"
                                else "پیام ارسالی • دستگیره‌ها را برای انتخاب بخشی از متن بکشید"
                            } else {
                                if (isIncoming) "Received • Drag handles to select any part"
                                else "Sent • Drag handles to select any part"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("selection_dialog_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = if (isPersian) "بستن" else "Close"
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp, max = 340.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { updated ->
                                // Preserve immutable text & AnnotatedString highlights; only update selection
                                if (updated.text == messageBody) {
                                    fieldValue = fieldValue.copy(
                                        selection = updated.selection,
                                        composition = updated.composition
                                    )
                                }
                            },
                            readOnly = true,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                                .testTag("selection_dialog_text_field")
                        )
                    }
                }

                if (hasSelection) {
                    val count = PhoneNumberUtilsExt.localizeDigits(selectedText.length.toString(), isPersian)
                    Text(
                        text = if (isPersian) {
                            if (selectedText.length == messageBody.length) "کل متن انتخاب شده ($count نویسه)"
                            else "$count نویسه انتخاب شده"
                        } else {
                            if (selectedText.length == messageBody.length) "All text selected ($count chars)"
                            else "$count characters selected"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            fieldValue = fieldValue.copy(
                                selection = TextRange(0, messageBody.length)
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("selection_dialog_select_all_btn")
                    ) {
                        Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPersian) "همه" else "All")
                    }

                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(selectedText))
                            onFeedback(
                                if (isPersian) {
                                    if (hasSelection && selectedText.length < messageBody.length) {
                                        "بخش انتخاب‌شده کپی شد"
                                    } else {
                                        strings.messageCopied
                                    }
                                } else {
                                    if (hasSelection && selectedText.length < messageBody.length) {
                                        "Selected text copied"
                                    } else {
                                        strings.messageCopied
                                    }
                                }
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("selection_dialog_copy_btn")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (hasSelection && selectedText.length < messageBody.length) {
                                if (isPersian) "کپی انتخاب‌شده" else "Copy Selected"
                            } else {
                                if (isPersian) "کپی کل متن" else "Copy All"
                            }
                        )
                    }

                    IconButton(
                        onClick = {
                            SmsLinkLauncher.shareText(context, selectedText, isPersian)
                        },
                        modifier = Modifier.testTag("selection_dialog_share_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = if (isPersian) "اشتراک‌گذاری" else "Share",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
