package tachiyomi.domain.category.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.repository.CategoryRepository

@Inject
class ReorderCategory(
    private val categoryRepository: CategoryRepository,
) {
    private val mutex = Mutex()

    suspend fun await(category: Category, newIndex: Int) = mutex.withLock {
        val categories = categoryRepository.getAll()
            .sortedBy { it.order }
            .toMutableList()

        val currentIndex = categories.indexOfFirst { it.id == category.id }
        // Index 0 is the default category. It stays put, and nothing can be dropped in front of it.
        if (currentIndex <= 0 || newIndex <= 0) {
            return@withLock Result.Unchanged
        }

        val target = newIndex.coerceIn(1, categories.lastIndex)
        if (target == currentIndex) {
            return@withLock Result.Unchanged
        }

        try {
            categories.add(target, categories.removeAt(currentIndex))

            categoryRepository.updateAllOrders(orderedIds = categories.map { it.id })
            Result.Success
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            Result.InternalError(e)
        }
    }

    sealed interface Result {
        data object Success : Result
        data object Unchanged : Result
        data class InternalError(val error: Throwable) : Result
    }
}
