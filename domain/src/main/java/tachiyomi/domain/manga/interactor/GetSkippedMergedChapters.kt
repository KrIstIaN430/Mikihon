package tachiyomi.domain.manga.interactor

import dev.zacsweers.metro.Inject
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.SkippedMergedChapter
import tachiyomi.domain.manga.repository.MangaMergeRepository

/**
 * SY-specific file
 */
@Inject
class GetSkippedMergedChapters(
    private val mangaMergeRepository: MangaMergeRepository,
) {

    suspend fun await(mangaIds: List<Long>): List<SkippedMergedChapter> {
        return try {
            mangaMergeRepository.getSkippedChapters(mangaIds)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            emptyList()
        }
    }

    suspend fun awaitByMergeId(mergeId: Long): List<SkippedMergedChapter> {
        return try {
            mangaMergeRepository.getSkippedChaptersByMergeId(mergeId)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            emptyList()
        }
    }
}
