package com.example.facedetector.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.io.ByteArrayOutputStream

object ImageUtils {

    fun bitmapToByteArray(bitmap: Bitmap, quality: Int = 80): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return stream.toByteArray()
    }

    fun byteArrayToBitmap(byteArray: ByteArray): Bitmap {
        return BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size)
    }

    fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun scaleBitmap(bitmap: Bitmap, maxWidth: Int = 800, maxHeight: Int = 800): Bitmap {
        val width = bitmap.width
        val height = bitmap.height

        val scale = minOf(
            maxWidth.toFloat() / width,
            maxHeight.toFloat() / height
        )

        if (scale >= 1) return bitmap

        val newWidth = (width * scale).toInt()
        val newHeight = (height * scale).toInt()

        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    fun floatArrayToByteArray(floatArray: FloatArray): ByteArray {
        val byteArray = ByteArray(floatArray.size * 4)
        var index = 0
        for (value in floatArray) {
            val bits = value.toBits()
            byteArray[index++] = (bits shr 24).toByte()
            byteArray[index++] = (bits shr 16).toByte()
            byteArray[index++] = (bits shr 8).toByte()
            byteArray[index++] = bits.toByte()
        }
        return byteArray
    }

    fun byteArrayToFloatArray(byteArray: ByteArray): FloatArray {
        val floatArray = FloatArray(byteArray.size / 4)
        var index = 0
        for (i in floatArray.indices) {
            val bits = ((byteArray[index++].toInt() and 0xFF) shl 24) or
                    ((byteArray[index++].toInt() and 0xFF) shl 16) or
                    ((byteArray[index++].toInt() and 0xFF) shl 8) or
                    (byteArray[index++].toInt() and 0xFF)
            floatArray[i] = Float.fromBits(bits)
        }
        return floatArray
    }
}
