package eu.kanade.tachiyomi.ui.library

import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.biometric.auth.AuthPrompt
import androidx.biometric.auth.startClass2BiometricAuthentication
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * SY-specific file
 *
 * The lock screen used to be its own window. A biometric prompt started from that window is
 * cancelled immediately, and cancelling the queued prompt later flashes it over the library.
 */

fun Context.isHiddenLibraryBiometricSupported(): Boolean {
    return BiometricManager.from(this).canAuthenticate(Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS
}

/**
 * Bumped when the lock screen is leaving, so a prompt cancelled on the way out is not shown again.
 */
private val promptGeneration = AtomicInteger(0)

private var activePrompt: AuthPrompt? = null

private var sessionStaying: AtomicBoolean? = null

/**
 * Set while the lock screen is leaving or has just unlocked. A new prompt must not start
 * on the way out. Cleared only when the hidden library is opened or locked again on purpose.
 */
private val promptSuppressed = AtomicBoolean(false)

private const val BIOMETRIC_FRAGMENT_TAG = "androidx.biometric.BiometricFragment"

private const val FINGERPRINT_FRAGMENT_TAG = "androidx.biometric.FingerprintDialogFragment"

/** True from the moment a prompt is requested until that attempt has finished. */
private val promptRequested = AtomicBoolean(false)

internal fun bindHiddenLibraryBiometricSession(staying: AtomicBoolean) {
    sessionStaying = staying
}

internal fun suppressHiddenLibraryBiometricPrompt() {
    promptSuppressed.set(true)
}

internal fun allowHiddenLibraryBiometricPrompt() {
    promptSuppressed.set(false)
}

internal fun hiddenLibraryBiometricPromptSuppressed(): Boolean = promptSuppressed.get()

internal fun unbindHiddenLibraryBiometricSession(staying: AtomicBoolean) {
    if (sessionStaying === staying) sessionStaying = null
}

/**
 * Stops any prompt that is up, and does not return until its window is gone.
 * Call this before the lock screen leaves. Cancelling after the screen is gone shows the prompt again.
 */
internal suspend fun FragmentActivity.dismissHiddenLibraryPromptBeforeLeaving() {
    suppressHiddenLibraryBiometricPrompt()
    sessionStaying?.set(false)
    promptGeneration.incrementAndGet()
    val prompt = activePrompt
    activePrompt = null
    AuthenticatorUtil.isAuthenticating = false
    val involved = prompt != null || promptRequested.get() || systemPromptShowing()
    if (!involved) return
    // Cancelling a prompt that has not appeared yet makes the system show it.
    // Wait until the dialog is actually up, then cancel it over the lock screen.
    val appearDeadline = SystemClock.uptimeMillis() + 800
    while (prompt != null && !systemPromptShowing() && SystemClock.uptimeMillis() < appearDeadline) {
        delay(16)
    }
    if (prompt != null && systemPromptShowing()) {
        prompt.cancelAuthentication()
    }
    awaitSystemPromptDismissed()
}

/** Waits out the system prompt's own dismiss. Does not cancel, and does not start another prompt. */
internal suspend fun FragmentActivity.awaitHiddenLibraryPromptGone() {
    suppressHiddenLibraryBiometricPrompt()
    awaitSystemPromptDismissed()
}

private suspend fun FragmentActivity.awaitSystemPromptDismissed() {
    val deadline = SystemClock.uptimeMillis() + 2000
    var stableSince = 0L
    while (SystemClock.uptimeMillis() < deadline) {
        if (systemPromptShowing()) {
            stableSince = 0L
        } else {
            if (stableSince == 0L) stableSince = SystemClock.uptimeMillis()
            // The framework drops its fragment before the system window finishes closing.
            if (SystemClock.uptimeMillis() - stableSince >= 400) return
        }
        delay(16)
    }
}

private fun FragmentActivity.systemPromptShowing(): Boolean {
    return hiddenLibraryPromptUiShowing() || !window.decorView.hasWindowFocus()
}

private fun FragmentActivity.hiddenLibraryPromptUiShowing(): Boolean {
    val fragments = supportFragmentManager
    return fragments.findFragmentByTag(BIOMETRIC_FRAGMENT_TAG) != null ||
        fragments.findFragmentByTag(FINGERPRINT_FRAGMENT_TAG) != null
}

internal class HiddenLibraryBiometricAutoShow {
    private var holdUntilBackground = false

    fun shouldShow(inForeground: Boolean): Boolean = inForeground && !holdUntilBackground

    fun onDismissedInForeground() {
        holdUntilBackground = true
    }

    fun onBackground() {
        holdUntilBackground = false
    }
}

internal enum class HiddenLibraryBiometricOutcome {
    Unlocked,
    Dismissed,
    Unavailable,

    /** The lock screen is going away, so the prompt must not be started again. */
    Left,
}

/**
 * Class 2 biometrics only. The device PIN is not accepted, so it cannot stand in for the
 * hidden-library PIN.
 *
 * Waits until [FragmentActivity] is resumed. A dialog window that is still in front is made
 * unfocusable for the prompt, then restored so the PIN pad can take input again.
 */
internal suspend fun FragmentActivity.authenticateHiddenLibraryBiometric(
    title: String,
    negativeButtonText: String,
    subtitle: String? = null,
    confirmationRequired: Boolean = false,
    dialogWindow: Window? = null,
): HiddenLibraryBiometricOutcome {
    if (!isHiddenLibraryBiometricSupported() || promptSuppressed.get()) {
        return HiddenLibraryBiometricOutcome.Unavailable
    }
    lifecycle.awaitAtLeast(Lifecycle.State.RESUMED)
    if (promptSuppressed.get()) return HiddenLibraryBiometricOutcome.Left
    val generation = promptGeneration.get()
    if (AuthenticatorUtil.isAuthenticating) {
        if (activePrompt == null) {
            AuthenticatorUtil.isAuthenticating = false
        } else {
            return HiddenLibraryBiometricOutcome.Unavailable
        }
    }
    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        return HiddenLibraryBiometricOutcome.Unavailable
    }
    val restoreFocus = dialogWindow?.let { window ->
        val alreadyUnfocused = window.attributes.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0
        if (alreadyUnfocused) {
            false
        } else {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            )
            true
        }
    } ?: false
    AuthenticatorUtil.isAuthenticating = true
    promptRequested.set(true)
    return try {
        suspendCancellableCoroutine { cont ->
            val prompt = try {
                startClass2BiometricAuthentication(
                    title = title,
                    negativeButtonText = negativeButtonText,
                    subtitle = subtitle,
                    confirmationRequired = confirmationRequired,
                    executor = ContextCompat.getMainExecutor(this),
                    callback = object : AuthenticatorUtil.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            activity: FragmentActivity?,
                            result: BiometricPrompt.AuthenticationResult,
                        ) {
                            super.onAuthenticationSucceeded(activity, result)
                            activePrompt = null
                            if (generation != promptGeneration.get()) {
                                if (cont.isActive) cont.resume(HiddenLibraryBiometricOutcome.Left)
                            } else if (cont.isActive) {
                                cont.resume(HiddenLibraryBiometricOutcome.Unlocked)
                            }
                        }

                        override fun onAuthenticationError(
                            activity: FragmentActivity?,
                            errorCode: Int,
                            errString: CharSequence,
                        ) {
                            super.onAuthenticationError(activity, errorCode, errString)
                            activePrompt = null
                            if (generation != promptGeneration.get()) {
                                if (cont.isActive) cont.resume(HiddenLibraryBiometricOutcome.Left)
                                return
                            }
                            val cancelled = errorCode == BiometricPrompt.ERROR_CANCELED ||
                                errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                                errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                            if (!cancelled) {
                                (activity ?: this@authenticateHiddenLibraryBiometric).toast(errString.toString())
                            }
                            if (cont.isActive) cont.resume(HiddenLibraryBiometricOutcome.Dismissed)
                        }
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(HiddenLibraryBiometricOutcome.Unavailable)
                return@suspendCancellableCoroutine
            }
            if (generation != promptGeneration.get() || promptSuppressed.get()) {
                // Do not cancel here. Cancelling a prompt that has not appeared yet shows it.
                if (cont.isActive) cont.resume(HiddenLibraryBiometricOutcome.Left)
                return@suspendCancellableCoroutine
            }
            activePrompt = prompt
            cont.invokeOnCancellation { activePrompt = null }
        }
    } finally {
        promptRequested.set(false)
        AuthenticatorUtil.isAuthenticating = false
        if (restoreFocus) {
            dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        }
    }
}

internal suspend fun Lifecycle.awaitAtLeast(state: Lifecycle.State) {
    if (currentState.isAtLeast(state)) return
    suspendCancellableCoroutine { cont ->
        val resumed = AtomicBoolean(false)
        lateinit var observer: LifecycleEventObserver
        fun finish() {
            if (!resumed.compareAndSet(false, true)) return
            removeObserver(observer)
            if (cont.isActive) cont.resume(Unit)
        }
        observer = LifecycleEventObserver { _, _ ->
            if (currentState.isAtLeast(state)) finish()
        }
        addObserver(observer)
        if (currentState.isAtLeast(state)) finish()
        cont.invokeOnCancellation { removeObserver(observer) }
    }
}

internal suspend fun Lifecycle.awaitBelow(state: Lifecycle.State) {
    if (!currentState.isAtLeast(state)) return
    suspendCancellableCoroutine { cont ->
        val resumed = AtomicBoolean(false)
        lateinit var observer: LifecycleEventObserver
        fun finish() {
            if (!resumed.compareAndSet(false, true)) return
            removeObserver(observer)
            if (cont.isActive) cont.resume(Unit)
        }
        observer = LifecycleEventObserver { _, _ ->
            if (!currentState.isAtLeast(state)) finish()
        }
        addObserver(observer)
        if (!currentState.isAtLeast(state)) finish()
        cont.invokeOnCancellation { removeObserver(observer) }
    }
}

internal fun View.findDialogWindow(): Window? {
    var current: View? = this
    while (current != null) {
        if (current is DialogWindowProvider) return current.window
        current = current.parent as? View
    }
    return null
}
