package com.dragony.faturatakibi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import com.dragony.faturatakibi.Money
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.data.Category

/* ---------------- Units & colors ---------------- */

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.spf(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

@ColorInt
fun Context.colorOf(@ColorRes id: Int): Int = ContextCompat.getColor(this, id)

/* ---------------- Edge-to-edge ---------------- */

/**
 * Draws behind transparent system bars. [top] gets the status bar (and cutout) inset added to its
 * top padding, [bottom] the navigation bar / keyboard inset added to its bottom padding. Original
 * paddings are kept. Both may be the same view, or null.
 */
fun applyEdgeToEdge(activity: AppCompatActivity, top: View?, bottom: View?) {
    val window = activity.window
    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
    }
    val light = activity.resources.getBoolean(R.bool.light_bars)
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = light
        isAppearanceLightNavigationBars = light
    }
    if (top != null && top === bottom) {
        padWithInsets(top, padTop = true, padBottom = true)
    } else {
        top?.let { padWithInsets(it, padTop = true, padBottom = false) }
        bottom?.let { padWithInsets(it, padTop = false, padBottom = true) }
    }
}

private fun padWithInsets(view: View, padTop: Boolean, padBottom: Boolean) {
    val l = view.paddingLeft
    val t = view.paddingTop
    val r = view.paddingRight
    val b = view.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        v.setPadding(
            l + bars.left,
            if (padTop) t + bars.top else t,
            r + bars.right,
            if (padBottom) b + maxOf(bars.bottom, ime.bottom) else b,
        )
        insets
    }
    requestInsetsWhenAttached(view)
}

/**
 * For scrolling content inside MainActivity: keeps the view's bottom padding (e.g. @dimen/nav_clearance)
 * and adds the system navigation bar inset, so the last row clears the floating nav pill and FAB.
 * Use with android:clipToPadding="false".
 */
fun padForBottomNav(view: View) {
    val b = view.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, b + bars.bottom)
        insets
    }
    requestInsetsWhenAttached(view)
}

internal fun requestInsetsWhenAttached(view: View) {
    if (view.isAttachedToWindow) ViewCompat.requestApplyInsets(view)
    else view.doOnAttach { ViewCompat.requestApplyInsets(it) }
}

/* ---------------- Badges & status ---------------- */

/** Shows the category emoji in a soft circle tinted with the category color (~22% alpha). */
fun categoryBadge(view: TextView, category: Category) {
    val ctx = view.context
    view.text = category.emoji
    view.gravity = Gravity.CENTER
    val bg = ContextCompat.getDrawable(ctx, R.drawable.bg_circle)?.mutate()
    bg?.setTint(ColorUtils.setAlphaComponent(category.color, 56))
    view.background = bg
    view.contentDescription = ctx.getString(category.labelRes)
}

/** Tints a view's background (e.g. a bg_circle dot) with [color]. */
fun tintBackground(view: View, @ColorInt color: Int) {
    val bg = view.background?.mutate() ?: ContextCompat.getDrawable(view.context, R.drawable.bg_circle)?.mutate()
    bg?.setTint(color)
    view.background = bg
}

/** Overdue (<0) red, due soon (0..3 days) amber, later indigo. */
@ColorInt
fun dueColor(ctx: Context, daysLeft: Long): Int = ContextCompat.getColor(
    ctx,
    when {
        daysLeft < 0 -> R.color.status_overdue
        daysLeft <= 3 -> R.color.status_due
        else -> R.color.status_upcoming
    }
)

/* ---------------- Motion ---------------- */

fun animationsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

/**
 * Counts a money amount up from 0 to [target]. Returns the running animator (cancel it before
 * starting another on the same view), or null when it set the text immediately.
 */
fun animateMoney(view: TextView, target: Double, animate: Boolean = true): ValueAnimator? {
    val ctx = view.context
    if (!animate || !animationsEnabled() || target <= 0.0) {
        view.text = Money.format(ctx, target)
        return null
    }
    return ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 900L
        interpolator = DecelerateInterpolator(2f)
        addUpdateListener {
            val f = it.animatedValue as Float
            view.text = if (f >= 1f) Money.format(ctx, target)
            else Money.format(ctx, Math.round(target * f).toDouble())
        }
        start()
    }
}

/** Soft fade + rise used when a screen's content first appears. */
fun View.revealUp(delayMs: Long = 0L) {
    if (!animationsEnabled()) return
    alpha = 0f
    translationY = context.dpf(14f)
    animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(420L)
        .setInterpolator(DecelerateInterpolator(2f)).start()
}

/* ---------------- Navigation ---------------- */

/** Opens the add/edit screen; [billId] 0 = new bill. */
fun openEditBill(ctx: Context, billId: Long = 0L) {
    val i = Intent(ctx, EditBillActivity::class.java)
    if (billId > 0) i.putExtra(MainActivity.EXTRA_BILL, billId)
    ctx.startActivity(i)
}
