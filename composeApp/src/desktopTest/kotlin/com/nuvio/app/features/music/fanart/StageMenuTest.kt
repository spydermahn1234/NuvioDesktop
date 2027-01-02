package com.nuvio.app.features.music.fanart

import kotlin.test.*

class StageMenuTest {
    private fun action(id: StageAction, label: String = id.name) = MusicMenuItem(id, label) {}

    @Test fun everyAvailableActionHasOnePlace() {
        val all = StageAction.entries.reversed().map { action(it) }
        val root = StageMenuCursor().rows(all) {}
        assertEquals(listOf("Like", "Queue"), root.take(2).map { it.id })
        assertEquals(StageCategory.entries.toList(), root.mapNotNull { it.opens })
        assertEquals(9, root.size)
        val leaves = root.filter { it.opens == null }.map { it.item } + root.mapNotNull { it.opens }.flatMap {
            val rows = StageMenuCursor(it).rows(all) {}
            assertEquals("back", rows.last().id)
            rows.dropLast(1).map { row -> row.item }
        }
        assertEquals(all.size, leaves.size)
        assertEquals(all.toSet(), leaves.toSet())
    }

    @Test fun emptySectionsDisappearAndBackFindsTheSameCategory() {
        var cursor = StageMenuCursor()
        val edition = action(StageAction.Edition)
        val actions = listOf(action(StageAction.Queue), edition)
        fun rows() = cursor.rows(actions) { cursor = it }
        assertEquals(2, rows().size)
        rows().last().item.run()
        assertEquals(StageCategory.Performances, cursor.category)
        assertSame(edition, rows().first().item)
        rows().last().item.run()
        assertNull(cursor.category)
        assertEquals(1, cursor.index(rows()))
        assertEquals(2, cursor.index(cursor.rows(actions + action(StageAction.Like)) {}))
    }

    @Test fun changingLabelsAndAvailabilityCannotSelectReleaseByAccident() {
        val cursor = StageMenuCursor(StageCategory.Performances, StageAction.Save.name)
        val release = action(StageAction.Release)
        val updated = cursor.rows(listOf(action(StageAction.EndPreview), action(StageAction.Save, "Update"), release)) {}
        assertEquals("Update", updated[cursor.index(updated)].item.title)
        val after = cursor.rows(listOf(release)) {}
        assertEquals("back", after[cursor.index(after)].id)
    }

    @Test fun existingStepAndRunBehavioursArePreserved() {
        var volume = 50
        val control = MusicMenuItem(StageAction.Volume, "Volume", stays = true, step = { volume += it }) { volume = 0 }
        val row = StageMenuCursor(StageCategory.Playback).rows(listOf(control)) {}.first()
        assertTrue(row.item.stays)
        row.item.step?.invoke(1)
        assertEquals(51, volume)
        row.item.run()
        assertEquals(0, volume)
    }
}
