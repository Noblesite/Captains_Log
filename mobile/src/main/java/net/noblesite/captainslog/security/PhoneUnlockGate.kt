package net.noblesite.captainslog.security

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.util.Log

class PhoneUnlockGate(private val activity: Activity) {
    private var cancellationSignal: CancellationSignal? = null

    fun authenticate(
        onUnlocked: () -> Unit,
        onUnavailable: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            showBiometricPrompt(onUnlocked, onError)
        } else {
            showDeviceCredentialFallback(onUnavailable)
        }
    }

    fun cancel() {
        cancellationSignal?.cancel()
        cancellationSignal = null
    }

    private fun showDeviceCredentialFallback(onUnavailable: (String) -> Unit) {
        val keyguard = activity.getSystemService(KeyguardManager::class.java)
        val intent = keyguard?.createConfirmDeviceCredentialIntent(
            "Unlock Captain’s Log",
            "Authenticate to view or modify log entries.",
        )
        if (intent == null) {
            onUnavailable("No secure screen lock is configured.")
        } else {
            onUnavailable("Device credential fallback is available from Android system settings.")
        }
    }

    private fun showBiometricPrompt(
        onUnlocked: () -> Unit,
        onError: (String) -> Unit,
    ) {
        cancellationSignal?.cancel()
        val signal = CancellationSignal()
        cancellationSignal = signal

        val builder = BiometricPrompt.Builder(activity)
            .setTitle("Unlock Captain’s Log")
            .setSubtitle("Authenticate to access the event log.")
            .setDescription("Use fingerprint, face unlock, or your device credential.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setDeviceCredentialAllowed(true)
        } else {
            builder.setNegativeButton("Cancel", activity.mainExecutor) { _, _ ->
                onError("Authentication canceled.")
            }
        }

        runCatching {
            builder.build().authenticate(
                signal,
                activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        Log.i(TAG, "Phone unlock succeeded")
                        onUnlocked()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        val message = errString?.toString().orEmpty().ifBlank {
                            "Authentication failed."
                        }
                        Log.w(TAG, "Phone unlock error code=$errorCode message=$message")
                        onError(message)
                    }

                    override fun onAuthenticationFailed() {
                        Log.w(TAG, "Phone unlock attempt failed")
                    }
                },
            )
        }.onFailure {
            Log.e(TAG, "Unable to show biometric prompt", it)
            onError(it.message ?: "Unable to show biometric prompt.")
        }
    }

    companion object {
        private const val TAG = "CaptainsLogPhone"
    }
}
