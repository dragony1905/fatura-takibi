package com.dragony.faturatakibi.ui

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import androidx.annotation.ColorInt
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.dragony.faturatakibi.R

/** Small helpers for the Liquid Glass look. */
object Glass {

    /** Blurs the view's own content on Android 12+; does nothing on older versions. */
    fun blur(view: View, radius: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Api31.blur(view, radius)
    }

    fun clearBlur(view: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Api31.clear(view)
    }

    /** A rounded glass shape (pill when [radiusPx] is large) built in code. */
    fun shape(
        ctx: Context,
        @ColorInt fill: Int = ContextCompat.getColor(ctx, R.color.glass_fill),
        @ColorInt stroke: Int = ContextCompat.getColor(ctx, R.color.glass_stroke),
        radiusPx: Float = ctx.dp(999).toFloat(),
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fill)
        setStroke(ctx.dp(1), stroke)
    }

    /** A filled circle in [color]. */
    fun dot(@ColorInt color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private object Api31 {
        fun blur(view: View, radius: Float) {
            view.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
        }

        fun clear(view: View) {
            view.setRenderEffect(null)
        }
    }
}
