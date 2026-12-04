package eu.kanade.tachiyomi.extension.util

import android.content.Context
import android.widget.Toast
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.util.system.toast
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import mihon.domain.extension.model.ContentWarning
import mihon.domain.extension.model.ExtensionStore
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.sy.SYMR

/**
 * SY-specific file
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExtensionInstallerReportFailureTest {

    private val dispatcher = StandardTestDispatcher()
    private val context = mockk<Context>()
    private val installer = ExtensionInstaller(
        scope = CoroutineScope(dispatcher),
        context = context,
        basePreferences = mockk<BasePreferences>(relaxed = true),
        networkHelper = mockk<NetworkHelper>(),
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(LOCALIZE_KT, TOAST_EXTENSIONS_KT)
        every { any<Context>().stringResource(any<StringResource>()) } answers {
            resolved(secondArg())
        }
        every { any<Context>().stringResource(any<StringResource>(), *anyVararg()) } answers {
            val formatArgs = args[2] as Array<*>
            resolved(secondArg(), *formatArgs)
        }
        every { any<Context>().toast(any<String>(), any(), any()) } returns mockk()
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(LOCALIZE_KT, TOAST_EXTENSIONS_KT)
        Dispatchers.resetMain()
    }

    @Test
    fun `no toast when the download isn't active`() {
        installer.reportFailure(downloadId, ExtensionInstallFailure.Downgrade)
        dispatcher.scheduler.advanceUntilIdle()

        verify(exactly = 0) { any<Context>().toast(any<String>(), any(), any()) }
    }

    @Test
    fun `no toast when the install step is already completed`() {
        startAttempt()
        installer.updateInstallStep(downloadId, InstallStep.Installed)

        installer.reportFailure(downloadId, ExtensionInstallFailure.Downgrade)
        dispatcher.scheduler.advanceUntilIdle()

        verify(exactly = 0) { any<Context>().toast(any<String>(), any(), any()) }
    }

    @Test
    fun `one toast naming the extension and the reason when the download is active`() {
        startAttempt()

        installer.reportFailure(downloadId, ExtensionInstallFailure.Downgrade)
        dispatcher.scheduler.advanceUntilIdle()

        val reason = resolved(SYMR.strings.ext_install_failed_downgrade)
        val text = resolved(SYMR.strings.ext_install_failed, extension.name, reason)
        verify(exactly = 1) { any<Context>().toast(any<String>(), any(), any()) }
        verify(exactly = 1) { context.toast(text, Toast.LENGTH_LONG, any()) }
    }

    @Test
    fun `a second report for the same attempt shows no toast`() {
        startAttempt()

        installer.reportFailure(downloadId, ExtensionInstallFailure.Other("binder died"))
        installer.reportFailure(downloadId, ExtensionInstallFailure.InstallerStopped)
        dispatcher.scheduler.advanceUntilIdle()

        val reason = resolved(SYMR.strings.ext_install_failed_other, "binder died")
        val text = resolved(SYMR.strings.ext_install_failed, extension.name, reason)
        verify(exactly = 1) { any<Context>().toast(any<String>(), any(), any()) }
        verify(exactly = 1) { context.toast(text, Toast.LENGTH_LONG, any()) }
    }

    @Test
    fun `a new attempt for the same extension reports again`() {
        startAttempt()
        installer.reportFailure(downloadId, ExtensionInstallFailure.Downgrade)
        dispatcher.scheduler.advanceUntilIdle()

        startAttempt()
        installer.reportFailure(downloadId, ExtensionInstallFailure.InstallerStopped)
        dispatcher.scheduler.advanceUntilIdle()

        val reason = resolved(SYMR.strings.ext_install_failed_installer_stopped)
        val text = resolved(SYMR.strings.ext_install_failed, extension.name, reason)
        verify(exactly = 2) { any<Context>().toast(any<String>(), any(), any()) }
        verify(exactly = 1) { context.toast(text, Toast.LENGTH_LONG, any()) }
    }

    /**
     * Registers an active attempt without running its download: the job is queued on the
     * unadvanced test dispatcher and cancelled before it starts, which leaves the step at Pending.
     */
    private fun startAttempt() {
        installer.downloadAndInstall(extension)
        installer.cancelInstall(extension.pkgName)
    }

    private fun resolved(resource: StringResource, vararg formatArgs: Any?): String {
        return "${resource.resourceId}${formatArgs.toList()}"
    }

    private companion object {
        const val LOCALIZE_KT = "tachiyomi.core.common.i18n.LocalizeKt"
        const val TOAST_EXTENSIONS_KT = "eu.kanade.tachiyomi.util.system.ToastExtensionsKt"

        val extension = Extension.Available(
            name = "Foo",
            pkgName = "eu.kanade.tachiyomi.extension.en.foo",
            versionName = "1.4.12",
            versionCode = 12,
            libVersion = 1.4,
            lang = "en",
            contentWarning = ContentWarning.SAFE,
            sources = emptyList(),
            apkUrl = "https://example.org/foo.apk",
            iconUrl = "https://example.org/foo.png",
            store = ExtensionStore(
                indexUrl = "https://example.org/index.min.json",
                name = "Store",
                badgeLabel = "S",
                signingKey = "key",
                contact = ExtensionStore.Contact(website = "https://example.org", discord = null),
                isLegacy = false,
                extensionListUrl = null,
                iconUrl = null,
            ),
        )
        val downloadId = extension.pkgName.hashCode().toLong()
    }
}
