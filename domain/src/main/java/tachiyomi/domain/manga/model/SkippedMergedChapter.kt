package tachiyomi.domain.manga.model

/**
 * SY-specific file
 *
 * A chapter number the user skipped on one source inside a merge. The chapter row is kept.
 */
data class SkippedMergedChapter(
    val mangaId: Long,
    val chapterNumber: Double,
)
