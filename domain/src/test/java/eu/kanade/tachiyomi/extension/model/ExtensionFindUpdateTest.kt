package eu.kanade.tachiyomi.extension.model

import io.kotest.assertions.withClue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import mihon.domain.extension.model.ContentWarning
import mihon.domain.extension.model.ExtensionStore
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * SY-specific file
 */
@Execution(ExecutionMode.CONCURRENT)
class ExtensionFindUpdateTest {

    @Test
    fun `findUpdate doesn't offer a lower version code with a newer lib`() {
        val available = listOf(available(store = matchingStore, versionCode = 11, libVersion = 1.5))

        loaded(versionCode = 12, libVersion = 1.4).findUpdate(available).shouldBeNull()
        notLoaded(versionCode = 12, libVersion = 1.4).findUpdate(available).shouldBeNull()
    }

    @Test
    fun `findUpdate never offers a downgrade or a listing signed with another key`() {
        val random = Random(SEED)
        repeat(ITERATIONS) { iteration ->
            val installedVersionCode = random.nextLong(2, 100)
            val installedLibVersion = randomLibVersion(random, max = 18)
            val downgrade = available(
                store = matchingStore,
                versionCode = random.nextLong(1, installedVersionCode),
                libVersion = randomLibVersion(random, min = (installedLibVersion * 10).roundToInt() + 1),
            )
            val otherKeyListings = List(random.nextInt(0, 4)) {
                available(
                    store = otherStores[random.nextInt(otherStores.size)],
                    versionCode = random.nextLong(1, 200),
                    libVersion = randomLibVersion(random),
                )
            }
            val available = (otherKeyListings + downgrade).shuffled(random)

            val installedExtensions = listOf(
                loaded(versionCode = installedVersionCode, libVersion = installedLibVersion),
                notLoaded(versionCode = installedVersionCode, libVersion = installedLibVersion),
            )
            installedExtensions.forEach { installed ->
                val update = installed.findUpdate(available)
                val input = "seed=$SEED iteration=$iteration installed=${installed::class.simpleName}" +
                    "($installedVersionCode, $installedLibVersion) available=${available.map(::describe)} " +
                    "update=${update?.let(::describe)}"

                withClue(input) {
                    (update == null || update.store.signingKey in installed.signatures) shouldBe true
                    update.shouldBeNull()
                }
            }
        }
    }

    @Test
    fun `findUpdate offers a higher version code, or a newer lib at the same version code`() {
        val installed = listOf(
            loaded(versionCode = 12, libVersion = 1.4),
            notLoaded(versionCode = 12, libVersion = 1.4),
        )
        installed.forEach { extension ->
            withClue(extension::class.simpleName) {
                val higherVersionCode = available(store = matchingStore, versionCode = 13, libVersion = 1.0)
                extension.findUpdate(listOf(higherVersionCode)) shouldBe higherVersionCode

                val newerLib = available(store = matchingStore, versionCode = 12, libVersion = 1.5)
                extension.findUpdate(listOf(newerLib)) shouldBe newerLib

                val sameLib = available(store = matchingStore, versionCode = 12, libVersion = 1.4)
                extension.findUpdate(listOf(sameLib)).shouldBeNull()

                val olderLib = available(store = matchingStore, versionCode = 12, libVersion = 1.3)
                extension.findUpdate(listOf(olderLib)).shouldBeNull()
            }
        }

        val newerLib = available(store = matchingStore, versionCode = 12, libVersion = 1.5)
        notLoaded(versionCode = 12, libVersion = null).findUpdate(listOf(newerLib)).shouldBeNull()
    }

    @Test
    fun `findUpdate matches the previous predicate when no downgrade is listed`() {
        val random = Random(SEED)
        repeat(ITERATIONS) { iteration ->
            val installedVersionCode = random.nextLong(2, 100)
            val installedLibVersion = randomLibVersion(random)
            val hasMatchingListing = random.nextInt(4) != 0
            val matchingListings = if (hasMatchingListing) {
                val best = available(
                    store = matchingStore,
                    versionCode = random.nextLong(installedVersionCode, installedVersionCode + 3),
                    libVersion = randomLibVersion(random),
                )
                val others = List(random.nextInt(0, 3)) {
                    available(
                        store = matchingStore,
                        versionCode = random.nextLong(1, best.versionCode + 1),
                        libVersion = randomLibVersion(random),
                    )
                }
                others + best
            } else {
                emptyList()
            }
            val otherKeyListings = List(random.nextInt(0, 4)) {
                available(
                    store = otherStores[random.nextInt(otherStores.size)],
                    versionCode = random.nextLong(1, 200),
                    libVersion = randomLibVersion(random),
                )
            }
            val available = (matchingListings + otherKeyListings).shuffled(random)

            val installedExtensions = listOf(
                loaded(versionCode = installedVersionCode, libVersion = installedLibVersion),
                notLoaded(versionCode = installedVersionCode, libVersion = installedLibVersion),
                notLoaded(versionCode = installedVersionCode, libVersion = null),
            )
            installedExtensions.forEach { installed ->
                val update = installed.findUpdate(available)
                val input = "seed=$SEED iteration=$iteration installed=${installed::class.simpleName}" +
                    "($installedVersionCode, ${installed.libVersion}) available=${available.map(::describe)} " +
                    "update=${update?.let(::describe)}"

                withClue(input) {
                    (update == null || update.store.signingKey in installed.signatures) shouldBe true
                    update shouldBe previousFindUpdate(installed, available)
                }
            }
        }
    }

    /** `findUpdate` before the version code guard, the oracle for inputs outside the bug condition. */
    private fun previousFindUpdate(installed: Extension.Installed, available: List<Extension.Available>): Extension.Available? {
        val versionCode = installed.versionCode
        val installedLibVersion = installed.libVersion
        return installed.findListing(available)?.takeIf {
            it.versionCode > versionCode || (installedLibVersion != null && it.libVersion > installedLibVersion)
        }
    }

    private fun randomLibVersion(random: Random, min: Int = 10, max: Int = 20): Double {
        return random.nextInt(min, max + 1) / 10.0
    }

    private fun describe(listing: Extension.Available): String {
        return "${listing.store.signingKey}:(${listing.versionCode}, ${listing.libVersion})"
    }

    private fun loaded(versionCode: Long, libVersion: Double) = Extension.Loaded(
        name = NAME,
        pkgName = PKG_NAME,
        versionName = "1.4.$versionCode",
        versionCode = versionCode,
        libVersion = libVersion,
        lang = "en",
        contentWarning = ContentWarning.SAFE,
        isShared = false,
        signatures = listOf(MATCHING_KEY),
        pkgFactory = null,
        sources = emptyList(),
    )

    private fun notLoaded(versionCode: Long, libVersion: Double?) = Extension.NotLoaded(
        name = NAME,
        pkgName = PKG_NAME,
        versionName = "1.4.$versionCode",
        versionCode = versionCode,
        isShared = false,
        contentWarning = ContentWarning.SAFE,
        signatures = listOf(MATCHING_KEY),
        libVersion = libVersion,
        reason = Extension.NotLoaded.Reason.Filtered,
    )

    private fun available(store: ExtensionStore, versionCode: Long, libVersion: Double) = Extension.Available(
        name = NAME,
        pkgName = PKG_NAME,
        versionName = "$libVersion.$versionCode",
        versionCode = versionCode,
        libVersion = libVersion,
        lang = "en",
        contentWarning = ContentWarning.SAFE,
        sources = emptyList(),
        apkUrl = "https://example.org/${store.signingKey}/$versionCode.apk",
        iconUrl = "https://example.org/${store.signingKey}/icon.png",
        store = store,
    )

    private companion object {
        const val SEED = 20240601
        const val ITERATIONS = 1000
        const val NAME = "Example"
        const val PKG_NAME = "eu.kanade.tachiyomi.extension.en.example"
        const val MATCHING_KEY = "matching-key"

        fun store(signingKey: String) = ExtensionStore(
            indexUrl = "https://example.org/$signingKey/index.min.json",
            name = signingKey,
            badgeLabel = signingKey,
            signingKey = signingKey,
            contact = ExtensionStore.Contact(website = "https://example.org", discord = null),
            isLegacy = false,
            extensionListUrl = null,
            iconUrl = null,
        )

        val matchingStore = store(MATCHING_KEY)
        val otherStores = listOf(store("other-key-1"), store("other-key-2"))
    }
}
