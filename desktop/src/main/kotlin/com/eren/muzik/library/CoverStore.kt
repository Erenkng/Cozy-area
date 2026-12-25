package com.eren.muzik.library

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** Kapaklar; telefondakiyle aynı düzen ve aynı adlar: 300 ve 1080 piksel, ad içeriğin özeti. */
class CoverStore(private val dir: File, /** Dosyadaki gömülü ya da yanındaki kapak. */ private val find: suspend (String) -> ByteArray?) : CoverMaker {
    fun small(key: String) = File(dir, "${key}_300.jpg")
    fun large(key: String) = File(dir, "${key}_1080.jpg")

    override suspend fun make(uri: String): Cover? = find(uri)?.let { makeFrom(it) }

    fun makeFrom(bytes: ByteArray, square: Boolean = false): Cover? {
        val key = MessageDigest.getInstance("SHA-256").digest(bytes).take(16).joinToString("") { "%02x".format(it) }
        if (large(key).exists() && small(key).exists()) return ImageIO.read(small(key))?.let { Cover(key, color(it)) }
        val image = try {
            ImageIO.read(bytes.inputStream())
        } catch (_: IOException) {
            null
        } ?: return null
        val shown = if (!square) image else minOf(image.width, image.height).let { image.getSubimage((image.width - it) / 2, (image.height - it) / 2, it, it) }
        dir.mkdirs()
        write(fit(shown, LARGE), large(key))
        val small = fit(shown, SMALL)
        write(small, small(key))
        return Cover(key, color(small))
    }

    /** Kapak küçük, kare değil ya da çerçeveli mi? */
    fun isPoor(key: String): Boolean {
        val image = large(key).takeIf { it.isFile }?.let(ImageIO::read) ?: return true
        val short = minOf(image.width, image.height)
        if (short < POOR || maxOf(image.width, image.height) > short * 1.08f) return true
        val small = ImageIO.read(small(key)) ?: return true
        return CoverFrame.isFramed(small.getRGB(0, 0, small.width, small.height, null, 0, small.width), small.width, small.height)
    }

    private fun color(image: BufferedImage): Int? {
        val side = 48
        val small = scale(image, side, side)
        return DominantColor.of(small.getRGB(0, 0, side, side, null, 0, side))
    }

    /** Küçük resim büyütülmez. */
    private fun fit(image: BufferedImage, most: Int): BufferedImage {
        val ratio = most.toDouble() / maxOf(image.width, image.height)
        return if (ratio >= 1) scale(image, image.width, image.height) else scale(image, (image.width * ratio).toInt().coerceAtLeast(1), (image.height * ratio).toInt().coerceAtLeast(1))
    }

    private fun scale(from: BufferedImage, width: Int, height: Int): BufferedImage {
        var now = from
        // Yarıdan fazla küçültme adım adım yapılır; tek seferde tırtıklanır.
        while (now.width > width * 2 && now.height > height * 2) now = draw(now, now.width / 2, now.height / 2)
        return draw(now, width, height)
    }

    private fun draw(from: BufferedImage, width: Int, height: Int) = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).also { to ->
        to.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(from, 0, 0, width, height, null)
            dispose()
        }
    }

    private fun write(image: BufferedImage, to: File) {
        // Bir albümün şarkıları aynı kapağı aynı anda yazabilir; herkes kendi geçici dosyasına yazar.
        val part = File.createTempFile("kapak", null, dir)
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        ImageIO.createImageOutputStream(part).use { out ->
            writer.output = out
            writer.write(null, IIOImage(image, null, null), writer.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = 0.9f })
        }
        writer.dispose()
        Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private companion object {
        const val POOR = 480
        const val SMALL = 300
        const val LARGE = 1080
    }
}
