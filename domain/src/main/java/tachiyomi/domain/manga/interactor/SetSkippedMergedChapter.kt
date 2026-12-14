package tachiyomi.domain.manga.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.manga.repository.MangaMergeRepository

/**
 * SY-specific file
 */
@Inject
class SetSkippedMergedChapter(
    private val mangaMergeRepository: MangaMergeRepository,
) {

    suspend fun skip(mangaId: Long, chapterNumber: Double) {
        mangaMergeRepository.skipChapter(mangaId, chapterNumber)
    }

    suspend fun restore(mangaId: Long, chapterNumber: Double) {
        mangaMergeRepository.restoreSkippedChapter(mangaId, chapterNumber)
    }
}
