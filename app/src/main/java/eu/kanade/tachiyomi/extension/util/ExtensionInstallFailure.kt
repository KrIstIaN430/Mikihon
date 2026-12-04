package eu.kanade.tachiyomi.extension.util

import android.content.Context
import android.content.pm.PackageInstaller
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.sy.SYMR

/**
 * SY-specific file
 * Why an extension install failed, in categories the user can act on.
 */
sealed interface ExtensionInstallFailure {
    data object SignatureConflict : ExtensionInstallFailure
    data object Downgrade : ExtensionInstallFailure
    data class StoreKeyMismatch(val storeName: String) : ExtensionInstallFailure
    data object Incompatible : ExtensionInstallFailure
    data object Invalid : ExtensionInstallFailure
    data object Storage : ExtensionInstallFailure
    data object Blocked : ExtensionInstallFailure

    /** Nothing on the device can show the install confirmation. */
    data object NoConfirmation : ExtensionInstallFailure

    /** The installer service stopped before the install of a queued or active entry ended. */
    data object InstallerStopped : ExtensionInstallFailure

    /** The system installer activity couldn't be started for a legacy install. */
    data object SystemInstallerUnavailable : ExtensionInstallFailure

    /** Shizuku's user service wasn't connected when the install ran. */
    data object ShizukuUnavailable : ExtensionInstallFailure

    data class Other(val detail: String?) : ExtensionInstallFailure

    companion object {
        fun fromPackageInstallerStatus(status: Int, message: String?): ExtensionInstallFailure {
            return when (status) {
                PackageInstaller.STATUS_FAILURE_CONFLICT -> SignatureConflict
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> Incompatible
                PackageInstaller.STATUS_FAILURE_INVALID -> Invalid
                PackageInstaller.STATUS_FAILURE_STORAGE -> Storage
                PackageInstaller.STATUS_FAILURE_BLOCKED -> Blocked
                else -> Other(message)
            }
        }

        /** Maps the `android.intent.extra.INSTALL_RESULT` code of `ACTION_INSTALL_PACKAGE`. */
        fun fromLegacyInstallResult(code: Int?): ExtensionInstallFailure {
            return when (code) {
                INSTALL_FAILED_UPDATE_INCOMPATIBLE -> SignatureConflict
                INSTALL_FAILED_VERSION_DOWNGRADE -> Downgrade
                INSTALL_FAILED_INSUFFICIENT_STORAGE -> Storage
                else -> Other(null)
            }
        }

        fun from(e: Throwable): ExtensionInstallFailure {
            val causes = generateSequence(e) { it.cause }
            val failureException = causes.filterIsInstance<ExtensionInstallFailureException>().firstOrNull()
            return failureException?.failure ?: Other(causes.last().message)
        }
    }
}

/** Keeps the English [message] so existing log lines read the same. */
class ExtensionInstallFailureException(
    val failure: ExtensionInstallFailure,
    message: String,
) : IllegalStateException(message)

fun ExtensionInstallFailure.message(context: Context): String {
    return when (this) {
        ExtensionInstallFailure.SignatureConflict -> context.stringResource(SYMR.strings.ext_install_failed_signature)
        ExtensionInstallFailure.Downgrade -> context.stringResource(SYMR.strings.ext_install_failed_downgrade)
        is ExtensionInstallFailure.StoreKeyMismatch ->
            context.stringResource(SYMR.strings.ext_install_failed_store_key, storeName)
        ExtensionInstallFailure.Incompatible -> context.stringResource(SYMR.strings.ext_install_failed_incompatible)
        ExtensionInstallFailure.Invalid -> context.stringResource(SYMR.strings.ext_install_failed_invalid)
        ExtensionInstallFailure.Storage -> context.stringResource(SYMR.strings.ext_install_failed_storage)
        ExtensionInstallFailure.Blocked -> context.stringResource(SYMR.strings.ext_install_failed_blocked)
        ExtensionInstallFailure.NoConfirmation ->
            context.stringResource(SYMR.strings.ext_install_failed_no_confirmation)
        ExtensionInstallFailure.InstallerStopped ->
            context.stringResource(SYMR.strings.ext_install_failed_installer_stopped)
        ExtensionInstallFailure.SystemInstallerUnavailable ->
            context.stringResource(SYMR.strings.ext_install_failed_system_installer)
        ExtensionInstallFailure.ShizukuUnavailable -> context.stringResource(SYMR.strings.ext_install_failed_shizuku)
        is ExtensionInstallFailure.Other -> if (detail.isNullOrBlank()) {
            context.stringResource(SYMR.strings.ext_install_failed_unknown)
        } else {
            context.stringResource(SYMR.strings.ext_install_failed_other, detail)
        }
    }
}

// Constants hidden from the SDK, PackageManager.INSTALL_FAILED_*
// https://cs.android.com/android/platform/superproject/main/+/main:frameworks/base/core/java/android/content/pm/PackageManager.java
private const val INSTALL_FAILED_INSUFFICIENT_STORAGE = -4
private const val INSTALL_FAILED_UPDATE_INCOMPATIBLE = -7
private const val INSTALL_FAILED_VERSION_DOWNGRADE = -25
