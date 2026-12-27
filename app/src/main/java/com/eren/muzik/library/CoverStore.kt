package com.eren.muzik.library

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.os.Environment
import android.provider.MediaStore
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import androidx.core.graphics.scale
import androidx.core.net.toUri
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Kapaklar files/covers altında 300 ve 1080 piksel. Aynı kapak bir kez saklanır: ad, içeriğin özetidir. */
class CoverStore(private val context: Context) : CoverMaker {
    private val dir = File(context.filesDir, "covers")

    fun small(key: String) = File(dir, "${key}_300.jpg")
    fun large(key: String) = File(dir, "${key}_1080.jpg")

    /** Saklanan büyük kapağın kısa kenarı, piksel; dosya yoksa 0. */
    fun side(key: String): Int = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(large(key).path, it) }.let { minOf(it.outWidth, it.outHeight).coerceAtLeast(0) }

    /** Büyük kapağı galeriye, Resimler/Müzik klasörüne kopyalar. */
    suspend fun keepInGallery(key: String, name: String): Boolean = withContext(Dispatchers.IO) {
        val file = large(key)
        if (!file.isFile) return@withContext false
        val images = context.contentResolver
        val row = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(80).ifEmpty { "Kapak" } + ".jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Müzik")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = images.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, row) ?: return@withContext false
        try {
            images.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: throw IOException()
            images.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            true
        } catch (_: IOException) {
            // Yarım kalan kayıt galeride boş görünmesin.
            images.delete(uri, null, null)
            false
        }
    }

    /** Ekranda kötü duran kapak: küçük, kare değil ya da çevresi düz renkli çerçeve (YouTube resmi). */
    fun isPoor(key: String): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(large(key).path, options)
        val short = minOf(options.outWidth, options.outHeight)
        if (short < POOR || maxOf(options.outWidth, options.outHeight) > short * 1.08f) return true
        val bitmap = BitmapFactory.decodeFile(small(key).path) ?: return true
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return CoverFrame.isFramed(pixels, bitmap.width, bitmap.height)
    }

    override suspend fun make(uri: String): Cover? {
        val parsed = uri.toUri()
        val embedded = embeddedPicture(parsed)
        val key: String
        val bitmap: Bitmap
        if (embedded != null) {
            key = digest(embedded)
            cached(key)?.let { return it }
            bitmap = decode(embedded) ?: return null
        } else {
            // Dosyada yoksa sistem aynı klasördeki kapak resmine bakar.
            bitmap = try {
                context.contentResolver.loadThumbnail(parsed, Size(LARGE, LARGE), null)
            } catch (_: IOException) {
                return null
            }
            key = digest(uri.toByteArray())
        }
        return store(key, bitmap)
    }

    /** İnternetten gelen resim; çözülemezse null. [square] ise ortasından kare kesilir. */
    fun makeFrom(bytes: ByteArray, square: Boolean = false): Cover? {
        val key = digest(bytes)
        return cached(key) ?: decode(bytes)?.let { store(key, if (square) it.centerSquare() else it) }
    }

    private fun Bitmap.centerSquare(): Bitmap {
        val side = minOf(width, height)
        return Bitmap.createBitmap(this, (width - side) / 2, (height - side) / 2, side, side)
    }

    private fun store(key: String, bitmap: Bitmap): Cover {
        val small = bitmap.fitInto(SMALL)
        write(bitmap.fitInto(LARGE), large(key))
        write(small, small(key))
        return Cover(key, small.dominantColor())
    }

    private fun embeddedPicture(uri: Uri): ByteArray? = try {
        MediaMetadataRetriever().use { reader ->
            reader.setDataSource(context, uri)
            reader.embeddedPicture
        }
    } catch (_: RuntimeException) {
        null // Bozuk ya da tanınmayan dosya; kapaksız sayılır.
    }

    private fun cached(key: String): Cover? {
        if (!large(key).isFile) return null
        return BitmapFactory.decodeFile(small(key).path)?.let { Cover(key, it.dominantColor()) }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val side = maxOf(options.outWidth, options.outHeight)
        if (side <= 0) return null
        // Dev kapakları belleğe tam boy açma, ama hedefin altına da inme.
        var sample = 1
        while (side / (sample * 2) >= LARGE) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Oran korunur, küçük resim büyütülmez. */
    private fun Bitmap.fitInto(side: Int): Bitmap {
        val scale = side.toFloat() / maxOf(width, height)
        if (scale >= 1) return this
        return scale((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
    }

    private fun Bitmap.dominantColor(): Int? {
        val tiny = copy(Bitmap.Config.ARGB_8888, false).scale(48, 48)
        val pixels = IntArray(48 * 48)
        tiny.getPixels(pixels, 0, 48, 0, 0, 48, 48)
        return DominantColor.of(pixels)
    }

    /** Yarım dosya kalmasın diye geçici ada yazılıp taşınır. */
    private fun write(bitmap: Bitmap, target: File) {
        dir.mkdirs()
        val temp = File.createTempFile("kapak", null, dir)
        try {
            temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
            if (!temp.renameTo(target)) throw IOException("Kapak yazılamadı: $target")
        } finally {
            temp.delete()
        }
    }

    private fun digest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes).take(10).joinToString("") { "%02x".format(it) }

    private companion object {
        const val SMALL = 300
        const val LARGE = 1080
        const val POOR = 700
    }
}
