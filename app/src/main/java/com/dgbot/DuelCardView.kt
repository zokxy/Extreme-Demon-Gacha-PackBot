package com.dgbot

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

data class DuelCardData(
    val uid: Int,
    val id: String,
    val name: String,
    val tier: String,
    val type: String,
    val cost: Int,
    val ability: String,
    val abilityName: String,
    val abilityText: String,
    val abilityTarget: String,
    val atk: Int,
    val baseAtk: Int,
    val hp: Int,
    val maxHp: Int,
    val thumb: String,
    val token: Boolean,
    val ready: Boolean,
    val fresh: Boolean,
    val sacReady: Boolean,
    val safe: Boolean,
    val safeHits: Int,
    val zeroed: Boolean,
    val frozen: Boolean,
    val silenced: Boolean,
    val stolen: Boolean,
    val doom: Int,
    val lust: Int,
    val poison: Int,
    val boosted: Int,
    val learned: Int
)

class DuelCardView(ctx: Context, private val compact: Boolean = false) : FrameLayout(ctx) {
    private val density = ctx.resources.displayMetrics.density
    private val frontBox: LinearLayout
    private val backBox: LinearLayout
    private val costTv: TextView
    private val typeTv: TextView
    private val thumbIv: ImageView
    private val fallbackTv: TextView
    private val statusTv: TextView
    private val nameTv: TextView
    private val abNameTv: TextView
    private val abDescTv: TextView
    private val footRow: LinearLayout
    private val atkTv: TextView
    private val hpTv: TextView
    private val frameBg: GradientDrawable

    private val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = Color.parseColor("#22FFFFFF")
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenMatrix = Matrix()
    private val rect = RectF()
    private var sheenShader: LinearGradient? = null
    private var sheenW = 0
    private var sheenH = 0
    private var sheenPhase = 0f
    private var foilAnim: ValueAnimator? = null
    private var hasFoil = false
    private var isFaceDown = false

    init {
        setWillNotDraw(false)
        elevation = dp(if (compact) 4f else 7f)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, out: Outline) {
                out.setRoundRect(0, 0, v.width, v.height, dp(if (compact) 9f else 11f))
            }
        }
        clipToOutline = true

        frameBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#1D1A26"), Color.parseColor("#111017"))
        ).apply {
            cornerRadius = dp(if (compact) 9f else 11f)
            setStroke(dp(1.8f).toInt(), Color.parseColor("#60A5FA"))
        }

        val padH = dp(if (compact) 4.5f else 7f).toInt()
        val padV = dp(if (compact) 3.5f else 5.5f).toInt()
        frontBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            background = frameBg
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        costTv = TextView(ctx).apply {
            textSize = if (compact) 9.5f else 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#93C5FD"))
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        typeTv = TextView(ctx).apply {
            textSize = if (compact) 6.5f else 7.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(4f).toInt(), dp(1.2f).toInt(), dp(4f).toInt(), dp(1.2f).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A324B"))
                cornerRadius = dp(4f)
            }
        }
        header.addView(costTv)
        header.addView(typeTv)
        frontBox.addView(header)

        val artFrame = FrameLayout(ctx).apply {
            layoutParams = if (compact) {
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    topMargin = dp(2.5f).toInt()
                    bottomMargin = dp(2.5f).toInt()
                }
            } else {
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(48f).toInt()).apply {
                    topMargin = dp(4f).toInt()
                    bottomMargin = dp(4f).toInt()
                }
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B0A10"))
                cornerRadius = dp(5f)
                setStroke(dp(0.8f).toInt(), Color.parseColor("#2E2A3A"))
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, out: Outline) {
                    out.setRoundRect(0, 0, v.width, v.height, dp(5f))
                }
            }
            clipToOutline = true
        }

        fallbackTv = TextView(ctx).apply {
            textSize = if (compact) 13f else 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        thumbIv = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        statusTv = TextView(ctx).apply {
            textSize = if (compact) 8f else 9f
            setTextColor(Color.WHITE)
            setPadding(dp(3.5f).toInt(), dp(1f).toInt(), dp(3.5f).toInt(), dp(1f).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC0D0B14"))
                cornerRadius = dp(4f)
            }
            visibility = View.GONE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        artFrame.addView(fallbackTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        artFrame.addView(thumbIv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        artFrame.addView(
            statusTv,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
                marginStart = dp(2f).toInt()
                bottomMargin = dp(2f).toInt()
            }
        )
        frontBox.addView(artFrame)

        nameTv = TextView(ctx).apply {
            textSize = if (compact) 8.5f else 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        frontBox.addView(nameTv)

        abNameTv = TextView(ctx).apply {
            textSize = if (compact) 7.5f else 8.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        frontBox.addView(abNameTv)

        abDescTv = TextView(ctx).apply {
            textSize = if (compact) 6.5f else 8f
            setTextColor(Color.parseColor("#A1A1AA"))
            maxLines = if (compact) 1 else 3
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(0f, 0.96f)
            layoutParams = if (compact) {
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            } else {
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    topMargin = dp(1f).toInt()
                }
            }
        }
        frontBox.addView(abDescTv)

        footRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2f).toInt(), 0, 0)
        }
        atkTv = TextView(ctx).apply {
            textSize = if (compact) 9.5f else 11f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        hpTv = TextView(ctx).apply {
            textSize = if (compact) 9.5f else 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.END
        }
        footRow.addView(atkTv)
        footRow.addView(hpTv)
        frontBox.addView(footRow)

        backBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#7C3AED"), Color.parseColor("#4C1D95"))
            ).apply {
                cornerRadius = dp(if (compact) 7f else 9f)
                setStroke(dp(1.5f).toInt(), Color.parseColor("#A78BFA"))
            }
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            addView(TextView(ctx).apply {
                text = "😈"
                textSize = if (compact) 11f else 18f
                gravity = Gravity.CENTER
            })
        }

        addView(frontBox)
        addView(backBox)
    }

    fun bind(
        c: DuelCardData,
        onBoard: Boolean = false,
        isSelected: Boolean = false,
        isTarget: Boolean = false,
        dimmed: Boolean = false
    ) {
        isFaceDown = false
        frontBox.visibility = View.VISIBLE
        backBox.visibility = View.GONE

        val tierColor = DropsStore.tierColor(c.tier)
        val strokeColor = when {
            isTarget -> Color.parseColor("#F59E0B")
            isSelected -> Color.parseColor("#38BDF8")
            onBoard && c.ready -> Color.parseColor("#4ADE80")
            else -> tierColor
        }
        val strokeW = dp(if (isTarget || isSelected || (onBoard && c.ready)) 2.4f else 1.5f).toInt()
        val topTint = blendDark(if (c.type == "spell") Color.parseColor("#8B5CF6") else tierColor, 0.22f)
        frameBg.colors = intArrayOf(topTint, Color.parseColor("#111017"))
        frameBg.setStroke(strokeW, strokeColor)

        costTv.text = "⚡${c.cost}"
        typeTv.text = when {
            c.type == "spell" -> "SPELL"
            c.token -> "TOKEN"
            else -> "UNIT"
        }
        typeTv.setTextColor(
            Color.parseColor(
                when {
                    c.type == "spell" -> "#C4B5FD"
                    c.token -> "#E5E7EB"
                    else -> "#93C5FD"
                }
            )
        )

        nameTv.text = c.name
        abNameTv.text = if (c.silenced) "✕ ${c.abilityName}" else c.abilityName
        abNameTv.setTextColor(Color.parseColor(if (c.silenced) "#F87171" else "#D4D4D8"))
        abDescTv.text = c.abilityText
        abDescTv.visibility = if (!compact && c.abilityText.isNotBlank()) View.VISIBLE else View.GONE

        if (c.type == "spell") {
            footRow.visibility = View.GONE
        } else {
            footRow.visibility = View.VISIBLE
            atkTv.text = "⚔ ${c.atk}"
            atkTv.setTextColor(
                when {
                    c.zeroed -> Color.parseColor("#94A3B8")
                    c.atk > c.baseAtk -> Color.parseColor("#4ADE80")
                    else -> Color.parseColor("#FBBF24")
                }
            )
            val hpCur = c.hp.coerceAtLeast(0)
            hpTv.text = if (onBoard && c.maxHp > 0 && hpCur < c.maxHp) "❤ $hpCur/${c.maxHp}" else "❤ $hpCur"
            hpTv.setTextColor(Color.parseColor(if (hpCur < c.maxHp) "#FB7185" else "#F87171"))
        }

        val badges = buildStatusSummary(c)
        if (onBoard && badges.isNotEmpty()) {
            statusTv.text = badges
            statusTv.visibility = View.VISIBLE
        } else {
            statusTv.visibility = View.GONE
        }

        if (c.token) {
            thumbIv.visibility = View.GONE
            fallbackTv.visibility = View.VISIBLE
            fallbackTv.text = "▲"
            fallbackTv.setTextColor(Color.parseColor("#E5E7EB"))
        } else {
            fallbackTv.text = c.name.take(2).uppercase(Locale.getDefault())
            fallbackTv.setTextColor(tierColor)
            DropsStore.loadThumb(context, c.thumb, thumbIv) { ok ->
                thumbIv.visibility = if (ok) View.VISIBLE else View.GONE
                fallbackTv.visibility = if (ok) View.GONE else View.VISIBLE
            }
        }

        alpha = if (dimmed) 0.48f else 1f
        hasFoil = c.cost >= 8 || c.tier.equals("Mythic", true) || c.tier.equals("Apex", true)
        updateFoilAnim()
        invalidate()
    }

    fun bindSleeve() {
        isFaceDown = true
        hasFoil = false
        alpha = 1f
        frontBox.visibility = View.GONE
        backBox.visibility = View.VISIBLE
        updateFoilAnim()
        invalidate()
    }

    private fun buildStatusSummary(c: DuelCardData): String {
        val sb = StringBuilder()
        if (c.safe) sb.append("🛡")
        if (c.frozen) sb.append("❄")
        if (c.silenced) sb.append("🔇")
        if (c.stolen) sb.append("⇄")
        if (c.poison > 0) sb.append("☠${c.poison}")
        if (c.doom > 0) sb.append("⏳${c.doom}")
        if (c.lust > 0) sb.append("🔥")
        if (c.boosted > 0) sb.append("⚡")
        return sb.toString()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        val inset = dp(3f)
        rect.set(inset, inset, w - inset, h - inset)
        canvas.drawRoundRect(rect, dp(if (compact) 6f else 8f), dp(if (compact) 6f else 8f), innerBorderPaint)

        if (hasFoil && !isFaceDown) {
            if (sheenShader == null || sheenW != w || sheenH != h) {
                sheenW = w
                sheenH = h
                sheenShader = LinearGradient(
                    -w.toFloat(), 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.parseColor("#2438BDF8"),
                        Color.parseColor("#36E879F9"),
                        Color.parseColor("#24FDE047"),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0.25f, 0.42f, 0.50f, 0.58f, 0.75f),
                    Shader.TileMode.CLAMP
                )
                sheenPaint.shader = sheenShader
            }
            val shift = (sheenPhase * 2f - 1f) * w * 1.1f
            sheenMatrix.setTranslate(shift, 0f)
            sheenShader?.setLocalMatrix(sheenMatrix)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sheenPaint)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateFoilAnim()
    }

    override fun onDetachedFromWindow() {
        foilAnim?.cancel()
        foilAnim = null
        super.onDetachedFromWindow()
    }

    private fun updateFoilAnim() {
        if (hasFoil && !isFaceDown && isAttachedToWindow) {
            if (foilAnim == null) {
                foilAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 2600
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    interpolator = LinearInterpolator()
                    addUpdateListener {
                        sheenPhase = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            }
        } else {
            foilAnim?.cancel()
            foilAnim = null
        }
    }

    private fun blendDark(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor + 20 * (1f - factor)).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor + 18 * (1f - factor)).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor + 26 * (1f - factor)).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun dp(v: Float) = v * density
}
