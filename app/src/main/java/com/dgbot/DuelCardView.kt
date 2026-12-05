package com.dgbot

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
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
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class DuelCardView(ctx: Context) : FrameLayout(ctx) {
    private val density = ctx.resources.displayMetrics.density
    private val frontBox: LinearLayout
    private val backBox: LinearLayout
    private val rankTv: TextView
    private val tierTv: TextView
    private val thumbIv: ImageView
    private val fallbackTv: TextView
    private val nameTv: TextView
    private val powerTv: TextView
    private val frameBg: GradientDrawable
    private val backBg: GradientDrawable

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        color = Color.parseColor("#33FFFFFF")
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenMatrix = Matrix()
    private val rect = RectF()
    private var sheenShader: LinearGradient? = null
    private var sheenW = 0
    private var sheenH = 0
    private var sheenPhase = 0f
    private var holoAnim: ValueAnimator? = null

    var cardItem: DropItem? = null
        private set
    var power: Int = 0
        private set
    var isHoloCard: Boolean = false
        private set
    var isFaceDown: Boolean = false
        private set

    init {
        setWillNotDraw(false)
        cameraDistance = 10000f * density
        elevation = dp(6f)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, out: Outline) {
                out.setRoundRect(0, 0, v.width, v.height, dp(10f))
            }
        }
        clipToOutline = true

        frameBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#251624"), Color.parseColor("#0D111A"))
        ).apply {
            cornerRadius = dp(10f)
            setStroke(dp(2.5f).toInt(), Color.parseColor("#60A5FA"))
        }

        frontBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6f).toInt(), dp(5f).toInt(), dp(6f).toInt(), dp(6f).toInt())
            background = frameBg
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        rankTv = TextView(ctx).apply {
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        tierTv = TextView(ctx).apply {
            textSize = 7.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(4f).toInt(), dp(1f).toInt(), dp(4f).toInt(), dp(1f).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#66000000"))
                cornerRadius = dp(4f)
            }
        }
        header.addView(rankTv)
        header.addView(tierTv)
        frontBox.addView(header)

        val artFrame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(4f).toInt()
                bottomMargin = dp(4f).toInt()
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#090D16"))
                cornerRadius = dp(6f)
                setStroke(dp(1f).toInt(), Color.parseColor("#334155"))
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, out: Outline) {
                    out.setRoundRect(0, 0, v.width, v.height, dp(6f))
                }
            }
            clipToOutline = true
        }
        fallbackTv = TextView(ctx).apply {
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        thumbIv = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        artFrame.addView(fallbackTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        artFrame.addView(thumbIv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        frontBox.addView(artFrame)

        nameTv = TextView(ctx).apply {
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        frontBox.addView(nameTv)

        val footer = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2f).toInt(), 0, 0)
        }
        powerTv = TextView(ctx).apply {
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE047"))
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        footer.addView(powerTv)
        frontBox.addView(footer)

        backBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#1E1B4B"), Color.parseColor("#0F172A"))
        ).apply {
            cornerRadius = dp(10f)
            setStroke(dp(2.5f).toInt(), Color.parseColor("#475569"))
        }
        backBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = backBg
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            addView(TextView(ctx).apply {
                text = "◆"
                textSize = 26f
                setTextColor(Color.parseColor("#EF4444"))
                gravity = Gravity.CENTER
            })
            addView(TextView(ctx).apply {
                text = "DG"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
            })
        }

        addView(frontBox)
        addView(backBox)
    }

    fun bind(item: DropItem, calcPower: Int, faceDown: Boolean = false) {
        cardItem = item
        power = calcPower
        isHoloCard = item.holo || item.holoCount > 0
        isFaceDown = faceDown

        val accent = DropsStore.tierColor(item.tier)
        val topTint = blendDark(accent, 0.24f)
        frameBg.colors = intArrayOf(topTint, Color.parseColor("#0D111A"))
        frameBg.setStroke(dp(2.5f).toInt(), accent)

        rankTv.text = if (item.rank > 0) "#${item.rank}" else "★"
        tierTv.text = if (isHoloCard) "HOLO" else item.tier.take(4).uppercase(Locale.getDefault())
        tierTv.setTextColor(if (isHoloCard) Color.parseColor("#E879F9") else accent)
        nameTv.text = item.name
        powerTv.text = "⚔ $calcPower"
        fallbackTv.text = item.name.take(2).uppercase(Locale.getDefault())
        fallbackTv.setTextColor(accent)

        frontBox.visibility = if (faceDown) View.GONE else View.VISIBLE
        backBox.visibility = if (faceDown) View.VISIBLE else View.GONE

        DropsStore.loadThumb(context, item.thumb, thumbIv) { ok ->
            thumbIv.visibility = if (ok) View.VISIBLE else View.GONE
            fallbackTv.visibility = if (ok) View.GONE else View.VISIBLE
        }
        updateHoloAnim()
        invalidate()
    }

    fun bindSleeve() {
        cardItem = null
        power = 0
        isHoloCard = false
        isFaceDown = true
        frontBox.visibility = View.GONE
        backBox.visibility = View.VISIBLE
        updateHoloAnim()
        invalidate()
    }

    fun flipReveal(onDone: (() -> Unit)? = null) {
        if (!isFaceDown) {
            onDone?.invoke()
            return
        }
        animate().rotationY(90f).setDuration(140).setInterpolator(DecelerateInterpolator())
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    isFaceDown = false
                    frontBox.visibility = View.VISIBLE
                    backBox.visibility = View.GONE
                    rotationY = -90f
                    updateHoloAnim()
                    invalidate()
                    animate().rotationY(0f).setDuration(160).setInterpolator(DecelerateInterpolator())
                        .setListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(a: Animator) {
                                animate().setListener(null)
                                onDone?.invoke()
                            }
                        }).start()
                }
            }).start()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        val inset = dp(4f)
        rect.set(inset, inset, w - inset, h - inset)
        canvas.drawRoundRect(rect, dp(7f), dp(7f), borderPaint)

        if (isHoloCard && !isFaceDown) {
            if (sheenShader == null || sheenW != w || sheenH != h) {
                sheenW = w
                sheenH = h
                sheenShader = LinearGradient(
                    -w.toFloat(), 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.parseColor("#2638BDF8"),
                        Color.parseColor("#3AE879F9"),
                        Color.parseColor("#26FDE047"),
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
        updateHoloAnim()
    }

    override fun onDetachedFromWindow() {
        holoAnim?.cancel()
        holoAnim = null
        super.onDetachedFromWindow()
    }

    private fun updateHoloAnim() {
        if (isHoloCard && !isFaceDown && isAttachedToWindow) {
            if (holoAnim == null) {
                holoAnim = ValueAnimator.ofFloat(0f, 1f).apply {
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
            holoAnim?.cancel()
            holoAnim = null
        }
    }

    private fun blendDark(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor + 15 * (1f - factor)).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor + 23 * (1f - factor)).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor + 42 * (1f - factor)).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun dp(v: Float) = v * density
}
