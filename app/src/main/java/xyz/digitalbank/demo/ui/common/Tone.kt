package xyz.digitalbank.demo.ui.common

import android.content.res.ColorStateList
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import xyz.digitalbank.demo.R
import java.util.Locale

/**
 * Semantic colour tone used by pills, icon bubbles and notification rows (light + dark aware via @color/tone_*).
 * Map backend `tone` values and statuses with [Tone.of].
 */
enum class Tone(@ColorRes val background: Int, @ColorRes val foreground: Int) {
    PRIMARY(R.color.tone_primary_bg, R.color.tone_primary_fg),
    SUCCESS(R.color.tone_success_bg, R.color.tone_success_fg),
    WARNING(R.color.tone_warning_bg, R.color.tone_warning_fg),
    DANGER(R.color.tone_danger_bg, R.color.tone_danger_fg),
    INFO(R.color.tone_info_bg, R.color.tone_info_fg),
    NEUTRAL(R.color.tone_neutral_bg, R.color.tone_neutral_fg);

    /** Tints a pill TextView (style Widget.DigitalBank.Pill). */
    fun applyPill(view: TextView) {
        val context = view.context
        view.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, background))
        view.setTextColor(ContextCompat.getColor(context, foreground))
    }

    /** Tints an icon bubble ImageView (style Widget.DigitalBank.IconBubble). */
    fun applyBubble(view: ImageView) {
        val context = view.context
        view.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, background))
        ImageViewCompat.setImageTintList(view, ColorStateList.valueOf(ContextCompat.getColor(context, foreground)))
    }

    companion object {
        /**
         * Backend tone ("primary"/"success"/"warning"/"danger"/"info") or status
         * (ACTIVE, COMPLETED, PAID, FUNDED, OK, WARNING, PENDING_REVIEW, FROZEN (info), FAILED, OVER, DECLINED, …).
         */
        @JvmStatic
        fun of(value: String?): Tone = when (value?.trim()?.uppercase(Locale.ROOT)) {
            "PRIMARY" -> PRIMARY
            "SUCCESS", "OK", "ACTIVE", "COMPLETED", "PAID", "FUNDED", "REFUNDED", "RECEIVED" -> SUCCESS
            "WARNING", "PENDING", "PENDING_REVIEW", "SUBMITTED", "DUE" -> WARNING
            "DANGER", "ERROR", "FAILED", "OVER", "DECLINED", "REJECTED", "OVERDUE" -> DANGER
            "INFO", "SENT", "SCHEDULED", "FROZEN" -> INFO
            else -> NEUTRAL
        }
    }
}

/** Shows [text] in a pill with the tone derived from [toneOrStatus] (hides the view when text is blank). */
fun TextView.showPill(text: String?, toneOrStatus: String? = text) {
    if (text.isNullOrBlank()) {
        visibility = android.view.View.GONE
        return
    }
    visibility = android.view.View.VISIBLE
    this.text = text
    Tone.of(toneOrStatus).applyPill(this)
}
