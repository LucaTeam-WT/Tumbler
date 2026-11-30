package io.github.lucateam_wt.tumbler.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import io.github.lucateam_wt.tumbler.R

/**
 * [AppAuthenticator] with the system's own screens. Make it in the activity's `onCreate` (both
 * `BiometricPrompt` and the activity-result launcher must be registered before the activity
 * starts), so a prompt that is showing during a rotation still reports to [onResult].
 *
 * - API 30+: `BiometricPrompt` with `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` (a Class 3
 *   biometric or the device PIN, pattern or password).
 * - API 26–29: the device credential only, through `KeyguardManager`'s confirm-credential
 *   screen. androidx.biometric does not support `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` on 28–29
 *   or `DEVICE_CREDENTIAL` alone below 30, and on 26–27 it would use `FingerprintManager`, which
 *   needs the `USE_FINGERPRINT` permission the app does not declare.
 *
 * The prompt is not bound to a key (no `CryptoObject`): it gates the UI only.
 */
class BiometricAppAuthenticator(
    private val activity: FragmentActivity,
    private val onResult: (AuthResult) -> Unit,
) : AppAuthenticator {

    private val keyguard: KeyguardManager? = activity.getSystemService(KeyguardManager::class.java)

    private val prompt: BiometricPrompt? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
                    onResult(AuthResult.SUCCESS)

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                    onResult(authResultForPromptError(errorCode))

                // A rejected finger or face: the prompt stays open for another try.
                override fun onAuthenticationFailed() = Unit
            },
        )
    } else {
        null
    }

    /**
     * The confirm-credential screen is open (below API 30): a second tap does not open another.
     * Only this activity's authenticator remembers it, so a lost result cannot block a later one.
     */
    private var credentialScreenOpen = false

    private val credentialScreen: ActivityResultLauncher<Intent>? =
        if (prompt == null) {
            activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                credentialScreenOpen = false
                onResult(if (it.resultCode == Activity.RESULT_OK) AuthResult.SUCCESS else AuthResult.CANCELLED)
            }
        } else {
            null
        }

    override fun isAvailable(): Boolean = if (prompt != null) {
        BiometricManager.from(activity).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    } else {
        keyguard?.isDeviceSecure == true
    }

    override fun authenticate(purpose: AuthPurpose) {
        val title = activity.getString(purpose.title)
        if (prompt != null) {
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setAllowedAuthenticators(AUTHENTICATORS)
                    .build(),
            )
            return
        }
        @Suppress("DEPRECATION") // The replacement is BiometricPrompt, which cannot do this below API 30.
        val intent = keyguard?.createConfirmDeviceCredentialIntent(title, activity.getString(R.string.lock_prompt_credential_description))
        val launcher = credentialScreen
        if (intent == null || launcher == null) {
            onResult(AuthResult.UNAVAILABLE)
            return
        }
        if (credentialScreenOpen) return
        try {
            launcher.launch(intent)
            credentialScreenOpen = true
        } catch (_: ActivityNotFoundException) {
            onResult(AuthResult.UNAVAILABLE)
        }
    }

    private companion object {
        const val AUTHENTICATORS = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
    }
}

@get:StringRes
private val AuthPurpose.title: Int
    get() = when (this) {
        AuthPurpose.UNLOCK -> R.string.lock_prompt_title_unlock
        AuthPurpose.TURN_ON -> R.string.lock_prompt_title_turn_on
        AuthPurpose.TURN_OFF -> R.string.lock_prompt_title_turn_off
    }

/**
 * The [AuthResult] for a `BiometricPrompt` error code: dismissed or timed out is
 * [AuthResult.CANCELLED]; no hardware, nothing enrolled or no screen lock is
 * [AuthResult.UNAVAILABLE] (the lock then pauses if the device check agrees); everything else
 * (lockouts, vendor errors) is [AuthResult.FAILED].
 */
internal fun authResultForPromptError(errorCode: Int): AuthResult = when (errorCode) {
    BiometricPrompt.ERROR_USER_CANCELED,
    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
    BiometricPrompt.ERROR_CANCELED,
    BiometricPrompt.ERROR_TIMEOUT,
    -> AuthResult.CANCELLED
    BiometricPrompt.ERROR_HW_NOT_PRESENT,
    BiometricPrompt.ERROR_HW_UNAVAILABLE,
    BiometricPrompt.ERROR_NO_BIOMETRICS,
    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
    -> AuthResult.UNAVAILABLE
    else -> AuthResult.FAILED
}
