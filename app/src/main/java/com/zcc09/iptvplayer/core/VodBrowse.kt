package com.zcc09.iptvplayer.core

/**
 * The browsing rules behind the Movies and Shows tabs, kept pure so they can be
 * asserted without a device.
 *
 * Two rules matter and both are easy to get subtly wrong in a composable:
 * "All" is the union of every category the viewer has loaded, and a search is a
 * question about that whole union - not about whichever chip happens to be lit.
 * Filtering by the selected category before searching is exactly how a viewer
 * concludes a film is missing from the app.
 */
object VodBrowse {

    /** Virtual category id for "every category". */
    const val ALL = "__all__"

    /** Union of the per-category lists, in the order they were loaded, no duplicates. */
    fun mergeAll(perCategory: List<List<VodItem>>): List<VodItem> =
        perCategory.asSequence()
            .flatten()
            .distinctBy { it.id }
            .toList()

    /** Case-insensitive title match; a blank query matches everything. */
    fun search(items: List<VodItem>, query: String): List<VodItem> {
        val q = query.trim()
        if (q.isEmpty()) return items
        return items.filter { it.name.contains(q, ignoreCase = true) }
    }

    /** What the list should show for the current selection and query. */
    fun visible(
        all: List<VodItem>,
        selectedItems: List<VodItem>,
        selectedIsAll: Boolean,
        query: String
    ): List<VodItem> =
        if (query.isBlank()) {
            if (selectedIsAll) all else selectedItems
        } else {
            // A search always spans everything.
            search(all, query)
        }
}
