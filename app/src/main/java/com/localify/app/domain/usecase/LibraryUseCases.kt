package com.localify.app.domain.usecase

import com.localify.app.domain.model.Track
import com.localify.app.domain.model.SearchResults
import com.localify.app.domain.repository.CatalogRepository
import com.localify.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

class SearchTracksUseCase @Inject constructor(private val repository: LibraryRepository) {
    operator fun invoke(query: String): Flow<List<Track>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) flowOf(emptyList()) else repository.searchTracks(trimmed)
    }
}

class CreatePlaylistUseCase @Inject constructor(private val repository: LibraryRepository) {
    /** Mengembalikan id playlist baru, atau null jika nama kosong. */
    suspend operator fun invoke(name: String): Long? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        return repository.createPlaylist(trimmed)
    }
}

class SetFavoriteUseCase @Inject constructor(private val repository: LibraryRepository) {
    suspend operator fun invoke(songId: String, favorite: Boolean) =
        repository.setFavorite(songId, favorite)
}

class SearchCatalogUseCase @Inject constructor(private val repository: CatalogRepository) {
    operator fun invoke(query: String): Flow<SearchResults> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) flowOf(SearchResults()) else repository.search(trimmed)
    }
}
