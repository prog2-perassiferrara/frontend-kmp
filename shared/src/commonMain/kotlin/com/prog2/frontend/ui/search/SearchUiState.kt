package com.prog2.frontend.ui.search

import com.prog2.frontend.catalog.data.CatalogCategory
import com.prog2.frontend.catalog.data.Professional

/**
 * Estado temporal de búsqueda; se conserva mientras viva el ViewModel del proceso.
 * No persiste datos del catálogo ni del usuario.
 */
data class SearchUiState(
    val name: String = "",
    val categoryId: Long? = null,
    val enabled: Boolean? = null,
    val availableOn: String = "",
    val categories: List<CatalogCategory> = emptyList(),
    val categoriesUnavailable: Boolean = false,
    val page: Int = 0,
    val totalPages: Int = 0,
    val totalElements: Long = 0,
    val results: List<Professional> = emptyList(),
    val isSearching: Boolean = false,
    val hasResult: Boolean = false,
    val catalogOutdated: Boolean = false,
    val error: String? = null,
    val nameError: String? = null,
) {
    val canGoBack: Boolean get() = hasResult && page > 0
    val canGoForward: Boolean get() = hasResult && page + 1 < totalPages
    val isEmptyResult: Boolean get() = hasResult && error == null && results.isEmpty()
}
