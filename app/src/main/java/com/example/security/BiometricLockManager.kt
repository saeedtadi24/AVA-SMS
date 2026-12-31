package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.util.concurrent.atomic.AtomicBoolean

enum class BiometricCapability {
    /** Strong/weak biometric or device credential is ready to authenticate immediately. */
    AVAILABLE,

    /** Device supports lock screen / biometrics, but the user hasn't enrolled one yet. */
    NONE_ENROLLED,

    /** Hardware unavailable or unsupported. */
    UNAVAILABLE
}

/**
 * Standard, API-safe AndroidX BiometricPrompt helper supporting Android 8 through 16.
 * Accepts fingerprint / face / iris biometrics with graceful fallback to device PIN/pattern/password.
 */
object BiometricLockManager {

    private val isPromptActive = AtomicBoolean(false)

    /** Used by MainActivity lifecycle to avoid immediately re-locking while the system prompt itself pauses the activity. */
    fun isAuthenticationInProgress(): Boolean = isPromptActive.get()

    fun checkCapability(context: Context): BiometricCapability {
        val biometricManager = BiometricManager.from(context)
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            val bioStatus = biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            if (bioStatus == BiometricManager.BIOMETRIC_SUCCESS) {
                BiometricManager.BIOMETRIC_SUCCESS
            } else {
                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (km?.isDeviceSecure == true) {
                    BiometricManager.BIOMETRIC_SUCCESS
                } else {
                    bioStatus
                }
            }
        }

        return when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability.NONE_ENROLLED
            else -> {
                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (km?.isDeviceSecure == true) BiometricCapability.AVAILABLE
                else BiometricCapability.NONE_ENROLLED
            }
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        description: String? = null,
        onSuccess: () -> Unit,
        onError: (message: String?, isCancelled: Boolean) -> Unit = { _, _ -> }
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onError(null, true)
            return
        }
        if (checkCapability(activity) != BiometricCapability.AVAILABLE) {
            onError(null, false)
            return
        }
        if (!isPromptActive.compareAndSet(false, true)) {
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                isPromptActive.set(false)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                isPromptActive.set(false)
                val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                onError(errString.toString().takeIf { it.isNotBlank() }, cancelled)
            }

            override fun onAuthenticationFailed() {
                // Keep prompt open so the user can retry their finger/face.
            }
        }

        val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setConfirmationRequired(false)

        if (!description.isNullOrBlank()) {
            promptInfoBuilder.setDescription(description)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            promptInfoBuilder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            @Suppress("DEPRECATION")
            promptInfoBuilder.setDeviceCredentialAllowed(true)
        }

        runCatching {
            BiometricPrompt(activity, executor, callback).authenticate(promptInfoBuilder.build())
        }.onFailure { e ->
            isPromptActive.set(false)
            onError(e.message, false)
        }
    }

    fun openSecurityEnrollSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                putExtra(
                    Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }
}
