package eu.kanade.tachiyomi.ui.library

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

/**
 * Mikihon-specific file
 */
class HiddenLibrarySessionTest {

    @AfterEach
    fun tearDown() {
        HiddenLibrarySession.reset()
    }

    @Test
    fun `opening an entry keeps the hidden library for the trip back`() {
        HiddenLibrarySession.show()
        HiddenLibrarySession.markUnlocked()
        HiddenLibrarySession.retainOpen()

        HiddenLibrarySession.consumeRetain() shouldBe true
        HiddenLibrarySession.open.value shouldBe true
        HiddenLibrarySession.unlocked.value shouldBe true
        HiddenLibrarySession.consumeRetain() shouldBe false
    }

    @Test
    fun `leaving the library tab closes the hidden library`() {
        HiddenLibrarySession.show()
        HiddenLibrarySession.markUnlocked()

        HiddenLibrarySession.consumeRetain() shouldBe false
        HiddenLibrarySession.dismiss()

        HiddenLibrarySession.open.value shouldBe false
        HiddenLibrarySession.unlocked.value shouldBe false
    }

    @Test
    fun `backgrounding a hidden place locks it when a pin is set`() {
        HiddenLibrarySession.show()
        HiddenLibrarySession.markUnlocked()
        HiddenLibrarySession.enterCover()

        HiddenLibrarySession.onAppBackgrounded(pinSet = true)

        HiddenLibrarySession.locked.value shouldBe true
        HiddenLibrarySession.open.value shouldBe true
        HiddenLibrarySession.unlocked.value shouldBe true
    }

    @Test
    fun `backgrounding does not lock when nothing hidden is open or the pin is unset`() {
        HiddenLibrarySession.onAppBackgrounded(pinSet = true)
        HiddenLibrarySession.locked.value shouldBe false

        HiddenLibrarySession.enterCover()
        HiddenLibrarySession.onAppBackgrounded(pinSet = false)
        HiddenLibrarySession.locked.value shouldBe false
    }

    @Test
    fun `the pin returns to the same place and leaving opens the normal library`() {
        HiddenLibrarySession.show()
        HiddenLibrarySession.markUnlocked()
        HiddenLibrarySession.enterCover()
        HiddenLibrarySession.onAppBackgrounded(pinSet = true)
        var popped = false
        HiddenLibrarySession.popToLibrary = { popped = true }

        HiddenLibrarySession.unlock("123456") { it == "123456" } shouldBe true
        HiddenLibrarySession.locked.value shouldBe false
        HiddenLibrarySession.open.value shouldBe true

        HiddenLibrarySession.onAppBackgrounded(pinSet = true)
        HiddenLibrarySession.unlock("000000") { it == "123456" } shouldBe false
        HiddenLibrarySession.locked.value shouldBe true

        HiddenLibrarySession.leaveToLibrary()
        HiddenLibrarySession.open.value shouldBe false
        HiddenLibrarySession.locked.value shouldBe false
        popped shouldBe true
    }

    @Test
    fun `biometrics open the same session only when the setting is on`() {
        HiddenLibrarySession.show()
        HiddenLibrarySession.markUnlocked()
        HiddenLibrarySession.enterCover()
        HiddenLibrarySession.onAppBackgrounded(pinSet = true)

        HiddenLibrarySession.unlockWithBiometric(enabled = false) shouldBe false
        HiddenLibrarySession.locked.value shouldBe true
        HiddenLibrarySession.unlocked.value shouldBe true

        HiddenLibrarySession.unlockWithBiometric(enabled = true) shouldBe true
        HiddenLibrarySession.locked.value shouldBe false
        HiddenLibrarySession.unlocked.value shouldBe true
        HiddenLibrarySession.open.value shouldBe true
    }

    @Test
    fun `the biometric prompt shows again after leaving the app and stays dismissed until then`() {
        val autoShow = HiddenLibraryBiometricAutoShow()

        autoShow.shouldShow(inForeground = true) shouldBe true

        autoShow.onDismissedInForeground()
        autoShow.shouldShow(inForeground = true) shouldBe false

        autoShow.onBackground()
        autoShow.shouldShow(inForeground = false) shouldBe false
        autoShow.shouldShow(inForeground = true) shouldBe true
    }

    @Test
    fun `turning the hidden library off asks for the pin only when something is hidden`() {
        hiddenLibraryDisableNeedsPin(pinSet = true, hiddenCount = 1) shouldBe true
        hiddenLibraryDisableNeedsPin(pinSet = true, hiddenCount = 0) shouldBe false
        hiddenLibraryDisableNeedsPin(pinSet = false, hiddenCount = 3) shouldBe false
    }
}
