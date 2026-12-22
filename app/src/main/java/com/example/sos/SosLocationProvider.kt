package com.example.sos

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import com.example.util.PhoneNumberUtilsExt
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class LocationFixResult(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val timestampMillis: Long,
    val provider: String,
    val isFresh: Boolean,
    val ageMinutes: Long
)

object SosLocationProvider {

    private const val GOOD_ACCURACY_METERS = 25f
    private const val FRESH_THRESHOLD_MS = 2 * 60 * 1000L

    /**
     * Acquires the most accurate location available within [timeoutMs].
     * Uses Google FusedLocationProviderClient when Play Services is available,
     * falling back seamlessly to Android LocationManager (GPS + Network + Passive)
     * for Huawei/AOSP/offline devices across Android 8-16.
     */
    suspend fun acquireBestLocation(
        context: Context,
        timeoutMs: Long = 15_000L
    ): LocationFixResult? {
        if (!SosPermissionHelper.hasForegroundLocation(context)) return null

        val lastKnown = getBestLastKnownLocation(context)
        val hasGms = isGooglePlayServicesAvailable(context)

        val liveFix = if (hasGms) {
            withTimeoutOrNull(timeoutMs) { requestFusedLocationFix(context) }
                ?: withTimeoutOrNull(4_500L) { requestPlatformLocationFix(context) }
        } else {
            withTimeoutOrNull(timeoutMs) { requestPlatformLocationFix(context) }
        }

        val chosen = pickBetterLocation(liveFix, lastKnown) ?: return null
        return chosen.toFixResult()
    }

    /**
     * Quickly returns the best cached last-known location without spinning up GPS hardware.
     * Used as a safe fallback when Android 12-16 restricts starting a background FGS.
     */
    fun getCachedLocation(context: Context): LocationFixResult? {
        if (!SosPermissionHelper.hasForegroundLocation(context)) return null
        return getBestLastKnownLocation(context)?.toFixResult()
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFusedLocationFix(context: Context): Location? =
        suspendCancellableCoroutine { cont ->
            val client = LocationServices.getFusedLocationProviderClient(context)
            var best: Location? = null
            var resumed = false

            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
                .setMinUpdateIntervalMillis(500L)
                .setMaxUpdates(12)
                .setWaitForAccurateLocation(false)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val candidate = result.locations.minByOrNull {
                        if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE
                    } ?: result.lastLocation ?: return

                    best = pickBetterLocation(candidate, best)
                    if (!resumed && candidate.hasAccuracy() && candidate.accuracy <= GOOD_ACCURACY_METERS) {
                        resumed = true
                        runCatching { client.removeLocationUpdates(this) }
                        if (cont.isActive) cont.resume(best)
                    }
                }
            }

            cont.invokeOnCancellation {
                runCatching { client.removeLocationUpdates(callback) }
            }

            runCatching {
                client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                    .addOnFailureListener {
                        if (!resumed && cont.isActive) {
                            resumed = true
                            cont.resume(best)
                        }
                    }
            }.onFailure {
                if (!resumed && cont.isActive) {
                    resumed = true
                    cont.resume(null)
                }
            }
        }

    @SuppressLint("MissingPermission")
    private suspend fun requestPlatformLocationFix(context: Context): Location? =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                if (lm == null) {
                    cont.resume(null)
                    return@suspendCancellableCoroutine
                }
                var best: Location? = null
                var resumed = false

                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        best = pickBetterLocation(location, best)
                        if (!resumed && location.hasAccuracy() && location.accuracy <= GOOD_ACCURACY_METERS) {
                            resumed = true
                            runCatching { lm.removeUpdates(this) }
                            if (cont.isActive) cont.resume(best)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit
                }

                cont.invokeOnCancellation {
                    runCatching { lm.removeUpdates(listener) }
                }

                var registeredAny = false
                listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
                    val enabled = runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
                    if (enabled) {
                        runCatching {
                            lm.requestLocationUpdates(
                                provider,
                                500L,
                                0f,
                                listener,
                                Looper.getMainLooper()
                            )
                            registeredAny = true
                        }
                    }
                }
                if (!registeredAny && cont.isActive) {
                    resumed = true
                    cont.resume(null)
                }
            }
        }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            best = pickBetterLocation(loc, best)
        }
        return best
    }

    private fun pickBetterLocation(a: Location?, b: Location?): Location? {
        if (a == null) return b
        if (b == null) return a

        val ageDiffMs = a.time - b.time
        val aMuchNewer = ageDiffMs > 90_000L
        val bMuchNewer = ageDiffMs < -90_000L
        if (aMuchNewer) return a
        if (bMuchNewer) return b

        val accA = if (a.hasAccuracy()) a.accuracy else Float.MAX_VALUE
        val accB = if (b.hasAccuracy()) b.accuracy else Float.MAX_VALUE
        return if (accA <= accB) a else b
    }

    private fun Location.toFixResult(): LocationFixResult {
        val nowWall = System.currentTimeMillis()
        val locTime = if (time > 0L) time else nowWall
        val ageMs = if (elapsedRealtimeNanos > 0L) {
            val elapsedNow = SystemClock.elapsedRealtimeNanos()
            ((elapsedNow - elapsedRealtimeNanos) / 1_000_000L).coerceAtLeast(0L)
        } else {
            (nowWall - locTime).coerceAtLeast(0L)
        }
        val ageMinutes = (ageMs / 60_000L).coerceAtLeast(0L)
        return LocationFixResult(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = if (hasAccuracy()) accuracy else null,
            timestampMillis = locTime,
            provider = provider.orEmpty(),
            isFresh = ageMs <= FRESH_THRESHOLD_MS,
            ageMinutes = ageMinutes
        )
    }

    private fun isGooglePlayServicesAvailable(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    fun readBatteryPercent(context: Context): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val fromBm = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (fromBm in 0..100) return fromBm

        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return -1
        val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else -1
    }

    fun formatSosSmsBody(
        fix: LocationFixResult,
        batteryPercent: Int,
        personName: String,
        customHeader: String,
        isRemoteQuery: Boolean,
        isPersian: Boolean
    ): String {
        val latStr = String.format(Locale.US, "%.6f", fix.latitude)
        val lngStr = String.format(Locale.US, "%.6f", fix.longitude)
        val geoUri = "geo:$latStr,$lngStr?q=$latStr,$lngStr"
        val webLink = if (isPersian) {
            "https://nshn.ir/?lat=$latStr&lng=$lngStr"
        } else {
            "https://www.openstreetmap.org/?mlat=$latStr&mlon=$lngStr#map=17/$latStr/$lngStr"
        }
        val timeFmt = SimpleDateFormat("HH:mm yyyy/MM/dd", Locale.US)
        val timeStr = timeFmt.format(Date(fix.timestampMillis))

        return if (isPersian) {
            val header = when {
                customHeader.isNotBlank() && !isRemoteQuery -> customHeader
                isRemoteQuery -> "پاسخ خودکار موقعیت مکانی"
                else -> "درخواست کمک / ارسال موقعیت اضطراری"
            }
            val whoLine = if (personName.isNotBlank()) "نام: $personName\n" else ""
            val accLine = fix.accuracyMeters?.let {
                "دقت GPS: ±${PhoneNumberUtilsExt.toPersianDigits(it.roundToInt().toString())} متر\n"
            }.orEmpty()
            val batteryLine = if (batteryPercent in 0..100) {
                "شارژ باتری: ${PhoneNumberUtilsExt.toPersianDigits(batteryPercent.toString())}٪\n"
            } else {
                ""
            }
            val staleNote = if (!fix.isFresh) {
                val mins = PhoneNumberUtilsExt.toPersianDigits(fix.ageMinutes.coerceAtLeast(1L).toString())
                "(آخرین موقعیت ذخیره‌شده - حدود $mins دقیقه پیش)\n"
            } else {
                ""
            }
            "$header\n$whoLine$staleNote$webLink\n$geoUri\nمختصات: $latStr,$lngStr\n$accLine${batteryLine}زمان: ${PhoneNumberUtilsExt.toPersianDigits(timeStr)}"
        } else {
            val header = when {
                customHeader.isNotBlank() && !isRemoteQuery -> customHeader
                isRemoteQuery -> "Auto Location Reply"
                else -> "SOS Emergency Location"
            }
            val whoLine = if (personName.isNotBlank()) "Name: $personName\n" else ""
            val accLine = fix.accuracyMeters?.let { "GPS accuracy: ±${it.roundToInt()}m\n" }.orEmpty()
            val batteryLine = if (batteryPercent in 0..100) "Battery: $batteryPercent%\n" else ""
            val staleNote = if (!fix.isFresh) {
                "(Last known location - ~${fix.ageMinutes.coerceAtLeast(1L)}m ago)\n"
            } else {
                ""
            }
            "$header\n$whoLine$staleNote$webLink\n$geoUri\nCoords: $latStr,$lngStr\n$accLine${batteryLine}Time: $timeStr"
        }
    }

    /**
     * Opens coordinates using the Google-independent geo: URI so Android lets the user open
     * Neshan, Balad, OsmAnd, or any installed map app, with OpenStreetMap browser fallback.
     */
    fun openInAnyMapApp(context: Context, latitude: Double, longitude: Double, isPersian: Boolean) {
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lngStr = String.format(Locale.US, "%.6f", longitude)
        val geoIntent = Intent(
            Intent.ACTION_VIEW,
            android.net.Uri.parse("geo:$latStr,$lngStr?q=$latStr,$lngStr")
        )
        val chooserTitle = if (isPersian) "باز کردن با برنامه نقشه" else "Open with map app"
        runCatching {
            val chooser = Intent.createChooser(geoIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            val fallbackUrl = if (isPersian) {
                "https://nshn.ir/?lat=$latStr&lng=$lngStr"
            } else {
                "https://www.openstreetmap.org/?mlat=$latStr&mlon=$lngStr#map=17/$latStr/$lngStr"
            }
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(fallbackUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }
}
