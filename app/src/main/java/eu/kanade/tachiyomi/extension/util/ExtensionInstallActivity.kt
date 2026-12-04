package eu.kanade.tachiyomi.extension.util

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.util.system.hasMiuiPackageInstaller
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.util.system.logcat
import kotlin.time.Duration.Companion.seconds

/**
 * Activity used to install extensions, because we can only receive the result of the installation
 * with [startActivityForResult], which we need to update the UI.
 */
class ExtensionInstallActivity : Activity() {

    @Inject private lateinit var extensionManager: ExtensionManager

    // MIUI package installer bug workaround
    private var ignoreUntil = 0L
    private var ignoreResult = false
    private var hasIgnoredResult = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // SY -->
        appGraph.inject(this)
        // SY <--
        super.onCreate(savedInstanceState)

        @Suppress("DEPRECATION")
        val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(intent.data, intent.type)
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
            .setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        if (hasMiuiPackageInstaller) {
            ignoreResult = true
            ignoreUntil = System.nanoTime() + 1.seconds.inWholeNanoseconds
        }

        try {
            startActivityForResult(installIntent, INSTALL_REQUEST_CODE)
        } catch (error: Exception) {
            // Either install package can't be found (probably bots) or there's a security exception
            // with the download manager. Nothing we can workaround.
            // SY -->
            logcat(LogPriority.INFO, error) { "Couldn't start the system installer" }
            val downloadId = intent.extras!!.getLong(ExtensionInstaller.EXTRA_DOWNLOAD_ID)
            extensionManager.reportInstallFailure(downloadId, ExtensionInstallFailure.SystemInstallerUnavailable)
            extensionManager.updateInstallStep(downloadId, InstallStep.Error)
            finish()
            // SY <--
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (ignoreResult && System.nanoTime() < ignoreUntil) {
            hasIgnoredResult = true
            return
        }
        if (requestCode == INSTALL_REQUEST_CODE) {
            checkInstallationResult(resultCode, /* SY --> */ data /* SY <-- */)
        }
        finish()
    }

    override fun onStart() {
        super.onStart()
        if (hasIgnoredResult) {
            checkInstallationResult(RESULT_CANCELED, /* SY --> */ null /* SY <-- */)
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        intent.data?.let { contentResolver.delete(it, null, null) }
    }

    private fun checkInstallationResult(resultCode: Int, /* SY --> */ data: Intent? /* SY <-- */) {
        val downloadId = intent.extras!!.getLong(ExtensionInstaller.EXTRA_DOWNLOAD_ID)
        val newStep = when (resultCode) {
            RESULT_OK -> InstallStep.Installed
            RESULT_CANCELED -> InstallStep.Idle
            else -> {
                logcat(LogPriority.INFO) { "The installer reported a failure ($resultCode)" }
                // SY -->
                val installResult = data?.getIntExtra(EXTRA_INSTALL_RESULT, 0)?.takeIf { it != 0 }
                extensionManager.reportInstallFailure(
                    downloadId,
                    ExtensionInstallFailure.fromLegacyInstallResult(installResult),
                )
                // SY <--
                InstallStep.Error
            }
        }
        extensionManager.updateInstallStep(downloadId, newStep)
    }
}

private const val INSTALL_REQUEST_CODE = 500

// SY -->
// Intent.EXTRA_INSTALL_RESULT is a hidden system API; the installer puts a PackageManager.INSTALL_FAILED_* code in it
private const val EXTRA_INSTALL_RESULT = "android.intent.extra.INSTALL_RESULT"
// SY <--
