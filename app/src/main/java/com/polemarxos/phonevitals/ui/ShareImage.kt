package com.polemarxos.phonevitals.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One stat drawn on a shared image: label, value and the tile's accent colour (ARGB). */
data class ShareStat(val label: String, val value: String, val color: Int)

/** Draws stats as a card image and opens Android's share sheet. */
object ShareImage {
    private const val W = 1080
    private const val PAD = 56f
    private const val GAP = 24f
    private const val TILE_H = 200f

    fun render(title: String, subtitle: String?, stats: List<ShareStat>, now: Long = System.currentTimeMillis()): Bitmap {
        val rows = (stats.size + 1) / 2
        val headerH = if (subtitle != null) 230f else 180f
        val h = (PAD + headerH + rows * TILE_H + (rows - 1).coerceAtLeast(0) * GAP + 150f).toInt()
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF0E1320.toInt())

        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Header: app name, title, period and phone.
        p.color = 0xFF4ADE80.toInt(); p.textSize = 34f; p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        c.drawText("PhoneVitals", PAD, PAD + 34f, p)
        p.color = 0xFFF1F5F9.toInt(); p.textSize = 64f
        c.drawText(title, PAD, PAD + 110f, p)
        p.typeface = Typeface.DEFAULT; p.textSize = 34f; p.color = 0xFF94A3B8.toInt()
        val device = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        if (subtitle != null) c.drawText(subtitle, PAD, PAD + 165f, p)
        c.drawText(device, PAD, PAD + (if (subtitle != null) 212f else 165f), p)

        // Tiles, two per row.
        val tileW = (W - 2 * PAD - GAP) / 2
        val top0 = PAD + headerH
        stats.forEachIndexed { i, s ->
            val x = PAD + (i % 2) * (tileW + GAP)
            val y = top0 + (i / 2) * (TILE_H + GAP)
            p.color = 0xFF1B2234.toInt(); p.style = Paint.Style.FILL
            c.drawRoundRect(RectF(x, y, x + tileW, y + TILE_H), 36f, 36f, p)
            p.color = s.color
            c.drawCircle(x + 46f, y + 62f, 11f, p)
            p.color = 0xFF94A3B8.toInt(); p.textSize = 36f; p.typeface = Typeface.DEFAULT
            c.drawText(fit(s.label, p, tileW - 110f), x + 74f, y + 75f, p)
            p.color = 0xFFF8FAFC.toInt(); p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            p.textSize = 66f
            while (p.measureText(s.value) > tileW - 80f && p.textSize > 30f) p.textSize -= 2f
            c.drawText(s.value, x + 40f, y + 155f, p)
        }

        // Footer with the date.
        p.typeface = Typeface.DEFAULT; p.textSize = 30f; p.color = 0xFF64748B.toInt()
        val date = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(now))
        c.drawText(date, PAD, h - 60f, p)
        p.textAlign = Paint.Align.RIGHT
        c.drawText("Shared from PhoneVitals", W - PAD, h - 60f, p)
        return bmp
    }

    private fun fit(text: String, p: Paint, max: Float): String {
        if (p.measureText(text) <= max) return text
        var t = text
        while (t.length > 1 && p.measureText("$t…") > max) t = t.dropLast(1)
        return "$t…"
    }

    fun share(ctx: Context, bmp: Bitmap, name: String = "phonevitals-stats.png") {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Share stats").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
