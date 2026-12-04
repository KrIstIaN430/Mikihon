package eu.kanade.tachiyomi.extension.util

import android.content.Context
import android.content.pm.PackageInstaller
import dev.icerock.moko.resources.StringResource
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.sy.SYMR
import java.io.IOException
import kotlin.random.Random

/**
 * SY-specific file
 */
class ExtensionInstallFailureTest {

    private val context = mockk<Context>()

    @BeforeEach
    fun mockStringResources() {
        mockkStatic(LOCALIZE_KT)
        every { any<Context>().stringResource(any<StringResource>()) } answers {
            resolved(secondArg())
        }
        every { any<Context>().stringResource(any<StringResource>(), *anyVararg()) } answers {
            val formatArgs = args[2] as Array<*>
            resolved(secondArg(), *formatArgs)
        }
    }

    @AfterEach
    fun unmockStringResources() {
        unmockkStatic(LOCALIZE_KT)
    }

    @Test
    fun `fromPackageInstallerStatus maps each public failure status`() {
        val expected = mapOf(
            PackageInstaller.STATUS_FAILURE_CONFLICT to ExtensionInstallFailure.SignatureConflict,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE to ExtensionInstallFailure.Incompatible,
            PackageInstaller.STATUS_FAILURE_INVALID to ExtensionInstallFailure.Invalid,
            PackageInstaller.STATUS_FAILURE_STORAGE to ExtensionInstallFailure.Storage,
            PackageInstaller.STATUS_FAILURE_BLOCKED to ExtensionInstallFailure.Blocked,
            PackageInstaller.STATUS_FAILURE to ExtensionInstallFailure.Other("details"),
            PackageInstaller.STATUS_FAILURE_TIMEOUT to ExtensionInstallFailure.Other("details"),
            UNKNOWN_STATUS to ExtensionInstallFailure.Other("details"),
        )

        expected.forEach { (status, failure) ->
            withClue("status=$status") {
                ExtensionInstallFailure.fromPackageInstallerStatus(status, "details") shouldBe failure
            }
        }
        ExtensionInstallFailure.fromPackageInstallerStatus(UNKNOWN_STATUS, null) shouldBe
            ExtensionInstallFailure.Other(null)
    }

    @Test
    fun `fromPackageInstallerStatus returns Other exactly for unmapped statuses`() {
        val random = Random(SEED)
        val statuses = List(ITERATIONS) { random.nextInt() } + MAPPED_STATUSES + (-2..10)

        statuses.forEach { status ->
            val message = if (random.nextBoolean()) "message $status" else null
            val failure = ExtensionInstallFailure.fromPackageInstallerStatus(status, message)

            withClue("seed=$SEED status=$status message=$message failure=$failure") {
                if (status in MAPPED_STATUSES) {
                    (failure is ExtensionInstallFailure.Other) shouldBe false
                } else {
                    failure shouldBe ExtensionInstallFailure.Other(message)
                }
            }
        }
    }

    @Test
    fun `fromLegacyInstallResult maps the known install result codes`() {
        ExtensionInstallFailure.fromLegacyInstallResult(-7) shouldBe ExtensionInstallFailure.SignatureConflict
        ExtensionInstallFailure.fromLegacyInstallResult(-25) shouldBe ExtensionInstallFailure.Downgrade
        ExtensionInstallFailure.fromLegacyInstallResult(-4) shouldBe ExtensionInstallFailure.Storage
        ExtensionInstallFailure.fromLegacyInstallResult(null) shouldBe ExtensionInstallFailure.Other(null)
        ExtensionInstallFailure.fromLegacyInstallResult(-110) shouldBe ExtensionInstallFailure.Other(null)
    }

    @Test
    fun `from keeps the failure of an ExtensionInstallFailureException`() {
        val failureException = ExtensionInstallFailureException(
            ExtensionInstallFailure.StoreKeyMismatch("Store"),
            "Extension isn't signed with the key of Store",
        )

        ExtensionInstallFailure.from(failureException) shouldBe ExtensionInstallFailure.StoreKeyMismatch("Store")
    }

    @Test
    fun `from finds an ExtensionInstallFailureException wrapped as a cause`() {
        val failureException = ExtensionInstallFailureException(
            ExtensionInstallFailure.Downgrade,
            "Downgrading isn't allowed",
        )
        val wrapper = RuntimeException("outer", IllegalStateException("middle", failureException))

        ExtensionInstallFailure.from(wrapper) shouldBe ExtensionInstallFailure.Downgrade
    }

    @Test
    fun `from returns Other with the root message for other exceptions`() {
        val nested = RuntimeException("outer", IllegalStateException("middle", IOException("root")))

        ExtensionInstallFailure.from(nested) shouldBe ExtensionInstallFailure.Other("root")
        ExtensionInstallFailure.from(IOException()) shouldBe ExtensionInstallFailure.Other(null)
    }

    @Test
    fun `message resolves each category to its string`() {
        val expected = mapOf(
            ExtensionInstallFailure.SignatureConflict to resolved(SYMR.strings.ext_install_failed_signature),
            ExtensionInstallFailure.Downgrade to resolved(SYMR.strings.ext_install_failed_downgrade),
            ExtensionInstallFailure.StoreKeyMismatch("Store") to
                resolved(SYMR.strings.ext_install_failed_store_key, "Store"),
            ExtensionInstallFailure.Incompatible to resolved(SYMR.strings.ext_install_failed_incompatible),
            ExtensionInstallFailure.Invalid to resolved(SYMR.strings.ext_install_failed_invalid),
            ExtensionInstallFailure.Storage to resolved(SYMR.strings.ext_install_failed_storage),
            ExtensionInstallFailure.Blocked to resolved(SYMR.strings.ext_install_failed_blocked),
            ExtensionInstallFailure.NoConfirmation to resolved(SYMR.strings.ext_install_failed_no_confirmation),
            ExtensionInstallFailure.InstallerStopped to
                resolved(SYMR.strings.ext_install_failed_installer_stopped),
            ExtensionInstallFailure.SystemInstallerUnavailable to
                resolved(SYMR.strings.ext_install_failed_system_installer),
            ExtensionInstallFailure.ShizukuUnavailable to resolved(SYMR.strings.ext_install_failed_shizuku),
            ExtensionInstallFailure.Other("details") to resolved(SYMR.strings.ext_install_failed_other, "details"),
            ExtensionInstallFailure.Other(null) to resolved(SYMR.strings.ext_install_failed_unknown),
            ExtensionInstallFailure.Other("  ") to resolved(SYMR.strings.ext_install_failed_unknown),
        )

        expected.forEach { (failure, text) ->
            withClue(failure) {
                failure.message(context) shouldBe text
            }
        }
    }

    @Test
    fun `string resource ids are distinct, so the message checks can tell them apart`() {
        val resources = listOf(
            SYMR.strings.ext_install_failed_signature,
            SYMR.strings.ext_install_failed_downgrade,
            SYMR.strings.ext_install_failed_store_key,
            SYMR.strings.ext_install_failed_incompatible,
            SYMR.strings.ext_install_failed_invalid,
            SYMR.strings.ext_install_failed_storage,
            SYMR.strings.ext_install_failed_blocked,
            SYMR.strings.ext_install_failed_no_confirmation,
            SYMR.strings.ext_install_failed_installer_stopped,
            SYMR.strings.ext_install_failed_system_installer,
            SYMR.strings.ext_install_failed_shizuku,
            SYMR.strings.ext_install_failed_other,
            SYMR.strings.ext_install_failed_unknown,
        )

        resources.map { it.resourceId }.toSet().size shouldBe resources.size
    }

    private fun resolved(resource: StringResource, vararg formatArgs: Any?): String {
        return "${resource.resourceId}${formatArgs.toList()}"
    }

    private companion object {
        const val LOCALIZE_KT = "tachiyomi.core.common.i18n.LocalizeKt"
        const val SEED = 20240611
        const val ITERATIONS = 1000
        const val UNKNOWN_STATUS = 99

        val MAPPED_STATUSES = setOf(
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_STORAGE,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
        )
    }
}
