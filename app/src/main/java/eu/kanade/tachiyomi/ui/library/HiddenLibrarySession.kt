package eu.kanade.tachiyomi.ui.library

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Mikihon-specific file
 *
 * The hidden library stays open across the entry and its reader. Leaving the app
 * locks it until the PIN is entered again, or biometrics when that setting is on.
 */
object HiddenLibrarySession {
    val open = MutableStateFlow(false)
    val unlocked = MutableStateFlow(false)
    val locked = MutableStateFlow(false)

    /** Pops the entry off the main navigator so the normal library is showing. */
    var popToLibrary: (() -> Unit)? = null

    private var coverCount = 0
    private var retain = false

    val covering: Boolean
        get() = coverCount > 0

    fun show() {
        allowHiddenLibraryBiometricPrompt()
        open.value = true
    }

    fun dismiss() {
        // Stop a prompt before the exit animation can mount the PIN screen and start another one.
        suppressHiddenLibraryBiometricPrompt()
        open.value = false
        unlocked.value = false
        locked.value = false
        retain = false
    }

    fun markUnlocked() {
        unlocked.value = true
        locked.value = false
    }

    fun unlock(pin: String, matches: (String) -> Boolean): Boolean {
        if (!matches(pin)) {
            return false
        }
        markUnlocked()
        return true
    }

    /**
     * Same session as a correct PIN. [enabled] is the biometric setting, so a prompt
     * cannot open the library while that setting is off.
     */
    fun unlockWithBiometric(enabled: Boolean): Boolean {
        if (!enabled) {
            return false
        }
        markUnlocked()
        return true
    }

    fun retainOpen() {
        retain = true
    }

    /**
     * @return true when this disappearance is the entry opened from the hidden library,
     * so the session stays open for the trip back.
     */
    fun consumeRetain(): Boolean {
        val keep = retain
        retain = false
        return keep
    }

    fun enterCover() {
        coverCount++
    }

    fun exitCover() {
        coverCount = (coverCount - 1).coerceAtLeast(0)
    }

    fun onAppBackgrounded(pinSet: Boolean) {
        if (!pinSet || !covering) {
            return
        }
        allowHiddenLibraryBiometricPrompt()
        locked.value = true
    }

    fun leaveToLibrary() {
        dismiss()
        popToLibrary?.invoke()
    }

    internal fun reset() {
        dismiss()
        coverCount = 0
        popToLibrary = null
    }
}
