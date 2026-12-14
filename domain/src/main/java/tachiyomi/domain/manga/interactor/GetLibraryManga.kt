package tachiyomi.domain.manga.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retry
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.repository.MangaRepository
import kotlin.time.Duration.Companion.seconds

@Inject
class GetLibraryManga(
    private val mangaRepository: MangaRepository,
) {

    suspend fun await(): List<LibraryManga> {
        return mangaRepository.getLibraryManga()
    }

    fun subscribe(): Flow<List<LibraryManga>> = observe(mangaRepository.getLibraryMangaAsFlow())

    // SY -->
    suspend fun awaitHidden(): List<LibraryManga> {
        return mangaRepository.getHiddenLibraryManga()
    }

    fun subscribeHidden(): Flow<List<LibraryManga>> = observe(mangaRepository.getHiddenLibraryMangaAsFlow())
    // SY <--

    private fun observe(library: Flow<List<LibraryManga>>): Flow<List<LibraryManga>> {
        return library
            .retry {
                if (it is NullPointerException) {
                    delay(0.5.seconds)
                    true
                } else {
                    false
                }
            }.catch {
                this@GetLibraryManga.logcat(LogPriority.ERROR, it)
            }
    }
}
