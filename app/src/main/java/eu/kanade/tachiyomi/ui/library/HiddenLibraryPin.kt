package eu.kanade.tachiyomi.ui.library

import tachiyomi.domain.library.service.LibraryPreferences
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * SY-specific file
 */
fun LibraryPreferences.saveHiddenLibraryPin(pin: String) {
    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
    hiddenLibraryPinSalt.set(salt)
    hiddenLibraryPinHash.set(hashHiddenLibraryPin(pin, salt))
}

fun hiddenLibraryDisableNeedsPin(pinSet: Boolean, hiddenCount: Int): Boolean {
    return pinSet && hiddenCount > 0
}

fun LibraryPreferences.hiddenLibraryPinMatches(pin: String): Boolean {
    val expected = hiddenLibraryPinHash.get()
    if (expected.isEmpty()) {
        return false
    }
    return hashHiddenLibraryPin(pin, hiddenLibraryPinSalt.get()) == expected
}

private fun hashHiddenLibraryPin(pin: String, salt: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(salt.encodeToByteArray())
    return digest.digest(pin.encodeToByteArray()).toHex()
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
