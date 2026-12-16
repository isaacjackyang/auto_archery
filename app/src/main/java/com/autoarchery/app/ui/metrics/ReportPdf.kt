package com.autoarchery.app.ui.metrics

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.DeflaterOutputStream

/**
 * Stream one RGB image per PDF page. Drawing via Android's font fallback keeps
 * Traditional Chinese and mixed scripts readable without bundling a font.
 * Only a page bitmap, its compressed stream and the xref offsets are retained.
 */
internal class ReportPdf(private val output: OutputStream) {
    private var offset = 0L
    private val offsets = mutableListOf<Long>()
    private fun bytes(data: ByteArray) {
        output.write(data)
        offset += data.size
    }
    private fun ascii(value: String) = bytes(value.toByteArray(Charsets.US_ASCII))
    private fun begin() {
        offsets.add(offset)
        ascii("${offsets.size} 0 obj\n")
    }

    fun write(count: Int, draw: (Canvas, Int) -> Unit) {
        require(count > 0)
        ascii("%PDF-1.4\n")
        begin()
        ascii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        begin()
        ascii("<< /Type /Pages /Count $count /Kids [")
        repeat(count) { ascii("${3 + it * 3} 0 R ") }
        ascii("] >>\nendobj\n")
        val bitmap = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        try {
            repeat(count) { index ->
                val canvas = Canvas(bitmap)
                canvas.scale(2f, 2f)
                draw(canvas, index)
                val id = 3 + index * 3
                begin()
                ascii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 600 800] " +
                    "/Resources << /XObject << /Photo ${id + 2} 0 R >> >> /Contents ${id + 1} 0 R >>\nendobj\n")
                val content = "q 600 0 0 800 0 0 cm /Photo Do Q\n"
                begin()
                ascii("<< /Length ${content.length} >>\nstream\n${content}endstream\nendobj\n")
                begin()
                val compressed = rgb(bitmap)
                ascii("<< /Type /XObject /Subtype /Image /Width 1200 /Height 1600 /ColorSpace /DeviceRGB " +
                    "/BitsPerComponent 8 /Filter /FlateDecode /Length ${compressed.size} >>\nstream\n")
                bytes(compressed)
                ascii("\nendstream\nendobj\n")
            }
        } finally { bitmap.recycle() }
        val start = offset
        val size = offsets.size + 1
        ascii("xref\n0 $size\n0000000000 65535 f \n")
        for (pos in offsets) ascii("${pos.toString().padStart(10,'0')} 00000 n \n")
        ascii("trailer\n<< /Size $size /Root 1 0 R >>\nstartxref\n$start\n%%EOF\n")
    }

    private fun rgb(bitmap: Bitmap): ByteArray {
        val buffer = ByteArrayOutputStream()
        val row = IntArray(bitmap.width)
        val rgb = ByteArray(row.size * 3)
        DeflaterOutputStream(buffer).use { zip ->
            for (y in 0 until bitmap.height) {
                bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
                for ((i, pixel) in row.withIndex()) {
                    rgb[i*3] = (pixel ushr 16).toByte()
                    rgb[i*3+1] = (pixel ushr 8).toByte()
                    rgb[i*3+2] = pixel.toByte()
                }
                zip.write(rgb)
            }
        }
        return buffer.toByteArray()
    }
}
