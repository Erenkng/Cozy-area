package android.graphics

import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import javax.imageio.ImageIO

/** Kapakların renklerini okuyan ortak kod için. */
class Bitmap internal constructor(private val image: BufferedImage) {
    val width: Int get() = image.width
    val height: Int get() = image.height

    fun getPixels(to: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int) {
        image.getRGB(x, y, width, height, to, offset, stride)
    }

    fun recycle() = Unit
}

object BitmapFactory {
    class Options {
        var inSampleSize = 1
    }

    fun decodeFile(path: String, options: Options = Options()): Bitmap? = try {
        ImageIO.read(File(path))?.let { whole ->
            val sample = options.inSampleSize.coerceAtLeast(1)
            if (sample == 1) Bitmap(whole)
            else {
                val small = BufferedImage((whole.width / sample).coerceAtLeast(1), (whole.height / sample).coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB)
                for (y in 0 until small.height) for (x in 0 until small.width) small.setRGB(x, y, whole.getRGB(x * sample, y * sample))
                Bitmap(small)
            }
        }
    } catch (_: IOException) {
        null
    }
}
