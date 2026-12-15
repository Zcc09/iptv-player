package com.zcc09.iptvplayer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VodBrowseTest {

    private fun item(id: String, name: String, category: String = "c1") = VodItem(
        id = id.toInt(),
        playlistId = "p",
        name = name,
        categoryId = category,
        icon = "",
        containerExtension = "mkv",
        kind = MediaKind.MOVIE
    )

    @Test
    fun mergeAllIsTheUnionOfEveryCategoryWithoutDuplicates() {
        val merged = VodBrowse.mergeAll(
            listOf(
                listOf(item("1", "Alpha"), item("2", "Beta")),
                listOf(item("2", "Beta"), item("3", "Gamma"))
            )
        )
        assertEquals(listOf(1, 2, 3), merged.map { it.id })
    }

    @Test
    fun mergeAllOfNothingIsEmpty() {
        assertTrue(VodBrowse.mergeAll(emptyList()).isEmpty())
        assertTrue(VodBrowse.mergeAll(listOf(emptyList(), emptyList())).isEmpty())
    }

    @Test
    fun searchIsCaseInsensitiveAndTrimsTheQuery() {
        val all = listOf(item("1", "The Matrix"), item("2", "Dune"))
        assertEquals(listOf(1), VodBrowse.search(all, "  matrix ").map { it.id })
        assertEquals(listOf(2), VodBrowse.search(all, "DUNE").map { it.id })
    }

    @Test
    fun blankQueryKeepsEverythingInOrder() {
        val all = listOf(item("1", "A"), item("2", "B"))
        assertEquals(all, VodBrowse.search(all, ""))
        assertEquals(all, VodBrowse.search(all, "   "))
    }

    @Test
    fun aSearchSpansTheWholeCatalogueEvenWhenOneCategoryIsSelected() {
        val all = listOf(item("1", "Alpha", "news"), item("2", "Beta", "films"))
        val selected = listOf(item("2", "Beta", "films"))
        // Beta lives in the category the viewer did NOT select, and search must still find it.
        assertEquals(
            listOf(2),
            VodBrowse.visible(all, selected, selectedIsAll = false, query = "bet").map { it.id }
        )
    }

    @Test
    fun selectingAllShowsEverythingAndSelectingOneCategoryShowsOnlyThat() {
        val all = listOf(item("1", "Alpha"), item("2", "Beta"))
        val selected = listOf(item("1", "Alpha"))
        assertEquals(all, VodBrowse.visible(all, selected, selectedIsAll = true, query = ""))
        assertEquals(selected, VodBrowse.visible(all, selected, selectedIsAll = false, query = ""))
    }
}
