package com.littlekt.graphics

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Saves this [Pixmap] to [file] as a PNG, creating its directories if needed. */
fun Pixmap.writePng(file: File) {
    val source = pixels.toArray()
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val argb = IntArray(width * height)
    for (i in argb.indices) {
        val offset = i * 4
        argb[i] =
            (source[offset + 3].toInt() and 0xff shl 24) or
                (source[offset].toInt() and 0xff shl 16) or
                (source[offset + 1].toInt() and 0xff shl 8) or
                (source[offset + 2].toInt() and 0xff)
    }
    image.setRGB(0, 0, width, height, argb, 0, width)
    file.absoluteFile.parentFile?.mkdirs()
    ImageIO.write(image, "png", file)
}
