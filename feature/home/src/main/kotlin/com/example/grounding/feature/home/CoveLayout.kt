package com.example.grounding.feature.home

/** Pixel bounds relative to the usable window. Hinges can have zero thickness. */
data class Fold(
    val low: Int,
    val high: Int,
    val vertical: Boolean,
)

data class Pane(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

object CoveLayout {
    /** The idle screen has exactly one set of controls, even in a wide or folded window. */
    internal fun landingPane(
        w: Int,
        h: Int,
        density: Float,
        folds: List<Fold>,
    ): Pane {
        if (folds.isEmpty()) return Pane(0, 0, w, h)
        val usable = panes(w, h, density, folds)
        return if (usable.size == 3) usable[1] else usable.maxBy { it.width * it.height }
    }

    fun panes(
        w: Int,
        h: Int,
        density: Float,
        folds: List<Fold>,
    ): List<Pane> {
        val pad = (10 * density).toInt()

        fun intervals(
            size: Int,
            vertical: Boolean,
        ): List<Pair<Int, Int>> =
            buildList {
                var cursor = 0
                folds.filter { it.vertical == vertical && it.high > 0 && it.low < size }.sortedBy { it.low }.forEach {
                    if (it.low - pad > cursor) add(cursor to it.low - pad)
                    cursor = maxOf(cursor, it.high + pad)
                }
                if (cursor < size) add(cursor to size)
            }
        val xs = intervals(w, true)
        val ys = intervals(h, false)
        val physical =
            ys.flatMap { (top, bottom) ->
                xs.map { (left, right) -> Pane(left, top, right - left, bottom - top) }
            }
        if (folds.isNotEmpty() && physical.isNotEmpty()) {
            val usable = physical.filter { it.width >= density * 215 && it.height >= density * 180 }
            if (usable.isEmpty()) return listOf(physical.maxBy { it.width * it.height })
            return usable.take(3)
        }
        if (w >= 570 * density && w >= h * 0.86) {
            val mid = (w * 0.48).toInt()
            return listOf(Pane(0, 0, mid, h), Pane(mid, 0, w - mid, h))
        }
        return listOf(Pane(0, 0, w, h))
    }
}
