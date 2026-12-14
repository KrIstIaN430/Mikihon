package eu.kanade.tachiyomi.util.chapter

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

/**
 * SY-specific file
 */
class ChapterRemoveDuplicatesTest {

    @Test
    fun `same scan is kept when a different scan is downloaded`() {
        val current = chapter(1, 1.0, "Alpha")
        val same = chapter(2, 2.0, "Alpha")
        val downloaded = chapter(3, 2.0, "Beta")

        val chosen = listOf(current, downloaded, same).removeDuplicates(
            currentChapter = current,
            preferDownloaded = false,
            downloadedIds = setOf(downloaded.id),
        )

        chosen.map { it.id } shouldBe listOf(current.id, same.id)
    }

    @Test
    fun `downloaded scan is used when that option is on`() {
        val current = chapter(1, 1.0, "Alpha")
        val same = chapter(2, 2.0, "Alpha")
        val downloaded = chapter(3, 2.0, "Beta")

        val chosen = listOf(current, same, downloaded).removeDuplicates(
            currentChapter = current,
            preferDownloaded = true,
            downloadedIds = setOf(downloaded.id),
        )

        chosen.map { it.id } shouldBe listOf(current.id, downloaded.id)
    }

    @Test
    fun `downloaded scan from the same group wins over another download`() {
        val current = chapter(1, 1.0, "Alpha")
        val sameDownloaded = chapter(2, 2.0, "Alpha")
        val otherDownloaded = chapter(3, 2.0, "Beta")

        val chosen = listOf(otherDownloaded, sameDownloaded).removeDuplicates(
            currentChapter = current,
            preferDownloaded = true,
            downloadedIds = setOf(otherDownloaded.id, sameDownloaded.id),
        )

        chosen.single().id shouldBe sameDownloaded.id
    }

    @Test
    fun `same scan is used when nothing is downloaded`() {
        val current = chapter(1, 1.0, "Alpha")
        val same = chapter(2, 2.0, "Alpha")
        val other = chapter(3, 2.0, "Beta")

        val chosen = listOf(other, same).removeDuplicates(
            currentChapter = current,
            preferDownloaded = true,
            downloadedIds = emptySet(),
        )

        chosen.single().id shouldBe same.id
    }

    private fun chapter(id: Long, number: Double, scanlator: String) = Chapter.create().copy(
        id = id,
        chapterNumber = number,
        scanlator = scanlator,
        name = "Chapter $number",
        url = "/$id",
    )
}
