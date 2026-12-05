package com.dgbot

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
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

class DuelsTab(private val act: Activity) {
    private val density = act.resources.displayMetrics.density
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val lobbyScroll: ScrollView
    private val lobbyRoot: LinearLayout
    private val matchView: LinearLayout

    private val titleTv: TextView
    private val timerTv: TextView
    private val roundTv: TextView
    private val oppBar: LinearLayout
    private val oppNameTv: TextView
    private val oppLpTv: TextView
    private val oppMetaTv: TextView
    private val oppFanRow: LinearLayout
    private val oppLanesRow: LinearLayout
    private val bannerTv: TextView
    private val castBtn: Button
    private val myLanesRow: LinearLayout
    private val myBar: LinearLayout
    private val myLpTv: TextView
    private val myEnergyTv: TextView
    private val myMetaTv: TextView
    private val endTurnBtn: Button
    private val hintTv: TextView
    private val myHandRow: LinearLayout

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

    val view: FrameLayout

    private val clockTick = object : Runnable {
        override fun run() {
            if (destroyed) return
            updateClocks()
            main.postDelayed(this, 500)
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
            setBackgroundColor(Color.parseColor("#0F1117"))
        }

        lobbyRoot = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(24))
        }
        lobbyScroll = ScrollView(act).apply {
            clipToPadding = false
            addView(lobbyRoot)
        }

        matchView = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0B1324"), Color.parseColor("#0F1D2E"), Color.parseColor("#090F1C"))
            )
            setPadding(dp(8), dp(8), dp(8), dp(6))
            visibility = View.GONE
            clipChildren = false
            clipToPadding = false
        }

        val topBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(smallLink("← Лобби") { exitMatch() })
        titleTv = TextView(act).apply {
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            layoutParams = weight(1f, start = 6, end = 6)
        }
        topBar.addView(titleTv)
        timerTv = TextView(act).apply {
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FBBF24"))
            setPadding(dp(4), 0, dp(6), 0)
        }
        topBar.addView(timerTv)
        roundTv = TextView(act).apply {
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, dp(4), 0)
        }
        topBar.addView(roundTv)
        topBar.addView(smallLink("Лог") { showLogDialog() })
        topBar.addView(smallLink("Чат") { showChatDialog() })
        topBar.addView(smallLink("🏳", "#F87171") { confirmForfeit() })
        matchView.addView(topBar)

        oppBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = roundBg("#162033", 10, "#233554")
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        }
        val oppCol = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = weight(1f)
        }
        oppNameTv = TextView(act).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        oppMetaTv = TextView(act).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        oppCol.addView(oppNameTv)
        oppCol.addView(oppMetaTv)
        oppFanRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(8), 0)
        }
        oppLpTv = TextView(act).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F87171"))
        }
        oppBar.addView(oppCol)
        oppBar.addView(oppFanRow)
        oppBar.addView(oppLpTv)
        matchView.addView(oppBar)

        val arena = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(6), dp(4), dp(6))
            background = roundBg("#2A000000", 12, "#1E3A5F")
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
            clipChildren = false
        }

        oppLanesRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
        }
        arena.addView(oppLanesRow)

        val midRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        bannerTv = TextView(act).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            layoutParams = weight(1f)
        }
        castBtn = pillBtn("✦ Применить", "#7C3AED") {
            if (selFrom == "hand" && selUid >= 0) sendAction(JSONObject().put("type", "spell").put("uid", selUid))
        }.apply {
            visibility = View.GONE
            textSize = 11.5f
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        midRow.addView(bannerTv)
        midRow.addView(castBtn)
        arena.addView(midRow)

        myLanesRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
        }
        arena.addView(myLanesRow)
        matchView.addView(arena)

        myBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(8), dp(6))
            background = roundBg("#162033", 10, "#233554")
        }
        val myCol = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = weight(1f)
        }
        val myTopStats = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        myLpTv = TextView(act).apply {
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#4ADE80"))
        }
        myEnergyTv = TextView(act).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(dp(12), 0, 0, 0)
        }
        myTopStats.addView(myLpTv)
        myTopStats.addView(myEnergyTv)
        myMetaTv = TextView(act).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        myCol.addView(myTopStats)
        myCol.addView(myMetaTv)

        endTurnBtn = pillBtn("Конец хода", "#2563EB") {
            sendEndTurn()
        }.apply {
            textSize = 12.5f
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        myBar.addView(myCol)
        myBar.addView(endTurnBtn)
        matchView.addView(myBar)

        hintTv = TextView(act).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(2))
        }
        matchView.addView(hintTv)

        myHandRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            setPadding(dp(10), dp(18), dp(10), dp(4))
            clipChildren = false
            clipToPadding = false
        }
        val handScroll = HorizontalScrollView(act).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(156))
            addView(myHandRow)
        }
        matchView.addView(handScroll)

        view.addView(lobbyScroll)
        view.addView(matchView)
        main.post(clockTick)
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
                text = "Дуэли (Онлайн)"
                textSize = 21f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            }, weight(1f))
            addView(smallLink("Обновить ↻") { loadLobby() })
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
                        text = "В поиске сейчас: $queueWaiting"
                        textSize = 12f
                        setTextColor(Color.parseColor("#94A3B8"))
                        setPadding(0, dp(6), 0, 0)
                    })
                }
            }

            addView(rowBox(10).apply {
                if (botMatch != null) {
                    val bId = botMatch.optInt("id")
                    addView(pillBtn("🤖 Продолжить с ботом", "#374151") { openMatch(bId) }, weight(1.2f, end = 6))
                    addView(pillBtn("Новая", "#4B5563") { startBotMatch() }, weight(0.8f, start = 6))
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
                        addView(sectionTitle("Колода: $curName"), weight(1f))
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
                        text = "Собрать/изменить состав колоды можно на сайте — здесь выбирается активная сохранённая колода."
                        textSize = 11.5f
                        setTextColor(Color.parseColor("#94A3B8"))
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
                            addView(smallBtn("Нет", "#374151") { respondChallenge(pId, false) }, LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginStart = dp(6) })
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
                hint = "Ник игрока"
                setHintTextColor(Color.parseColor("#6B7280"))
                setTextColor(Color.WHITE)
                textSize = 14f
                isSingleLine = true
                background = roundBg("#232836", 8)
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
                addView(sectionTitle("История"))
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
        clearSelection()
        expiring = false
        lobbyScroll.visibility = View.GONE
        matchView.visibility = View.VISIBLE
        bannerTv.text = "Загружаю матч..."
        io.execute {
            val r = runCatching { apiGet("/api/duels/$id") }.getOrNull()
            main.post {
                if (destroyed || matchId != id) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null) {
                    applyMatchState(json)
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
        main.removeCallbacks(matchPollTask)
        matchView.visibility = View.GONE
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
                    if (nextUpd >= prevUpd) {
                        applyMatchState(json)
                    }
                }
                if (matchJson?.optString("status") == "active") scheduleMatchPoll()
            }
        }
    }

    private fun scheduleMatchPoll() {
        main.removeCallbacks(matchPollTask)
        val status = matchJson?.optString("status")
        if (matchId != null && status == "active") {
            main.postDelayed(matchPollTask, 2_000L)
        }
    }

    private fun applyMatchState(incoming: JSONObject) {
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
        renderMatch()
    }

    private fun sendAction(payload: JSONObject) {
        val id = matchId ?: return
        val seq = matchJson?.optJSONObject("view")?.optInt("seq", 0) ?: 0
        if (actBusy) return
        actBusy = true
        clearSelection()
        payload.put("seq", seq)
        renderMatch()
        io.execute {
            val r = runCatching { apiPost("/api/duels/$id/act", payload) }.getOrNull()
            main.post {
                actBusy = false
                if (destroyed || matchId != id) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null) {
                    applyMatchState(json)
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
        renderMatch()
        io.execute {
            val r = runCatching { apiPost("/api/duels/$id/end", JSONObject().put("seq", seq)) }.getOrNull()
            main.post {
                actBusy = false
                if (destroyed || matchId != id) return@post
                val json = r?.json
                if (r != null && r.code == 200 && json != null) {
                    applyMatchState(json)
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
                        if (r != null && r.code == 200 && json != null) applyMatchState(json)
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

    private fun renderMatch() {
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
        val tg = computeTargets()

        titleTv.text = if (spectator) "$myName vs $oppName" else "vs $oppName"
        roundTv.text = "R${v.optInt("round", 1)}/${v.optInt("roundLimit", 20)}"

        val them = v.optJSONObject("them") ?: JSONObject()
        val you = v.optJSONObject("you") ?: JSONObject()
        val oppHandCnt = them.optInt("hand", 0)

        oppNameTv.text = if (tg.player) "⚔ АТАКОВАТЬ $oppName!" else oppName
        oppNameTv.setTextColor(Color.parseColor(if (tg.player) "#FDE047" else "#FFFFFF"))
        oppMetaTv.text = "Рука: $oppHandCnt • Колода: ${them.optInt("deck")} • Сброс: ${them.optInt("discard")}"
        oppLpTv.text = "❤ ${them.optInt("attempts").coerceAtLeast(0)}"
        oppBar.background = roundBg(
            if (tg.player) "#451A03" else "#162033",
            10,
            if (tg.player) "#F59E0B" else if (status == "active" && !v.optBoolean("yourTurn")) "#EF4444" else "#233554"
        )
        oppBar.setOnClickListener {
            if (tg.player && selFrom == "board" && selLane >= 0) {
                sendAction(JSONObject().put("type", "attack").put("lane", selLane).put("target", "player"))
            }
        }

        oppFanRow.removeAllViews()
        for (i in 0 until oppHandCnt.coerceAtMost(7)) {
            val s = DuelCardView(act, compact = true).apply { bindSleeve() }
            oppFanRow.addView(s, LinearLayout.LayoutParams(dp(18), dp(26)).apply {
                if (i > 0) marginStart = -dp(7)
            })
        }

        val lanes = v.optJSONArray("lanes") ?: JSONArray()
        oppLanesRow.removeAllViews()
        myLanesRow.removeAllViews()
        val pending = v.optJSONObject("pending")
        val pendingKind = pending?.optString("kind").orEmpty()

        for (i in 0 until lanes.length()) {
            val laneObj = lanes.getJSONObject(i)
            val thObj = laneObj.optJSONObject("theirs")
            val thKey = "them-$i"
            val thIsTarget = tg.slots.contains(thKey)
            oppLanesRow.addView(buildBoardSlot(thObj, laneObj.optInt("theirAttack", -1), "them", i, thIsTarget, false, rules, pendingKind), weight(1f, start = 2, end = 2))

            val yrObj = laneObj.optJSONObject("yours")
            val yrKey = "you-$i"
            val yrIsTarget = tg.slots.contains(yrKey)
            val yrSel = selFrom == "board" && selLane == i
            myLanesRow.addView(buildBoardSlot(yrObj, laneObj.optInt("yourAttack", -1), "you", i, yrIsTarget, yrSel, rules, pendingKind), weight(1f, start = 2, end = 2))
        }

        castBtn.visibility = if (tg.cast) View.VISIBLE else View.GONE
        bannerTv.text = when {
            status == "done" -> when (d.optString("result")) {
                "won" -> "ПОБЕДА!"
                "lost" -> "ПОРАЖЕНИЕ"
                else -> "НИЧЬЯ"
            }
            status == "cancelled" -> "Матч отменён"
            spectator -> "Просмотр матча"
            actBusy -> "Отправляю ход..."
            pending != null -> when (pendingKind) {
                "discard" -> "Сбрось карту из руки (${pending.optInt("left", 1)})"
                "silence" -> "Выбери юнита врага для Silence"
                "mimic" -> "Выбери юнита врага для копирования"
                else -> "Выбери цель"
            }
            yourTurn -> "Твой ход"
            else -> "Ход соперника ($oppName)..."
        }
        bannerTv.setTextColor(
            when {
                status == "done" && d.optString("result") == "won" -> Color.parseColor("#4ADE80")
                status == "done" && d.optString("result") == "lost" -> Color.parseColor("#F87171")
                pending != null -> Color.parseColor("#FBBF24")
                yourTurn -> Color.parseColor("#38BDF8")
                else -> Color.parseColor("#94A3B8")
            }
        )

        val myEnergy = you.optInt("energy", 0)
        val turnEnergy = you.optInt("turnEnergy", myEnergy).coerceAtLeast(myEnergy)
        myLpTv.text = "❤ ${you.optInt("attempts").coerceAtLeast(0)}"
        myEnergyTv.text = "⚡ $myEnergy/$turnEnergy"
        myMetaTv.text = "Колода: ${you.optInt("deck")} • Сброс: ${you.optInt("discard")}"
        myBar.background = roundBg("#162033", 10, if (yourTurn) "#22C55E" else "#233554")
        endTurnBtn.isEnabled = yourTurn && !actBusy && pending == null
        endTurnBtn.visibility = if (status == "active" && !spectator) View.VISIBLE else View.GONE
        (endTurnBtn.background as GradientDrawable).setColor(
            Color.parseColor(if (endTurnBtn.isEnabled) "#2563EB" else "#334155")
        )

        hintTv.text = buildHintText(d, v, rules, tg)

        myHandRow.removeAllViews()
        val handArr = you.optJSONArray("hand")
        if (handArr == null) {
            myHandRow.addView(TextView(act).apply {
                text = if (spectator) "Карты скрыты (${you.optInt("hand", 0)})" else "В руке пусто"
                textSize = 12.5f
                setTextColor(Color.parseColor("#94A3B8"))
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
                    rotation = if (isSel) 0f else (i - mid) * 3.5f
                    translationY = if (isSel) -dp(14).toFloat() else abs(i - mid) * dp(3).toFloat()
                    scaleX = if (isSel) 1.07f else 1f
                    scaleY = if (isSel) 1.07f else 1f
                    elevation = dp(if (isSel) 14 else 6).toFloat()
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
                            renderMatch()
                        }
                    }
                    setOnLongClickListener {
                        showCardInfoDialog(cardData)
                        true
                    }
                }
                myHandRow.addView(cardView, LinearLayout.LayoutParams(dp(88), dp(130)).apply {
                    if (i > 0) marginStart = -dp(10)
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
        pendingKind: String
    ): FrameLayout {
        val slot = FrameLayout(act).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (isTarget && cardObj == null) "#33F59E0B" else "#22000000"))
                cornerRadius = dp(9).toFloat()
                setStroke(
                    dp(if (isTarget) 2 else 1),
                    Color.parseColor(if (isTarget) "#F59E0B" else "#334155")
                )
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }

        if (cardObj == null) {
            slot.addView(TextView(act).apply {
                text = if (isTarget) "+" else ""
                textSize = 18f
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
                if (side == "you") {
                    if (isSelected) {
                        showCardInfoDialog(data)
                    } else {
                        selFrom = "board"
                        selLane = laneIdx
                        selUid = -1
                        renderMatch()
                    }
                } else {
                    showCardInfoDialog(data)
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

    private fun parseCard(o: JSONObject, rules: JSONObject, overrideAtk: Int): DuelCardData {
        val abKey = o.optString("ability")
        val ab = rules.optJSONObject("abilities")?.optJSONObject(abKey)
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
            abilityName = ab?.optString("name").orEmpty().ifEmpty { abKey },
            abilityText = ab?.optString("text").orEmpty(),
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

    private fun buildHintText(d: JSONObject, v: JSONObject, rules: JSONObject, tg: Targets): String {
        if (d.optString("status") != "active") return "Матч завершён • нажми «← Лобби» для нового боя"
        if (d.optBoolean("spectator")) return "Нажми на любую карту, чтобы прочитать её способность"
        if (!v.optBoolean("yourTurn")) return "Ждём ход соперника • можно нажать на карту для просмотра"
        if (selFrom == "hand") {
            val hand = v.optJSONObject("you")?.optJSONArray("hand")
            if (hand != null) {
                for (i in 0 until hand.length()) {
                    val o = hand.getJSONObject(i)
                    if (o.optInt("uid") == selUid) {
                        val c = parseCard(o, rules, -1)
                        val energy = v.optJSONObject("you")?.optInt("energy") ?: 0
                        return when {
                            c.cost > energy -> "${c.name}: нужно ⚡${c.cost} (сейчас ⚡$energy)"
                            tg.cast -> "${c.name} (${c.abilityName}) — жми «✦ Применить»"
                            c.type == "unit" -> "${c.name} — тапни на жёлтый слот «+» (повторный тап — инфо)"
                            else -> "${c.name} — тапни на подсвеченного юнита"
                        }
                    }
                }
            }
        }
        if (selFrom == "board") {
            return when {
                tg.slots.isNotEmpty() && tg.player -> "Тапни по вражескому юниту или по полосе соперника"
                tg.slots.isNotEmpty() -> "Тапни по подсвеченной цели"
                tg.player -> "Тапни по полосе соперника сверху, чтобы атаковать!"
                else -> "Этот юнит сейчас не может атаковать (повторный тап — инфо)"
            }
        }
        return "Тап по карте в руке или по зелёному юниту на столе • Удержание — инфо"
    }

    private fun showCardInfoDialog(c: DuelCardData) {
        val sb = StringBuilder()
        sb.append(if (c.type == "spell") "Заклинание" else "Юнит")
        sb.append(" • ${c.tier} • ⚡${c.cost}\n")
        if (c.type != "spell") sb.append("Атака: ⚔ ${c.atk}   Здоровье: ❤ ${c.hp.coerceAtLeast(0)}/${c.maxHp}\n")
        sb.append("\n${c.abilityName}")
        if (c.silenced) sb.append(" (ОТКЛЮЧЕНО)")
        sb.append(":\n${c.abilityText}")

        val st = ArrayList<String>()
        if (c.safe) st.add("🛡 Shield (${c.safeHits})")
        if (c.frozen) st.add("❄ Заморожен")
        if (c.silenced) st.add("🔇 Без способности")
        if (c.stolen) st.add("⇄ Под контролем врага до конца хода")
        if (c.poison > 0) st.add("☠ Яд (${c.poison})")
        if (c.doom > 0) st.add("⏳ Doomsday (${c.doom} ход.)")
        if (c.lust > 0) st.add("🔥 Bloodlust (+${c.lust}/+${c.lust})")
        if (c.boosted > 0) st.add("⚡ Усилен (+${c.boosted} ATK)")
        if (c.learned > 0) st.add("📈 Вырос (+${c.learned} ATK)")
        if (st.isNotEmpty()) sb.append("\n\nЭффекты:\n").append(st.joinToString("\n"))

        AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(c.name)
            .setMessage(sb.toString())
            .setPositiveButton("ОК", null)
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
                "turn" -> "— Раунд ${e.optInt("round")}: ход $side (⚡${e.optInt("energy")})"
                "play" -> "$side выставил ${e.optJSONObject("card")?.optString("name").orEmpty()}"
                "spell" -> "$side применил ${e.optJSONObject("card")?.optString("name").orEmpty()}"
                "attack" -> "$side: ${e.optString("name")} → ${e.optString("targetName").ifEmpty { "игроку" }} (-${e.optInt("dmg")})"
                "effect", "hit" -> "${e.optString("why")}: -${e.optInt("dmg")} (${e.optString("name").ifEmpty { side }})"
                "heal", "restore" -> "+${e.optInt("amount")} HP (${e.optString("why")})"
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
        timerTv.setTextColor(Color.parseColor(if (urgent) "#EF4444" else "#FBBF24"))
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
        background = roundBg("#181C25", 14)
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
