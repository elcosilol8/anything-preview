package dev.rotalexdev.anything.preview.engine.paint

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/*
 * PNG export via javax.imageio (JVM surface) plus dependency-free PPM.
 * This is the one deliberately JVM-specific file in the paint package;
 * the IR and rasterizer above it stay platform-neutral.
 */
public object ImageExport {
    /** Encodes [buffer] as PNG bytes. */
    public fun toPngBytes(buffer: ArgbBuffer): ByteArray {
        val image = BufferedImage(buffer.width, buffer.height, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, buffer.width, buffer.height, buffer.pixels, 0, buffer.width)
        val out = ByteArrayOutputStream()
        check(ImageIO.write(image, "png", out)) { "no PNG writer available in this JRE" }
        return out.toByteArray()
    }

    /** Writes [buffer] as a PNG file, creating parent directories. */
    public fun writePng(buffer: ArgbBuffer, file: File) {
        file.parentFile?.mkdirs()
        file.writeBytes(toPngBytes(buffer))
    }

    /** Decodes PNG/JPEG bytes back into a buffer; null when undecodable. */
    public fun fromImageBytes(bytes: ByteArray): ArgbBuffer? {
        val image = ImageIO.read(bytes.inputStream()) ?: return null
        val buffer = ArgbBuffer(image.width, image.height)
        image.getRGB(0, 0, image.width, image.height, buffer.pixels, 0, image.width)
        return buffer
    }

    /**
     * Binary PPM (P6). Alpha is composited over [background] because PPM
     * has no alpha channel; useful for golden files diffable by any tool.
     */
    public fun toPpmBytes(buffer: ArgbBuffer, background: ArgbColor = ArgbColor.WHITE): ByteArray {
        val header = "P6\n${buffer.width} ${buffer.height}\n255\n".toByteArray(Charsets.US_ASCII)
        val body = ByteArray(buffer.width * buffer.height * 3)
        var index = 0
        for (y in 0 until buffer.height) {
            for (x in 0 until buffer.width) {
                val color = blendColors(background, buffer.get(x, y), BlendMode.SRC_OVER)
                body[index++] = color.red.toByte()
                body[index++] = color.green.toByte()
                body[index++] = color.blue.toByte()
            }
        }
        return header + body
    }

    public fun writePpm(buffer: ArgbBuffer, file: File, background: ArgbColor = ArgbColor.WHITE) {
        file.parentFile?.mkdirs()
        file.writeBytes(toPpmBytes(buffer, background))
    }
}

/** Convenience: render + PNG in one call (the CLI PNG surface). */
public fun DisplayList.renderToPng(rasterizer: Rasterizer = Rasterizer()): ByteArray =
    ImageExport.toPngBytes(rasterizer.render(this))
