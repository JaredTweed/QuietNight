package dev.jaredtweed.quietnight

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors

/** Shared presentation for Quiet Night's full-screen activities. */
abstract class NightActivity : AppCompatActivity() {
    protected val colors by lazy { NightColors(this) }
    protected val widePage get() = resources.configuration.screenWidthDp >= 600

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        delegate.localNightMode = AppCompatDelegate.MODE_NIGHT_YES
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        window.statusBarColor = colors.background
        window.navigationBarColor = colors.background
    }

    protected fun pageScroll() = ScrollView(this).apply {
        setBackgroundColor(colors.background)
        isFillViewport = true
    }

    protected fun pageBody(scroll: ScrollView, bottomPadding: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(16), dp(20), dp(bottomPadding))
        scroll.addView(this, FrameLayout.LayoutParams(
            if (widePage) dp(560) else -1, -2, Gravity.CENTER_HORIZONTAL
        ))
    }

    protected fun applyPageInsets(view: View, scroll: ScrollView, onInsets: (Insets) -> Unit = {}) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            scroll.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            onInsets(bars)
            insets
        }
    }

    protected fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    protected fun text(value: String, size: Float = 14f, color: Int = colors.text, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            setLineSpacing(dp(3).toFloat(), 1f)
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

    protected fun heading(label: String, size: Float) = text(label, size).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        isAccessibilityHeading = true
    }

    protected fun LinearLayout.add(view: View, top: Int = 0) {
        addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
    }

    protected fun card(parent: LinearLayout, title: String): LinearLayout {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            add(heading(title, 18f))
        }
        parent.add(MaterialCardView(this).apply {
            radius = dp(24).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(colors.surface)
            strokeWidth = 0
            addView(content)
        }, 12)
        return content
    }

    protected fun button(label: String, primary: Boolean = false, action: () -> Unit) =
        MaterialButton(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            minHeight = dp(50)
            minimumWidth = 0
            setPadding(dp(14), dp(10), dp(14), dp(10))
            val foreground = if (primary) colors.onPrimary else colors.secondaryAccent
            setTextColor(ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(colors.secondary, foreground)
            ))
            backgroundTintList = ColorStateList.valueOf(if (primary) colors.primary else colors.surface)
            cornerRadius = dp(24)
            strokeWidth = if (primary) 0 else dp(1)
            strokeColor = ColorStateList.valueOf(colors.stroke)
            setOnClickListener { action() }
        }

    protected fun iconButton(icon: Int, label: String, action: (View) -> Unit) = button("") {}.apply {
        contentDescription = label
        setIconResource(icon)
        iconPadding = 0
        iconTint = ColorStateList.valueOf(colors.secondary)
        setPadding(dp(12), 0, dp(12), 0)
        strokeWidth = 0
        backgroundTintList = ColorStateList.valueOf(colors.background)
        setOnClickListener(action)
    }

    protected fun dialogContent() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), dp(8), dp(24), dp(8))
    }
}
