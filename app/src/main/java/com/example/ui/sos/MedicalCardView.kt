package com.example.ui.sos

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MedicalCardInfo
import com.example.util.PhoneNumberUtilsExt

@Composable
fun MedicalCardView(
    card: MedicalCardInfo,
    isPersian: Boolean,
    modifier: Modifier = Modifier,
    fallbackCaregiverName: String = "",
    fallbackCaregiverPhone: String = "",
    onEditClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val caregiverName = card.caregiverName.ifBlank { fallbackCaregiverName }
    val caregiverPhone = card.caregiverPhone.ifBlank { fallbackCaregiverPhone }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sos_medical_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.LocalHospital,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isPersian) "کارت پزشکی و تماس با سرپرست" else "Emergency Medical Card",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                if (card.bloodType.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.error
                    ) {
                        Text(
                            text = card.bloodType,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (onEditClick != null) {
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier.testTag("edit_medical_card_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = if (isPersian) "ویرایش کارت پزشکی" else "Edit medical card",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!card.hasAnyInfo && caregiverPhone.isBlank()) {
                Text(
                    text = if (isPersian) {
                        "هنوز اطلاعات پزشکی یا شماره سرپرست ثبت نشده است. برای کمک سریع‌تر به کودک یا سالمند، این کارت را تکمیل کنید."
                    } else {
                        "No medical details saved yet. Add name, blood type, conditions, and caregiver contact for responders."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            } else {
                if (card.fullName.isNotBlank()) {
                    MedicalInfoLine(
                        label = if (isPersian) "نام:" else "Name:",
                        value = card.fullName
                    )
                }
                if (card.conditions.isNotBlank()) {
                    MedicalInfoLine(
                        label = if (isPersian) "شرایط پزشکی:" else "Conditions:",
                        value = card.conditions
                    )
                }
                if (card.allergiesAndMeds.isNotBlank()) {
                    MedicalInfoLine(
                        label = if (isPersian) "دارو / حساسیت:" else "Meds / Allergies:",
                        value = card.allergiesAndMeds
                    )
                }
                if (card.addressNote.isNotBlank()) {
                    MedicalInfoLine(
                        label = if (isPersian) "نشانی / یادداشت:" else "Address / Note:",
                        value = card.addressNote
                    )
                }
                if (caregiverName.isNotBlank() || caregiverPhone.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = caregiverName.ifBlank {
                                    if (isPersian) "سرپرست / همراه" else "Caregiver"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            if (caregiverPhone.isNotBlank()) {
                                Text(
                                    text = PhoneNumberUtilsExt.localizeDigits(caregiverPhone, isPersian),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                        if (caregiverPhone.isNotBlank()) {
                            Button(
                                onClick = {
                                    val dial = PhoneNumberUtilsExt.sanitizeForSmsSend(caregiverPhone)
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dial")).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("call_caregiver_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Call,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPersian) "تماس" else "Call")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MedicalInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
            modifier = Modifier.weight(1f)
        )
    }
}
