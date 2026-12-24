/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.shelf

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** What goes along with the finger: the picture of a thing, or up to three on top of each other when there are more. */
internal class ShelfShadow(view: View, private val items: List<ShelfItem>, private val thumbs: Map<String, Bitmap>) : View.DragShadowBuilder(view) {
    private val d = view.resources.displayMetrics.density
    private val side = 92f * d
    private val room = 14f * d
    private val top = items.takeLast(3)

    override fun onProvideShadowMetrics(size: Point, touch: Point) {
        val all = (side + 2f * room).toInt()
        size.set(all, all)
        // A little above the finger, or it would hide it
        touch.set(all / 2, (all * 0.72f).toInt())
    }

    override fun onDrawShadow(canvas: Canvas) {
        val middle = side / 2f + room
        top.forEachIndexed { i, item ->
            val below = top.size - 1 - i
            canvas.save()
            canvas.rotate(if (below == 0) 0f else if (below == 1) -7f else 7f, middle, middle)
            val s = 1f - 0.05f * below
            canvas.scale(s, s, middle, middle)
            sheet(canvas, item, RectF(room, room, room + side, room + side))
            canvas.restore()
        }
        if (items.size < 2) return
        val r = 13f * d
        val x = room + side - r * 0.4f
        val y = room + r * 0.4f
        canvas.drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLUE })
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14f * d
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        canvas.drawText("${items.size}", x, y - (text.ascent() + text.descent()) / 2f, text)
    }

    private fun sheet(canvas: Canvas, item: ShelfItem, at: RectF) {
        val corner = 20f * d
        val thumb = thumbs[item.id]
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (thumb != null && item.kind == ShelfKind.Sticker) {
            val by = min(at.width() / thumb.width, at.height() / thumb.height)
            val w = thumb.width * by / 2f
            val h = thumb.height * by / 2f
            canvas.drawBitmap(thumb, null, RectF(at.centerX() - w, at.centerY() - h, at.centerX() + w, at.centerY() + h), paint)
            return
        }
        if (thumb != null) {
            val by = max(at.width() / thumb.width, at.height() / thumb.height)
            paint.shader = BitmapShader(thumb, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(by, by)
                    postTranslate(at.centerX() - thumb.width * by / 2f, at.centerY() - thumb.height * by / 2f)
                })
            }
            canvas.drawRoundRect(at, corner, corner, paint)
            return
        }
        paint.color = 0xFF23272E.toInt()
        canvas.drawRoundRect(at, corner, corner, paint)
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f * d
        }
        val pad = 11f * d
        val lines = if (item.kind == ShelfKind.Text) item.text.trim().split(Regex("\\s+")).fold(mutableListOf("")) { rows, word ->
            val longer = if (rows.last().isEmpty()) word else "${rows.last()} $word"
            if (text.measureText(longer) <= at.width() - 2f * pad) rows[rows.lastIndex] = longer else rows += word
            rows
        }.take(4) else listOf(if (item.kind == ShelfKind.Link) item.host else item.name)
        lines.forEachIndexed { i, line ->
            val cut = TextUtils.ellipsize(line, text, at.width() - 2f * pad, TextUtils.TruncateAt.END)
            canvas.drawText(cut, 0, cut.length, at.left + pad, at.top + pad + 12f * d + i * 17f * d, text)
        }
    }

    private companion object {
        const val BLUE = 0xFF2E86FF.toInt()
    }
}
