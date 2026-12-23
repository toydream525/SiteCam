package com.sitecam.app.core.watermark.renderer

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import com.sitecam.app.core.watermark.engine.WatermarkLayoutResult
import com.sitecam.app.core.watermark.engine.watermarkPaint

/** The sole drawing path for the live preview, saved photos and video overlay textures. */
object WatermarkCanvasPainter {
    fun draw(canvas: Canvas, layout: WatermarkLayoutResult) {
        // The opacity setting affects the background; text remains legible.
        val alpha = ((layout.opacity.takeIf { it.isFinite() } ?: 1f).coerceIn(0f,1f) * 255).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun fill(color: Int) { paint.color = color; paint.alpha = alpha }
        val transparent = layout.opacity <= 0f
        if (!transparent) {
            fill(layout.cardColor)
            canvas.drawRoundRect(layout.cardRect, layout.cornerRadius, layout.cornerRadius, paint)
            fill(layout.accentColor)
            layout.headerRect?.let { canvas.drawRect(it,paint) }
            layout.accentBarRect?.let { canvas.drawRect(it,paint) }
            layout.decorations.forEach { fill(it.color); canvas.drawRect(it.rect,paint) }
        }
        for(line in layout.lines) {
            val labelPaint=watermarkPaint(line.textSize,line.labelColor,true,layout.fontId).apply { this.alpha = 255 }
            val valuePaint=watermarkPaint(line.textSize,line.textColor,line.isBold,layout.fontId).apply { this.alpha = 255 }
            if (layout.opacity <= .3f) {
                fun outline(text: String, x: Float, source: Paint) {
                    val rgb = source.color
                    val luminance = Color.red(rgb) * 299 + Color.green(rgb) * 587 + Color.blue(rgb) * 114
                    val stroke = Paint(source).apply {
                        color = if (luminance < 128000) Color.WHITE else Color.BLACK
                        this.alpha = 210
                        style = Paint.Style.STROKE
                        strokeWidth = (line.textSize * .09f).coerceAtLeast(1f)
                        strokeJoin = Paint.Join.ROUND
                    }
                    canvas.drawText(text, x, line.y, stroke)
                }
                if(line.label.isNotEmpty()) outline(line.label,line.x,labelPaint)
                outline(line.value,line.x+labelPaint.measureText(line.label),valuePaint)
            }
            if(line.label.isNotEmpty()) canvas.drawText(line.label,line.x,line.y,labelPaint)
            canvas.drawText(line.value,line.x+labelPaint.measureText(line.label),line.y,valuePaint)
        }
    }
}
