package com.example.sos

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Handles temporary GPS activation before an SOS location fix and automatic restoration
 * afterward across Android 8 through Android 16.
 *
 * Technical platform behavior:
 * - When `WRITE_SECURE_SETTINGS` is granted (via one-time ADB command, device owner, or root),
 *   this controller silently turns Location ON before acquiring GPS and turns it right back OFF
 *   once all concurrent SOS dispatches finish (only if it was originally OFF).
 * - Without `WRITE_SECURE_SETTINGS`, Android blocks regular apps from silently toggling the
 *   system GPS switch; in that case foreground screens offer a one-tap Play Services
 *   `ResolvableApiException` dialog to turn Location ON (with Settings fallback).
 */
object SosGpsController {

    private val activeAutoSessions = AtomicInteger(0)
    private val turnedOnByUs = AtomicBoolean(false)

    @Volatile
    private var savedPreviousMode: Int = Settings.Secure.LOCATION_MODE_OFF

    fun hasWriteSecureSettings(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

    fun getAdbGrantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    @Suppress("DEPRECATION")
    fun getLocationMode(context: Context): Int = runCatching {
        Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.LOCATION_MODE,
            Settings.Secure.LOCATION_MODE_OFF
        )
    }.getOrDefault(
        if (SosPermissionHelper.isLocationServiceEnabled(context)) {
            Settings.Secure.LOCATION_MODE_HIGH_ACCURACY
        } else {
            Settings.Secure.LOCATION_MODE_OFF
        }
    )

    @Suppress("DEPRECATION")
    fun setLocationMode(context: Context, mode: Int): Boolean {
        if (!hasWriteSecureSettings(context)) return false
        return runCatching {
            Settings.Secure.putInt(
                context.contentResolver,
                Settings.Secure.LOCATION_MODE,
                mode
            )
        }.getOrDefault(false)
    }

    /**
     * Begins a temporary GPS session if Location is currently OFF and `WRITE_SECURE_SETTINGS`
     * is granted. Returns true if a session was acquired and [endTemporaryGpsSession] must be
     * called in a `finally` block.
     */
    @Suppress("DEPRECATION")
    suspend fun beginTemporaryGpsSessionIfNeeded(
        context: Context,
        autoToggleEnabled: Boolean,
        waitTimeoutMs: Long = 3_500L
    ): Boolean {
        if (!autoToggleEnabled) return false
        if (!hasWriteSecureSettings(context)) return false

        // If another SOS dispatch already turned GPS on temporarily, join its ref-counted session
        if (turnedOnByUs.get()) {
            activeAutoSessions.incrementAndGet()
            awaitLocationEnabled(context, waitTimeoutMs)
            return true
        }

        if (SosPermissionHelper.isLocationServiceEnabled(context)) {
            return false
        }

        val previousMode = getLocationMode(context)
        val wrote = setLocationMode(context, Settings.Secure.LOCATION_MODE_HIGH_ACCURACY)
        if (!wrote) return false

        val enabledNow = awaitLocationEnabled(context, waitTimeoutMs)
        if (!enabledNow && !SosPermissionHelper.isLocationServiceEnabled(context)) {
            // Best-effort restore if OS ignored the toggle
            setLocationMode(context, previousMode)
            return false
        }

        savedPreviousMode = previousMode
        turnedOnByUs.set(true)
        activeAutoSessions.incrementAndGet()
        return true
    }

    /**
     * Releases a temporary GPS session acquired via [beginTemporaryGpsSessionIfNeeded].
     * When the last active session finishes, turns GPS back OFF (restoring the previous mode).
     */
    @Suppress("DEPRECATION")
    suspend fun endTemporaryGpsSession(context: Context, restoreDelayMs: Long = 600L) {
        val remaining = activeAutoSessions.decrementAndGet()
        if (remaining > 0) return

        // Clamp in case of unexpected extra calls
        if (remaining < 0) activeAutoSessions.set(0)

        if (!turnedOnByUs.compareAndSet(true, false)) return

        if (restoreDelayMs > 0L) delay(restoreDelayMs)

        // Only restore if no new session started during the brief grace delay
        if (activeAutoSessions.get() == 0 && hasWriteSecureSettings(context)) {
            val targetMode = if (savedPreviousMode == Settings.Secure.LOCATION_MODE_OFF) {
                Settings.Secure.LOCATION_MODE_OFF
            } else {
                savedPreviousMode
            }
            setLocationMode(context, targetMode)
        }
    }

    suspend fun awaitLocationEnabled(context: Context, timeoutMs: Long = 3_500L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (SosPermissionHelper.isLocationServiceEnabled(context)) return true
            delay(150L)
        }
        return SosPermissionHelper.isLocationServiceEnabled(context)
    }

    /**
     * Requests a one-tap Play Services system dialog to enable GPS from a foreground Activity.
     * Invokes [onAlreadyEnabled] when location is already ready, [onResolutionRequired] with
     * the system `ResolvableApiException` to launch, or [onUnavailable] to fall back to Settings.
     */
    fun promptEnableLocationDialog(
        activity: Activity,
        onAlreadyEnabled: () -> Unit,
        onResolutionRequired: (ResolvableApiException) -> Unit,
        onUnavailable: () -> Unit
    ) {
        if (SosPermissionHelper.isLocationServiceEnabled(activity)) {
            onAlreadyEnabled()
            return
        }
        val gmsReady = runCatching {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(activity) == ConnectionResult.SUCCESS
        }.getOrDefault(false)
        if (!gmsReady) {
            onUnavailable()
            return
        }

        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L).build()
        val settingsReq = LocationSettingsRequest.Builder()
            .addLocationRequest(req)
            .setAlwaysShow(true)
            .build()

        LocationServices.getSettingsClient(activity)
            .checkLocationSettings(settingsReq)
            .addOnSuccessListener { onAlreadyEnabled() }
            .addOnFailureListener { ex ->
                if (ex is ResolvableApiException) {
                    onResolutionRequired(ex)
                } else {
                    onUnavailable()
                }
            }
    }
}
