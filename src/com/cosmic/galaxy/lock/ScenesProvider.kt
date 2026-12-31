/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.lock

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.ImageDecoder
import android.util.Size
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Hands somebody's own picture to the lock screen, which may show it before the phone was ever unlocked. */
class ScenesProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val name = uri.lastPathSegment
        if (mode != "r" || name != BACK && name != FRONT) throw FileNotFoundException()
        return ParcelFileDescriptor.open(file(context!!, name), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/webp"
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    companion object {
        const val BACK = "back"
        const val FRONT = "front"

        private fun file(context: Context, name: String) = File(context.createDeviceProtectedStorageContext().filesDir, "scene_$name.webp")

        /** Keeps the picture at [from] as somebody's own scene, no larger than a screen can show. What stood in front goes. */
        fun keep(context: Context, from: Uri) {
            val picture = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, from)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val much = max(info.size.width / 2000f, info.size.height / 3200f)
                if (much > 1) decoder.setTargetSize((info.size.width / much).roundToInt(), (info.size.height / much).roundToInt())
            }
            write(context, BACK, picture)
            file(context, FRONT).delete()
        }

        fun has(context: Context) = file(context, BACK).exists()

        /** How large the picture is, or null if there is none. */
        fun size(context: Context): Size? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file(context, BACK).path, options)
            return if (options.outWidth > 0) Size(options.outWidth, options.outHeight) else null
        }

        /** What stands in front, small, or null if nothing does. */
        fun front(context: Context): Bitmap? = BitmapFactory.decodeFile(file(context, FRONT).path, BitmapFactory.Options().apply { inSampleSize = 8 })

        /**
         * Puts whatever is at [places] in front of the clock, or nothing if there are none. Each place goes from 0 to 1 across and
         * down the picture. Says whether anything was found there. Unless somebody pointed at it, what is found has to be [likely]:
         * neither a speck nor everything.
         */
        fun stand(context: Context, places: List<PointF>, likely: Boolean = false): Boolean {
            if (places.isEmpty()) {
                file(context, FRONT).delete()
                return false
            }
            val picture = BitmapFactory.decodeFile(file(context, BACK).path) ?: return false
            val shape = Cutter(context).use { cutter -> cutter.cut(picture, places) }
            val share = shape.count { it > 0.5f } / shape.size.toFloat()
            if (share < 0.002f || likely && share !in 0.04f..0.6f) return false
            val pixels = IntArray(Cutter.SIDE * Cutter.SIDE) { i ->
                // The edge is a little soft where the model isn't sure. That much is left of it, and nothing of its doubts elsewhere.
                val sure = min(max((shape[i] - 0.4f) / 0.4f, 0f), 1f)
                (sure * sure * (3 - 2 * sure) * 255).toInt() shl 24
            }
            val small = Bitmap.createBitmap(pixels, Cutter.SIDE, Cutter.SIDE, Bitmap.Config.ARGB_8888)
            val front = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
            Canvas(front).apply {
                drawBitmap(picture, 0f, 0f, null)
                drawBitmap(small, null, Rect(0, 0, front.width, front.height), Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
            }
            write(context, FRONT, front)
            return true
        }

        private fun write(context: Context, name: String, picture: Bitmap) {
            val whole = file(context, name)
            val part = File(whole.path + ".part")
            part.outputStream().use { picture.compress(Bitmap.CompressFormat.WEBP_LOSSY, 94, it) }
            if (!part.renameTo(whole)) throw java.io.IOException("Could not keep the picture")
        }
    }
}
