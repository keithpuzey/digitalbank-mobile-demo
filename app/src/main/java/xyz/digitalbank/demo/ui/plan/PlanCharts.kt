package xyz.digitalbank.demo.ui.plan

import android.content.Context
import android.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.google.android.material.color.MaterialColors
import xyz.digitalbank.demo.R
import xyz.digitalbank.demo.data.model.CategorySpend
import xyz.digitalbank.demo.data.model.TrendPoint
import xyz.digitalbank.demo.ui.common.MoneyFormat
import java.math.BigDecimal
import java.math.RoundingMode

/** MPAndroidChart setup for the Budgets & Insights screen (amounts converted to the display currency). */
object PlanCharts {

    private val PALETTE = intArrayOf(
        R.color.brand_primary, R.color.brand_teal, R.color.brand_warning, R.color.brand_danger,
        R.color.brand_success, R.color.tone_neutral_fg, R.color.brand_primary_dark, R.color.tone_info_fg,
    )

    fun color(context: Context, index: Int): Int {
        val base = ContextCompat.getColor(context, PALETTE[index % PALETTE.size])
        return if (index < PALETTE.size) base else ColorUtils.setAlphaComponent(base, 0x99)
    }

    private fun display(usd: BigDecimal?): Float = MoneyFormat.toDisplay(usd ?: BigDecimal.ZERO).toFloat()

    /** Compact axis labels in the display currency without decimals. */
    private val axisFormatter = object : ValueFormatter() {
        override fun getFormattedValue(value: Float): String {
            val currency = MoneyFormat.current.copy(decimals = 0)
            return MoneyFormat.formatDisplayAmount(BigDecimal(value.toDouble()).setScale(0, RoundingMode.HALF_UP), currency)
        }
    }

    /** Donut of spending per category; colours by index (same as the legend rows). */
    fun bindDonut(chart: PieChart, categories: List<CategorySpend>, total: BigDecimal?) {
        val context = chart.context
        val onSurface = MaterialColors.getColor(chart, com.google.android.material.R.attr.colorOnSurface)
        val surface = MaterialColors.getColor(chart, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT)
        val entries = categories.map { PieEntry(display(it.amount), it.name.orEmpty()) }
        val dataSet = PieDataSet(entries, "").apply {
            colors = categories.indices.map { color(context, it) }
            sliceSpace = 2f
            setDrawValues(false)
        }
        chart.apply {
            data = PieData(dataSet)
            description.isEnabled = false
            legend.isEnabled = false
            setDrawEntryLabels(false)
            isDrawHoleEnabled = true
            holeRadius = 62f
            transparentCircleRadius = 0f
            setHoleColor(surface)
            setCenterTextColor(onSurface)
            setCenterTextSize(16f)
            centerText = MoneyFormat.format(total ?: categories.fold(BigDecimal.ZERO) { s, c -> s + (c.amount ?: BigDecimal.ZERO) })
            isRotationEnabled = false
            setTouchEnabled(true)
            contentDescription = categories.joinToString(", ") { "${it.name}: ${MoneyFormat.format(it.amount)}" }
            invalidate()
        }
    }

    /** Grouped bars: spending vs income per month. */
    fun bindTrend(chart: BarChart, trend: List<TrendPoint>, spendingLabel: String, incomeLabel: String, emptyText: String) {
        val context = chart.context
        val onSurface = MaterialColors.getColor(chart, com.google.android.material.R.attr.colorOnSurface)
        val muted = MaterialColors.getColor(chart, com.google.android.material.R.attr.colorOnSurfaceVariant)
        chart.setNoDataText(emptyText)
        chart.setNoDataTextColor(muted)
        if (trend.isEmpty()) {
            chart.clear()
            return
        }
        val spending = BarDataSet(trend.mapIndexed { i, p -> BarEntry(i.toFloat(), display(p.spending)) }, spendingLabel).apply {
            color = ContextCompat.getColor(context, R.color.brand_danger)
            setDrawValues(false)
        }
        val income = BarDataSet(trend.mapIndexed { i, p -> BarEntry(i.toFloat(), display(p.income)) }, incomeLabel).apply {
            color = ContextCompat.getColor(context, R.color.brand_success)
            setDrawValues(false)
        }
        val groupSpace = 0.2f
        val barSpace = 0.04f
        val barWidth = 0.36f // (0.36 + 0.04) * 2 + 0.2 = 1
        chart.data = BarData(spending, income).apply { this.barWidth = barWidth }
        chart.groupBars(0f, groupSpace, barSpace)
        chart.xAxis.apply {
            position = XAxis.XAxisPosition.BOTTOM
            granularity = 1f
            isGranularityEnabled = true
            setCenterAxisLabels(true)
            axisMinimum = 0f
            axisMaximum = trend.size.toFloat()
            setDrawGridLines(false)
            textColor = muted
            valueFormatter = IndexAxisValueFormatter(trend.map { PlanRules.shortMonth(it.month, it.label) })
        }
        chart.axisLeft.apply {
            axisMinimum = 0f
            textColor = muted
            valueFormatter = axisFormatter
            gridColor = ColorUtils.setAlphaComponent(muted, 0x33)
        }
        chart.axisRight.isEnabled = false
        chart.legend.apply {
            textColor = onSurface
            verticalAlignment = Legend.LegendVerticalAlignment.TOP
            horizontalAlignment = Legend.LegendHorizontalAlignment.RIGHT
        }
        chart.description.isEnabled = false
        chart.setScaleEnabled(false)
        chart.setPinchZoom(false)
        chart.isDoubleTapToZoomEnabled = false
        chart.contentDescription = trend.joinToString(", ") {
            "${it.label ?: it.month}: $spendingLabel ${MoneyFormat.format(it.spending)}, $incomeLabel ${MoneyFormat.format(it.income)}"
        }
        chart.invalidate()
    }
}
