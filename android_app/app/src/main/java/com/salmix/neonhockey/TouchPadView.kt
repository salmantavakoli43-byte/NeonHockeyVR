package com.salmix.neonhockey

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

class TouchPadView(context: Context) : View(context) {
    var playerId: Int = 1
        set(value) {
            field = value
            invalidate()
        }

    var touchControlEnabled: Boolean = true
    var normX: Float = 0f
    var normY: Float = 0f
    var onPadChanged: ((Float, Float) -> Unit)? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#06B6D4")
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        strokeWidth = 2f
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    private val rect = RectF()

    fun updatePreview(px: Float, py: Float) {
        normX = max(-1f, min(1f, px))
        normY = max(-1f, min(1f, py))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val accent = if (playerId == 1) Color.parseColor("#06B6D4") else Color.parseColor("#EC4899")
        borderPaint.color = accent

        rect.set(6f, 6f, w - 6f, h - 6f)
        canvas.drawRoundRect(rect, 32f, 32f, bgPaint)

        // Crosshair & grid
        canvas.drawLine(w / 2f, 16f, w / 2f, h - 16f, gridPaint)
        canvas.drawLine(16f, h / 2f, w - 16f, h / 2f, gridPaint)
        canvas.drawCircle(w / 2f, h / 2f, min(w, h) * 0.25f, gridPaint.apply { style = Paint.Style.STROKE })
        gridPaint.style = Paint.Style.FILL

        canvas.drawRoundRect(rect, 32f, 32f, borderPaint)

        val pad = 44f
        val cx = (w / 2f) + normX * (w / 2f - pad)
        val cy = (h / 2f) + normY * (h / 2f - pad)

        glowPaint.color = accent
        glowPaint.alpha = 70
        canvas.drawCircle(cx, cy, 48f, glowPaint)

        dotPaint.color = accent
        canvas.drawCircle(cx, cy, 28f, dotPaint)
        canvas.drawCircle(cx, cy, 28f, ringPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!touchControlEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val w = max(1f, width.toFloat())
                val h = max(1f, height.toFloat())
                val nx = ((event.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                val ny = ((event.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                normX = nx
                normY = ny
                onPadChanged?.invoke(nx, ny)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
