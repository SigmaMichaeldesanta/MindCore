package com.mindcore.oss.design

import android.content.Context
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import com.mindcore.oss.R

/**
 * Typed Kotlin mirror of the MindCore Material 3 design tokens.
 */
object MindCoreDesignTokens {

    object Colors {
        @ColorInt fun brandBlue(context: Context) = ContextCompat.getColor(context, R.color.ms_color_blue)
        @ColorInt fun backgroundWithCard(context: Context) = ContextCompat.getColor(context, R.color.ms_color_background_with_card)
        @ColorInt fun cardSurface(context: Context) = ContextCompat.getColor(context, R.color.ms_color_card)
        @ColorInt fun elevatedSurface(context: Context) = ContextCompat.getColor(context, R.color.ms_color_background_elevated)
        @ColorInt fun labelPrimary(context: Context) = ContextCompat.getColor(context, R.color.ms_color_label_primary)
        @ColorInt fun labelSecondary(context: Context) = ContextCompat.getColor(context, R.color.ms_color_label_secondary)
        @ColorInt fun labelTertiary(context: Context) = ContextCompat.getColor(context, R.color.ms_color_label_tertiary)
        @ColorInt fun divider(context: Context) = ContextCompat.getColor(context, R.color.ms_color_divider)

        fun sweepOutlineStops(context: Context): IntArray {
            val c1 = ContextCompat.getColor(context, R.color.summary_item_outline_1)
            return intArrayOf(
                c1,
                ContextCompat.getColor(context, R.color.summary_item_outline_2),
                ContextCompat.getColor(context, R.color.summary_item_outline_3),
                ContextCompat.getColor(context, R.color.summary_item_outline_4),
                ContextCompat.getColor(context, R.color.summary_item_outline_5),
                ContextCompat.getColor(context, R.color.summary_item_outline_6),
                c1
            )
        }

        fun moodGradientStops(context: Context): IntArray = intArrayOf(
            ContextCompat.getColor(context, R.color.ms_mood_start),
            ContextCompat.getColor(context, R.color.ms_mood_mid),
            ContextCompat.getColor(context, R.color.ms_mood_end)
        )
    }

    object CornersDp {
        const val XS = 4f
        const val S = 8f
        const val M = 12f
        const val L = 16f
        const val XL = 20f
        const val XXL = 24f
        const val FULL = 72f
    }

    object SpacingDp {
        const val BOUNDARY = 12f
        const val SIDE_MARGIN = 16f
        const val CARD_PADDING = 16f
        const val DIVIDER_HAIRLINE = 0.33f
    }

    object TypographySp {
        const val MAIN_TITLE = 20f
        const val PAGE_TITLE = 24f
        const val DETAIL_TITLE = 20f
        const val CARD_TITLE = 16f
        const val BODY_L = 16f
        const val BODY = 14f
        const val DESCRIPTION = 12f
        const val CAPTION = 10f
    }
}
