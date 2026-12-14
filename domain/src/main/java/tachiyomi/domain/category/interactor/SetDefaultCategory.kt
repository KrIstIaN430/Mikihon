package tachiyomi.domain.category.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.library.service.LibraryPreferences

/**
 * SY-specific file
 */
@Inject
class SetDefaultCategory(
    private val categoryRepository: CategoryRepository,
    private val libraryPreferences: LibraryPreferences,
) {

    suspend fun set(categoryId: Long) {
        libraryPreferences.defaultCategory.set(categoryId.toInt())
        pin(categoryId)
    }

    suspend fun pin(categoryId: Long) {
        categoryRepository.pinFirst(categoryId)
    }

    /**
     * The system category is the default until the user picks another one.
     * Existing installs stored "always ask", which is not a category.
     */
    suspend fun ensureInitial() {
        val system = categoryRepository.get(Category.UNCATEGORIZED_ID)
        if (system != null && system.name.isBlank()) {
            categoryRepository.updateName(Category.UNCATEGORIZED_ID, Category.DEFAULT_NAME)
        }
        if (!libraryPreferences.defaultCategoryChosen.get()) {
            if (libraryPreferences.defaultCategory.get() < 0) {
                libraryPreferences.defaultCategory.set(Category.UNCATEGORIZED_ID.toInt())
            }
            libraryPreferences.defaultCategoryChosen.set(true)
        }
        val stored = libraryPreferences.defaultCategory.get()
        pin(if (stored < 0) Category.UNCATEGORIZED_ID else stored.toLong())
    }
}
