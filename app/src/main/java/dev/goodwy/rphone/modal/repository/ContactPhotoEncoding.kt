package dev.goodwy.rphone.modal.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.io.InputStream

private const val PHOTO_EDGE = 720

internal data class ContactPhotoDecode(val sample: Int, val width: Int, val height: Int)

internal fun contactPhotoDecode(width: Int, height: Int): ContactPhotoDecode? {
    if (width <= 0 || height <= 0) return null
    val edge = maxOf(width, height)
    if (edge <= PHOTO_EDGE) return ContactPhotoDecode(1, width, height)
    // Decode at most twice the target edge, retaining enough pixels for filtered scaling.
    val sample = Integer.highestOneBit(edge / PHOTO_EDGE)
    fun scaled(size: Int) = (size.toLong() * PHOTO_EDGE / edge).toInt().coerceAtLeast(1)
    return ContactPhotoDecode(sample, scaled(width), scaled(height))
}

internal fun encodeContactPhoto(open: () -> InputStream?): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val plan = contactPhotoDecode(bounds.outWidth, bounds.outHeight) ?: return null
    val options = BitmapFactory.Options().apply { inSampleSize = plan.sample }
    val source = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    try {
        val photo = source.scale(plan.width, plan.height)
        try {
            val output = ByteArrayOutputStream()
            if (!photo.compress(Bitmap.CompressFormat.JPEG, 90, output)) return null
            return output.toByteArray()
        } finally {
            if (photo !== source) photo.recycle()
        }
    } finally {
        source.recycle()
    }
}
