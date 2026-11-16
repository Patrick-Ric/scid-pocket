package io.github.patrickric.scidpocket.ui

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Own icons that are not in material-icons-core (the extended set would add several MB). */
object AppIcons {
    /**
     * "History": a clock with an arrow going back round it (path of the Material icon "history",
     * Apache-2.0), as Patrick's model (16.11.); drawn in one colour, tinted with the theme colour.
     */
    val History: ImageVector by lazy {
        val path = PathParser().parsePathString(
            "M13,3c-4.97,0 -9,4.03 -9,9L1,12l3.89,3.89 0.07,0.14L9,12L6,12c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 " +
                "-3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9" +
                "s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08L13.5,8L12,8z",
        ).toNodes()
        ImageVector.Builder("History", 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = path,
            fill = SolidColor(Color.Black),
        ).build()
    }
}
