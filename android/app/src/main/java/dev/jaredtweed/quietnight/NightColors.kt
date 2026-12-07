package dev.jaredtweed.quietnight

import android.content.Context
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors

/** Resolve one palette from the view or activity theme, including wallpaper colors. */
class NightColors(context: Context) {
    val background = MaterialColors.getColor(context, android.R.attr.colorBackground, context.getColor(R.color.gv_background))
    val surface = MaterialColors.getColor(context, MaterialR.attr.colorSurfaceContainerLow, context.getColor(R.color.gv_surface))
    val stroke = MaterialColors.getColor(context, MaterialR.attr.colorOutlineVariant, context.getColor(R.color.gv_surface_stroke))
    val text = MaterialColors.getColor(context, MaterialR.attr.colorOnSurface, context.getColor(R.color.gv_text_primary))
    val secondary = MaterialColors.getColor(context, MaterialR.attr.colorOnSurfaceVariant, context.getColor(R.color.gv_text_secondary))
    val primary = MaterialColors.getColor(context, MaterialR.attr.colorPrimary, context.getColor(R.color.gv_accent))
    val onPrimary = MaterialColors.getColor(context, MaterialR.attr.colorOnPrimary, context.getColor(R.color.gv_on_accent))
    val secondaryAccent = MaterialColors.getColor(context, MaterialR.attr.colorSecondary, context.getColor(R.color.gv_accent_text))
}
