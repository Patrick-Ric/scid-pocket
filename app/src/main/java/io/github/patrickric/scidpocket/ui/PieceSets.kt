package io.github.patrickric.scidpocket.ui

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.caverock.androidsvg.SVG
import java.util.zip.ZipInputStream

/**
 * The piece sets of DroidFish (Patrick 16.11.: "Figurensätze"): SVG files in zip archives
 * (assets/pieces/<name>.zip, from DroidFishApp/src/main/assets/pieces), drawn with AndroidSVG into
 * pictures of the square size, as DroidFish's PieceSet does. "cburnett" (the Lichess look) is built
 * in as vector paths (PieceGraphics.kt) and stays the default.
 */
object PieceSets {
    const val DEFAULT = "cburnett"

    /** All sets, the built-in one first; the names are the names of the sets (not translated). */
    val NAMES = listOf(
        DEFAULT, "merida", "merida_new", "alpha", "leipzig", "chesscases", "kilfiger", "magnetic", "maya",
        "alfonso", "chessicons", "chessmonk", "freestaunton", "metaltops", "pirat", "regular", "wikimedia",
    )

    private const val TAG = "PieceSets"
    private val FILES = listOf("", "wk", "wq", "wr", "wb", "wn", "wp", "bk", "bq", "br", "bb", "bn", "bp")

    @Volatile private var assets: AssetManager? = null
    private val svgs = HashMap<String, Array<SVG?>>()
    /** Pictures by set and size in pixels; only the last few sizes are kept (board, dragged piece, icons). */
    private val images = object : LinkedHashMap<String, Array<ImageBitmap?>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Array<ImageBitmap?>>?) = size > 8
    }

    fun init(a: AssetManager) { assets = a }

    /** The picture of [piece] (Piece.WKING ...) in [set] at [sizePx] pixels, or null for the built-in set. */
    @Synchronized
    fun image(set: String, piece: Int, sizePx: Int): ImageBitmap? {
        if (set == DEFAULT || sizePx <= 0 || piece !in 1..12) return null
        val key = "$set@$sizePx"
        images[key]?.let { return it[piece] }
        val table = svgs.getOrPut(set) { load(set) }
        if (table.all { it == null }) return null
        val out = arrayOfNulls<ImageBitmap>(13)
        for (i in 1..12) {
            val svg = table[i] ?: continue
            val bm = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            Canvas(bm).drawPicture(svg.renderToPicture(), Rect(0, 0, sizePx, sizePx))
            out[i] = bm.asImageBitmap()
        }
        images[key] = out
        return out[piece]
    }

    private fun load(set: String): Array<SVG?> {
        val table = arrayOfNulls<SVG>(13)
        val a = assets ?: return table
        try {
            ZipInputStream(a.open("pieces/$set.zip")).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    val i = FILES.indexOf(e.name.removeSuffix(".svg"))
                    if (i > 0 && e.name.endsWith(".svg")) {
                        try { table[i] = SVG.getFromInputStream(zis.readBytes().inputStream()) } catch (ex: Exception) { Log.w(TAG, "$set/${e.name}", ex) }
                    }
                    zis.closeEntry()
                }
            }
        } catch (ex: Exception) {
            Log.w(TAG, "cannot read piece set $set", ex)
        }
        return table
    }
}
