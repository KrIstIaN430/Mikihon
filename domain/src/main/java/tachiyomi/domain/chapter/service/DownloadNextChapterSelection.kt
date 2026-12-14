package tachiyomi.domain.chapter.service

import tachiyomi.domain.chapter.model.Chapter

/**
 * SY-specific file
 *
 * One chapter number in a download-next batch, with every scan listed for it.
 */
data class ChapterScanGroup(
    val chapters: List<Chapter>,
) {
    val chapterNumber: Double
        get() = chapters.first().chapterNumber

    fun orderedScanlators(): List<String?> {
        val scanlators = LinkedHashSet<String?>()
        for (chapter in chapters) {
            scanlators += chapter.scanlator.normalizedScanlator()
        }
        return scanlators.toList()
    }

    fun chapterFor(scanlator: String?): Chapter? {
        val key = scanlator.normalizedScanlator()
        return chapters.firstOrNull { it.scanlator.normalizedScanlator() == key }
    }

    fun onlyScan(): Chapter {
        val scanlator = orderedScanlators().singleOrNull()
        return chapterFor(scanlator) ?: chapters.first()
    }
}

/**
 * The next [amount] distinct chapter numbers, in the order they first appear.
 * A null [amount] keeps every distinct number. A recognized number's scans stay
 * in one group. An unrecognized number is not a chapter identity, so each of
 * those entries stays alone.
 */
fun List<Chapter>.nextDistinctChapterGroups(amount: Int?): List<ChapterScanGroup> {
    if (amount != null && amount <= 0) return emptyList()
    val groups = mutableListOf<ChapterScanGroup>()
    val indexByKey = HashMap<GroupKey, Int>()
    for (chapter in this) {
        val key = chapter.groupKey()
        val existing = indexByKey[key]
        if (existing != null) {
            groups[existing] = groups[existing].copy(
                chapters = groups[existing].chapters + chapter,
            )
            continue
        }
        // A later scan of a number already in the batch still belongs to it.
        // A new number past [amount] does not.
        if (amount != null && groups.size >= amount) continue
        indexByKey[key] = groups.size
        groups += ChapterScanGroup(chapters = listOf(chapter))
    }
    return groups
}

/**
 * Recognized chapter numbers that already have a downloaded scan.
 * An unrecognized number is not a shared chapter, so it is ignored here.
 */
fun downloadedChapterNumbers(chapters: List<Chapter>, downloadedIds: Set<Long>): Set<Double> {
    return chapters.mapNotNullTo(mutableSetOf()) { chapter ->
        if (chapter.id in downloadedIds && chapter.isRecognizedNumber) {
            chapter.chapterNumber
        } else {
            null
        }
    }
}

/** Drops every entry whose chapter number already has a downloaded scan. */
fun List<Chapter>.excludingDownloadedChapterNumbers(downloadedNumbers: Set<Double>): List<Chapter> {
    if (downloadedNumbers.isEmpty()) return this
    return filter { chapter ->
        !chapter.isRecognizedNumber || chapter.chapterNumber !in downloadedNumbers
    }
}

sealed interface ScanDownloadStep {
    data class Ask(
        val scanlators: List<String?>,
    ) : ScanDownloadStep

    data class Ready(val chapters: List<Chapter>) : ScanDownloadStep
}

/**
 * Picks one scan for each chapter number.
 *
 * A single scan is kept without asking. When a chapter has several scans, one
 * ordered list covers the rest of the batch: the first scan in that list that
 * the chapter offers is the one downloaded.
 */
class ScanDownloadSession(
    private val groups: List<ChapterScanGroup>,
) {
    private var index = 0
    private val selected = mutableListOf<Chapter>()

    fun nextStep(): ScanDownloadStep {
        while (index < groups.size) {
            val group = groups[index]
            if (group.orderedScanlators().size <= 1) {
                selected += group.onlyScan()
                index++
                continue
            }
            return ScanDownloadStep.Ask(scanlators = scanlatorsFrom(index))
        }
        return ScanDownloadStep.Ready(selected.toList())
    }

    fun applyPriority(priority: List<String?>): ScanDownloadStep.Ready {
        val order = priority.map { it.normalizedScanlator() }
        while (index < groups.size) {
            val group = groups[index]
            val scanlators = group.orderedScanlators()
            val chapter = if (scanlators.size <= 1) {
                group.onlyScan()
            } else {
                order.firstNotNullOfOrNull { group.chapterFor(it) } ?: group.chapters.first()
            }
            selected += chapter
            index++
        }
        return ScanDownloadStep.Ready(selected.toList())
    }

    /** Chapters already resolved. Everything from the open prompt onward is dropped. */
    fun cancel(): List<Chapter> = selected.toList()

    private fun scanlatorsFrom(start: Int): List<String?> {
        val scanlators = LinkedHashSet<String?>()
        for (group in groups.drop(start)) {
            val options = group.orderedScanlators()
            if (options.size > 1) scanlators += options
        }
        return scanlators.toList()
    }
}

private sealed interface GroupKey {
    data class Number(val chapterNumber: Double) : GroupKey
    data class Entry(val chapterId: Long) : GroupKey
}

private fun Chapter.groupKey(): GroupKey {
    return if (isRecognizedNumber) {
        GroupKey.Number(chapterNumber)
    } else {
        GroupKey.Entry(id)
    }
}

private fun String?.normalizedScanlator(): String? = this?.ifBlank { null }
