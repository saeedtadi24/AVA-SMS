package com.example.data.telephony

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telephony.SubscriptionManager
import com.example.model.SimInfo

object SimManagerHelper {

    @SuppressLint("MissingPermission")
    fun getActiveSims(context: Context): List<SimInfo> {
        if (!DefaultSmsHelper.hasPhoneStatePermission(context)) {
            return defaultFallbackSim()
        }
        return try {
            val subscriptionManager =
                context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                    ?: return defaultFallbackSim()
            val activeList = subscriptionManager.activeSubscriptionInfoList.orEmpty()
            if (activeList.isEmpty()) {
                defaultFallbackSim()
            } else {
                activeList.sortedBy { it.simSlotIndex }.map { info ->
                    val slot = info.simSlotIndex.coerceAtLeast(0)
                    val carrier = info.carrierName?.toString()?.takeIf { it.isNotBlank() }
                        ?: info.displayName?.toString()?.takeIf { it.isNotBlank() }
                        ?: "SIM ${slot + 1}"
                    val display = info.displayName?.toString()?.takeIf { it.isNotBlank() }
                        ?: carrier
                    val phoneNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        runCatching { subscriptionManager.getPhoneNumber(info.subscriptionId) }
                            .getOrDefault("")
                    } else {
                        @Suppress("DEPRECATION")
                        info.number.orEmpty()
                    }
                    SimInfo(
                        subscriptionId = info.subscriptionId,
                        slotIndex = slot,
                        displayName = display,
                        carrierName = carrier,
                        number = phoneNumber,
                        iconTint = info.iconTint
                    )
                }
            }
        } catch (_: SecurityException) {
            defaultFallbackSim()
        } catch (_: Exception) {
            defaultFallbackSim()
        }
    }

    fun defaultSubscriptionId(): Int {
        return SubscriptionManager.getDefaultSmsSubscriptionId()
    }

    private fun defaultFallbackSim(): List<SimInfo> {
        val defaultId = SubscriptionManager.getDefaultSmsSubscriptionId()
        return listOf(
            SimInfo(
                subscriptionId = defaultId,
                slotIndex = 0,
                displayName = "SIM 1",
                carrierName = "Default SIM"
            )
        )
    }
}
