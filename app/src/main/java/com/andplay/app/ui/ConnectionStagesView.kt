package com.andplay.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.widget.AppCompatButton
import com.andplay.app.R
import com.andplay.app.diagnostics.ConnectionProgress
import com.andplay.app.diagnostics.ConnectionProgress.StepState
import com.andplay.app.diagnostics.ConnectionStage
import kotlin.math.roundToInt

/** Shows each observed stage independently, including the Bluetooth path bypassed by a bench connection. */
class ConnectionStagesView(
    context: Context,
    attrs: AttributeSet?,
) : LinearLayout(context, attrs) {
    private data class Row(
        val marker: TextView,
        val status: TextView,
    )

    internal data class Status(
        val state: StepState?,
        @StringRes val label: Int? = null,
        val showWirelessDebuggingAction: Boolean = false,
    )

    private val rows: List<Row>
    private val wirelessDebuggingButton =
        AppCompatButton(context, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.andplay_open_wireless_debugging)
            setAllCaps(false)
            minHeight = resources.getDimensionPixelSize(R.dimen.ui_touch_min)
            setTextColor(context.getColor(R.color.ui_btn_secondary_text))
            setBackgroundResource(R.drawable.ui_btn_secondary)
            visibility = View.GONE
        }
    private var previousStates: List<Status>? = null

    init {
        orientation = VERTICAL
        setBackgroundResource(R.drawable.bg_andplay_glass)
        setPadding(dp(18), dp(15), dp(18), dp(13))
        addView(
            label(16f, R.color.ui_text).apply {
                setTypeface(null, Typeface.BOLD)
                setText(R.string.andplay_connection_stages)
                isAccessibilityHeading = true
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) },
        )
        val carPlayRows = ConnectionProgress.LAYERS.map { addStageRow(stageLabel(it)) }
        val helperRow = addStageRow(R.string.andplay_authorize)
        addView(
            wirelessDebuggingButton,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(33)
                bottomMargin = dp(8)
            },
        )
        rows = carPlayRows + listOf(helperRow, addStageRow(R.string.andplay_cluster))
        render(null, bypassBluetooth = false, streaming = false)
    }

    private fun addStageRow(
        @StringRes title: Int,
    ): Row {
        val marker =
            label(12f, R.color.andplay_glass_ink).apply {
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        val name = label(14f, R.color.andplay_glass_ink).apply { setText(title) }
        val status = label(12f, R.color.andplay_glass_muted).apply { gravity = Gravity.END }
        val row =
            LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                isScreenReaderFocusable = true
                minimumHeight = dp(33)
                addView(marker, LayoutParams(dp(23), dp(23)).apply { marginEnd = dp(10) })
                addView(name, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
                addView(status, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            }
        addView(row)
        return Row(marker, status)
    }

    internal fun setOnOpenWirelessDebugging(listener: () -> Unit) {
        wirelessDebuggingButton.setOnClickListener { listener() }
    }

    internal fun render(
        progress: ConnectionProgress.Progress?,
        bypassBluetooth: Boolean,
        streaming: Boolean,
        helper: Status = Status(StepState.PENDING),
        instrument: Status = Status(StepState.PENDING),
    ) {
        val states =
            ConnectionProgress.LAYERS.mapIndexed { index, stage ->
                val state = progress?.steps?.get(index)?.state ?: StepState.PENDING
                Status(
                    when {
                        progress != null && bypassBluetooth && stage == ConnectionStage.BLUETOOTH -> null
                        streaming && stage == ConnectionStage.STREAMING -> StepState.DONE
                        else -> state
                    },
                )
            } + listOf(helper, instrument)
        val prior = previousStates
        if (states == prior) return
        previousStates = states
        wirelessDebuggingButton.visibility = if (helper.showWirelessDebuggingAction) View.VISIBLE else View.GONE
        states.forEachIndexed { index, status ->
            if (prior != null && prior[index] == status) return@forEachIndexed
            val state = status.state
            val row = rows[index]
            val label =
                status.label ?: when (state) {
                    StepState.DONE -> R.string.andplay_stage_done
                    StepState.ACTIVE -> R.string.andplay_stage_active
                    StepState.FAILED -> R.string.andplay_stage_failed
                    StepState.STOPPED -> R.string.andplay_stage_stopped
                    StepState.PENDING -> R.string.andplay_stage_pending
                    null -> R.string.andplay_stage_skipped
                }
            val tone =
                when (state) {
                    StepState.DONE -> R.color.ui_ok_text
                    StepState.ACTIVE -> R.color.ui_accent_text
                    StepState.FAILED -> R.color.ui_error_text
                    else -> R.color.andplay_glass_muted
                }
            val fill =
                when (state) {
                    StepState.DONE -> R.color.ui_ok_tint
                    StepState.ACTIVE -> R.color.ui_accent_tint
                    StepState.FAILED -> R.color.ui_error_tint
                    else -> R.color.andplay_glass_track
                }
            row.status.setText(label)
            row.status.setTextColor(context.getColor(tone))
            row.marker.setTextColor(context.getColor(tone))
            row.marker.text =
                when (state) {
                    StepState.DONE -> "✓"
                    StepState.FAILED -> "!"
                    null -> "–"
                    else -> (index + 1).toString()
                }
            row.marker.background =
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(context.getColor(fill))
                    if (state == StepState.ACTIVE) setStroke(dp(1), context.getColor(tone))
                }
            if (prior != null && isShown && ValueAnimator.areAnimatorsEnabled()) {
                row.marker.animate().cancel()
                row.marker.alpha = 0.45f
                row.marker.scaleX = 0.82f
                row.marker.scaleY = 0.82f
                row.marker
                    .animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220)
                    .start()
            }
        }
    }

    private fun stageLabel(stage: ConnectionStage) =
        when (stage) {
            ConnectionStage.BLUETOOTH -> R.string.andplay_stage_bluetooth
            ConnectionStage.WIFI -> R.string.andplay_stage_wifi
            ConnectionStage.DISCOVERY -> R.string.andplay_stage_discovery
            ConnectionStage.PAIRING -> R.string.andplay_stage_pairing
            ConnectionStage.SETUP -> R.string.andplay_stage_setup
            ConnectionStage.CARWITH -> R.string.andplay_stage_carwith
            ConnectionStage.STREAMING -> R.string.andplay_stage_streaming
            else -> error("Unexpected connection stage: $stage")
        }

    private fun label(
        size: Float,
        color: Int,
    ) = TextView(context).apply {
        textSize = size
        setTextColor(context.getColor(color))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
