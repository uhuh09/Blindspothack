package com.example.grounding.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoveLayoutTest {
    @Test fun landingUsesOneUnbrokenSurfaceRegardlessOfWidthOrFolds() {
        assertEquals(Pane(0, 0, 980, 420), CoveLayout.landingPane(980, 420, 1f, emptyList()))
        val hinges = listOf(Fold(412, 422, true), Fold(824, 836, true))
        assertEquals(Pane(432, 0, 382, 820), CoveLayout.landingPane(1248, 820, 1f, hinges))
        assertEquals(Pane(0, 410, 720, 390), CoveLayout.landingPane(720, 800, 1f, listOf(Fold(370, 400, false))))
        assertEquals(Pane(105, 0, 375, 650), CoveLayout.landingPane(480, 650, 1f, listOf(Fold(80, 95, true))))
    }

    @Test fun windowsStayInBounds() {
        for (w in listOf(200, 260, 300, 320, 393, 440, 540, 600, 640, 720, 840, 1024, 1440, 2160)) {
            for (h in listOf(180, 300, 400, 540, 810, 940, 1024, 1200, 1800)) {
                val panels = CoveLayout.panes(w, h, 1f, emptyList())
                assertTrue(
                    panels.all { it.width > 0 && it.height > 0 && it.x + it.width <= w && it.y + it.height <= h },
                )
                assertEquals(w, panels.sumOf { it.width })
            }
        }
    }

    @Test fun twoHingesMakeThreeSeparatePanels() {
        val panes = CoveLayout.panes(1248, 820, 1f, listOf(Fold(824, 836, true), Fold(412, 422, true)))
        assertEquals(3, panes.size)
        assertEquals(402, panes[0].width)
        assertEquals(432, panes[1].x)
        assertEquals(814, panes[1].x + panes[1].width)
        assertEquals(846, panes[2].x)
    }

    @Test fun tabletopAndNarrowSplitAvoidCreases() {
        val parts = CoveLayout.panes(720, 800, 1f, listOf(Fold(390, 390, false)))
        assertEquals(2, parts.size)
        assertEquals(380, parts[0].height)
        assertEquals(400, parts[1].y)
        val narrow = CoveLayout.panes(480, 680, 1f, listOf(Fold(80, 94, true)))
        assertEquals(listOf(Pane(104, 0, 376, 680)), narrow)
    }

    @Test fun rotatedTrifoldAndPixelDensity() {
        for (vertical in listOf(true, false)) {
            val hinges = listOf(Fold(750, 780, vertical), Fold(1510, 1550, vertical))
            val panes = CoveLayout.panes(2340, 2300, 2.75f, hinges)
            assertEquals(3, panes.size)
            for (p in panes) {
                for (hinge in hinges) {
                    val start = if (vertical) p.x else p.y
                    val end = start + if (vertical) p.width else p.height
                    assertTrue(end < hinge.low || start > hinge.high)
                }
            }
        }
    }
}
