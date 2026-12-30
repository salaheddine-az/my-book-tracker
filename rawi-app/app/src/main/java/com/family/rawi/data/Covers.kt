package com.family.rawi.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withTranslation
import com.family.rawi.R
import java.io.File

/** Saves book covers, and designs one when a book has none. */
class Covers(private val context: Context) : Scanner.CoverMaker {
    private val dir = File(context.filesDir, "covers").apply { mkdirs() }

    override fun fromBytes(id: String, bytes: ByteArray): Cover? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        if (size.outWidth <= 0) return null
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / (sample * 2) >= MAX) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val k = MAX / maxOf(bmp.width, bmp.height).toFloat()
        return save(id, if (k < 1) bmp.scale((bmp.width * k).toInt(), (bmp.height * k).toInt()) else bmp)
    }

    fun fromUri(id: String, uri: Uri): Cover? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { fromBytes(id, it) }
    }.getOrNull()

    private fun save(id: String, bmp: Bitmap): Cover {
        val (field, accent) = CoverColors.of(bmp)
        return Cover(write(id, bmp), field, accent, false, bmp.width / bmp.height.toFloat())
    }

    override fun design(id: String, title: String, author: String): Cover {
        val n = 800
        val (field, accent) = CoverColors.forTitle(title)
        val bmp = createBitmap(n, n)
        val c = Canvas(bmp)
        c.drawColor(field)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        c.drawCircle(610f, 170f, 250f, p)
        val bold = ResourcesCompat.getFont(context, R.font.readex_700)
        val medium = ResourcesCompat.getFont(context, R.font.readex_500)
        fun text(s: String, size: Float, face: android.graphics.Typeface?, ink: Int, lines: Int) = StaticLayout.Builder
            .obtain(s, 0, s.length, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; color = ink }, n - 112)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, .94f).setIncludePad(false).build()
        val ink = 0xFFFFF6EE.toInt()
        val name = listOf(104f, 88f, 74f, 62f).map { text(title, it, bold, ink, 5) }.let { all -> all.firstOrNull { it.height < 360 && it.lineCount <= 4 } ?: all.last() }
        val by = text(author, 38f, medium, accent, 1)
        c.withTranslation(56f, n - 60f - by.height) { by.draw(this) }
        c.withTranslation(56f, n - 86f - by.height - name.height) { name.draw(this) }
        return Cover(write(id, bmp), field, accent, true)
    }

    /** A fresh file name each time, so image caches never show an old cover. */
    private fun write(id: String, bmp: Bitmap): String {
        val f = File(dir, "$id-${System.nanoTime().toString(36)}.jpg")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return f.path
    }

    fun deleteUnused(used: Set<String>) {
        dir.listFiles()?.filter { it.path !in used && System.currentTimeMillis() - it.lastModified() > 60_000 }?.forEach { it.delete() }
    }

    private companion object { const val MAX = 1200 }
}
