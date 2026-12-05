package com.dgbot

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class DuelsTab(private val act: Activity) {
    private val density = act.resources.displayMetrics.density
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val lobbyScroll: ScrollView
    private val lobbyRoot: LinearLayout
    private val matchHost: FrameLayout
    private val matchView: LinearLayout
    private val fxOverlay: FrameLayout

    private val titleTv: TextView
    private val oppBar: LinearLayout
    private val oppNameTv: TextView
    private val oppLpTv: TextView
    private val oppHandTv: TextView
    private val oppFanRow: LinearLayout
    private val oppDeckBadge: TextView
    private val oppDiscardBadge: TextView

    private val arenaPanel: LinearLayout
    private val oppLanesRow: LinearLayout
    private val bannerTv: TextView
    private val castBtn: Button
    private val timerTv: TextView
    private val roundTv: TextView
    private val myLanesRow: LinearLayout

    private val myBar: LinearLayout
    private val myNameTv: TextView
    private val myLpTv: TextView
    private val myEnergyTv: TextView
    private val myHandTv: TextView
    private val myTurnChip: TextView
    private val emoteBtn: TextView

    private val myHandRow: LinearLayout
    private val myDeckBadge: TextView
    private val myDiscardBadge: TextView

    private val infoTitleTv: TextView
    private val infoDescTv: TextView
    private val infoActionTv: TextView
    private val endTurnBtn: Button
    private val forfeitBtn: Button

    private val oppSlotViews = ArrayList<FrameLayout>()
    private val mySlotViews = ArrayList<FrameLayout>()
    private val knownBoardUids = HashMap<String, Int>()

    private var loaded = false
    private var destroyed = false

    private var lobbyData: JSONObject? = null
    private var deckData: JSONObject? = null
    private var liveMatches: JSONArray = JSONArray()
    private var queueSince: Long? = null
    private var queueWaiting: Int = 0
    private var queueBusy = false

    private var matchId: Int? = null
    private var matchJson: JSONObject? = null
    private var matchRules: JSONObject? = null
    private var serverOffset = 0L
    private var selFrom: String? = null
    private var selUid: Int = -1
    private var selLane: Int = -1
    private var actBusy = false
    private var expiring = false
    private var lastAnimLogN = -1
    private var lastEmoteId = -1
    private var prevMyLp = -1
    private var prevOppLp = -1

    val view: FrameLayout

    private val clockTick = object : Runnable {
        override fun run() {
            if (destroyed) return
            updateClocks()
            main.postDelayed(this, 450)
        }
    }

    private val queuePollTask = object : Runnable {
        override fun run() {
            if (destroyed || queueSince == null || matchId != null) return
            pollQueue()
        }
    }

    private val matchPollTask = object : Runnable {
        override fun run() {
            if (destroyed || matchId == null) return
            pollMatch()
        }
    }

    init {
        view = FrameLayout(act).apply {
            setBackgroundColor(Color.parseColor("#0C0B10"))
        }

        lobbyRoot = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(24))
        }
        lobbyScroll = ScrollView(act).apply {
            clipToPadding = false
            addView(lobbyRoot)
        }

        matchHost = FrameLayout(act).apply {
            visibility = View.GONE
            clipChildren = false
            clipToPadding = false
        }

        matchView = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#111722"), Color.parseColor("#0D0C12"), Color.parseColor("#0A090E"))
            )
            setPadding(dp(8), dp(6), dp(8), dp(8))
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val topBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }
        topBar.addView(smallLink("← Лобби") { exitMatch() })
        titleTv = TextView(act).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = weight(1f, start = 6, end = 4)
        }
        topBar.addView(titleTv)
        topBar.addView(smallLink("?") { showRulesDialog() })
        topBar.addView(smallLink("Лог") { showLogDialog() })
        topBar.addView(smallLink("Чат") { showChatDialog() })
        matchView.addView(topBar)

        val tableCard = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#141219"), Color.parseColor("#191318"), Color.parseColor("#121117"))
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#272330"))
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
            clipToPadding = false
        }

        oppBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(8), dp(6))
            background = roundBg("#1A1721", 10, "#2A2533")
        }
        val oppInfoCol = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = weight(1f)
        }
        val oppTopLine = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        oppNameTv = TextView(act).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        oppLpTv = TextView(act).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F87171"))
            setPadding(dp(8), 0, 0, 0)
        }
        oppTopLine.addView(oppNameTv)
        oppTopLine.addView(oppLpTv)
        oppHandTv = TextView(act).apply {
            textSize = 10.5f
            setTextColor(Color.parseColor("#9CA3AF"))
        }
        oppInfoCol.addView(oppTopLine)
        oppInfoCol.addView(oppHandTv)

        oppFanRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, dp(6), 0)
            clipChildren = false
        }

        val oppDeckPile = buildMiniPile(isDeck = true, clickable = false)
        oppDeckBadge = oppDeckPile.second
        val oppDiscardPile = buildMiniPile(isDeck = false, clickable = true) { showPileDialog("them", "discard") }
        oppDiscardBadge = oppDiscardPile.second

        oppBar.addView(oppInfoCol)
        oppBar.addView(oppFanRow)
        oppBar.addView(oppDeckPile.first)
        oppBar.addView(oppDiscardPile.first, LinearLayout.LayoutParams(dp(26), dp(34)).apply { marginStart = dp(4) })
        tableCard.addView(oppBar)

        arenaPanel = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
            clipToPadding = false
        }

        oppLanesRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
        }
        arenaPanel.addView(oppLanesRow)

        val midWrapper = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(3), dp(2), dp(3))
        }
        val midRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bannerTv = TextView(act).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FBBF24"))
            layoutParams = weight(1f)
        }
        castBtn = pillBtn("✦ Применить", "#7C3AED") {
            if (selFrom == "hand" && selUid >= 0) sendAction(JSONObject().put("type", "spell").put("uid", selUid))
        }.apply {
            visibility = View.GONE
            textSize = 11f
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        timerTv = TextView(act).apply {
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE68A"))
            setPadding(dp(6), 0, dp(6), 0)
        }
        roundTv = TextView(act).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#9CA3AF"))
        }
        midRow.addView(bannerTv)
        midRow.addView(castBtn)
        midRow.addView(timerTv)
        midRow.addView(roundTv)

        val dashedDivider = View(act).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.LINE
                setStroke(dp(1), Color.parseColor("#382C38"), dp(5).toFloat(), dp(4).toFloat())
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2)).apply {
                topMargin = dp(3)
            }
        }
        midWrapper.addView(midRow)
        midWrapper.addView(dashedDivider)
        arenaPanel.addView(midWrapper)

        myLanesRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
        }
        arenaPanel.addView(myLanesRow)
        tableCard.addView(arenaPanel)

        myBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(8), dp(6))
            background = roundBg("#1A1721", 10, "#2A2533")
        }
        myNameTv = TextView(act).apply {
            text = "Ты"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        myLpTv = TextView(act).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F87171"))
            setPadding(dp(8), 0, dp(10), 0)
        }
        myEnergyTv = TextView(act).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#60A5FA"))
            setPadding(0, 0, dp(8), 0)
        }
        myHandTv = TextView(act).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#9CA3AF"))
            layoutParams = weight(1f)
        }
        emoteBtn = TextView(act).apply {
            text = "😀"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnClickListener { showEmoteDialog() }
        }
        myTurnChip = TextView(act).apply {
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111017"))
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = roundBg("#F59E0B", 12)
            visibility = View.GONE
        }
        myBar.addView(myNameTv)
        myBar.addView(myLpTv)
        myBar.addView(myEnergyTv)
        myBar.addView(myHandTv)
        myBar.addView(emoteBtn)
        myBar.addView(myTurnChip)
        tableCard.addView(myBar)

        val handSection = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(164)).apply {
                topMargin = dp(4)
            }
            clipChildren = false
            clipToPadding = false
        }

        myHandRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.BOTTOM
            setPadding(dp(4), dp(14), dp(8), dp(2))
            clipChildren = false
            clipToPadding = false
        }
        val handScroll = HorizontalScrollView(act).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            addView(myHandRow)
        }

        val myPilesCol = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, 0, 0)
        }
        val myDeckPile = buildMiniPile(isDeck = true, clickable = true) { showPileDialog("you", "draw") }
        myDeckBadge = myDeckPile.second
        val myDiscardPile = buildMiniPile(isDeck = false, clickable = true) { showPileDialog("you", "discard") }
        myDiscardBadge = myDiscardPile.second
        myPilesCol.addView(TextView(act).apply {
            text = "DECK"
            textSize = 7.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#9CA3AF"))
            gravity = Gravity.CENTER
        })
        myPilesCol.addView(myDeckPile.first)
        myPilesCol.addView(TextView(act).apply {
            text = "DISCARD"
            textSize = 7.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#9CA3AF"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        })
        myPilesCol.addView(myDiscardPile.first)

        handSection.addView(handScroll)
        handSection.addView(myPilesCol)
        tableCard.addView(handSection)
        matchView.addView(tableCard)

        val bottomPanel = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundBg("#16151E", 12, "#282534")
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
        val infoCol = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = weight(1f, end = 8)
        }
        infoTitleTv = TextView(act).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        infoDescTv = TextView(act).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#A1A1AA"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1), 0, 0)
        }
        infoActionTv = TextView(act).apply {
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FBBF24"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        }
        infoCol.addView(infoTitleTv)
        infoCol.addView(infoDescTv)
        infoCol.addView(infoActionTv)

        val btnCol = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        endTurnBtn = pillBtn("Конец хода", "#38BDF8") { sendEndTurn() }.apply {
            setTextColor(Color.parseColor("#0B1120"))
            setTypeface(null, Typeface.BOLD)
            textSize = 12f
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        forfeitBtn = Button(act).apply {
            text = "Сдаться"
            isAllCaps = false
            textSize = 10.5f
            setTextColor(Color.parseColor("#F87171"))
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundBg("#1E151B", 8, "#7F1D1D")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(5) }
            setOnClickListener { confirmForfeit() }
        }
        btnCol.addView(endTurnBtn)
        btnCol.addView(forfeitBtn)

        bottomPanel.addView(infoCol)
        bottomPanel.addView(btnCol)
        matchView.addView(bottomPanel)

        fxOverlay = FrameLayout(act).apply {
            isClickable = false
            isFocusable = false
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        matchHost.addView(matchView)
        matchHost.addView(fxOverlay)

        view.addView(lobbyScroll)
        view.addView(matchHost)
        main.post(clockTick)
    }

    private fun buildMiniPile(isDeck: Boolean, clickable: Boolean, onClick: (() -> Unit)? = null): Pair<FrameLayout, TextView> {
        val box = FrameLayout(act).apply {
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(34))
            background = if (isDeck) {
                GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.parseColor("#7C3AED"), Color.parseColor("#4C1D95"))
                ).apply {
                    cornerRadius = dp(5).toFloat()
                    setStroke(dp(1), Color.parseColor("#A78BFA"))
                }
            } else {
                GradientDrawable().apply {
                    setColor(Color.parseColor("#1A1721"))
                    cornerRadius = dp(5).toFloat()
                    setStroke(dp(1), Color.parseColor("#4B5563"), dp(3).toFloat(), dp(2).toFloat())
                }
            }
            if (clickable && onClick != null) setOnClickListener { onClick() }
        }
        if (isDeck) {
            box.addView(TextView(act).apply {
                text = "😈"
                textSize = 9f
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        val badge = TextView(act).apply {
            text = "0"
            textSize = 9f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg("#0F172A", 8, "#64748B")
            setPadding(dp(3), 0, dp(3), 0)
        }
        box.addView(
            badge,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            )
        )
        return box to badge
    }

    fun ensureLoaded() {
        if (!loaded) {
            loaded = true
            loadLobby()
        } else if (matchId == null) {
            loadLobby()
        }
    }

    fun handleBack(): Boolean {
        if (matchId != null) {
            exitMatch()
            return true
        }
        return false
    }

    fun destroy() {
        destroyed = true
        main.removeCallbacksAndMessages(null)
        io.shutdownNow()
    }

    private fun apiGet(path: String) = Net.get(act, path).let { r ->
        if (r.code == 403) {
            runCatching { Net.refreshCloudflare(act) }
            Net.get(act, path)
        } else r
    }

    private fun apiPost(path: String, body: JSONObject = JSONObject()) = Net.post(act, path, body).let { r ->
        if (r.code == 403) {
            runCatching { Net.refreshCloudflare(act) }
            Net.post(act, path, body)
        } else r
    }

    private fun loadLobby() {
        renderLobbyLoading()
        io.execute {
            val dRes = runCatching { apiGet("/api/duels") }.getOrNull()
            val dkRes = runCatching { apiGet("/api/duels/deck") }.getOrNull()
            val lvRes = runCatching { apiGet("/api/duels/live?page=1") }.getOrNull()
            main.post {
                if (destroyed) return@post
                if (dRes == null) {
                    renderLobbyError("Нет сети")
                    return@post
                }
                if (dRes.code == 401) {
                    renderLobbyError("Нужно войти через Discord")
                    return@post
                }
                val dJson = dRes.json
                if (dRes.code != 200 || dJson == null) {
                    renderLobbyError("Ошибка загрузки: HTTP ${dRes.code}")
                    return@post
                }
                lobbyData = dJson
                val dkJson = dkRes?.json
                if (dkRes != null && dkRes.code == 200 && dkJson != null) deckData = dkJson
                val lvJson = lvRes?.json
                if (lvRes != null && lvRes.code == 200 && lvJson != null) {
                    liveMatches = lvJson.optJSONArray("matches") ?: JSONArray()
                }
                val q = dJson.optJSONObject("queue")
                queueWaiting = q?.optInt("waiting", 0) ?: 0
                if (q != null && q.optBoolean("queued", false) && q.optInt("duel", 0) == 0) {
                    val srvNow = q.optLong("serverNow", System.currentTimeMillis())
                    val since = q.optLong("since", srvNow)
                    queueSince = System.currentTimeMillis() - (srvNow - since).coerceAtLeast(0L)
                    scheduleQueuePoll()
                } else {
                    queueSince = null
                    main.removeCallbacks(queuePollTask)
                }
                renderLobby()
            }
        }
    }

    private fun renderLobbyLoading() {
        if (lobbyData != null) return
        lobbyRoot.removeAllViews()
        lobbyRoot.addView(TextView(act).apply {
            text = "Загружаю дуэли..."
            textSize = 14f
            setTextColor(Color.parseColor("#9CA3AF"))
        })
    }

    private fun renderLobbyError(msg: String) {
        lobbyRoot.removeAllViews()
        lobbyRoot.addView(cardBox().apply {
            addView(TextView(act).apply {
                text = msg
                textSize = 14f
                setTextColor(Color.parseColor("#F87171"))
            })
            addView(pillBtn("Повторить", "#2563EB") { loadLobby() }.apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(10)
                }
            })
        })
    }

    private fun renderLobby() {
        val d = lobbyData ?: return
        lobbyRoot.removeAllViews()

        lobbyRoot.addView(rowBox(0).apply {
            addView(TextView(act).apply {
                text = "Дуэли"
                textSize = 22f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            }, weight(1f))
            addView(smallLink("Правила ?") { showRulesDialog() })
            addView(smallLink("↻") { loadLobby() })
        })

        val activeArr = d.optJSONArray("active") ?: JSONArray()
        var pvpMatch: JSONObject? = null
        var botMatch: JSONObject? = null
        for (i in 0 until activeArr.length()) {
            val m = activeArr.getJSONObject(i)
            if (m.optBoolean("bot")) botMatch = m else pvpMatch = m
        }

        lobbyRoot.addView(cardBox().apply {
            addView(sectionTitle("Играть"))
            when {
                pvpMatch != null -> {
                    val opp = pvpMatch.optJSONObject("opponent")?.optString("username").orEmpty()
                    val mId = pvpMatch.optInt("id")
                    addView(TextView(act).apply {
                        text = "Идёт матч против $opp"
                        textSize = 13.5f
                        setTextColor(Color.parseColor("#CBD5E1"))
                        setPadding(0, dp(4), 0, dp(8))
                    })
                    addView(pillBtn("Продолжить матч", "#16A34A") { openMatch(mId) })
                }
                queueSince != null -> {
                    addView(TextView(act).apply {
                        tag = "queueStatus"
                        text = "Ищем соперника... • в очереди: $queueWaiting"
                        textSize = 13.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#FBBF24"))
                        setPadding(0, dp(4), 0, dp(8))
                    })
                    addView(pillBtn("Отменить поиск", "#DC2626") { leaveQueue() })
                }
                else -> {
                    addView(pillBtn("⚔ Найти онлайн-матч", "#2563EB") { joinQueue() })
                    addView(TextView(act).apply {
                        text = "Игроков в поиске: $queueWaiting"
                        textSize = 12f
                        setTextColor(Color.parseColor("#94A3B8"))
                        setPadding(0, dp(6), 0, 0)
                    })
                }
            }

            addView(rowBox(10).apply {
                if (botMatch != null) {
                    val bId = botMatch.optInt("id")
                    addView(pillBtn("🤖 Продолжить vs Glungus", "#374151") { openMatch(bId) }, weight(1.25f, end = 6))
                    addView(pillBtn("Новая", "#4B5563") { startBotMatch() }, weight(0.75f, start = 6))
                } else {
                    addView(pillBtn("🤖 Тренировка (Glungus Bot)", "#374151") { startBotMatch() }, weight(1f))
                }
            })
        })

        val dk = deckData
        if (dk != null) {
            val decks = dk.optJSONArray("decks") ?: JSONArray()
            val activeSlot = dk.optInt("active", 0)
            if (decks.length() > 0) {
                var curName = "Deck ${activeSlot + 1}"
                var curIdx = 0
                for (i in 0 until decks.length()) {
                    val obj = decks.getJSONObject(i)
                    if (obj.optInt("slot") == activeSlot) {
                        curIdx = i
                        curName = obj.optString("name").ifEmpty { "Deck ${activeSlot + 1}" }
                        break
                    }
                }
                lobbyRoot.addView(cardBox().apply {
                    addView(rowBox(0).apply {
                        addView(sectionTitle("Активная колода: $curName"), weight(1f))
                        if (decks.length() > 1) {
                            addView(smallLink("‹") {
                                val next = decks.getJSONObject((curIdx - 1 + decks.length()) % decks.length())
                                switchDeck(next.optInt("slot"))
                            })
                            addView(smallLink("›") {
                                val next = decks.getJSONObject((curIdx + 1) % decks.length())
                                switchDeck(next.optInt("slot"))
                            })
                        }
                    })
                    addView(TextView(act).apply {
                        text = "Переключай сохранённые колоды стрелками — новые дуэли будут играть выбранной колодой."
                        textSize = 11.5f
                        setTextColor(Color.parseColor("#94A3B8"))
                        setPadding(0, dp(3), 0, 0)
                    })
                })
            }
        }

        val pendingArr = d.optJSONArray("pending") ?: JSONArray()
        if (pendingArr.length() > 0) {
            lobbyRoot.addView(cardBox().apply {
                addView(sectionTitle("Вызовы (${pendingArr.length()})"))
                for (i in 0 until pendingArr.length()) {
                    val p = pendingArr.getJSONObject(i)
                    val pId = p.optInt("id")
                    val opp = p.optJSONObject("opponent")?.optString("username").orEmpty()
                    val inc = p.optBoolean("incoming")
                    addView(rowBox(8).apply {
                        addView(TextView(act).apply {
                            text = if (inc) "$opp вызывает тебя" else "Ждём ответа: $opp"
                            textSize = 13.5f
                            setTextColor(Color.WHITE)
                        }, weight(1f))
                        if (inc) {
                            addView(smallBtn("Принять", "#16A34A") { respondChallenge(pId, true) })
                            addView(
                                smallBtn("Нет", "#374151") { respondChallenge(pId, false) },
                                LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.WRAP_CONTENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply { marginStart = dp(6) }
                            )
                        } else {
                            addView(smallBtn("Отмена", "#374151") { cancelChallenge(pId) })
                        }
                    })
                }
            })
        }

        lobbyRoot.addView(cardBox().apply {
            addView(sectionTitle("Вызвать игрока"))
            val chEt = EditText(act).apply {
                hint = "Введи ник игрока"
                setHintTextColor(Color.parseColor("#6B7280"))
                setTextColor(Color.WHITE)
                textSize = 14f
                isSingleLine = true
                background = roundBg("#23202D", 8)
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }
            addView(rowBox(6).apply {
                addView(chEt, weight(1f, end = 8))
                addView(pillBtn("Вызов", "#2563EB") {
                    val nick = chEt.text.toString().trim()
                    if (nick.isNotEmpty()) sendChallenge(nick)
                })
            })
        })

        if (activeArr.length() > 0) {
            lobbyRoot.addView(cardBox().apply {
                addView(sectionTitle("Активные матчи"))
                for (i in 0 until activeArr.length()) {
                    val m = activeArr.getJSONObject(i)
                    val mId = m.optInt("id")
                    val name = if (m.optBoolean("bot")) "Glungus Bot" else m.optJSONObject("opponent")?.optString("username").orEmpty()
                    val v = m.optJSONObject("view")
                    val turnTxt = if (v?.optBoolean("yourTurn") == true) "Твой ход" else "Их ход"
                    val myA = v?.optJSONObject("you")?.optInt("attempts") ?: 0
                    val thA = v?.optJSONObject("them")?.optInt("attempts") ?: 0
                    addView(rowBox(8).apply {
                        addView(TextView(act).apply {
                            text = "$name  •  ❤ $myA:$thA  •  $turnTxt"
                            textSize = 13f
                            setTextColor(Color.WHITE)
                        }, weight(1f))
                        addView(smallBtn("Открыть", "#2563EB") { openMatch(mId) })
                    })
                }
            })
        }

        if (liveMatches.length() > 0) {
            lobbyRoot.addView(cardBox().apply {
                addView(sectionTitle("Сейчас играют"))
                for (i in 0 until liveMatches.length().coerceAtMost(8)) {
                    val m = liveMatches.getJSONObject(i)
                    val mId = m.optInt("id")
                    val pls = m.optJSONArray("players")
                    val p0 = pls?.optJSONObject(0)?.optString("username").orEmpty()
                    val p1 = pls?.optJSONObject(1)?.optString("username").orEmpty()
                    val life = m.optJSONArray("life")
                    val l0 = life?.optInt(0) ?: 0
                    val l1 = life?.optInt(1) ?: 0
                    addView(rowBox(8).apply {
                        addView(TextView(act).apply {
                            text = "$p0 vs $p1 (❤ $l0:$l1)"
                            textSize = 12.5f
                            setTextColor(Color.parseColor("#CBD5E1"))
                        }, weight(1f))
                        addView(smallBtn("👁", "#374151") { openMatch(mId) })
                    })
                }
            })
        }

        val histArr = d.optJSONArray("history") ?: JSONArray()
        if (histArr.length() > 0) {
            lobbyRoot.addView(cardBox().apply {
                addView(sectionTitle("История матчей"))
                for (i in 0 until histArr.length().coerceAtMost(10)) {
                    val m = histArr.getJSONObject(i)
                    val mId = m.optInt("id")
                    val name = if (m.optBoolean("bot")) "Glungus Bot" else m.optJSONObject("opponent")?.optString("username").orEmpty()
                    val res = when (m.optString("result")) {
                        "won" -> "Победа"
                        "lost" -> "Поражение"
                        else -> "Ничья"
                    }
                    val col = when (m.optString("result")) {
                        "won" -> "#4ADE80"
                        "lost" -> "#F87171"
                        else -> "#FBBF24"
                    }
                    addView(rowBox(8).apply {
                        addView(TextView(act).apply {
                            text = name
                            textSize = 13f
                            setTextColor(Color.WHITE)
                        }, weight(1f))
                        addView(TextView(act).apply {
                            text = res
                            textSize = 12.5f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor(col))
                            setPadding(0, 0, dp(8), 0)
                        })
                        if (m.optJSONObject("view") != null) {
                            addView(smallBtn("Смотреть", "#374151") { openMatch(mId) })
                        }
                    })
                }
            })
        }
    }

    private fun joinQueue() {
        if (queueBusy) return
        queueBusy = true
        io.execute {
            val r = runCatching { apiPost("/api/duels/queue") }.getOrNull()
            main.post {
                queueBusy = false
                if (destroyed) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null) {
                    handleQueueState(json)
                } else {
                    toast(json?.optString("error").orEmpty().ifEmpty { "Не удалось войти в очередь" })
                }
            }
        }
    }

    private fun leaveQueue() {
        queueSince = null
        main.removeCallbacks(queuePollTask)
        io.execute {
            runCatching { apiPost("/api/duels/queue/leave") }
            main.post { if (!destroyed) renderLobby() }
        }
    }

    private fun pollQueue() {
        io.execute {
            val r = runCatching { apiGet("/api/duels/queue") }.getOrNull()
            main.post {
                if (destroyed || queueSince == null || matchId != null) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null) {
                    handleQueueState(json)
                } else {
                    scheduleQueuePoll()
                }
            }
        }
    }

    private fun handleQueueState(q: JSONObject) {
        queueWaiting = q.optInt("waiting", queueWaiting)
        val duelId = q.optInt("duel", 0)
        if (duelId > 0) {
            queueSince = null
            main.removeCallbacks(queuePollTask)
            toast("Матч найден!")
            openMatch(duelId)
            return
        }
        if (!q.optBoolean("queued", false)) {
            queueSince = null
            main.removeCallbacks(queuePollTask)
            renderLobby()
            return
        }
        if (queueSince == null) {
            val srv = q.optLong("serverNow", System.currentTimeMillis())
            val since = q.optLong("since", srv)
            queueSince = System.currentTimeMillis() - (srv - since).coerceAtLeast(0L)
            renderLobby()
        }
        scheduleQueuePoll()
    }

    private fun scheduleQueuePoll() {
        main.removeCallbacks(queuePollTask)
        main.postDelayed(queuePollTask, 2_000L)
    }

    private fun startBotMatch() {
        io.execute {
            val r = runCatching { apiPost("/api/duels/bot") }.getOrNull()
            main.post {
                if (destroyed) return@post
                val id = r?.json?.optInt("id", 0) ?: 0
                if (r != null && r.code in 200..299 && id > 0) {
                    queueSince = null
                    main.removeCallbacks(queuePollTask)
                    openMatch(id)
                } else {
                    toast(r?.json?.optString("error").orEmpty().ifEmpty { "Ошибка запуска бота" })
                }
            }
        }
    }

    private fun sendChallenge(nick: String) {
        io.execute {
            val r = runCatching { apiPost("/api/duels", JSONObject().put("to", nick)) }.getOrNull()
            main.post {
                if (destroyed) return@post
                if (r != null && r.code in 200..299) {
                    toast("Вызов отправлен: $nick")
                    loadLobby()
                } else {
                    toast(r?.json?.optString("error").orEmpty().ifEmpty { "Не удалось вызвать игрока" })
                }
            }
        }
    }

    private fun respondChallenge(id: Int, accept: Boolean) {
        io.execute {
            val r = runCatching { apiPost("/api/duels/$id/respond", JSONObject().put("accept", accept)) }.getOrNull()
            main.post {
                if (destroyed) return@post
                if (r != null && r.code in 200..299) {
                    if (accept) openMatch(id) else loadLobby()
                } else {
                    toast(r?.json?.optString("error").orEmpty().ifEmpty { "Ошибка" })
                }
            }
        }
    }

    private fun cancelChallenge(id: Int) {
        io.execute {
            val r = runCatching { apiPost("/api/duels/$id/cancel") }.getOrNull()
            main.post {
                if (destroyed) return@post
                if (r != null && r.code in 200..299) loadLobby() else toast("Не удалось отменить")
            }
        }
    }

    private fun switchDeck(slot: Int) {
        io.execute {
            val r = runCatching { apiPost("/api/duels/deck/use", JSONObject().put("slot", slot)) }.getOrNull()
            main.post {
                if (destroyed) return@post
                if (r != null && r.code in 200..299) {
                    deckData?.put("active", slot)
                    renderLobby()
                } else {
                    toast(r?.json?.optString("error").orEmpty().ifEmpty { "Ошибка смены колоды" })
                }
            }
        }
    }

    private fun openMatch(id: Int) {
        matchId = id
        matchJson = null
        matchRules = null
        lastAnimLogN = -1
        lastEmoteId = -1
        prevMyLp = -1
        prevOppLp = -1
        knownBoardUids.clear()
        fxOverlay.removeAllViews()
        clearSelection()
        expiring = false
        lobbyScroll.visibility = View.GONE
        matchHost.visibility = View.VISIBLE
        bannerTv.text = "Загружаю матч..."
        io.execute {
            val r = runCatching { apiGet("/api/duels/$id") }.getOrNull()
            main.post {
                if (destroyed || matchId != id) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null) {
                    applyMatchState(json, isInitial = true)
                    scheduleMatchPoll()
                } else {
                    toast(json?.optString("error").orEmpty().ifEmpty { "Не удалось открыть матч" })
                    exitMatch()
                }
            }
        }
    }

    private fun exitMatch() {
        matchId = null
        matchJson = null
        clearSelection()
        fxOverlay.removeAllViews()
        main.removeCallbacks(matchPollTask)
        matchHost.visibility = View.GONE
        lobbyScroll.visibility = View.VISIBLE
        loadLobby()
    }

    private fun pollMatch() {
        val id = matchId ?: return
        if (actBusy) {
            scheduleMatchPoll()
            return
        }
        io.execute {
            val r = runCatching { apiGet("/api/duels/$id?poll=1") }.getOrNull()
            main.post {
                if (destroyed || matchId != id) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null && !actBusy) {
                    val prevUpd = matchJson?.optLong("updatedAt", 0L) ?: 0L
                    val nextUpd = json.optLong("updatedAt", 0L)
                    val prevEm = lastEmoteOf(matchJson)
                    val nextEm = lastEmoteOf(json)
                    if (nextUpd > prevUpd || nextEm > prevEm) {
                        applyMatchState(json, isInitial = false)
                    }
                }
                if (matchJson?.optString("status") == "active") scheduleMatchPoll()
            }
        }
    }

    private fun lastEmoteOf(j: JSONObject?): Int {
        val arr = j?.optJSONArray("emotes") ?: return 0
        return if (arr.length() > 0) arr.getJSONObject(arr.length() - 1).optInt("id", 0) else 0
    }

    private fun scheduleMatchPoll() {
        main.removeCallbacks(matchPollTask)
        val status = matchJson?.optString("status")
        if (matchId != null && status == "active") {
            main.postDelayed(matchPollTask, 1_800L)
        }
    }

    private fun applyMatchState(incoming: JSONObject, isInitial: Boolean) {
        val old = matchJson
        val rules = incoming.optJSONObject("rules") ?: matchRules
        if (rules != null) matchRules = rules
        if (!incoming.has("chat") && old?.has("chat") == true) incoming.put("chat", old.opt("chat"))
        if (!incoming.has("emotes") && old?.has("emotes") == true) incoming.put("emotes", old.opt("emotes"))
        val oldTurn = old?.optJSONObject("view")?.optInt("turn", -1) ?: -1
        val newTurn = incoming.optJSONObject("view")?.optInt("turn", -1) ?: -1
        if (oldTurn != newTurn) clearSelection()
        if (incoming.optLong("deadline", -1L) != old?.optLong("deadline", -1L)) expiring = false
        matchJson = incoming
        val srvNow = incoming.optLong("serverNow", 0L)
        if (srvNow > 0L) serverOffset = srvNow - System.currentTimeMillis()

        val logArr = incoming.optJSONObject("view")?.optJSONArray("log") ?: JSONArray()
        val newEvents = ArrayList<JSONObject>()
        var maxN = lastAnimLogN
        for (i in 0 until logArr.length()) {
            val ev = logArr.getJSONObject(i)
            val n = ev.optInt("n", i)
            if (n > maxN) maxN = n
            if (!isInitial && lastAnimLogN >= 0 && n > lastAnimLogN) {
                newEvents.add(ev)
            }
        }
        lastAnimLogN = maxN

        renderMatch(animateChanges = !isInitial)

        if (isInitial) {
            lastEmoteId = lastEmoteOf(incoming)
            if (incoming.optString("status") == "active" && !incoming.optBoolean("spectator")) {
                val yt = incoming.optJSONObject("view")?.optBoolean("yourTurn") == true
                matchView.post {
                    if (!destroyed && matchId != null) {
                        fxTurnBanner(if (yt) "ТВОЙ ХОД" else "ХОД СОПЕРНИКА", yt)
                    }
                }
            }
        } else {
            if (newEvents.isNotEmpty()) {
                matchView.post {
                    if (!destroyed && matchId != null) playEventFx(newEvents)
                }
            }
            popNewEmotes(incoming)
        }
    }

    private fun popNewEmotes(d: JSONObject) {
        val arr = d.optJSONArray("emotes") ?: return
        val emotesMeta = matchRules?.optJSONObject("cosmetics")?.optJSONArray("emotes") ?: return
        val spectator = d.optBoolean("spectator")
        val myNick = if (spectator) d.optJSONObject("players")?.optJSONObject("you")?.optString("username").orEmpty() else ""
        val oppNick = when {
            spectator -> d.optJSONObject("players")?.optJSONObject("them")?.optString("username").orEmpty()
            d.optBoolean("bot") -> "Glungus Bot"
            else -> d.optJSONObject("opponent")?.optString("username").orEmpty()
        }
        for (i in 0 until arr.length()) {
            val em = arr.getJSONObject(i)
            val emId = em.optInt("id", 0)
            if (emId <= lastEmoteId) continue
            lastEmoteId = emId
            val key = em.optString("key")
            var label = key
            for (j in 0 until emotesMeta.length()) {
                val meta = emotesMeta.getJSONObject(j)
                if (meta.optString("key") == key) {
                    label = "${meta.optString("icon")} ${meta.optString("text")}"
                    break
                }
            }
            val by = em.optString("by")
            val isOpp = by.equals(oppNick, ignoreCase = true) && !by.equals(myNick, ignoreCase = true)
            matchView.post {
                if (!destroyed && matchId != null) {
                    showEmoteBubble(if (isOpp) oppBar else myBar, label, isOpp)
                }
            }
        }
    }

    private fun showEmoteBubble(anchor: View, text: String, below: Boolean) {
        val pos = relativeCenter(anchor) ?: return
        val bubble = TextView(act).apply {
            this.text = text
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = roundBg("#231F30", 14, "#A78BFA")
            elevation = dp(12).toFloat()
            alpha = 0f
            scaleX = 0.7f
            scaleY = 0.7f
        }
        fxOverlay.addView(bubble, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        bubble.post {
            val x = (pos.first - bubble.width / 2f).coerceIn(dp(8).toFloat(), (fxOverlay.width - bubble.width - dp(8)).coerceAtLeast(dp(8)).toFloat())
            val y = if (below) pos.second + anchor.height / 2f + dp(4) else pos.second - anchor.height / 2f - bubble.height - dp(4)
            bubble.x = x
            bubble.y = y
            bubble.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(OvershootInterpolator()).withEndAction {
                main.postDelayed({
                    bubble.animate().alpha(0f).translationYBy(dp(if (below) 10 else -10).toFloat()).setDuration(280).withEndAction {
                        fxOverlay.removeView(bubble)
                    }.start()
                }, 2200)
            }.start()
        }
    }

    private fun sendAction(payload: JSONObject) {
        val id = matchId ?: return
        val seq = matchJson?.optJSONObject("view")?.optInt("seq", 0) ?: 0
        if (actBusy) return
        actBusy = true
        clearSelection()
        payload.put("seq", seq)
        renderMatch(animateChanges = false)
        io.execute {
            val r = runCatching { apiPost("/api/duels/$id/act", payload) }.getOrNull()
            main.post {
                actBusy = false
                if (destroyed || matchId != id) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null) {
                    applyMatchState(json, isInitial = false)
                    scheduleMatchPoll()
                } else {
                    toast(json?.optString("error").orEmpty().ifEmpty { "Ход не принят" })
                    pollMatch()
                }
            }
        }
    }

    private fun sendEndTurn() {
        val id = matchId ?: return
        val seq = matchJson?.optJSONObject("view")?.optInt("seq", 0) ?: 0
        if (actBusy) return
        actBusy = true
        clearSelection()
        renderMatch(animateChanges = false)
        io.execute {
            val r = runCatching { apiPost("/api/duels/$id/end", JSONObject().put("seq", seq)) }.getOrNull()
            main.post {
                actBusy = false
                if (destroyed || matchId != id) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null) {
                    applyMatchState(json, isInitial = false)
                    scheduleMatchPoll()
                } else {
                    toast(json?.optString("error").orEmpty().ifEmpty { "Не удалось завершить ход" })
                    pollMatch()
                }
            }
        }
    }

    private fun confirmForfeit() {
        val d = matchJson ?: return
        val id = matchId ?: return
        if (d.optBoolean("spectator") || d.optString("status") != "active") return
        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Сдаться?")
            .setMessage("Завершить этот матч поражением?")
            .setPositiveButton("Сдаться") { _, _ ->
                io.execute {
                    val r = runCatching { apiPost("/api/duels/$id/forfeit") }.getOrNull()
                    main.post {
                        if (destroyed || matchId != id) return@post
                        val json = r?.json
                        if (r != null && r.code == 200 && json != null) applyMatchState(json, isInitial = false)
                    }
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun clearSelection() {
        selFrom = null
        selUid = -1
        selLane = -1
    }

    private data class Targets(
        val slots: HashSet<String> = HashSet(),
        var player: Boolean = false,
        var cast: Boolean = false
    )

    private fun computeTargets(): Targets {
        val out = Targets()
        val d = matchJson ?: return out
        val v = d.optJSONObject("view") ?: return out
        val rules = matchRules ?: return out
        if (d.optString("status") != "active" || d.optBoolean("spectator") || !v.optBoolean("yourTurn") || actBusy) return out

        val lanes = v.optJSONArray("lanes") ?: JSONArray()
        val pending = v.optJSONObject("pending")
        if (pending != null) {
            val kind = pending.optString("kind")
            if (kind == "silence" || kind == "mimic") {
                for (i in 0 until lanes.length()) {
                    val th = lanes.getJSONObject(i).optJSONObject("theirs")
                    if (th != null && !(kind == "silence" && th.optBoolean("silenced"))) {
                        out.slots.add("them-$i")
                    }
                }
            }
            return out
        }

        if (selFrom == "board" && selLane in 0 until lanes.length()) {
            val laneObj = lanes.getJSONObject(selLane)
            val yours = laneObj.optJSONObject("yours") ?: return out
            val yt = laneObj.optJSONObject("yourTargets")
            if (yours.optBoolean("ready") && yt != null) {
                val sl = yt.optJSONArray("slots")
                if (sl != null) {
                    for (j in 0 until sl.length()) out.slots.add("them-${sl.getInt(j)}")
                }
                out.player = yt.optBoolean("player", false)
            }
            if (yours.optBoolean("sacReady")) {
                for (i in 0 until lanes.length()) {
                    if (i != selLane && lanes.getJSONObject(i).optJSONObject("yours") != null) {
                        out.slots.add("you-$i")
                    }
                }
            }
            return out
        }

        if (selFrom == "hand") {
            val you = v.optJSONObject("you") ?: return out
            val energy = you.optInt("energy", 0)
            val handArr = you.optJSONArray("hand") ?: return out
            var cardObj: JSONObject? = null
            for (i in 0 until handArr.length()) {
                val item = handArr.getJSONObject(i)
                if (item.optInt("uid") == selUid) {
                    cardObj = item
                    break
                }
            }
            if (cardObj == null || cardObj.optInt("cost") > energy) return out
            val type = cardObj.optString("type", "unit")
            if (type == "unit") {
                for (i in 0 until lanes.length()) {
                    if (lanes.getJSONObject(i).optJSONObject("yours") == null) out.slots.add("you-$i")
                }
                return out
            }
            val abKey = cardObj.optString("ability")
            val ab = rules.optJSONObject("abilities")?.optJSONObject(abKey)
            val targetKind = ab?.optString("target").orEmpty()
            if (targetKind.isEmpty() || targetKind == "null") {
                out.cast = true
                return out
            }
            if (abKey == "cognito") {
                var allFull = true
                for (i in 0 until lanes.length()) {
                    if (lanes.getJSONObject(i).optJSONObject("yours") == null) allFull = false
                }
                if (allFull) return out
            }
            for (i in 0 until lanes.length()) {
                val l = lanes.getJSONObject(i)
                val y = l.optJSONObject("yours")
                val th = l.optJSONObject("theirs")
                if (y != null && !(y.optString("ability") == "atomic3" && !y.optBoolean("silenced")) && targetKind != "enemy" && !(abKey == "delete" && l.optInt("yourAttack", y.optInt("atk")) > 4)) {
                    out.slots.add("you-$i")
                }
                if (th != null && !(th.optString("ability") == "atomic3" && !th.optBoolean("silenced")) && targetKind != "friendly" && !(abKey == "delete" && l.optInt("theirAttack", th.optInt("atk")) > 4)) {
                    out.slots.add("them-$i")
                }
            }
        }
        return out
    }

    private fun renderMatch(animateChanges: Boolean) {
        val d = matchJson ?: return
        val v = d.optJSONObject("view") ?: return
        val rules = matchRules ?: return
        val spectator = d.optBoolean("spectator")
        val status = d.optString("status")
        val isBot = d.optBoolean("bot")
        val oppName = when {
            spectator -> d.optJSONObject("players")?.optJSONObject("them")?.optString("username").orEmpty()
            isBot -> "Glungus Bot"
            else -> d.optJSONObject("opponent")?.optString("username").orEmpty()
        }
        val myName = if (spectator) d.optJSONObject("players")?.optJSONObject("you")?.optString("username").orEmpty() else "Ты"
        val yourTurn = status == "active" && !spectator && v.optBoolean("yourTurn")
        val maxHand = rules.optInt("maxHand", 8)
        val tg = computeTargets()

        titleTv.text = if (spectator) "$myName vs $oppName" else oppName
        roundTv.text = "Раунд ${v.optInt("round", 1)}/${v.optInt("roundLimit", 20)}"

        val them = v.optJSONObject("them") ?: JSONObject()
        val you = v.optJSONObject("you") ?: JSONObject()
        val oppHandCnt = them.optInt("hand", 0)
        val newOppLp = them.optInt("attempts").coerceAtLeast(0)
        val newMyLp = you.optInt("attempts").coerceAtLeast(0)

        oppNameTv.text = if (tg.player) "⚔ АТАКОВАТЬ $oppName!" else oppName
        oppNameTv.setTextColor(Color.parseColor(if (tg.player) "#FDE047" else "#FFFFFF"))
        oppHandTv.text = "Рука $oppHandCnt/$maxHand"
        oppDeckBadge.text = them.optInt("deck").toString()
        oppDiscardBadge.text = them.optInt("discard").toString()
        if (animateChanges && prevOppLp >= 0 && prevOppLp != newOppLp) {
            animateLpText(oppLpTv, prevOppLp, newOppLp)
        } else {
            oppLpTv.text = "❤ $newOppLp"
        }
        prevOppLp = newOppLp

        oppBar.background = roundBg(
            if (tg.player) "#421B0A" else "#1A1721",
            10,
            when {
                tg.player -> "#F59E0B"
                status == "active" && !v.optBoolean("yourTurn") -> "#EF4444"
                else -> "#2A2533"
            }
        )
        oppBar.setOnClickListener {
            if (tg.player && selFrom == "board" && selLane >= 0) {
                sendAction(JSONObject().put("type", "attack").put("lane", selLane).put("target", "player"))
            }
        }

        oppFanRow.removeAllViews()
        val fanCnt = oppHandCnt.coerceAtMost(6)
        val oppMid = (fanCnt - 1) / 2f
        for (i in 0 until fanCnt) {
            val s = DuelCardView(act, compact = true).apply {
                bindSleeve()
                rotation = (i - oppMid) * 5f
            }
            oppFanRow.addView(s, LinearLayout.LayoutParams(dp(20), dp(28)).apply {
                if (i > 0) marginStart = -dp(7)
            })
        }

        val lanes = v.optJSONArray("lanes") ?: JSONArray()
        oppLanesRow.removeAllViews()
        myLanesRow.removeAllViews()
        oppSlotViews.clear()
        mySlotViews.clear()
        val pending = v.optJSONObject("pending")
        val pendingKind = pending?.optString("kind").orEmpty()
        val nextUids = HashMap<String, Int>()

        for (i in 0 until lanes.length()) {
            val laneObj = lanes.getJSONObject(i)

            val thObj = laneObj.optJSONObject("theirs")
            val thKey = "them-$i"
            val thUid = thObj?.optInt("uid", -1) ?: -1
            if (thUid >= 0) nextUids[thKey] = thUid
            val thNew = animateChanges && thUid >= 0 && knownBoardUids[thKey] != thUid
            val thIsTarget = tg.slots.contains(thKey)
            val thSel = selFrom == "enemy" && selLane == i
            val thSlot = buildBoardSlot(thObj, laneObj.optInt("theirAttack", -1), "them", i, thIsTarget, thSel, rules, pendingKind, thNew)
            oppSlotViews.add(thSlot)
            oppLanesRow.addView(thSlot, weight(1f, start = 2, end = 2))

            val yrObj = laneObj.optJSONObject("yours")
            val yrKey = "you-$i"
            val yrUid = yrObj?.optInt("uid", -1) ?: -1
            if (yrUid >= 0) nextUids[yrKey] = yrUid
            val yrNew = animateChanges && yrUid >= 0 && knownBoardUids[yrKey] != yrUid
            val yrIsTarget = tg.slots.contains(yrKey)
            val yrSel = selFrom == "board" && selLane == i
            val yrSlot = buildBoardSlot(yrObj, laneObj.optInt("yourAttack", -1), "you", i, yrIsTarget, yrSel, rules, pendingKind, yrNew)
            mySlotViews.add(yrSlot)
            myLanesRow.addView(yrSlot, weight(1f, start = 2, end = 2))
        }
        knownBoardUids.clear()
        knownBoardUids.putAll(nextUids)

        castBtn.visibility = if (tg.cast) View.VISIBLE else View.GONE
        bannerTv.text = when {
            status == "done" -> when (d.optString("result")) {
                "won" -> "🏆 ПОБЕДА!"
                "lost" -> "💀 ПОРАЖЕНИЕ"
                else -> "🤝 НИЧЬЯ"
            }
            status == "cancelled" -> "Матч отменён"
            spectator -> "👁 Просмотр матча"
            actBusy -> "Отправляю ход..."
            pending != null -> when (pendingKind) {
                "discard" -> "Сбрось карту из руки (ост.: ${pending.optInt("left", 1)})"
                "silence" -> "Выбери врага для Тишины"
                "mimic" -> "Выбери врага для копирования"
                else -> "Выбери цель"
            }
            yourTurn -> "Твой ход"
            else -> "Ход $oppName..."
        }
        bannerTv.setTextColor(
            when {
                status == "done" && d.optString("result") == "won" -> Color.parseColor("#4ADE80")
                status == "done" && d.optString("result") == "lost" -> Color.parseColor("#F87171")
                pending != null -> Color.parseColor("#FBBF24")
                yourTurn -> Color.parseColor("#FBBF24")
                else -> Color.parseColor("#9CA3AF")
            }
        )

        val myEnergy = you.optInt("energy", 0)
        val turnEnergy = you.optInt("turnEnergy", myEnergy).coerceAtLeast(myEnergy)
        val handArr = you.optJSONArray("hand")
        val myHandCnt = handArr?.length() ?: you.optInt("hand", 0)

        myNameTv.text = myName
        if (animateChanges && prevMyLp >= 0 && prevMyLp != newMyLp) {
            animateLpText(myLpTv, prevMyLp, newMyLp)
            if (newMyLp < prevMyLp && !spectator) fxRedVignette()
        } else {
            myLpTv.text = "❤ $newMyLp"
        }
        prevMyLp = newMyLp

        myEnergyTv.text = "◆ $myEnergy/$turnEnergy"
        myHandTv.text = "Рука $myHandCnt/$maxHand"
        myDeckBadge.text = you.optInt("deck").toString()
        myDiscardBadge.text = you.optInt("discard").toString()
        myTurnChip.visibility = if (yourTurn) View.VISIBLE else View.GONE
        myTurnChip.text = "Твой ход"
        emoteBtn.visibility = if (!spectator && status == "active") View.VISIBLE else View.GONE
        myBar.background = roundBg(
            if (yourTurn) "#221D15" else "#1A1721",
            10,
            if (yourTurn) "#D97706" else "#2A2533"
        )

        endTurnBtn.isEnabled = yourTurn && !actBusy && pending == null
        endTurnBtn.visibility = if (status == "active" && !spectator) View.VISIBLE else View.GONE
        forfeitBtn.visibility = if (status == "active" && !spectator) View.VISIBLE else View.GONE
        (endTurnBtn.background as GradientDrawable).setColor(
            Color.parseColor(if (endTurnBtn.isEnabled) "#38BDF8" else "#334155")
        )
        endTurnBtn.setTextColor(Color.parseColor(if (endTurnBtn.isEnabled) "#0B1120" else "#94A3B8"))

        updateInfoPanel(d, v, rules, tg, oppName)

        myHandRow.removeAllViews()
        if (handArr == null) {
            myHandRow.addView(TextView(act).apply {
                text = if (spectator) "Карты игрока скрыты ($myHandCnt)" else "В руке нет карт"
                textSize = 12.5f
                setTextColor(Color.parseColor("#9CA3AF"))
            })
        } else {
            val mid = (handArr.length() - 1) / 2f
            for (i in 0 until handArr.length()) {
                val cObj = handArr.getJSONObject(i)
                val cardData = parseCard(cObj, rules, -1)
                val isSel = selFrom == "hand" && selUid == cardData.uid
                val isDiscardTarget = yourTurn && pendingKind == "discard"
                val affordable = cardData.cost <= myEnergy
                val cardView = DuelCardView(act, compact = false).apply {
                    bind(
                        cardData,
                        onBoard = false,
                        isSelected = isSel,
                        isTarget = isDiscardTarget,
                        dimmed = yourTurn && pending == null && !affordable
                    )
                    val targetRot = if (isSel) 0f else (i - mid) * 2.2f
                    val targetTy = if (isSel) -dp(12).toFloat() else abs(i - mid) * dp(2).toFloat()
                    val targetSc = if (isSel) 1.06f else 1f
                    rotation = targetRot
                    translationY = if (isSel) 0f else targetTy
                    scaleX = if (isSel) 1f else targetSc
                    scaleY = if (isSel) 1f else targetSc
                    elevation = dp(if (isSel) 14 else 6).toFloat()
                    if (isSel) {
                        animate().translationY(targetTy).scaleX(targetSc).scaleY(targetSc)
                            .setDuration(170).setInterpolator(DecelerateInterpolator()).start()
                    }
                    setOnClickListener {
                        if (actBusy) return@setOnClickListener
                        if (isDiscardTarget) {
                            sendAction(JSONObject().put("type", "pick").put("uid", cardData.uid))
                            return@setOnClickListener
                        }
                        if (isSel) {
                            showCardInfoDialog(cardData)
                        } else {
                            selFrom = "hand"
                            selUid = cardData.uid
                            selLane = -1
                            renderMatch(animateChanges = false)
                        }
                    }
                    setOnLongClickListener {
                        showCardInfoDialog(cardData)
                        true
                    }
                }
                myHandRow.addView(cardView, LinearLayout.LayoutParams(dp(106), dp(148)).apply {
                    if (i > 0) marginStart = dp(6)
                })
            }
        }
        updateClocks()
    }

    private fun buildBoardSlot(
        cardObj: JSONObject?,
        overrideAtk: Int,
        side: String,
        laneIdx: Int,
        isTarget: Boolean,
        isSelected: Boolean,
        rules: JSONObject,
        pendingKind: String,
        animateEntrance: Boolean
    ): FrameLayout {
        val slot = FrameLayout(act).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (isTarget && cardObj == null) "#2D2110" else "#1D171F"))
                cornerRadius = dp(10).toFloat()
                setStroke(
                    dp(if (isTarget) 2 else 1),
                    Color.parseColor(if (isTarget) "#F59E0B" else "#2F2633")
                )
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            clipChildren = false
        }

        if (cardObj == null) {
            slot.addView(TextView(act).apply {
                text = if (isTarget) "+\nСюда" else ""
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FBBF24"))
                gravity = Gravity.CENTER
            })
            slot.setOnClickListener {
                if (isTarget && selFrom == "hand" && selUid >= 0) {
                    sendAction(JSONObject().put("type", "play").put("uid", selUid).put("lane", laneIdx))
                }
            }
            return slot
        }

        val data = parseCard(cardObj, rules, overrideAtk)
        val cv = DuelCardView(act, compact = true).apply {
            bind(
                data,
                onBoard = true,
                isSelected = isSelected,
                isTarget = isTarget,
                dimmed = false
            )
            if (animateEntrance) {
                scaleX = 1.18f
                scaleY = 1.18f
                translationY = dp(if (side == "you") 18 else -18).toFloat()
                alpha = 0f
                animate().scaleX(1f).scaleY(1f).translationY(0f).alpha(1f)
                    .setDuration(260).setInterpolator(OvershootInterpolator(1.1f)).start()
            }
            setOnClickListener {
                if (actBusy) return@setOnClickListener
                if (isTarget) {
                    when {
                        pendingKind == "silence" || pendingKind == "mimic" ->
                            sendAction(JSONObject().put("type", "pick").put("lane", laneIdx))
                        selFrom == "board" && side == "you" ->
                            sendAction(JSONObject().put("type", "sacrifice").put("lane", selLane).put("target", laneIdx))
                        selFrom == "board" && side == "them" ->
                            sendAction(JSONObject().put("type", "attack").put("lane", selLane).put("target", laneIdx))
                        selFrom == "hand" && selUid >= 0 ->
                            sendAction(JSONObject().put("type", "spell").put("uid", selUid).put("side", side).put("lane", laneIdx))
                    }
                    return@setOnClickListener
                }
                val fromKey = if (side == "you") "board" else "enemy"
                if (isSelected) {
                    showCardInfoDialog(data)
                } else {
                    selFrom = fromKey
                    selLane = laneIdx
                    selUid = -1
                    renderMatch(animateChanges = false)
                }
            }
            setOnLongClickListener {
                showCardInfoDialog(data)
                true
            }
        }
        slot.addView(cv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        return slot
    }

    private fun updateInfoPanel(d: JSONObject, v: JSONObject, rules: JSONObject, tg: Targets, oppName: String) {
        val status = d.optString("status")
        val spectator = d.optBoolean("spectator")
        val mine = status == "active" && !spectator && v.optBoolean("yourTurn")
        val pending = v.optJSONObject("pending")
        val energy = v.optJSONObject("you")?.optInt("energy") ?: 0

        if (status != "active") {
            val res = when (d.optString("result")) {
                "won" -> "Победа! Ты выиграл этот бой."
                "lost" -> "Поражение. Попробуй другую тактику или колоду."
                else -> "Матч завершился вничью."
            }
            infoTitleTv.text = res
            infoDescTv.text = "Нажми «Лог» сверху, чтобы посмотреть ход боя."
            infoActionTv.text = "Нажми «← Лобби» для нового матча."
            return
        }

        if (mine && pending != null) {
            val kind = pending.optString("kind")
            infoTitleTv.text = when (kind) {
                "discard" -> "Нужно сбросить карту (${pending.optInt("left", 1)})"
                "silence" -> "Способность Тишина"
                "mimic" -> "Способность Мимик"
                else -> "Обязательный выбор"
            }
            infoDescTv.text = when (kind) {
                "discard" -> "Тапни на карту в своей руке — она уйдёт в сброс."
                "silence" -> "Тапни на подсвеченного врага, чтобы отключить его способность."
                "mimic" -> "Тапни на подсвеченного врага, чтобы скопировать его статы."
                else -> "Выбери подсвеченную цель."
            }
            infoActionTv.text = "Завершить ход можно только после выбора."
            return
        }

        val selected = findSelectedCard(v, rules)
        if (selected != null) {
            val c = selected.first
            val where = selected.second
            val stats = if (c.type == "spell") "Заклинание • ⚡${c.cost}" else "Юнит • ⚡${c.cost} • ⚔${c.atk} ❤${c.hp.coerceAtLeast(0)}/${c.maxHp}"
            infoTitleTv.text = "${c.name} ($where • $stats)"
            val abTxt = "${c.abilityName}${if (c.silenced) " [отключено]" else ""}: ${c.abilityText}"
            infoDescTv.text = abTxt
            val nextStep = when {
                !mine -> "Второй тап по карте — подробнее о статусах."
                selFrom == "hand" -> when {
                    c.cost > energy -> "Не хватает энергии: нужно ⚡${c.cost}, а у тебя ⚡$energy."
                    tg.cast -> "Нажми «✦ Применить» по центру стола, чтобы скастовать."
                    c.type == "unit" -> if (tg.slots.isEmpty()) "На твоей стороне нет свободных слотов." else "Нажми на жёлтый слот «+ Сюда», чтобы выставить юнита."
                    else -> if (tg.slots.isEmpty()) "Сейчас нет подходящих целей на столе." else "Нажми на подсвеченного жёлтым юнита."
                }
                selFrom == "board" -> when {
                    tg.slots.any { it.startsWith("them-") } && tg.player -> "Тапни по жёлтому врагу или по полосе $oppName сверху."
                    tg.slots.any { it.startsWith("them-") } -> "Тапни по подсвеченному врагу (Провокацию нужно бить первой)."
                    tg.player -> "У врага нет преград — тапни по полосе $oppName сверху!"
                    tg.slots.any { it.startsWith("you-") } -> "Можно пожертвовать союзника — тапни на жёлтого своего юнита."
                    c.frozen -> "Юнит заморожен и пропускает атаку в этот ход."
                    c.fresh -> "В самый первый ход дуэли атаковать нельзя."
                    else -> "Этот юнит уже атаковал в этом ходу."
                }
                else -> "Вражеский юнит. Второй тап откроет подробное окно."
            }
            infoActionTv.text = nextStep
            return
        }

        if (mine) {
            infoTitleTv.text = "Твой ход • Энергия ◆ $energy"
            infoDescTv.text = "Тапни по карте в руке, чтобы сыграть, или по юниту с зелёной рамкой для атаки."
            infoActionTv.text = if (v.optBoolean("ceasefire")) {
                "Перемирие: в этот ход никто не может атаковать."
            } else {
                "Повторный тап или удержание любой карты откроет полное описание."
            }
        } else {
            infoTitleTv.text = if (spectator) "Режим зрителя" else "Ходит $oppName..."
            infoDescTv.text = "Пока ждёшь, можешь тапать по картам и стопкам, чтобы читать способности."
            infoActionTv.text = "Стол обновляется автоматически каждые 2 секунды."
        }
    }

    private fun findSelectedCard(v: JSONObject, rules: JSONObject): Pair<DuelCardData, String>? {
        if (selFrom == "hand") {
            val hand = v.optJSONObject("you")?.optJSONArray("hand") ?: return null
            for (i in 0 until hand.length()) {
                val o = hand.getJSONObject(i)
                if (o.optInt("uid") == selUid) return parseCard(o, rules, -1) to "рука"
            }
        } else if (selFrom == "board") {
            val l = v.optJSONArray("lanes")?.optJSONObject(selLane) ?: return null
            val o = l.optJSONObject("yours") ?: return null
            return parseCard(o, rules, l.optInt("yourAttack", -1)) to "твой стол"
        } else if (selFrom == "enemy") {
            val l = v.optJSONArray("lanes")?.optJSONObject(selLane) ?: return null
            val o = l.optJSONObject("theirs") ?: return null
            return parseCard(o, rules, l.optInt("theirAttack", -1)) to "враг"
        }
        return null
    }

    private fun playEventFx(events: List<JSONObject>) {
        var delay = 0L
        for (e in events.take(10)) {
            val t = e.optString("t")
            val side = e.optString("side")
            val lane = e.optInt("lane", -1)
            val d = delay
            when (t) {
                "turn" -> {
                    val isMine = side == "you" && matchJson?.optBoolean("spectator") != true
                    main.postDelayed({
                        if (!destroyed && matchId != null) {
                            fxTurnBanner(if (isMine) "ТВОЙ ХОД" else "ХОД СОПЕРНИКА", isMine)
                        }
                    }, d)
                    delay += 260L
                }
                "play" -> {
                    val slot = slotFor(side, lane)
                    if (slot != null) {
                        main.postDelayed({
                            if (!destroyed && matchId != null) {
                                fxRing(slot, "#FDE047")
                                fxSparks(slot, "#FBBF24", 10)
                            }
                        }, d)
                        delay += 160L
                    }
                }
                "spell" -> {
                    val tSide = e.optString("targetSide").ifEmpty { side }
                    val target = if (lane >= 0) slotFor(tSide, lane) else arenaPanel
                    val name = e.optJSONObject("card")?.optString("name").orEmpty()
                    if (target != null) {
                        main.postDelayed({
                            if (!destroyed && matchId != null) {
                                fxRing(target, "#C084FC")
                                fxSparks(target, "#A855F7", 14)
                                if (name.isNotEmpty()) fxFloatText(target, "✦ $name", "#E9D5FF", 13f)
                            }
                        }, d)
                        delay += 220L
                    }
                }
                "attack" -> {
                    val foeSide = if (side == "you") "them" else "you"
                    val atkSlot = slotFor(side, lane)
                    val targetRaw = e.opt("target")
                    val toPlayer = targetRaw == "player"
                    val tgtView: View? = if (toPlayer) {
                        if (foeSide == "them") oppBar else myBar
                    } else {
                        slotFor(foeSide, e.optInt("target", -1))
                    }
                    val dmg = e.optInt("dmg", 0)
                    main.postDelayed({
                        if (!destroyed && matchId != null) {
                            if (atkSlot != null && tgtView != null) fxLunge(atkSlot, tgtView)
                            if (tgtView != null) {
                                fxShake(tgtView, if (toPlayer) 8f else 11f)
                                fxSparks(tgtView, "#F87171", if (toPlayer) 16 else 12)
                                if (dmg > 0) fxFloatText(tgtView, "-$dmg", "#F87171", if (toPlayer) 20f else 17f)
                            }
                            if (toPlayer) fxShake(arenaPanel, 6f)
                        }
                    }, d)
                    delay += 240L
                }
                "effect", "hit", "fatigue", "retaliate" -> {
                    val target: View? = if (t == "retaliate") {
                        val foeSide = if (side == "you") "them" else "you"
                        slotFor(foeSide, e.optInt("toLane", -1))
                    } else if (lane >= 0) {
                        slotFor(side, lane)
                    } else {
                        if (side == "them") oppBar else myBar
                    }
                    val dmg = e.optInt("dmg", 0)
                    if (target != null && dmg > 0) {
                        main.postDelayed({
                            if (!destroyed && matchId != null) {
                                fxShake(target, 7f)
                                fxSparks(target, "#FB7185", 10)
                                fxFloatText(target, "-$dmg", "#F87171", 16f)
                            }
                        }, d)
                        delay += 170L
                    }
                }
                "heal", "restore" -> {
                    val target: View? = if (lane >= 0) slotFor(side, lane) else if (side == "them") oppBar else myBar
                    val amt = e.optInt("amount", 0)
                    if (target != null && amt > 0) {
                        main.postDelayed({
                            if (!destroyed && matchId != null) {
                                fxRing(target, "#4ADE80")
                                fxSparks(target, "#4ADE80", 10)
                                fxFloatText(target, "+$amt ❤", "#4ADE80", 16f)
                            }
                        }, d)
                        delay += 170L
                    }
                }
                "buff", "learn" -> {
                    val slot = slotFor(side, lane)
                    if (slot != null) {
                        main.postDelayed({
                            if (!destroyed && matchId != null) {
                                fxRing(slot, "#FDE047")
                                fxFloatText(slot, if (t == "learn") "+1 ⚔" else "Усилен!", "#FDE047", 14f)
                            }
                        }, d)
                        delay += 150L
                    }
                }
                "freeze", "poison", "silence", "saved" -> {
                    val slot = slotFor(side, lane)
                    if (slot != null) {
                        val pair = when (t) {
                            "freeze" -> "❄ Заморожен" to "#38BDF8"
                            "poison" -> "☠ Яд" to "#A3E635"
                            "silence" -> "🔇 Тишина" to "#F87171"
                            else -> "🛡 Выжил!" to "#FDE047"
                        }
                        main.postDelayed({
                            if (!destroyed && matchId != null) {
                                fxRing(slot, pair.second)
                                fxFloatText(slot, pair.first, pair.second, 13f)
                            }
                        }, d)
                        delay += 160L
                    }
                }
                "destroy" -> {
                    val slot = slotFor(side, lane)
                    if (slot != null) {
                        main.postDelayed({
                            if (!destroyed && matchId != null) {
                                fxSparks(slot, "#F97316", 16)
                                fxFloatText(slot, "💥", "#FDBA74", 18f)
                            }
                        }, d)
                        delay += 160L
                    }
                }
            }
        }
    }

    private fun slotFor(side: String, lane: Int): FrameLayout? {
        if (lane < 0) return null
        return if (side == "you") mySlotViews.getOrNull(lane) else oppSlotViews.getOrNull(lane)
    }

    private fun relativeCenter(target: View): Pair<Float, Float>? {
        if (!target.isAttachedToWindow || !fxOverlay.isAttachedToWindow) return null
        val tLoc = IntArray(2)
        val oLoc = IntArray(2)
        target.getLocationInWindow(tLoc)
        fxOverlay.getLocationInWindow(oLoc)
        val cx = (tLoc[0] - oLoc[0]) + target.width / 2f
        val cy = (tLoc[1] - oLoc[1]) + target.height / 2f
        return cx to cy
    }

    private fun fxTurnBanner(text: String, isMine: Boolean) {
        val bar = TextView(act).apply {
            this.text = text
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (isMine) "#FEF08A" else "#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(9), dp(24), dp(9))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.parseColor(if (isMine) "#D978350F" else "#D91E293B"),
                    Color.parseColor(if (isMine) "#E692400E" else "#E6334155"),
                    Color.TRANSPARENT
                )
            )
            alpha = 0f
            translationX = -dp(40).toFloat()
        }
        fxOverlay.addView(
            bar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        bar.animate().alpha(1f).translationX(0f).setDuration(240).setInterpolator(DecelerateInterpolator()).withEndAction {
            main.postDelayed({
                bar.animate().alpha(0f).translationX(dp(40).toFloat()).setDuration(260).withEndAction {
                    fxOverlay.removeView(bar)
                }.start()
            }, 680)
        }.start()
    }

    private fun fxFloatText(anchor: View, txt: String, colorHex: String, spSize: Float) {
        val pos = relativeCenter(anchor) ?: return
        val tv = TextView(act).apply {
            text = txt
            textSize = spSize
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(colorHex))
            setShadowLayer(dp(4).toFloat(), 0f, dp(1).toFloat(), Color.BLACK)
            alpha = 0f
            scaleX = 0.5f
            scaleY = 0.5f
        }
        fxOverlay.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        tv.post {
            tv.x = pos.first - tv.width / 2f
            tv.y = pos.second - tv.height / 2f
            tv.animate().alpha(1f).scaleX(1.15f).scaleY(1.15f).setDuration(150).setInterpolator(OvershootInterpolator()).withEndAction {
                tv.animate().translationYBy(-dp(42).toFloat()).scaleX(0.95f).scaleY(0.95f).alpha(0f)
                    .setDuration(750).setInterpolator(DecelerateInterpolator()).withEndAction {
                        fxOverlay.removeView(tv)
                    }.start()
            }.start()
        }
    }

    private fun fxRing(anchor: View, colorHex: String) {
        val pos = relativeCenter(anchor) ?: return
        val size = dp(48)
        val ring = View(act).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(3), Color.parseColor(colorHex))
            }
            x = pos.first - size / 2f
            y = pos.second - size / 2f
            scaleX = 0.35f
            scaleY = 0.35f
            alpha = 0.95f
        }
        fxOverlay.addView(ring, FrameLayout.LayoutParams(size, size))
        ring.animate().scaleX(2.1f).scaleY(2.1f).alpha(0f).setDuration(420).setInterpolator(DecelerateInterpolator()).withEndAction {
            fxOverlay.removeView(ring)
        }.start()
    }

    private fun fxSparks(anchor: View, colorHex: String, count: Int) {
        val pos = relativeCenter(anchor) ?: return
        val col = Color.parseColor(colorHex)
        val dotSize = dp(6)
        for (i in 0 until count) {
            val angle = (i.toDouble() / count) * Math.PI * 2.0 + Math.random() * 0.4
            val dist = dp(24) + (Math.random() * dp(28)).toFloat()
            val dot = View(act).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(col)
                }
                x = pos.first - dotSize / 2f
                y = pos.second - dotSize / 2f
                alpha = 1f
            }
            fxOverlay.addView(dot, FrameLayout.LayoutParams(dotSize, dotSize))
            dot.animate()
                .translationXBy((cos(angle) * dist).toFloat())
                .translationYBy((sin(angle) * dist).toFloat())
                .scaleX(0.1f)
                .scaleY(0.1f)
                .alpha(0f)
                .setDuration(380 + (Math.random() * 200).toLong())
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { fxOverlay.removeView(dot) }
                .start()
        }
    }

    private fun fxLunge(attacker: View, target: View) {
        val a = relativeCenter(attacker) ?: return
        val b = relativeCenter(target) ?: return
        val dx = (b.first - a.first) * 0.32f
        val dy = (b.second - a.second) * 0.32f
        attacker.animate().translationX(dx).translationY(dy).scaleX(1.07f).scaleY(1.07f)
            .setDuration(140).setInterpolator(DecelerateInterpolator()).withEndAction {
                attacker.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setDuration(200).setInterpolator(DecelerateInterpolator()).start()
            }.start()
    }

    private fun fxShake(target: View, px: Float) {
        target.animate().translationX(px).setDuration(55).withEndAction {
            target.animate().translationX(-px * 0.8f).setDuration(55).withEndAction {
                target.animate().translationX(px * 0.4f).setDuration(55).withEndAction {
                    target.animate().translationX(0f).setDuration(55).start()
                }.start()
            }.start()
        }.start()
    }

    private fun fxRedVignette() {
        val v = View(act).apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(12), Color.parseColor("#88DC2626"))
            }
            alpha = 0f
        }
        fxOverlay.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        v.animate().alpha(1f).setDuration(120).withEndAction {
            v.animate().alpha(0f).setDuration(420).withEndAction { fxOverlay.removeView(v) }.start()
        }.start()
    }

    private fun animateLpText(tv: TextView, from: Int, to: Int) {
        ValueAnimator.ofInt(from, to).apply {
            duration = 380
            addUpdateListener { tv.text = "❤ ${it.animatedValue}" }
            start()
        }
        tv.animate().scaleX(1.3f).scaleY(1.3f).setDuration(140).withEndAction {
            tv.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
        }.start()
    }

    private fun parseCard(o: JSONObject, rules: JSONObject, overrideAtk: Int): DuelCardData {
        val abKey = o.optString("ability")
        val ab = rules.optJSONObject("abilities")?.optJSONObject(abKey)
        val rawAbName = ab?.optString("name").orEmpty().ifEmpty { abKey }
        val rawAbText = ab?.optString("text").orEmpty()
        val rawSafe = o.opt("safe")
        val safeBool = rawSafe == true || (rawSafe is Number && rawSafe.toInt() > 0)
        val safeHits = if (rawSafe is Number) rawSafe.toInt() else if (rawSafe == true) 1 else 0
        val atkVal = if (overrideAtk >= 0) overrideAtk else o.optInt("atk", 0)
        return DuelCardData(
            uid = o.optInt("uid", -1),
            id = o.optString("id"),
            name = o.optString("name", "Card"),
            tier = o.optString("tier", "Common"),
            type = o.optString("type", "unit"),
            cost = o.optInt("cost", 0),
            ability = abKey,
            abilityName = DuelRu.name(abKey, rawAbName),
            abilityText = DuelRu.desc(abKey, rawAbText),
            abilityTarget = ab?.optString("target").orEmpty(),
            atk = atkVal,
            baseAtk = o.optInt("baseAtk", o.optInt("atk", atkVal)),
            hp = o.optInt("hp", 0),
            maxHp = o.optInt("maxHp", o.optInt("hp", 0)),
            thumb = o.optString("thumb"),
            token = o.optBoolean("token", false),
            ready = o.optBoolean("ready", false),
            fresh = o.optBoolean("fresh", false),
            sacReady = o.optBoolean("sacReady", false),
            safe = safeBool,
            safeHits = safeHits,
            zeroed = o.optBoolean("zeroed", false),
            frozen = o.optBoolean("frozen", false),
            silenced = o.optBoolean("silenced", false),
            stolen = o.optBoolean("stolen", false),
            doom = o.optInt("doom", 0),
            lust = o.optInt("lust", 0),
            poison = o.optInt("poison", 0),
            boosted = o.optInt("boosted", 0),
            learned = o.optInt("learned", 0)
        )
    }

    private fun showRulesDialog() {
        val r = matchRules ?: deckData?.optJSONObject("rules")
        val lp = r?.optInt("attempts", 20) ?: 20
        val rounds = r?.optInt("roundLimit", 20) ?: 20
        val maxEn = r?.optInt("maxEnergy", 10) ?: 10
        val maxH = r?.optInt("maxHand", 8) ?: 8
        val secs = r?.optInt("turnSeconds", 60) ?: 60

        val text = buildString {
            append("• Цель: снизить жизни (❤) соперника с $lp до 0. После $rounds раундов побеждает тот, у кого больше ❤.\n\n")
            append("• Энергия (◆): в 1-м раунде даётся 1 энергия, затем +1 каждый раунд (до $maxEn). Ходящий вторым получает +1 бонусную энергию в свой первый ход. На ход даётся $secs сек.\n\n")
            append("• Юниты (UNIT): выкладываются на свободный слот за энергию и могут бить сразу (кроме самого первого хода дуэли). При ударе юниты НЕ получают ответный урон, если у цели нет Шипов.\n\n")
            append("• Атака по игроку: можно бить соперника напрямую, только если у него нет юнитов на столе (юниты с Полётом умеют перелетать через стол). Юнитов с Провокацией нужно атаковать первыми.\n\n")
            append("• Заклинания (SPELL): срабатывают сразу — либо по кнопке «✦ Применить», либо по выбранному юниту.\n\n")
            append("• Колода и сброс: максимум $maxH карт в руке. Когда колода пуста, весь сброс автоматически замешивается обратно.")
        }

        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Как играть в Дуэли")
            .setMessage(text)
            .setPositiveButton("Понятно", null)
            .show()
    }

    private fun showPileDialog(who: String, kind: String) {
        val v = matchJson?.optJSONObject("view") ?: return
        val rules = matchRules ?: return
        val sideObj = v.optJSONObject(who) ?: return
        val arr = sideObj.optJSONArray(if (kind == "draw") "deckList" else "discardList")
        if (arr == null) {
            toast("Содержимое этой стопки скрыто")
            return
        }
        val lines = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val c = parseCard(arr.getJSONObject(i), rules, -1)
            val stats = if (c.type == "spell") "SPELL" else "⚔${c.atk} ❤${c.hp}"
            lines.add("⚡${c.cost}  ${c.name} ($stats) — ${c.abilityName}")
        }
        val title = if (kind == "draw") "Осталось в колоде (${lines.size})" else "Сброс (${lines.size})"
        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setMessage(lines.joinToString("\n").ifEmpty { "Пусто" })
            .setPositiveButton("Закрыть", null)
            .show()
    }

    private fun showEmoteDialog() {
        val id = matchId ?: return
        val arr = matchRules?.optJSONObject("cosmetics")?.optJSONArray("emotes") ?: return
        val labels = ArrayList<String>()
        val keys = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            labels.add("${o.optString("icon")}  ${o.optString("text")}")
            keys.add(o.optString("key"))
        }
        if (labels.isEmpty()) return
        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Отправить эмоцию")
            .setItems(labels.toTypedArray()) { _, which ->
                val key = keys[which]
                io.execute {
                    val r = runCatching { apiPost("/api/duels/$id/emote", JSONObject().put("key", key)) }.getOrNull()
                    main.post {
                        if (destroyed || matchId != id) return@post
                        val ems = r?.json?.optJSONArray("emotes")
                        if (r != null && r.code in 200..299 && ems != null) {
                            matchJson?.put("emotes", ems)
                            matchJson?.let { popNewEmotes(it) }
                        } else {
                            toast(r?.json?.optString("error").orEmpty().ifEmpty { "Не удалось отправить" })
                        }
                    }
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showCardInfoDialog(c: DuelCardData) {
        val rawAb = matchRules?.optJSONObject("abilities")?.optJSONObject(c.ability)
        val rawName = rawAb?.optString("name").orEmpty()
        val rawText = rawAb?.optString("text").orEmpty()

        val sb = StringBuilder()
        sb.append(if (c.type == "spell") "Заклинание" else "Юнит")
        sb.append(" • ${c.tier} • ⚡${c.cost}\n")
        if (c.type != "spell") sb.append("Атака: ⚔ ${c.atk}   Здоровье: ❤ ${c.hp.coerceAtLeast(0)}/${c.maxHp}\n")
        val abTitle = if (rawName.isNotEmpty() && !rawName.equals(c.abilityName, true)) {
            "${c.abilityName} ($rawName)"
        } else c.abilityName
        sb.append("\nСпособность — $abTitle")
        if (c.silenced) sb.append(" (ОТКЛЮЧЕНО)")
        sb.append(":\n${c.abilityText}")
        if (rawText.isNotEmpty() && !rawText.equals(c.abilityText, true)) {
            sb.append("\n\nОригинал: $rawText")
        }

        val st = ArrayList<String>()
        if (c.ready) st.add("⚔ Готов атаковать в этот ход")
        if (c.fresh && !c.ready) st.add("🌙 Ожидание (в 1-й ход дуэли нельзя бить)")
        if (c.safe) st.add("🛡 Щит: блокирует урон (${c.safeHits})")
        if (c.zeroed) st.add("⬇ Атака снижена до 0 до следующего хода")
        if (c.frozen) st.add("❄ Заморожен: не может атаковать в этот ход")
        if (c.silenced) st.add("🔇 Тишина: способность отключена")
        if (c.stolen) st.add("⇄ Под контролем другой стороны до конца хода")
        if (c.poison > 0) st.add("☠ Яд: -1 HP в начале хода владельца (ост.: ${c.poison})")
        if (c.doom > 0) st.add("⏳ Судный день: сработает через ${c.doom} ход.")
        if (c.lust > 0) st.add("🔥 Жажда крови: +${c.lust} ATK и +${c.lust} HP до следующего хода")
        if (c.boosted > 0) st.add("⚡ Усилен на этот ход (+${c.boosted} ATK)")
        if (c.learned > 0) st.add("📈 Накопленный рост (+${c.learned} ATK)")
        if (st.isNotEmpty()) sb.append("\n\nАктивные эффекты:\n").append(st.joinToString("\n"))

        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(c.name)
            .setMessage(sb.toString())
            .setPositiveButton("Закрыть", null)
            .show()
    }

    private fun showLogDialog() {
        val log = matchJson?.optJSONObject("view")?.optJSONArray("log") ?: return
        val lines = ArrayList<String>()
        for (i in (log.length() - 1) downTo (log.length() - 35).coerceAtLeast(0)) {
            val e = log.getJSONObject(i)
            val t = e.optString("t")
            val side = if (e.optString("side") == "you") "Ты" else "Враг"
            val line = when (t) {
                "turn" -> "— Раунд ${e.optInt("round")}: ход $side (◆${e.optInt("energy")})"
                "play" -> "$side выставил ${e.optJSONObject("card")?.optString("name").orEmpty()}"
                "spell" -> "$side применил ${e.optJSONObject("card")?.optString("name").orEmpty()}"
                "attack" -> "$side: ${e.optString("name")} → ${e.optString("targetName").ifEmpty { "игроку" }} (-${e.optInt("dmg")})"
                "effect", "hit" -> "${DuelRu.name("", e.optString("why"))}: -${e.optInt("dmg")} (${e.optString("name").ifEmpty { side }})"
                "heal", "restore" -> "+${e.optInt("amount")} HP (${DuelRu.name("", e.optString("why"))})"
                "destroy" -> "Уничтожен: ${e.optString("name")}"
                "over" -> "Конец матча (${e.optString("reason")})"
                else -> continue
            }
            lines.add(line)
        }
        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Лог матча")
            .setMessage(lines.joinToString("\n").ifEmpty { "Пока пусто" })
            .setPositiveButton("Закрыть", null)
            .show()
    }

    private fun showChatDialog() {
        val id = matchId ?: return
        val chatArr = matchJson?.optJSONArray("chat") ?: JSONArray()
        val lines = ArrayList<String>()
        for (i in 0 until chatArr.length()) {
            val m = chatArr.getJSONObject(i)
            val user = m.optJSONObject("user")?.optString("username").orEmpty().ifEmpty { "Игрок" }
            val body = if (m.optBoolean("removed")) "[удалено]" else m.optString("body")
            lines.add("$user: $body")
        }
        val box = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(4))
        }
        val msgTv = TextView(act).apply {
            text = lines.joinToString("\n").ifEmpty { "Сообщений пока нет" }
            textSize = 13f
            setTextColor(Color.parseColor("#E5E7EB"))
        }
        val input = EditText(act).apply {
            hint = "Написать сообщение..."
            setHintTextColor(Color.parseColor("#6B7280"))
            setTextColor(Color.WHITE)
            background = roundBg("#1E293B", 8)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        }
        box.addView(msgTv)
        box.addView(input)

        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Чат матча")
            .setView(box)
            .setPositiveButton("Отправить") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isEmpty()) return@setPositiveButton
                io.execute {
                    val r = runCatching { apiPost("/api/duels/$id/chat", JSONObject().put("body", text)) }.getOrNull()
                    main.post {
                        if (destroyed || matchId != id) return@post
                        val chat = r?.json?.optJSONArray("chat")
                        if (r != null && r.code in 200..299 && chat != null) {
                            matchJson?.put("chat", chat)
                            toast("Отправлено")
                        } else {
                            toast(r?.json?.optString("error").orEmpty().ifEmpty { "Не отправлено" })
                        }
                    }
                }
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun updateClocks() {
        val qs = queueSince
        if (qs != null && matchId == null) {
            val sec = ((System.currentTimeMillis() - qs) / 1000).coerceAtLeast(0L)
            val txt = "Ищем соперника... ${sec / 60}:${(sec % 60).toString().padStart(2, '0')} • в очереди: $queueWaiting"
            lobbyRoot.findViewWithTag<TextView>("queueStatus")?.text = txt
        }

        val d = matchJson ?: return
        if (matchId == null || d.optString("status") != "active") {
            timerTv.text = ""
            return
        }
        val dl = d.optLong("deadline", 0L)
        if (dl <= 0L) {
            timerTv.text = ""
            return
        }
        val leftMs = dl - (System.currentTimeMillis() + serverOffset)
        val secs = ((leftMs + 999) / 1000).coerceAtLeast(0L)
        timerTv.text = "⏱ ${secs}s"
        val urgent = d.optJSONObject("view")?.optBoolean("yourTurn") == true && secs <= 15
        timerTv.setTextColor(Color.parseColor(if (urgent) "#EF4444" else "#FDE68A"))
        if (leftMs <= 0L && !actBusy && !expiring) {
            expiring = true
            pollMatch()
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(act, msg, Toast.LENGTH_SHORT).show()
    }

    private fun roundBg(hex: String, radiusDp: Int, strokeHex: String? = null) = GradientDrawable().apply {
        setColor(Color.parseColor(hex))
        cornerRadius = dp(radiusDp).toFloat()
        if (strokeHex != null) setStroke(dp(1), Color.parseColor(strokeHex))
    }

    private fun cardBox() = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundBg("#16151E", 14, "#272330")
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        }
    }

    private fun rowBox(topPad: Int) = LinearLayout(act).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(topPad), 0, 0)
    }

    private fun sectionTitle(t: String) = TextView(act).apply {
        text = t
        textSize = 15.5f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.WHITE)
    }

    private fun smallLink(t: String, hex: String = "#60A5FA", onClick: () -> Unit) = TextView(act).apply {
        text = t
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor(hex))
        setPadding(dp(7), dp(5), dp(7), dp(5))
        setOnClickListener { onClick() }
    }

    private fun smallBtn(t: String, hex: String, onClick: () -> Unit) = Button(act).apply {
        text = t
        isAllCaps = false
        textSize = 12f
        setTextColor(Color.WHITE)
        minHeight = 0
        minimumHeight = 0
        minWidth = 0
        minimumWidth = 0
        setPadding(dp(10), dp(6), dp(10), dp(6))
        background = roundBg(hex, 8)
        setOnClickListener { onClick() }
    }

    private fun pillBtn(t: String, hex: String, onClick: () -> Unit) = Button(act).apply {
        text = t
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = roundBg(hex, 10)
        setOnClickListener { onClick() }
    }

    private fun weight(w: Float, start: Int = 0, end: Int = 0) =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w).apply {
            marginStart = dp(start)
            marginEnd = dp(end)
        }

    private fun dp(v: Int) = (v * density).toInt()
}
