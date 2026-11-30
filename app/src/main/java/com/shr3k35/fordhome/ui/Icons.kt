package com.shr3k35.fordhome.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Icônes au trait (mêmes tracés que les maquettes), sans dépendance supplémentaire. */
object Ico {
    private fun stroke(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in paths) {
            b.addPath(
                pathData = addPathNodes(p),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    private const val LOCK_BODY = "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z"

    val Refresh = stroke("refresh", "M20 11a8 8 0 1 0-2.3 5.7", "M20 4v7h-7")
    val Lock = stroke("lock", LOCK_BODY, "M8 11V7a4 4 0 0 1 8 0v4")
    val LockOpen = stroke("lock_open", LOCK_BODY, "M8 11V7a4 4 0 0 1 7.6-1.8")
    val Power = stroke("power", "M12 3v9", "M6.3 6.3a8 8 0 1 0 11.4 0")
    val Battery = stroke(
        "battery",
        "M4 7h14a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z",
        "M22 11v2", "M11 9l-2 3h4l-2 3",
    )
    val Fuel = stroke(
        "fuel",
        "M4 21V5a2 2 0 0 1 2-2h7a2 2 0 0 1 2 2v16", "M3 21h13",
        "M15 10h2a2 2 0 0 1 2 2v5a1.5 1.5 0 0 0 3 0V9l-3-3",
    )
    val Car = stroke("car", "M5 16v-4l2-5h10l2 5v4", "M3 16h18v3H3z")
    val Chart = stroke("chart", "M5 20V11", "M11 20V5", "M17 20v-7", "M2 20h20")
    val Left = stroke("left", "M15 6l-6 6 6 6")
    val Right = stroke("right", "M9 6l6 6-6 6")
    val Logout = stroke("logout", "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4", "M16 17l5-5-5-5", "M21 12H9")
    val Gauge = stroke("gauge", "M4 16a8 8 0 1 1 16 0", "M12 16l4-4", "M4 16h2", "M18 16h2")
    val Journal = stroke(
        "journal",
        "M8 6h11", "M8 12h11", "M8 18h11",
        "M4 6h.01", "M4 12h.01", "M4 18h.01",
    )
    val Calendar = stroke(
        "calendar",
        "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
        "M16 3v4", "M8 3v4", "M3 11h18",
    )
}
