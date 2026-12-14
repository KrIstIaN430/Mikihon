package eu.kanade.tachiyomi.util.chapter

import tachiyomi.domain.chapter.model.Chapter

/**
 * Returns a copy of the list with duplicate chapters removed
 */
fun List<Chapter>.removeDuplicates(
    currentChapter: Chapter,
    // SY -->
    preferDownloaded: Boolean = false,
    downloadedIds: Set<Long> = emptySet(),
    // SY <--
): List<Chapter> {
    return groupBy { it.chapterNumber }
        .map { (_, chapters) ->
            chapters.find { it.id == currentChapter.id }
                // SY -->
                ?: chapters.takeIf { preferDownloaded }?.find {
                    it.id in downloadedIds && it.scanlator == currentChapter.scanlator
                }
                ?: chapters.takeIf { preferDownloaded }?.find { it.id in downloadedIds }
                // SY <--
                ?: chapters.find { it.scanlator == currentChapter.scanlator }
                ?: chapters.first()
        }
}
