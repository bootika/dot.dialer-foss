package dev.goodwy.rphone.modal.repository

import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactPhotoEncodingDeviceTest {
    @Test fun fortyEightMegapixelPhotoKeepsBothEdgesInJpeg() {
        val png = landscape()
        val jpeg = requireNotNull(encodeContactPhoto { png.inputStream() })
        val image = requireNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size))
        try {
            assertEquals(720, image.width)
            assertEquals(540, image.height)
            check(Color.red(image.getPixel(5, 5)) < 20)
            check(Color.red(image.getPixel(714, 534)) > 235)
        } finally {
            image.recycle()
        }
    }

    @Test fun unreadableHeaderAndUnavailableSecondStreamFailClosed() {
        assertNull(encodeContactPhoto { byteArrayOf(1, 2).inputStream() })
        val png = landscape()
        var reads = 0
        assertNull(encodeContactPhoto { if (++reads == 1) png.inputStream() else null })
        assertEquals(2, reads)
    }

    // One grayscale scanline at a time so the fixture itself never allocates a 48 MP bitmap.
    private fun landscape(): ByteArray {
        val output = ByteArrayOutputStream()
        val stream = DataOutputStream(output)
        fun chunk(type: String, data: ByteArray) {
            val name = type.toByteArray()
            stream.writeInt(data.size)
            stream.write(name)
            stream.write(data)
            stream.writeInt(CRC32().apply { update(name); update(data) }.value.toInt())
        }
        stream.writeLong(0x89504E470D0A1A0AuL.toLong())
        val header = ByteArrayOutputStream()
        DataOutputStream(header).apply {
            writeInt(8000)
            writeInt(6000)
            write(byteArrayOf(8, 0, 0, 0, 0))
        }
        chunk("IHDR", header.toByteArray())
        val pixels = ByteArrayOutputStream()
        DeflaterOutputStream(pixels).use { compressed ->
            val row = ByteArray(8001)
            repeat(3000) { compressed.write(row) }
            row.fill(-1, 1)
            repeat(3000) { compressed.write(row) }
        }
        chunk("IDAT", pixels.toByteArray())
        chunk("IEND", byteArrayOf())
        return output.toByteArray()
    }
}
