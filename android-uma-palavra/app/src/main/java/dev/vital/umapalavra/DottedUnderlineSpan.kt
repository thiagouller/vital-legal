package dev.vital.umapalavra

import android.graphics.Canvas
import android.graphics.Paint
import android.text.style.ReplacementSpan
import kotlin.math.roundToInt

/**
 * Pinta a palavra escolhida e marca ela com pontinhos embaixo.
 *
 * O sublinhado pontilhado existe porque o laranja sozinho some para quem
 * não enxerga bem a diferença de cor: a marca precisa estar na forma também,
 * não só na cor.
 */
class DottedUnderlineSpan(
    private val color: Int,
    private val dotRadius: Float,
    private val dotGap: Float,
    private val dropBelowBaseline: Float
) : ReplacementSpan() {

    private val dots = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = this@DottedUnderlineSpan.color
    }

    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        paint.getFontMetricsInt()?.let { metrics ->
            fm?.ascent = metrics.ascent
            fm?.descent = metrics.descent
            fm?.top = metrics.top
            fm?.bottom = metrics.bottom
        }
        return paint.measureText(text, start, end).roundToInt()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        val previous = paint.color
        paint.color = color
        canvas.drawText(text, start, end, x, y.toFloat(), paint)
        paint.color = previous

        val width = paint.measureText(text, start, end)
        val lineY = y + dropBelowBaseline
        var cx = x + dotRadius
        while (cx <= x + width - dotRadius) {
            canvas.drawCircle(cx, lineY, dotRadius, dots)
            cx += dotGap
        }
    }
}
