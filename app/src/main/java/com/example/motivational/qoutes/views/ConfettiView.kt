package com.example.motivational.qoutes.views

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.example.motivational.qoutes.R
import kotlin.random.Random

class ConfettiView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private data class Piece(
        val x: Float, val y: Float, val fall: Float, val drift: Float,
        val angle: Float, val spin: Float, val color: Int, val circle: Boolean
    )

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = intArrayOf(
        context.getColor(R.color.ny_gold), Color.WHITE, Color.rgb(255, 143, 177), Color.rgb(127, 216, 255)
    )
    private var pieces = emptyArray<Piece>()
    private var animator: ValueAnimator? = null
    private var progress = 0f

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun play() {
        animator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) return

        // Fractions of the view size also work when Home starts before the first layout.
        pieces = Array(140) {
            Piece(
                x = Random.nextFloat(), y = -Random.nextFloat() * 0.55f,
                fall = 0.25f + Random.nextFloat() * 0.45f,
                drift = (Random.nextFloat() - 0.5f) * 100f * density,
                angle = Random.nextFloat() * 360f, spin = (Random.nextFloat() - 0.5f) * 720f,
                color = colors.random(), circle = Random.nextBoolean()
            )
        }
        progress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2800L
            interpolator = LinearInterpolator()
            addUpdateListener {
                progress = it.animatedFraction
                postInvalidateOnAnimation()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    pieces = emptyArray()
                    animator = null
                    invalidate()
                }
            })
        }
        animator?.start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val gravity = 1.35f * progress * progress
        for (piece in pieces) {
            val x = piece.x * width + piece.drift * progress
            val y = (piece.y + piece.fall * progress + gravity) * height - 6f * density
            paint.color = piece.color
            if (piece.circle) {
                canvas.drawCircle(x, y, 2.5f * density, paint)
            } else {
                canvas.save()
                canvas.rotate(piece.angle + piece.spin * progress, x, y)
                canvas.drawRect(x - 3f * density, y - 5f * density, x + 3f * density, y + 5f * density, paint)
                canvas.restore()
            }
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
