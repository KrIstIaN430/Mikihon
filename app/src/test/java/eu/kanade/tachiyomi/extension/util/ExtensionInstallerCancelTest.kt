package eu.kanade.tachiyomi.extension.util

import android.content.Context
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.util.system.toast
import io.kotest.assertions.assertSoftly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import mihon.domain.extension.model.ContentWarning
import mihon.domain.extension.model.ExtensionStore
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.sy.SYMR
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/**
 * SY-specific file
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExtensionInstallerCancelTest {

    @TempDir
    lateinit var tempDir: File

    private val context = mockk<Context>()
    private val networkHelper = mockk<NetworkHelper>()
    private val scopeJob = SupervisorJob()
    private val collectorScope = CoroutineScope(Dispatchers.Unconfined)
    private val sources = ConcurrentLinkedQueue<Source>()
    private val toasts = CopyOnWriteArrayList<String?>()

    private val fakeServer = Interceptor { chain ->
        val source = sources.poll() ?: error("No test source left for ${chain.request().url}")
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(source.buffer().asResponseBody())
            .build()
    }

    private val installer = ExtensionInstaller(
        scope = CoroutineScope(Dispatchers.IO + scopeJob),
        context = context,
        basePreferences = mockk<BasePreferences>(relaxed = true),
        networkHelper = networkHelper,
    )

    private val tmpFile get() = File(tempDir, "extension_${extension.pkgName}.apk")

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { context.cacheDir } returns tempDir
        every { networkHelper.client } returns OkHttpClient.Builder().addInterceptor(fakeServer).build()
        mockkStatic(LOCALIZE_KT, TOAST_EXTENSIONS_KT)
        every { any<Context>().stringResource(any<StringResource>()) } answers {
            resolved(secondArg())
        }
        every { any<Context>().stringResource(any<StringResource>(), *anyVararg()) } answers {
            val formatArgs = args[2] as Array<*>
            resolved(secondArg(), *formatArgs)
        }
        every { any<Context>().toast(any<String>(), any(), any()) } answers {
            toasts += secondArg<String?>()
            mockk()
        }
    }

    @AfterEach
    fun tearDown() {
        collectorScope.cancel()
        scopeJob.cancel()
        unmockkStatic(LOCALIZE_KT, TOAST_EXTENSIONS_KT)
        Dispatchers.resetMain()
    }

    @Test
    fun `a cancel mid-download ends as a cancel`() {
        val download = TestSource(bytes = ByteArray(1024) { 1 }, afterBytes = BlockUntilInterrupted)
        sources += download

        val steps = record(installer.downloadAndInstall(extension))
        download.awaitBytesReturned()
        installer.cancelInstall(extension.pkgName)
        joinDownloads()

        assertSoftly {
            toasts shouldBe emptyList()
            steps shouldNotContain InstallStep.Error
            steps.lastOrNull() shouldBe InstallStep.Downloading
            tmpFile.exists() shouldBe false
        }
    }

    @Test
    fun `a failure while the download is active is reported`() {
        sources += TestSource(bytes = ByteArray(1024) { 1 }, afterBytes = { throw IOException("connection reset") })

        val steps = record(installer.downloadAndInstall(extension))
        joinDownloads()

        val reason = resolved(SYMR.strings.ext_install_failed_other, "connection reset")
        val text = resolved(SYMR.strings.ext_install_failed, extension.name, reason)
        assertSoftly {
            toasts shouldBe listOf(text)

            steps.lastOrNull() shouldBe InstallStep.Error
        }
    }

    @Test
    fun `a newer attempt keeps its file and isn't reported by the attempt it replaced`() {
        val release = CountDownLatch(1)
        val firstDownload = TestSource(bytes = ByteArray(1024) { 1 }, afterBytes = blockIgnoringInterrupts(release))
        val secondBytes = ByteArray(2048) { 2 }
        val secondDownload = TestSource(bytes = secondBytes, afterBytes = BlockUntilInterrupted)
        sources += firstDownload
        sources += secondDownload

        record(installer.downloadAndInstall(extension))
        firstDownload.awaitBytesReturned()
        val firstJob = scopeJob.children.single()

        record(installer.downloadAndInstall(extension))
        secondDownload.awaitBytesReturned()
        release.countDown()
        runBlocking { withTimeout(5.seconds) { firstJob.join() } }

        assertSoftly {
            toasts shouldBe emptyList()
            tmpFile.readBytes().toList() shouldBe secondBytes.toList()
        }

        installer.cancelInstall(extension.pkgName)
        joinDownloads()

        assertSoftly {
            toasts shouldBe emptyList()
            tmpFile.exists() shouldBe false
        }
    }

    private fun record(steps: Flow<InstallStep>): List<InstallStep> {
        val recorded = CopyOnWriteArrayList<InstallStep>()
        collectorScope.launch { steps.collect { recorded += it } }
        return recorded
    }

    private fun joinDownloads() {
        runBlocking { withTimeout(5.seconds) { scopeJob.children.toList().joinAll() } }
    }

    private fun resolved(resource: StringResource, vararg formatArgs: Any?): String {
        return "${resource.resourceId}${formatArgs.toList()}"
    }

    /**
     * An APK body that returns [bytes] on its first read, then runs [afterBytes] on the next.
     */
    private class TestSource(
        private val bytes: ByteArray,
        private val afterBytes: () -> Nothing,
    ) : Source {
        private val bytesReturned = CountDownLatch(1)
        private var reads = 0

        override fun read(sink: Buffer, byteCount: Long): Long {
            reads++
            if (reads == 1) {
                sink.write(bytes)
                return bytes.size.toLong()
            }
            // The first chunk is in tmpFile once the copy asks for more
            bytesReturned.countDown()
            afterBytes()
        }

        fun awaitBytesReturned() {
            check(bytesReturned.await(5, TimeUnit.SECONDS)) { "The download didn't return its bytes" }
        }

        override fun timeout(): Timeout = Timeout.NONE

        override fun close() = Unit
    }

    private companion object {
        const val LOCALIZE_KT = "tachiyomi.core.common.i18n.LocalizeKt"
        const val TOAST_EXTENSIONS_KT = "eu.kanade.tachiyomi.util.system.ToastExtensionsKt"

        /** Throws on interrupt the way okio's `Timeout.throwIfReached` does. */
        val BlockUntilInterrupted: () -> Nothing = {
            try {
                while (true) Thread.sleep(10)
            } catch (_: InterruptedException) {
            }
            throw InterruptedIOException("interrupted")
        }

        /** Like a blocked socket read, which doesn't notice the interrupt until data arrives. */
        fun blockIgnoringInterrupts(release: CountDownLatch): () -> Nothing = {
            var released = false
            while (!released) {
                try {
                    released = release.await(10, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                }
            }
            throw InterruptedIOException("interrupted")
        }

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
    }
}
