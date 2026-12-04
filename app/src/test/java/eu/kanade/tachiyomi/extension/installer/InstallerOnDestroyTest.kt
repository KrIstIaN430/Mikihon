package eu.kanade.tachiyomi.extension.installer

import android.app.Service
import android.net.Uri
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.extension.util.ExtensionInstallFailure
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import io.mockk.verifyOrder
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * SY-specific file
 */
class InstallerOnDestroyTest {

    private val service = mockk<Service>(relaxed = true)
    private val extensionManager = mockk<ExtensionManager>(relaxed = true)
    private val uris = mutableMapOf<Long, Uri>()

    private class TestInstaller(service: Service) : Installer(service) {
        override var ready = true
        var cancelEntryResult = true

        override fun cancelEntry(entry: Entry): Boolean = cancelEntryResult
    }

    @BeforeEach
    fun setUp() {
        val graph = mockk<AppGraph> { every { extensionManager } returns this@InstallerOnDestroyTest.extensionManager }
        mockkStatic("mihon.app.di.AppGraphUtilsKt")
        every { service.appGraph } returns graph
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic("mihon.app.di.AppGraphUtilsKt")
    }

    private fun uri(downloadId: Long): Uri = uris.getOrPut(downloadId) { mockk() }

    @Test
    fun `active entry ends with a report then Error`() {
        val installer = TestInstaller(service)
        installer.addToQueue(1L, uri(1L))

        installer.onDestroy()

        verifyOrder {
            extensionManager.reportInstallFailure(1L, ExtensionInstallFailure.InstallerStopped)
            extensionManager.updateInstallStep(1L, InstallStep.Error)
        }
        verify(exactly = 1) { extensionManager.reportInstallFailure(1L, any()) }
        verify(exactly = 1) { extensionManager.updateInstallStep(1L, InstallStep.Error) }
    }

    @Test
    fun `result already delivered gets no report and no Error`() {
        val installer = TestInstaller(service)
        installer.addToQueue(1L, uri(1L))
        installer.continueQueue(InstallStep.Installed)

        installer.onDestroy()

        verify(exactly = 0) { extensionManager.reportInstallFailure(any(), any()) }
        verify(exactly = 0) { extensionManager.updateInstallStep(1L, InstallStep.Error) }
    }

    @Test
    fun `normal drain stops the service and onDestroy changes nothing`() {
        val installer = TestInstaller(service)
        installer.addToQueue(1L, uri(1L))
        installer.addToQueue(2L, uri(2L))
        installer.continueQueue(InstallStep.Installed)
        installer.continueQueue(InstallStep.Installed)

        verify { service.stopSelf() }

        installer.onDestroy()

        verify(exactly = 0) { extensionManager.reportInstallFailure(any(), any()) }
        verify(exactly = 0) { extensionManager.updateInstallStep(any(), InstallStep.Error) }
    }

    @Test
    fun `cancel window leaves the entry alone`() {
        val installer = TestInstaller(service)
        installer.cancelEntryResult = false
        installer.addToQueue(1L, uri(1L))
        Installer.cancelInstallQueue(1L)

        installer.onDestroy()

        verify(exactly = 0) { extensionManager.reportInstallFailure(any(), any()) }
        verify(exactly = 0) { extensionManager.updateInstallStep(any(), any()) }
    }

    @Test
    fun `cancel accepted sets Idle and onDestroy adds nothing`() {
        val installer = TestInstaller(service)
        installer.cancelEntryResult = true
        installer.addToQueue(1L, uri(1L))
        Installer.cancelInstallQueue(1L)

        verify(exactly = 1) { extensionManager.updateInstallStep(1L, InstallStep.Idle) }

        installer.onDestroy()

        verify(exactly = 0) { extensionManager.reportInstallFailure(any(), any()) }
        verify(exactly = 1) { extensionManager.updateInstallStep(any(), any()) }
    }

    @Test
    fun `retry after a cancel ends the new attempt`() {
        val installer = TestInstaller(service)
        installer.cancelEntryResult = false
        installer.addToQueue(1L, uri(1L))
        Installer.cancelInstallQueue(1L)
        installer.continueQueue(InstallStep.Idle)
        // Same ID and Uri, so this entry equals the cancelled one
        installer.addToQueue(1L, uri(1L))

        installer.onDestroy()

        verify(exactly = 1) {
            extensionManager.reportInstallFailure(1L, ExtensionInstallFailure.InstallerStopped)
        }
        verify(exactly = 1) { extensionManager.updateInstallStep(1L, InstallStep.Error) }
    }

    @Test
    fun `queued and active entries each end once`() {
        val installer = TestInstaller(service)
        installer.addToQueue(1L, uri(1L))
        installer.addToQueue(2L, uri(2L))
        installer.addToQueue(3L, uri(3L))

        installer.onDestroy()

        listOf(1L, 2L, 3L).forEach { id ->
            verify(exactly = 1) {
                extensionManager.reportInstallFailure(id, ExtensionInstallFailure.InstallerStopped)
            }
            verify(exactly = 1) { extensionManager.updateInstallStep(id, InstallStep.Error) }
        }
    }

    private sealed interface Event {
        data class Installing(val downloadId: Long) : Event
        data class Step(val downloadId: Long, val step: InstallStep) : Event
        data class Report(val downloadId: Long, val failure: ExtensionInstallFailure) : Event
    }

    /** Mirrors [Installer]'s queue, with the active and cancel-requested entries compared by identity. */
    private class Model {
        class ModelEntry(val downloadId: Long)

        val events = mutableListOf<Event>()
        private val queue = mutableListOf<ModelEntry>()
        private var active: ModelEntry? = null
        private var cancelRequested: ModelEntry? = null

        fun isPresent(downloadId: Long) =
            active?.downloadId == downloadId || queue.any { it.downloadId == downloadId }

        fun add(downloadId: Long) {
            queue += ModelEntry(downloadId)
            check()
        }

        fun continueQueue(step: InstallStep) {
            val completed = active ?: return
            active = null
            events += Event.Step(completed.downloadId, step)
            check()
        }

        fun cancel(downloadId: Long, cancelEntryResult: Boolean) {
            val activeEntry = active
            val toCancel = queue.find { it.downloadId == downloadId }
                ?: activeEntry?.takeIf { it.downloadId == downloadId }
                ?: return
            if (toCancel === activeEntry) cancelRequested = toCancel
            if (cancelEntryResult) {
                queue.remove(toCancel)
                if (toCancel === activeEntry) {
                    active = null
                    check()
                }
                events += Event.Step(downloadId, InstallStep.Idle)
            }
        }

        fun destroy() {
            val ended = queue.toList() + listOfNotNull(active?.takeIf { it !== cancelRequested })
            queue.clear()
            active = null
            ended.forEach {
                events += Event.Report(it.downloadId, ExtensionInstallFailure.InstallerStopped)
                events += Event.Step(it.downloadId, InstallStep.Error)
            }
        }

        private fun check() {
            if (active != null) return
            val next = queue.removeFirstOrNull() ?: return
            active = next
            events += Event.Installing(next.downloadId)
        }
    }

    @Test
    fun `random sequences end exactly the unfinished entries`() {
        val seed = 20240611L
        val random = Random(seed)
        val events = mutableListOf<Event>()
        every { extensionManager.setInstalling(any()) } answers { events += Event.Installing(firstArg()) }
        every { extensionManager.updateInstallStep(any(), any()) } answers {
            events += Event.Step(firstArg(), secondArg())
        }
        every { extensionManager.reportInstallFailure(any(), any()) } answers {
            events += Event.Report(firstArg(), secondArg())
        }
        val downloadIds = listOf(1L, 2L, 3L)
        val terminalSteps = listOf(InstallStep.Installed, InstallStep.Idle, InstallStep.Error)

        repeat(300) { run ->
            events.clear()
            val installer = TestInstaller(service)
            val model = Model()
            val operations = mutableListOf<String>()

            repeat(random.nextInt(1, 12)) {
                val downloadId = downloadIds.random(random)
                when (random.nextInt(3)) {
                    // ExtensionInstaller cancels an ID's previous attempt before queueing it again
                    0 -> if (!model.isPresent(downloadId)) {
                        operations += "add($downloadId)"
                        model.add(downloadId)
                        installer.addToQueue(downloadId, uri(downloadId))
                    }
                    1 -> {
                        val step = terminalSteps.random(random)
                        operations += "continue($step)"
                        model.continueQueue(step)
                        installer.continueQueue(step)
                    }
                    else -> {
                        val cancelEntryResult = random.nextBoolean()
                        operations += "cancel($downloadId, $cancelEntryResult)"
                        installer.cancelEntryResult = cancelEntryResult
                        model.cancel(downloadId, cancelEntryResult)
                        Installer.cancelInstallQueue(downloadId)
                    }
                }
            }
            operations += "onDestroy"
            model.destroy()
            installer.onDestroy()

            withClue("seed=$seed run=$run operations=$operations") {
                events.toList() shouldBe model.events
            }
        }
    }
}
