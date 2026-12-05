package com.dgbot

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kotlin.math.abs

class DuelsTab(private val act: Activity) {
    private val density = act.resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())

    private val oppLpTv: TextView
    private val oppLpBar: ProgressBar
    private val oppHandRow: LinearLayout
    private val clashTv: TextView
    private val oppSlot: FrameLayout
    private val mySlot: FrameLayout
    private val myLpTv: TextView
    private val myLpBar: ProgressBar
    private val myHandRow: LinearLayout
    private val hintTv: TextView

    private val myDeck = ArrayDeque<DropItem>()
    private val oppDeck = ArrayDeque<DropItem>()
    private val myHand = ArrayList<DropItem>()
    private val oppHand = ArrayList<DropItem>()
    private var selectedIdx = -1
    private var myLp = MAX_LP
    private var oppLp = MAX_LP
    private var round = 1
    private var busy = false
    private var initialized = false

    val view: LinearLayout

    init {
        view = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0B1324"), Color.parseColor("#0F1D2E"), Color.parseColor("#090F1C"))
            )
            setPadding(dp(12), dp(10), dp(12), dp(10))
            clipChildren = false
            clipToPadding = false
        }

        val topBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(TextView(act).apply {
            text = "Дуэль • Стол"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(act).apply {
            text = "Новая игра ↻"
            textSize = 12.5f
            setTextColor(Color.parseColor("#60A5FA"))
            setPadding(dp(10), dp(6), dp(6), dp(6))
            setOnClickListener { startMatch() }
        })
        view.addView(topBar)

        val oppHud = buildHudRow("Glungus Bot", "#F87171")
        oppLpTv = oppHud.second
        oppLpBar = oppHud.third
        view.addView(oppHud.first)

        oppHandRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)).apply {
                topMargin = dp(4)
            }
        }
        view.addView(oppHandRow)

        val arena = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#33000000"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#1E3A5F"))
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
            clipChildren = false
        }

        clashTv = TextView(act).apply {
            text = "Раунд 1 • Выбери карту из руки"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        arena.addView(clashTv)

        val slotsRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
        }
        mySlot = buildCardSlot("ТВОЯ КАРТА")
        oppSlot = buildCardSlot("СОПЕРНИК")
        slotsRow.addView(mySlot, LinearLayout.LayoutParams(dp(116), dp(166)).apply { marginEnd = dp(10) })
        slotsRow.addView(TextView(act).apply {
            text = "VS"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F59E0B"))
        })
        slotsRow.addView(oppSlot, LinearLayout.LayoutParams(dp(116), dp(166)).apply { marginStart = dp(10) })
        arena.addView(slotsRow)
        view.addView(arena)

        val myHud = buildHudRow("Ты (твоя колода)", "#4ADE80")
        myLpTv = myHud.second
        myLpBar = myHud.third
        view.addView(myHud.first)

        hintTv = TextView(act).apply {
            text = "Тап — выбрать, второй тап — выложить • Удержание — инфо о карте"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(4))
        }
        view.addView(hintTv)

        myHandRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            setPadding(dp(14), dp(24), dp(14), dp(6))
            clipChildren = false
            clipToPadding = false
        }
        val handScroll = HorizontalScrollView(act).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(168))
            addView(myHandRow)
        }
        view.addView(handScroll)
    }

    fun ensureLoaded() {
        if (initialized) return
        initialized = true
        if (DropsStore.inventory().isEmpty() && !DropsStore.inventoryLoading) {
            DropsStore.fetchInventory(act) { startMatch() }
        }
        startMatch()
    }

    fun handleBack(): Boolean = false

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
    }

    private fun startMatch() {
        handler.removeCallbacksAndMessages(null)
        busy = false
        selectedIdx = -1
        myLp = MAX_LP
        oppLp = MAX_LP
        round = 1

        val pool = buildPool()
        myDeck.clear()
        oppDeck.clear()
        myHand.clear()
        oppHand.clear()

        myDeck.addAll(pool.shuffled())
        oppDeck.addAll(pool.shuffled())

        repeat(5) {
            drawOne(myDeck, myHand)
            drawOne(oppDeck, oppHand)
        }

        mySlot.removeAllViews()
        mySlot.addView(slotPlaceholder("ТВОЯ КАРТА"))
        oppSlot.removeAllViews()
        oppSlot.addView(slotPlaceholder("СОПЕРНИК"))

        clashTv.text = "Раунд 1 • Твой ход"
        clashTv.setTextColor(Color.parseColor("#E2E8F0"))
        syncHud()
        renderHands()
    }

    private fun drawOne(deck: ArrayDeque<DropItem>, hand: MutableList<DropItem>) {
        if (deck.isEmpty()) deck.addAll(buildPool().shuffled())
        if (deck.isNotEmpty() && hand.size < 5) hand.add(deck.removeFirst())
    }

    private fun playCard(idx: Int) {
        if (busy || idx !in myHand.indices || myLp <= 0 || oppLp <= 0) return
        busy = true
        selectedIdx = -1

        val myCard = myHand.removeAt(idx)
        val oppIdx = if (oppHand.isNotEmpty()) (0 until oppHand.size).random() else -1
        val oppCard = if (oppIdx >= 0) oppHand.removeAt(oppIdx) else buildPool().random()

        renderHands()

        val myPower = calcPower(myCard)
        val oppPower = calcPower(oppCard)

        val myView = DuelCardView(act).apply {
            bind(myCard, myPower, faceDown = false)
            translationY = dp(40).toFloat()
            alpha = 0f
            setOnLongClickListener {
                CardDetailDialog.show(act, myCard) {}
                true
            }
        }
        mySlot.removeAllViews()
        mySlot.addView(myView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        myView.animate().translationY(0f).alpha(1f).setDuration(220).setInterpolator(DecelerateInterpolator()).start()

        val oppView = DuelCardView(act).apply {
            bind(oppCard, oppPower, faceDown = true)
            translationY = -dp(40).toFloat()
            alpha = 0f
            setOnLongClickListener {
                if (!isFaceDown) CardDetailDialog.show(act, oppCard) {}
                true
            }
        }
        oppSlot.removeAllViews()
        oppSlot.addView(oppView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        oppView.animate().translationY(0f).alpha(1f).setDuration(220).setInterpolator(DecelerateInterpolator()).start()

        clashTv.text = "${myCard.name} выходит на стол..."
        clashTv.setTextColor(Color.parseColor("#CBD5E1"))

        handler.postDelayed({
            oppView.flipReveal {
                resolveClash(myCard, myPower, myView, oppCard, oppPower, oppView)
            }
        }, 320)
    }

    private fun resolveClash(
        myCard: DropItem,
        myPower: Int,
        myView: DuelCardView,
        oppCard: DropItem,
        oppPower: Int,
        oppView: DuelCardView
    ) {
        val diff = myPower - oppPower
        when {
            diff > 0 -> {
                oppLp = (oppLp - diff).coerceAtLeast(0)
                clashTv.text = "Победа в раунде! -${diff} LP сопернику"
                clashTv.setTextColor(Color.parseColor("#4ADE80"))
                pulseHit(myView, oppView)
            }
            diff < 0 -> {
                val dmg = -diff
                myLp = (myLp - dmg).coerceAtLeast(0)
                clashTv.text = "${oppCard.name} сильнее! -${dmg} LP тебе"
                clashTv.setTextColor(Color.parseColor("#F87171"))
                pulseHit(oppView, myView)
            }
            else -> {
                clashTv.text = "Ничья! Обе карты по ⚔ $myPower"
                clashTv.setTextColor(Color.parseColor("#FBBF24"))
            }
        }
        syncHud()

        handler.postDelayed({
            if (oppLp <= 0) {
                clashTv.text = "Победа в дуэли за $round раунд.! Нажми «Новая игра»"
                clashTv.setTextColor(Color.parseColor("#4ADE80"))
                busy = false
            } else if (myLp <= 0) {
                clashTv.text = "Поражение на $round раунде. Нажми «Новая игра»"
                clashTv.setTextColor(Color.parseColor("#F87171"))
                busy = false
            } else {
                round++
                drawOne(myDeck, myHand)
                drawOne(oppDeck, oppHand)
                busy = false
                renderHands()
            }
        }, 850)
    }

    private fun pulseHit(winner: View, loser: View) {
        winner.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120).withEndAction {
            winner.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }.start()
        loser.animate().translationX(dp(8).toFloat()).alpha(0.65f).setDuration(90).withEndAction {
            loser.animate().translationX(-dp(8).toFloat()).setDuration(90).withEndAction {
                loser.animate().translationX(0f).alpha(1f).setDuration(100).start()
            }.start()
        }.start()
    }

    private fun renderHands() {
        oppHandRow.removeAllViews()
        val oppMid = (oppHand.size - 1) / 2f
        oppHand.indices.forEach { i ->
            val sleeve = DuelCardView(act).apply {
                bindSleeve()
                rotation = (oppMid - i) * 5f
            }
            oppHandRow.addView(sleeve, LinearLayout.LayoutParams(dp(42), dp(58)).apply {
                if (i > 0) marginStart = -dp(10)
            })
        }

        myHandRow.removeAllViews()
        val mid = (myHand.size - 1) / 2f
        myHand.forEachIndexed { idx, item ->
            val pwr = calcPower(item)
            val isSel = idx == selectedIdx
            val card = DuelCardView(act).apply {
                bind(item, pwr, faceDown = false)
                rotation = if (isSel) 0f else (idx - mid) * 4.5f
                translationY = if (isSel) -dp(18).toFloat() else abs(idx - mid) * dp(4).toFloat()
                scaleX = if (isSel) 1.08f else 1f
                scaleY = if (isSel) 1.08f else 1f
                elevation = dp(if (isSel) 16 else 6).toFloat()
                setOnClickListener {
                    if (busy) return@setOnClickListener
                    if (selectedIdx == idx) {
                        playCard(idx)
                    } else {
                        selectedIdx = idx
                        clashTv.text = "${item.name} (⚔ $pwr) — нажми ещё раз, чтобы выложить"
                        clashTv.setTextColor(DropsStore.tierColor(item.tier))
                        renderHands()
                    }
                }
                setOnLongClickListener {
                    CardDetailDialog.show(act, item) {}
                    true
                }
            }
            myHandRow.addView(card, LinearLayout.LayoutParams(dp(90), dp(132)).apply {
                if (idx > 0) marginStart = -dp(12)
            })
        }
    }

    private fun syncHud() {
        oppLpTv.text = "$oppLp / $MAX_LP LP"
        oppLpBar.progress = oppLp
        myLpTv.text = "$myLp / $MAX_LP LP"
        myLpBar.progress = myLp
    }

    private fun buildHudRow(title: String, colorHex: String): Triple<LinearLayout, TextView, ProgressBar> {
        val box = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(2))
        }
        val row = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(act).apply {
            text = title
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val lpTv = TextView(act).apply {
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(colorHex))
        }
        row.addView(lpTv)
        val bar = ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = MAX_LP
            progress = MAX_LP
            progressDrawable.setTint(Color.parseColor(colorHex))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8)).apply {
                topMargin = dp(2)
            }
        }
        box.addView(row)
        box.addView(bar)
        return Triple(box, lpTv, bar)
    }

    private fun buildCardSlot(label: String) = FrameLayout(act).apply {
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#22000000"))
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), Color.parseColor("#334155"), dp(5).toFloat(), dp(4).toFloat())
        }
        addView(slotPlaceholder(label))
    }

    private fun slotPlaceholder(label: String) = TextView(act).apply {
        text = label
        textSize = 10.5f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#475569"))
        gravity = Gravity.CENTER
        layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
    }

    private fun calcPower(d: DropItem): Int {
        val base = when {
            d.scoreValue > 0 -> (d.scoreValue / 4).coerceAtLeast(100)
            else -> {
                val t = when (d.tier.lowercase()) {
                    "mythic" -> 780
                    "legendary" -> 580
                    "epic" -> 420
                    "rare" -> 300
                    "uncommon" -> 200
                    else -> 130
                }
                val rBonus = if (d.rank in 1..1000) (1000 - d.rank) / 6 else 0
                t + rBonus
            }
        }
        return if (d.holo || d.holoCount > 0) (base * 1.25).toInt() else base
    }

    private fun buildPool(): List<DropItem> {
        val inv = DropsStore.inventory()
        if (inv.size >= 5) return inv
        val recent = DropsStore.all()
        if (recent.size >= 5) return recent
        val now = System.currentTimeMillis()
        return listOf(
            DropItem(name = "Tidal Wave", rank = 1, tier = "Mythic", holo = true, isNew = false, thumb = "", time = now, scoreValue = 3600),
            DropItem(name = "Thinking Space II", rank = 4, tier = "Mythic", holo = false, isNew = false, thumb = "", time = now, scoreValue = 3600),
            DropItem(name = "Avernus", rank = 5, tier = "Legendary", holo = false, isNew = false, thumb = "", time = now, scoreValue = 2200),
            DropItem(name = "Acheron", rank = 6, tier = "Legendary", holo = true, isNew = false, thumb = "", time = now, scoreValue = 2100),
            DropItem(name = "Slaughterhouse", rank = 12, tier = "Epic", holo = false, isNew = false, thumb = "", time = now, scoreValue = 1500),
            DropItem(name = "Bloodlust", rank = 140, tier = "Rare", holo = false, isNew = false, thumb = "", time = now, scoreValue = 900),
            DropItem(name = "Bloodbath", rank = 580, tier = "Uncommon", holo = false, isNew = false, thumb = "", time = now, scoreValue = 500)
        )
    }

    private fun dp(v: Int) = (v * density).toInt()

    companion object {
        private const val MAX_LP = 2000
    }
}
