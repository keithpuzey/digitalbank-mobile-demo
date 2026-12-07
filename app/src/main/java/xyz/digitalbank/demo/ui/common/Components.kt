package xyz.digitalbank.demo.ui.common

import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.databinding.ComponentHubTileBinding
import xyz.digitalbank.demo.databinding.ComponentListRowBinding
import xyz.digitalbank.demo.databinding.ComponentSectionHeaderBinding
import xyz.digitalbank.demo.databinding.ComponentStatTileBinding
import java.math.BigDecimal

/** Binds a `component_list_row`. [amountUsd] is formatted with [MoneyFormat] (credits green with "+"). */
fun ComponentListRowBinding.bind(
    title: CharSequence?,
    subtitle: CharSequence?,
    @DrawableRes icon: Int,
    tone: Tone = Tone.PRIMARY,
    amountUsd: BigDecimal? = null,
    meta: CharSequence? = null,
    trailingText: CharSequence? = null,
) {
    rowTitle.text = title
    rowSubtitle.text = subtitle
    rowSubtitle.isVisible = !subtitle.isNullOrBlank()
    rowIcon.setImageResource(icon)
    tone.applyBubble(rowIcon)
    when {
        amountUsd != null -> {
            rowAmount.text = MoneyFormat.formatSigned(amountUsd)
            rowAmount.setTextColor(
                ContextCompat.getColor(root.context, if (amountUsd.signum() > 0) R.color.amount_positive else R.color.amount_negative),
            )
            rowAmount.isVisible = true
        }
        trailingText != null -> {
            rowAmount.text = trailingText
            rowAmount.setTextColor(ContextCompat.getColor(root.context, R.color.db_on_surface))
            rowAmount.isVisible = true
        }
        else -> rowAmount.isVisible = false
    }
    rowMeta.text = meta
    rowMeta.isVisible = !meta.isNullOrBlank()
}

/** Binds a `component_stat_tile` (KPI). */
fun ComponentStatTileBinding.bind(
    label: CharSequence,
    value: CharSequence,
    @DrawableRes icon: Int,
    tone: Tone = Tone.PRIMARY,
    sub: CharSequence? = null,
) {
    statLabel.text = label
    statValue.text = value
    statIcon.setImageResource(icon)
    tone.applyBubble(statIcon)
    statSub.text = sub
    statSub.isVisible = !sub.isNullOrBlank()
}

/** Binds a `component_hub_tile` and its click. */
fun ComponentHubTileBinding.bind(
    title: CharSequence,
    subtitle: CharSequence?,
    @DrawableRes icon: Int,
    tone: Tone = Tone.PRIMARY,
    onClick: () -> Unit,
) {
    tileTitle.text = title
    tileSubtitle.text = subtitle
    tileSubtitle.isVisible = !subtitle.isNullOrBlank()
    tileIcon.setImageResource(icon)
    tone.applyBubble(tileIcon)
    root.contentDescription = if (subtitle.isNullOrBlank()) title else "$title. $subtitle"
    root.setOnClickListener { onClick() }
}

/** Binds a `component_section_header`; the action is shown only when [actionText] and [onAction] are set. */
fun ComponentSectionHeaderBinding.bind(title: CharSequence, actionText: CharSequence? = null, onAction: (() -> Unit)? = null) {
    sectionTitle.text = title
    sectionAction.isVisible = actionText != null && onAction != null
    sectionAction.text = actionText
    sectionAction.setOnClickListener { onAction?.invoke() }
}
