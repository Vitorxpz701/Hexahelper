package com.exemplo.hexahelper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

class HintView(context: Context) : View(context) {

    private var hint: Hint? = null

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 44f
        setShadowLayer(8f, 0f, 0f, Color.BLACK)
    }

    fun show(h: Hint?) {
        hint = h
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val h = hint ?: return
        if (h.fx >= 0f) {
            val fx = h.fx * width
            val fy = h.fy * height
            val tx = h.tx * width
            val ty = h.ty * height
            ring.color = Color.YELLOW
            canvas.drawCircle(fx, fy, 70f, ring)
            ring.color = Color.GREEN
            canvas.drawCircle(tx, ty, 70f, ring)
            ring.color = Color.WHITE
            canvas.drawLine(fx, fy, tx, ty, ring)
        }
        canvas.drawText(h.why, 40f, 180f, label)
    }
}
