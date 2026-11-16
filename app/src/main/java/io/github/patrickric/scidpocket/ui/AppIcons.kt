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

    /** "Live": a point with waves on both sides (path of the Material icon "sensors", Apache-2.0), for Broadcast. */
    val Live: ImageVector by lazy {
        val path = PathParser().parsePathString(
            "M7.76,16.24C6.67,15.16 6,13.66 6,12s0.67,-3.16 1.76,-4.24l1.42,1.42C8.45,9.9 8,10.9 8,12c0,1.1 0.45,2.1 1.17,2.83L7.76,16.24z" +
                "M16.24,16.24C17.33,15.16 18,13.66 18,12s-0.67,-3.16 -1.76,-4.24l-1.42,1.42C15.55,9.9 16,10.9 16,12c0,1.1 -0.45,2.1 -1.17,2.83L16.24,16.24z" +
                "M12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2s2,-0.9 2,-2S13.1,10 12,10z" +
                "M20,12c0,2.21 -0.9,4.21 -2.35,5.65l1.42,1.42C20.88,17.26 22,14.76 22,12s-1.12,-5.26 -2.93,-7.07l-1.42,1.42C19.1,7.79 20,9.79 20,12z" +
                "M6.35,6.35L4.93,4.93C3.12,6.74 2,9.24 2,12s1.12,5.26 2.93,7.07l1.42,-1.42C4.9,16.21 4,14.21 4,12S4.9,7.79 6.35,6.35z",
        ).toNodes()
        ImageVector.Builder("Live", 24.dp, 24.dp, 24f, 24f).addPath(pathData = path, fill = SolidColor(Color.Black)).build()
    }
}
