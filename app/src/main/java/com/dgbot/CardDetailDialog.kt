package com.dgbot

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

object CardDetailDialog {
    fun show(act: Activity, initialItem: DropItem, onChanged: () -> Unit) {
        var item = initialItem
        val dlg = Dialog(act)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val density = act.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val accent = DropsStore.tierColor(item.tier)

        val overlay = FrameLayout(act).apply {
            setBackgroundColor(Color.parseColor("#CC070B14"))
            setPadding(dp(12), dp(24), dp(12), dp(24))
        }

        val modal = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F172A"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#1E293B"))
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        val header = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(12), dp(8))
        }

        val titleCol = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(act).apply {
            text = if (item.rank > 0) "#${item.rank} ${item.name}" else item.name
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(act).apply {
            text = item.tier.uppercase(Locale.getDefault()) + if (item.holoCount > 0 || item.holo) " • HOLO" else ""
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            setPadding(0, dp(2), 0, 0)
        })
        header.addView(titleCol)

        val closeBtn = TextView(act).apply {
            text = "✕"
            textSize = 16f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(8).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { dlg.dismiss() }
        }
        header.addView(closeBtn)
        modal.addView(header)

        val scroll = ScrollView(act).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val body = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(16))
        }

        var rotX = 0f
        var rotY = 0f
        var animX: ValueAnimator? = null
        var animY: ValueAnimator? = null

        val cardWrap = FrameLayout(act).apply {
            layoutParams = LinearLayout.LayoutParams(dp(206), dp(296)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(6)
                bottomMargin = dp(10)
            }
            cameraDistance = 12000f * density
        }

        val frontFace = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#2A121C"), Color.parseColor("#11131C"))
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(3), accent)
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        frontFace.addView(LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(act).apply {
                text = if (item.rank > 0) "#${item.rank}" else "#"
                textSize = 20f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(act).apply {
                text = item.tier.uppercase(Locale.getDefault())
                textSize = 9.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(accent)
                setPadding(dp(6), dp(3), dp(6), dp(3))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#26000000"))
                    cornerRadius = dp(5).toFloat()
                    setStroke(dp(1), accent)
                }
            })
        })

        val thumbFrame = FrameLayout(act).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(110)
            ).apply { topMargin = dp(10) }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B0F1A"))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, out: Outline) {
                    out.setRoundRect(0, 0, v.width, v.height, dp(8).toFloat())
                }
            }
            clipToOutline = true
        }
        val fallbackTv = TextView(act).apply {
            text = item.name.take(2).uppercase(Locale.getDefault())
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            gravity = Gravity.CENTER
        }
        val cardIv = ImageView(act).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        thumbFrame.addView(fallbackTv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        thumbFrame.addView(cardIv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        DropsStore.loadThumb(act, item.thumb, cardIv) { ok ->
            cardIv.visibility = if (ok) View.VISIBLE else View.GONE
            fallbackTv.visibility = if (ok) View.GONE else View.VISIBLE
        }
        frontFace.addView(thumbFrame)

        frontFace.addView(TextView(act).apply {
            text = item.name
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 2
            setPadding(0, dp(12), 0, dp(4))
        })
        if (item.verifier.isNotBlank()) {
            frontFace.addView(TextView(act).apply {
                text = "Verified by ${item.verifier}"
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
            })
        }
        if (item.publisher.isNotBlank()) {
            frontFace.addView(TextView(act).apply {
                text = "Published by ${item.publisher}"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(2), 0, 0)
            })
        }

        val backFace = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(16), dp(16), dp(16))
            rotationY = 180f
            visibility = View.GONE
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#111827"), Color.parseColor("#1E1B2E"))
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(3), accent)
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(TextView(act).apply {
                text = "DEMON GACHA"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
            })
            addView(TextView(act).apply {
                text = if (item.rank > 0) "#${item.rank}" else "★"
                textSize = 36f
                setTypeface(null, Typeface.BOLD)
                setTextColor(accent)
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(6))
            })
            addView(TextView(act).apply {
                text = item.tier.uppercase(Locale.getDefault())
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            })
            addView(TextView(act).apply {
                text = "${item.normalCount} normal · ${item.holoCount} holo"
                textSize = 11.5f
                setTextColor(Color.parseColor("#CBD5E1"))
                gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, 0)
            })
        }

        cardWrap.addView(frontFace)
        cardWrap.addView(backFace)

        fun applyRotation() {
            cardWrap.rotationX = rotX
            cardWrap.rotationY = rotY
            val a = ((rotY % 360f) + 360f) % 360f
            val showBack = a > 90f && a < 270f
            frontFace.visibility = if (showBack) View.GONE else View.VISIBLE
            backFace.visibility = if (showBack) View.VISIBLE else View.GONE
        }

        var lastX = 0f
        var lastY = 0f
        cardWrap.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    animX?.cancel()
                    animY?.cancel()
                    lastX = e.rawX
                    lastY = e.rawY
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - lastX
                    val dy = e.rawY - lastY
                    lastX = e.rawX
                    lastY = e.rawY
                    rotY += dx * 0.65f
                    rotX = (rotX - dy * 0.4f).coerceIn(-35f, 35f)
                    applyRotation()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                else -> false
            }
        }

        body.addView(cardWrap)

        val ctrlRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(14))
        }

        fun smallAction(title: String, onClick: () -> Unit) = Button(act).apply {
            text = title
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            setOnClickListener { onClick() }
        }

        ctrlRow.addView(smallAction("Flip") {
            animY?.cancel()
            val target = rotY + 180f
            animY = ValueAnimator.ofFloat(rotY, target).apply {
                duration = 320
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    rotY = it.animatedValue as Float
                    applyRotation()
                }
                start()
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
        })

        ctrlRow.addView(smallAction("Reset") {
            animX?.cancel()
            animY?.cancel()
            animX = ValueAnimator.ofFloat(rotX, 0f).apply {
                duration = 260
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    rotX = it.animatedValue as Float
                    applyRotation()
                }
                start()
            }
            animY = ValueAnimator.ofFloat(rotY, 0f).apply {
                duration = 260
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    rotY = it.animatedValue as Float
                    applyRotation()
                }
                start()
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(10) }
        })

        ctrlRow.addView(TextView(act).apply {
            text = "Drag to spin"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
        })
        body.addView(ctrlRow)

        fun addInfoRow(label: String, value: String) {
            if (value.isBlank()) return
            val row = LinearLayout(act).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(4), 0, dp(4))
            }
            row.addView(TextView(act).apply {
                text = label
                textSize = 13f
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(dp(130), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            row.addView(TextView(act).apply {
                text = value
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F1F5F9"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            body.addView(row)
        }

        addInfoRow("Verifier", item.verifier)
        addInfoRow("Published by", item.publisher)
        if (item.levelId > 0L) addInfoRow("Level ID", item.levelId.toString())
        if (item.scoreValue > 0) {
            val sv = "${DropsStore.formatSpaced(item.scoreValue.toLong())} (${DropsStore.formatSpaced(item.holoScoreValue.toLong())} as a holo)"
            addInfoRow("Score value", sv)
        }
        if (item.aredlPoints > 0.0) {
            val ap = String.format(Locale.getDefault(), "%.1f", item.aredlPoints)
            addInfoRow("AREDL points", ap)
        }
        val copies = item.normalCount + item.holoCount
        if (item.yourScore > 0) {
            addInfoRow("Your score", "${DropsStore.formatSpaced(item.yourScore.toLong())} pts ($copies copies)")
        }
        addInfoRow("Drop chance", item.dropChance)
        addInfoRow("Holo chance", item.holoChance)
        addInfoRow("You own", "${item.normalCount} normal · ${item.holoCount} holo")
        if (item.tags.isNotEmpty()) addInfoRow("Tags", item.tags.joinToString(", "))

        if (item.description.isNotBlank()) {
            body.addView(TextView(act).apply {
                text = item.description
                textSize = 13f
                setTextColor(Color.parseColor("#CBD5E1"))
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(0, dp(10), 0, dp(12))
            })
        }

        val linksRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(10))
        }
        linksRow.addView(smallAction("▶ Verification video") {
            val url = item.videoUrl.ifEmpty {
                "https://www.youtube.com/results?search_query=" + Uri.encode("${item.name} verification gd")
            }
            runCatching { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        })
        linksRow.addView(smallAction("AREDL page ↗") {
            val url = item.aredlUrl.ifEmpty { "https://aredl.net" }
            runCatching { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
        })
        body.addView(linksRow)

        val bottomRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, 0)
        }
        val ownSummary = buildList {
            if (item.normalCount > 0) add("Normal ×${item.normalCount}")
            if (item.holoCount > 0) add("Holo ×${item.holoCount}")
        }.ifEmpty { listOf("×1") }.joinToString("  •  ")

        bottomRow.addView(TextView(act).apply {
            text = ownSummary
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })

        lateinit var favBtn: Button
        fun styleFav(fav: Boolean) {
            favBtn.text = if (fav) "★ Unfavorite" else "☆ Favorite"
            (favBtn.background as GradientDrawable).setColor(
                Color.parseColor(if (fav) "#312E81" else "#1E293B")
            )
        }
        favBtn = smallAction("") {
            favBtn.isEnabled = false
            DropsStore.toggleFavorite(act, item) { ok, newFav, msg ->
                favBtn.isEnabled = true
                if (ok) {
                    item = item.copy(favorite = newFav)
                    styleFav(newFav)
                    onChanged()
                }
                Toast.makeText(act, msg, Toast.LENGTH_SHORT).show()
            }
        }
        styleFav(item.favorite)
        bottomRow.addView(favBtn)
        body.addView(bottomRow)

        scroll.addView(body)
        modal.addView(scroll)
        overlay.addView(modal)
        dlg.setContentView(overlay)
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        }
        dlg.show()
    }
}
