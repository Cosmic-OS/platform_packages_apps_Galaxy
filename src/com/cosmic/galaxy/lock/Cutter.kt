/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.lock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.max
import org.tensorflow.lite.Interpreter

/** Finds the thing somebody points at in a picture, on the phone itself. The model is MagicTouch, see assets/cutter.txt. */
class Cutter(context: Context) : Closeable {
    private val work = context.assets.openFd("cutter.tflite").use { file ->
        val model = FileInputStream(file.fileDescriptor).use { it.channel.map(FileChannel.MapMode.READ_ONLY, file.startOffset, file.declaredLength) }
        Interpreter(model, Interpreter.Options().setNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)))
    }

    /** For each place in a square of [SIDE], row by row, how sure it is that it belongs to one of the things at [places]. */
    fun cut(picture: Bitmap, places: List<PointF>): FloatArray {
        val square = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        Canvas(square).drawBitmap(picture, null, Rect(0, 0, SIDE, SIDE), Paint(Paint.FILTER_BITMAP_FLAG))
        val pixels = IntArray(SIDE * SIDE).also { square.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
        val input = ByteBuffer.allocateDirect(SIDE * SIDE * 4 * 4).order(ByteOrder.nativeOrder())
        val output = ByteBuffer.allocateDirect(SIDE * SIDE * 4).order(ByteOrder.nativeOrder())
        val all = FloatArray(SIDE * SIDE)
        for (place in places) {
            input.rewind()
            for (i in pixels.indices) {
                val pixel = pixels[i]
                input.putFloat((pixel shr 16 and 0xFF) / 255f)
                input.putFloat((pixel shr 8 and 0xFF) / 255f)
                input.putFloat((pixel and 0xFF) / 255f)
                // The fourth colour is a dot where somebody points.
                val x = i % SIDE - place.x * SIDE
                val y = i / SIDE - place.y * SIDE
                input.putFloat(if (x * x + y * y <= DOT * DOT) 1f else 0f)
            }
            input.rewind()
            output.rewind()
            work.run(input, output)
            output.rewind()
            for (i in all.indices) all[i] = max(all[i], output.getFloat())
        }
        return all
    }

    override fun close() = work.close()

    companion object {
        const val SIDE = 512
        private const val DOT = 4f
    }
}
