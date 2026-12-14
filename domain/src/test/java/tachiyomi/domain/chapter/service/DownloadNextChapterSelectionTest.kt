package tachiyomi.domain.chapter.service

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.chapter.model.Chapter

/**
 * SY-specific file
 */
@Execution(ExecutionMode.CONCURRENT)
class DownloadNextChapterSelectionTest {

    @Test
    fun `next count is distinct chapter numbers, not duplicate scans`() {
        val chapters = (1..6).flatMap { number ->
            listOf("Alpha", "Beta", "Gamma", "Delta", "Epsilon").map { scan ->
                chapter(number.toDouble(), scan)
            }
        }

        val groups = chapters.nextDistinctChapterGroups(5)

        groups.map { it.chapterNumber } shouldBe (1..5).map { it.toDouble() }
        groups.forEach { group ->
            group.orderedScanlators() shouldBe listOf("Alpha", "Beta", "Gamma", "Delta", "Epsilon")
        }
    }

    @Test
    fun `a later scan of an included number stays in that group`() {
        val alpha = chapter(1.0, "Alpha")
        val beta = chapter(1.0, "Beta")
        val chapters = listOf(
            alpha,
            chapter(2.0, "Alpha"),
            chapter(3.0, "Alpha"),
            beta,
        )

        val groups = chapters.nextDistinctChapterGroups(2)

        groups.map { it.chapterNumber } shouldBe listOf(1.0, 2.0)
        groups[0].chapters shouldBe listOf(alpha, beta)
    }

    @Test
    fun `unrecognized numbers are not the same chapter`() {
        val first = chapter(-1.0, "Alpha")
        val second = chapter(-1.0, "Beta")

        val groups = listOf(first, second).nextDistinctChapterGroups(5)

        groups.map { it.chapters } shouldBe listOf(listOf(first), listOf(second))
    }

    @Test
    fun `blank scanlators are one scan`() {
        val first = chapter(1.0, null)
        val blank = chapter(1.0, " ")
        val named = chapter(1.0, "Alpha")
        val group = listOf(first, blank, named).nextDistinctChapterGroups(1).single()

        group.orderedScanlators() shouldBe listOf(null, "Alpha")

        val session = ScanDownloadSession(listOf(group))
        val ask = session.nextStep() as ScanDownloadStep.Ask
        ask.scanlators shouldBe listOf(null, "Alpha")

        val ready = session.applyPriority(listOf(null, "Alpha"))
        ready.chapters shouldBe listOf(first)
    }

    @Test
    fun `a chapter with a downloaded scan is left out of the next batch`() {
        val downloaded = chapter(1.0, "Alpha")
        val otherScan = chapter(1.0, "Beta")
        val following = chapter(2.0, "Alpha")
        val numbers = downloadedChapterNumbers(
            chapters = listOf(downloaded, otherScan, following),
            downloadedIds = setOf(downloaded.id),
        )

        val batch = listOf(otherScan, following)
            .excludingDownloadedChapterNumbers(numbers)
            .nextDistinctChapterGroups(25)

        numbers shouldBe setOf(1.0)
        batch.map { it.chapterNumber } shouldBe listOf(2.0)
    }

    @Test
    fun `unread keeps every distinct chapter number`() {
        val chapters = (1..3).flatMap { number ->
            listOf("Alpha", "Beta").map { scan -> chapter(number.toDouble(), scan) }
        }

        val groups = chapters.nextDistinctChapterGroups(null)

        groups.map { it.chapterNumber } shouldBe listOf(1.0, 2.0, 3.0)
        groups.forEach { it.orderedScanlators() shouldBe listOf("Alpha", "Beta") }
    }

    @Test
    fun `a single scan is kept without asking`() {
        val chapters = (1..5).map { chapter(it.toDouble(), "Alpha") }
        val ready = ScanDownloadSession(chapters.nextDistinctChapterGroups(5)).nextStep() as ScanDownloadStep.Ready

        ready.chapters.map { it.chapterNumber } shouldBe (1..5).map { it.toDouble() }
    }

    @Test
    fun `priority uses the next scan when an earlier one is missing`() {
        val chapters = (1..10).flatMap { number ->
            listOf("Alpha", "Beta", "Gamma", "Delta").map { scan -> chapter(number.toDouble(), scan) }
        } + (11..25).flatMap { number ->
            listOf("Beta", "Gamma").map { scan -> chapter(number.toDouble(), scan) }
        }
        val groups = chapters.nextDistinctChapterGroups(25)
        groups.size shouldBe 25

        val session = ScanDownloadSession(groups)
        val ask = session.nextStep() as ScanDownloadStep.Ask
        ask.scanlators shouldBe listOf("Alpha", "Beta", "Gamma", "Delta")

        val ready = session.applyPriority(listOf("Alpha", "Beta", "Gamma", "Delta"))
        ready.chapters.map { it.chapterNumber } shouldBe (1..25).map { it.toDouble() }
        ready.chapters.take(10).forEach { it.scanlator shouldBe "Alpha" }
        ready.chapters.drop(10).forEach { it.scanlator shouldBe "Beta" }
    }

    @Test
    fun `canceling before a choice does not download the duplicate scans`() {
        val chapters = listOf(
            chapter(1.0, "Alpha"),
            chapter(1.0, "Beta"),
            chapter(2.0, "Alpha"),
            chapter(2.0, "Beta"),
        )
        val session = ScanDownloadSession(chapters.nextDistinctChapterGroups(5))
        session.nextStep()

        session.cancel() shouldBe emptyList()
    }

    @Test
    fun `canceling keeps a single scan that did not need a prompt`() {
        val only = chapter(1.0, "Only")
        val chapters = listOf(
            only,
            chapter(2.0, "Alpha"),
            chapter(2.0, "Beta"),
        )
        val session = ScanDownloadSession(chapters.nextDistinctChapterGroups(5))
        val ask = session.nextStep() as ScanDownloadStep.Ask

        ask.scanlators shouldBe listOf("Alpha", "Beta")
        session.cancel() shouldBe listOf(only)
    }

    @Test
    fun `a single scan between duplicates follows the same priority`() {
        val chapters = listOf(
            chapter(1.0, "Alpha"),
            chapter(1.0, "Beta"),
            chapter(2.0, "Gamma"),
            chapter(3.0, "Alpha"),
            chapter(3.0, "Beta"),
        )
        val session = ScanDownloadSession(chapters.nextDistinctChapterGroups(5))
        session.nextStep()

        val ready = session.applyPriority(listOf("Alpha", "Beta"))

        ready.chapters.map { it.scanlator } shouldBe listOf("Alpha", "Gamma", "Alpha")
    }

    @Test
    fun `the priority list includes scans that only later chapters have`() {
        val chapters = listOf(
            chapter(1.0, "Alpha"),
            chapter(1.0, "Beta"),
            chapter(2.0, "Gamma"),
            chapter(2.0, "Delta"),
        )
        val session = ScanDownloadSession(chapters.nextDistinctChapterGroups(5))
        val ask = session.nextStep() as ScanDownloadStep.Ask
        ask.scanlators shouldBe listOf("Alpha", "Beta", "Gamma", "Delta")

        val ready = session.applyPriority(listOf("Gamma", "Alpha", "Beta", "Delta"))

        ready.chapters.map { it.scanlator } shouldBe listOf("Alpha", "Gamma")
    }

    private var nextId = 1L

    private fun chapter(number: Double, scanlator: String?): Chapter {
        val id = nextId++
        return Chapter.create().copy(
            id = id,
            mangaId = 1,
            name = "Chapter $number",
            url = "/$id",
            chapterNumber = number,
            scanlator = scanlator,
        )
    }
}
