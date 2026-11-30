package com.andplay.app.ui.kit

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.andplay.app.R
import kotlin.math.max

/** Static light behind the translucent panels. The blur never touches interactive content. */
class FrostedBackdrop(
    context: Context,
    attrs: AttributeSet?,
) : View(context, attrs) {
    private val blue = Paint()
    private val mint = Paint()

    init {
        val radius = 32 * resources.displayMetrics.density
        setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        if (w == 0 || h == 0) return
        val radius = max(w, h) * 0.64f
        blue.shader = RadialGradient(w * 0.03f, h * 0.18f, radius, context.getColor(R.color.andplay_glass_blue), 0, Shader.TileMode.CLAMP)
        mint.shader = RadialGradient(w * 0.91f, h * 0.63f, radius, context.getColor(R.color.andplay_glass_mint), 0, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPaint(blue)
        canvas.drawPaint(mint)
    }
}
