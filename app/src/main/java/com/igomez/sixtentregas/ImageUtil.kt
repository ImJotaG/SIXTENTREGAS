package com.igomez.sixtentregas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Prepara la foto para subirla: lado mayor hasta 2560 px y JPEG 88% (se siguen viendo bien los detalles de un daño).
 * Gira la foto según cómo estaba el celular. Una foto queda en ~700 KB (antes 3264 px / 92% ~1,5 MB: tardaba el doble en subir).
 */
object ImageUtil {
    private const val MAX_SIDE = 2560
    private const val QUALITY = 88

    fun compress(context: Context, uri: Uri): ByteArray = compress(context, uri, MAX_SIDE, QUALITY)

    /** Para mandar por mail: más chica (lado mayor y calidad a elección) */
    fun compress(context: Context, uri: Uri, maxSide: Int, quality: Int): ByteArray {
        val cr = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2

        val bmp = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalStateException("No se pudo leer la imagen")

        val rotation = runCatching {
            cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        }.getOrDefault(0)

        val longSide = max(bmp.width, bmp.height)
        val scale = if (longSide > maxSide) maxSide.toFloat() / longSide else 1f
        val finalBmp = if (scale < 1f || rotation != 0) {
            val m = Matrix().apply {
                if (scale < 1f) postScale(scale, scale)
                if (rotation != 0) postRotate(rotation.toFloat())
            }
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        } else bmp

        val bytes = ByteArrayOutputStream().use {
            finalBmp.compress(Bitmap.CompressFormat.JPEG, quality, it)
            it.toByteArray()
        }
        if (finalBmp !== bmp) finalBmp.recycle()
        bmp.recycle()
        return bytes
    }
}
