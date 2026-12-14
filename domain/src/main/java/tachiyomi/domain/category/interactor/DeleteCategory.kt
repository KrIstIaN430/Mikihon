package tachiyomi.domain.category.interactor

import dev.zacsweers.metro.Inject
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.category.service.CategoryTombstones
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.repository.MangaRepository

@Inject
class DeleteCategory(
    private val categoryRepository: CategoryRepository,
    private val mangaRepository: MangaRepository,
    private val libraryPreferences: LibraryPreferences,
    private val downloadPreferences: DownloadPreferences,
    // SY -->
    private val categoryTombstones: CategoryTombstones,
    // SY <--
) {

    suspend fun await(categoryId: Long): Result {
        val existing = categoryRepository.getAll().sortedBy { it.order }
        val deleting = existing.find { it.id == categoryId } ?: return Result.Success
        // One category has to remain, and that one is the default.
        if (existing.size <= 1) return Result.Success

        val storedDefault = libraryPreferences.defaultCategory.get().toLong()
        val currentDefault = existing.find { it.id == storedDefault }
            ?: existing.firstOrNull { it.order == -1L }
            ?: existing.first()
        val destination = if (currentDefault.id == deleting.id) {
            existing.first { it.id != deleting.id }
        } else {
            currentDefault
        }

        try {
            moveEntries(deleting.id, destination.id)
            // SY -->
            val uid = categoryRepository.get(categoryId)?.uid
            // SY <--
            categoryRepository.delete(categoryId)
            // SY -->
            if (uid != null) categoryTombstones.remember(uid)
            // SY <--
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            return Result.InternalError(e)
        }

        if (currentDefault.id == deleting.id || storedDefault == deleting.id) {
            libraryPreferences.defaultCategory.set(destination.id.toInt())
        }
        val remaining = categoryRepository.getAll().sortedBy { it.order }
        val pinnedId = if (currentDefault.id == deleting.id) destination.id else currentDefault.id
        val orderedIds = listOf(pinnedId) + remaining.filter { it.id != pinnedId }.map { it.id }

        val categoryPreferences = listOf(
            libraryPreferences.updateCategories,
            libraryPreferences.updateCategoriesExclude,
            downloadPreferences.removeExcludeCategories,
            downloadPreferences.downloadNewChapterCategories,
            downloadPreferences.downloadNewChapterCategoriesExclude,
        )
        val categoryIdString = categoryId.toString()
        categoryPreferences.forEach { preference ->
            val ids = preference.get()
            if (categoryIdString !in ids) return@forEach
            preference.set(ids.minus(categoryIdString))
        }

        return try {
            categoryRepository.updateAllOrders(orderedIds = orderedIds)
            Result.Success
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            Result.InternalError(e)
        }
    }

    private suspend fun moveEntries(categoryId: Long, destinationId: Long) {
        val library = mangaRepository.getLibraryManga()
        // SY -->
        val hidden = mangaRepository.getHiddenLibraryManga()
        // SY <--
        (library + hidden).distinctBy { it.id }.forEach { entry ->
            if (categoryId !in entry.categories) return@forEach
            mangaRepository.setMangaCategories(entry.id, entry.movedTo(categoryId, destinationId))
        }
    }

    sealed interface Result {
        data object Success : Result
        data class InternalError(val error: Throwable) : Result
    }
}

private fun LibraryManga.movedTo(categoryId: Long, destinationId: Long): List<Long> {
    return categories.map { if (it == categoryId) destinationId else it }.distinct()
}
