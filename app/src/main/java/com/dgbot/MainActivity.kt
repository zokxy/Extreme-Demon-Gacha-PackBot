package com.dgbot

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var profileNameTv: TextView
    private lateinit var profileStatsTv: TextView
    private lateinit var statusTv: TextView
    private lateinit var logTv: TextView
    private lateinit var toggleBtn: Button
    private lateinit var promoEt: EditText

    private lateinit var dropsList: LinearLayout
    private lateinit var dropsCountTv: TextView
    private lateinit var dropsActionBtn: TextView
    private lateinit var modeInvBtn: Button
    private lateinit var modeRecentBtn: Button
    private lateinit var searchEt: EditText
    private lateinit var filterTierSp: Spinner
    private lateinit var sortSp: Spinner
    private lateinit var filterHoloBtn: Button
    private lateinit var filterExtraBtn: Button
    private var showInventory = true
    private var onlyHolo = false
    private var onlyExtra = false
    private var renderedDropsVer = -1
    private var renderedInvVer = -1

    private lateinit var duelsTab: DuelsTab

    private lateinit var minBatchEt: EditText
    private lateinit var maxBatchEt: EditText
    private lateinit var minJitEt: EditText
    private lateinit var maxJitEt: EditText
    private lateinit var bonusSw: Switch
    private lateinit var swAutoStart: Switch
    private lateinit var sleepSw: Switch
    private lateinit var sleepFromEt: EditText
    private lateinit var sleepToEt: EditText
    private lateinit var tierSp: Spinner
    private lateinit var holoSw: Switch
    private lateinit var newSw: Switch

    private lateinit var tabViews: List<View>
    private lateinit var navBtns: List<TextView>
    private var currentTab = 0

    private val dropTimeFmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
    private val uiHandler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            syncUi()
            uiHandler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BotState.init(this)
        prefs = Prefs(this)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F1117"))
        }

        val contentHost = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val homeView = buildHomeTab()
        val dropsView = buildDropsTab()
        duelsTab = DuelsTab(this)
        val settingsView = buildSettingsTab()
        tabViews = listOf(homeView, dropsView, duelsTab.view, settingsView)
        tabViews.forEach { contentHost.addView(it) }

        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor("#232836"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        }

        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#141821"))
        }

        navBtns = listOf("Главная", "Дропы", "Дуэли", "Настройки").mapIndexed { idx, title ->
            TextView(this).apply {
                text = title
                textSize = 13.5f
                gravity = Gravity.CENTER
                setPadding(0, dp(13), 0, dp(13))
                setOnClickListener { selectTab(idx) }
                navBar.addView(this, weight(1f))
            }
        }

        if (Build.VERSION.SDK_INT >= 30) {
            shell.setOnApplyWindowInsetsListener { _, insets ->
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                contentHost.setPadding(b.left, b.top, b.right, 0)
                navBar.setPadding(b.left, 0, b.right, b.bottom)
                insets
            }
        }

        shell.addView(contentHost)
        shell.addView(divider)
        shell.addView(navBar)
        setContentView(shell)
        selectTab(0)
        Updater.checkAndUpdate(this, silent = true)
    }

    private fun buildHomeTab(): View {
        val root = pageContainer()

        root.addView(row(topPad = 0).apply {
            addView(TextView(context).apply {
                text = "DG PackBot"
                textSize = 22f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            }, weight(1f))
            addView(smallBtn("Обновить профиль") { checkAccount() })
        })

        root.addView(card().apply {
            profileNameTv = TextView(context).apply {
                text = "Проверяю аккаунт..."
                textSize = 15.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            }
            addView(profileNameTv)

            profileStatsTv = TextView(context).apply {
                textSize = 13f
                setTextColor(Color.parseColor("#9CA3AF"))
                setPadding(0, dp(4), 0, 0)
            }
            addView(profileStatsTv)
        })

        root.addView(card().apply {
            statusTv = TextView(context).apply {
                textSize = 15f
                setTextColor(Color.WHITE)
                setPadding(0, 0, 0, dp(12))
            }
            addView(statusTv)

            addView(row(topPad = 0).apply {
                toggleBtn = pillBtn("Запустить", "#16A34A") {
                    saveFields()
                    if (BotState.running) {
                        stopService(Intent(this@MainActivity, BotService::class.java))
                    } else {
                        startForegroundService(Intent(this@MainActivity, BotService::class.java))
                    }
                }
                addView(toggleBtn, weight(1.3f, end = 6))
                addView(pillBtn("Открыть сейчас", "#D97706") {
                    saveFields()
                    startForegroundService(Intent(this@MainActivity, BotService::class.java).setAction(BotService.ACTION_NOW))
                }, weight(1f, start = 6))
            })

            addView(row(topPad = 8).apply {
                addView(pillBtn("Войти (Discord)", "#5865F2") {
                    startActivity(Intent(this@MainActivity, LoginActivity::class.java))
                }, weight(1f, end = 6))
                addView(pillBtn("Батарея", "#374151") {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }, weight(1f, start = 6))
            })

            addView(pillBtn("Проверить обновления", "#374151") {
                Updater.checkAndUpdate(this@MainActivity, silent = false)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            })
        })

        root.addView(card().apply {
            addView(sectionTitle("Промокод"))
            addView(row(topPad = 6).apply {
                promoEt = textEt("Введи код из Discord")
                addView(promoEt, weight(1f, end = 8))
                addView(pillBtn("Забрать", "#2563EB") { redeemPromo() })
            })
        })

        root.addView(card().apply {
            addView(row(topPad = 0).apply {
                addView(sectionTitle("Лог"), weight(1f))
                addView(smallBtn("Очистить") { BotState.clearLogs(resetOpened = false) })
            })
            logTv = TextView(context).apply {
                typeface = Typeface.MONOSPACE
                textSize = 11.5f
                setTextColor(Color.parseColor("#D1D5DB"))
                setPadding(0, dp(6), 0, 0)
            }
            addView(logTv)
        })

        return wrapScroll(root)
    }

    private fun buildDropsTab(): View {
        val root = pageContainer()

        root.addView(row(topPad = 0).apply {
            addView(TextView(context).apply {
                text = "Дропы и инвентарь"
                textSize = 20f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            }, weight(1f))
            dropsActionBtn = smallBtn("Обновить") {
                if (showInventory) {
                    DropsStore.fetchInventory(this@MainActivity) { renderDrops() }
                    renderDrops()
                } else {
                    DropsStore.clear()
                    renderDrops()
                }
            }
            addView(dropsActionBtn)
        })

        root.addView(row(topPad = 10).apply {
            modeInvBtn = pillBtn("Инвентарь", "#2563EB") {
                showInventory = true
                onlyExtra = false
                updateModeBtns()
                if (DropsStore.inventory().isEmpty() && !DropsStore.inventoryLoading) {
                    DropsStore.fetchInventory(this@MainActivity) { renderDrops() }
                }
                renderDrops()
            }
            modeRecentBtn = pillBtn("Недавние", "#232836") {
                showInventory = false
                onlyExtra = false
                updateModeBtns()
                renderDrops()
            }
            addView(modeInvBtn, weight(1f, end = 6))
            addView(modeRecentBtn, weight(1f, start = 6))
        })

        root.addView(card().apply {
            searchEt = textEt("Поиск: название, #ранг, автор, тег").apply {
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                    override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) { renderDrops() }
                })
            }
            addView(searchEt)

            val tierOptions = listOf("Все редкости") + Prefs.TIERS.toList()
            filterTierSp = Spinner(context).apply {
                adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, tierOptions)
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { renderDrops() }
                    override fun onNothingSelected(p: AdapterView<*>?) {}
                }
            }
            addView(row(topPad = 8).apply {
                addView(label("Редкость"), weight(1f))
                addView(filterTierSp)
            })

            val sortOptions = listOf("По рангу", "По кол-ву", "По очкам", "Сначала новые")
            sortSp = Spinner(context).apply {
                adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, sortOptions)
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { renderDrops() }
                    override fun onNothingSelected(p: AdapterView<*>?) {}
                }
            }
            addView(row(topPad = 6).apply {
                addView(label("Сортировка"), weight(1f))
                addView(sortSp)
            })

            addView(row(topPad = 8).apply {
                filterHoloBtn = pillBtn("HOLO", "#232836") {
                    onlyHolo = !onlyHolo
                    updateFilterBtns()
                    renderDrops()
                }
                filterExtraBtn = pillBtn("★ Избр.", "#232836") {
                    onlyExtra = !onlyExtra
                    updateFilterBtns()
                    renderDrops()
                }
                addView(filterHoloBtn, weight(1f, end = 6))
                addView(filterExtraBtn, weight(1f, start = 6, end = 6))
                addView(pillBtn("Сброс", "#374151") {
                    searchEt.setText("")
                    filterTierSp.setSelection(0)
                    sortSp.setSelection(0)
                    onlyHolo = false
                    onlyExtra = false
                    updateFilterBtns()
                    renderDrops()
                }, weight(1f, start = 6))
            })
        })

        dropsCountTv = TextView(this).apply {
            textSize = 12.5f
            setTextColor(Color.parseColor("#9CA3AF"))
            setPadding(dp(4), dp(10), 0, dp(4))
        }
        root.addView(dropsCountTv)

        dropsList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(dropsList)

        return wrapScroll(root)
    }

    private fun buildSettingsTab(): View {
        val root = pageContainer()

        root.addView(TextView(this).apply {
            text = "Настройки"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })

        root.addView(card().apply {
            minBatchEt = numEt(prefs.minBatch)
            maxBatchEt = numEt(prefs.maxBatch)
            addView(rangeRow("Пачка (паков)", minBatchEt, maxBatchEt))

            minJitEt = numEt(prefs.minJitter)
            maxJitEt = numEt(prefs.maxJitter)
            addView(rangeRow("Разброс (сек)", minJitEt, maxJitEt))

            bonusSw = switchRow("Тратить бонусные паки", prefs.openBonus).also { addView(it.first) }.second
            swAutoStart = switchRow("Автозапуск после перезагрузки", prefs.autoStart).also { addView(it.first) }.second
            sleepSw = switchRow("Ночная пауза (часы)", prefs.sleepOn).also { addView(it.first) }.second

            sleepFromEt = numEt(prefs.sleepFrom)
            sleepToEt = numEt(prefs.sleepTo)
            addView(rangeRow("С / до (0–23)", sleepFromEt, sleepToEt))

            tierSp = Spinner(context).apply {
                adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, Prefs.NOTIFY_LABELS)
                setSelection(prefs.notifyTier.coerceIn(0, Prefs.NOTIFY_LABELS.lastIndex))
            }
            addView(row(topPad = 10).apply {
                addView(label("Пуш на редкость"), weight(1f))
                addView(tierSp)
            })

            holoSw = switchRow("Пуш на HOLO", prefs.notifyHolo).also { addView(it.first) }.second
            newSw = switchRow("Пуш на NEW", prefs.notifyNew).also { addView(it.first) }.second

            addView(pillBtn("Сохранить настройки", "#2563EB") {
                saveFields()
                if (BotState.running) {
                    startService(Intent(this@MainActivity, BotService::class.java).setAction(BotService.ACTION_POKE))
                }
                Toast.makeText(context, "Сохранено", Toast.LENGTH_SHORT).show()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(14) }
            })
        })

        return wrapScroll(root)
    }

    private fun selectTab(idx: Int) {
        currentTab = idx
        tabViews.forEachIndexed { i, v -> v.visibility = if (i == idx) View.VISIBLE else View.GONE }
        navBtns.forEachIndexed { i, tv ->
            val active = i == idx
            tv.setTextColor(Color.parseColor(if (active) "#60A5FA" else "#9CA3AF"))
            tv.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
        if (idx == 1) {
            if (showInventory && DropsStore.inventory().isEmpty() && !DropsStore.inventoryLoading) {
                DropsStore.fetchInventory(this) { renderDrops() }
            }
            renderDrops()
        } else if (idx == 2) {
            duelsTab.ensureLoaded()
        }
    }

    private fun updateModeBtns() {
        (modeInvBtn.background as GradientDrawable).setColor(
            Color.parseColor(if (showInventory) "#2563EB" else "#232836")
        )
        (modeRecentBtn.background as GradientDrawable).setColor(
            Color.parseColor(if (!showInventory) "#2563EB" else "#232836")
        )
        dropsActionBtn.text = if (showInventory) "Обновить" else "Очистить"
        filterExtraBtn.text = if (showInventory) "★ Избр." else "NEW"
        updateFilterBtns()
    }

    private fun updateFilterBtns() {
        (filterHoloBtn.background as GradientDrawable).setColor(
            Color.parseColor(if (onlyHolo) "#7C3AED" else "#232836")
        )
        (filterExtraBtn.background as GradientDrawable).setColor(
            Color.parseColor(if (onlyExtra) (if (showInventory) "#D97706" else "#059669") else "#232836")
        )
    }

    private fun renderDrops() {
        renderedDropsVer = DropsStore.version
        renderedInvVer = DropsStore.inventoryVersion
        val all = if (showInventory) DropsStore.inventory() else DropsStore.all()
        val q = searchEt.text.toString().trim().lowercase(Locale.getDefault()).removePrefix("#")
        val tierIdx = filterTierSp.selectedItemPosition
        val wantTier = if (tierIdx > 0) Prefs.TIERS.toList().getOrNull(tierIdx - 1) else null

        var filtered = all.filter { d ->
            if (wantTier != null && !d.tier.equals(wantTier, ignoreCase = true)) return@filter false
            if (onlyHolo && !(d.holo || d.holoCount > 0)) return@filter false
            if (onlyExtra && (if (showInventory) !d.favorite else !d.isNew)) return@filter false
            if (q.isNotEmpty()) {
                val match = d.name.lowercase(Locale.getDefault()).contains(q) ||
                    d.rank.toString().contains(q) ||
                    d.verifier.lowercase(Locale.getDefault()).contains(q) ||
                    d.publisher.lowercase(Locale.getDefault()).contains(q) ||
                    d.tags.any { it.lowercase(Locale.getDefault()).contains(q) }
                if (!match) return@filter false
            }
            true
        }

        filtered = when (sortSp.selectedItemPosition) {
            0 -> filtered.sortedBy { if (it.rank > 0) it.rank else Int.MAX_VALUE }
            1 -> filtered.sortedByDescending { it.normalCount + it.holoCount }
            2 -> filtered.sortedByDescending { it.yourScore.takeIf { s -> s > 0 } ?: it.scoreValue }
            else -> filtered.sortedByDescending { it.time }
        }

        dropsCountTv.text = when {
            showInventory && DropsStore.inventoryLoading -> "Загружаю инвентарь..."
            showInventory && DropsStore.inventoryError.isNotEmpty() -> "Ошибка: ${DropsStore.inventoryError}"
            else -> "Показано: ${filtered.size} из ${all.size}  •  нажми на карту для деталей"
        }
        dropsList.removeAllViews()

        if (filtered.isEmpty()) {
            val emptyMsg = when {
                showInventory && DropsStore.inventoryLoading -> "Подгружаю карты из инвентаря..."
                showInventory && DropsStore.inventoryError.isNotEmpty() -> "Не удалось загрузить инвентарь (${DropsStore.inventoryError}). Нажми «Обновить»."
                all.isEmpty() -> if (showInventory) "Инвентарь пуст" else "Карт пока нет — они появятся после открытия паков"
                else -> "По фильтрам ничего не найдено"
            }
            dropsList.addView(card().apply {
                addView(TextView(context).apply {
                    text = emptyMsg
                    textSize = 13.5f
                    setTextColor(Color.parseColor("#9CA3AF"))
                })
            })
            return
        }

        for (item in filtered.take(120)) {
            dropsList.addView(buildDropCard(item))
        }
    }

    private fun buildDropCard(item: DropItem): View {
        val accent = DropsStore.tierColor(item.tier)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#181C25"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#232836"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            setOnClickListener {
                CardDetailDialog.show(this@MainActivity, item) { renderDrops() }
            }

            val thumbBox = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(92), dp(54)).apply { marginEnd = dp(12) }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#111520"))
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(1), accent)
                }
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, out: Outline) {
                        out.setRoundRect(0, 0, v.width, v.height, dp(8).toFloat())
                    }
                }
                clipToOutline = true
            }

            val fallbackTv = TextView(context).apply {
                text = if (item.rank > 0) "#${item.rank}" else item.tier.take(3).uppercase(Locale.getDefault())
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(accent)
                gravity = Gravity.CENTER
            }
            val iv = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                visibility = View.GONE
            }
            thumbBox.addView(fallbackTv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            thumbBox.addView(iv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            DropsStore.loadThumb(context, item.thumb, iv) { ok ->
                iv.visibility = if (ok) View.VISIBLE else View.GONE
                fallbackTv.visibility = if (ok) View.GONE else View.VISIBLE
            }
            addView(thumbBox)

            val info = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = weight(1f)
            }
            info.addView(TextView(context).apply {
                text = (if (item.favorite) "★ " else "") + item.name
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                maxLines = 1
            })
            val sub = buildString {
                if (item.rank > 0) append("#${item.rank} • ")
                append(item.tier)
                if (item.verifier.isNotBlank()) append(" • ${item.verifier}")
            }
            info.addView(TextView(context).apply {
                text = sub
                textSize = 12f
                setTextColor(accent)
                maxLines = 1
                setPadding(0, dp(2), 0, 0)
            })
            val tags = row(topPad = 4)
            if (item.holo || item.holoCount > 0) tags.addView(badge("HOLO", "#7C3AED"))
            if (!showInventory && item.isNew) tags.addView(badge("NEW", "#059669"))
            val metaTxt = if (showInventory) {
                val total = item.normalCount + item.holoCount
                "×$total" + if (item.holoCount > 0) " (${item.holoCount} holo)" else ""
            } else {
                dropTimeFmt.format(Date(item.time))
            }
            tags.addView(TextView(context).apply {
                text = metaTxt
                textSize = 11f
                setTextColor(Color.parseColor("#9CA3AF"))
            })
            info.addView(tags)
            addView(info)
        }
    }

    private fun badge(text: String, hex: String) = TextView(this).apply {
        this.text = text
        textSize = 10f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.WHITE)
        setPadding(dp(6), dp(2), dp(6), dp(2))
        background = GradientDrawable().apply {
            setColor(Color.parseColor(hex))
            cornerRadius = dp(6).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) }
    }

    override fun onResume() {
        super.onResume()
        BotState.onUpdate = { syncUi() }
        uiHandler.removeCallbacks(tick)
        uiHandler.post(tick)
        checkAccount()
    }

    override fun onPause() {
        BotState.onUpdate = null
        uiHandler.removeCallbacks(tick)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (currentTab == 2 && duelsTab.handleBack()) return
        super.onBackPressed()
    }

    override fun onDestroy() {
        duelsTab.destroy()
        super.onDestroy()
    }

    private fun syncUi() {
        val left = (BotState.nextAt - System.currentTimeMillis()) / 1000
        val cd = if (BotState.running && left > 0) {
            val m = left / 60
            val s = left % 60
            " (${m}м ${s.toString().padStart(2, '0')}с)"
        } else ""
        statusTv.text = "${BotState.status}$cd  •  открыто: ${BotState.opened}"
        toggleBtn.text = if (BotState.running) "Остановить" else "Запустить"
        (toggleBtn.background as GradientDrawable).setColor(
            Color.parseColor(if (BotState.running) "#DC2626" else "#16A34A")
        )
        logTv.text = BotState.dumpLogs().ifEmpty { "Пока пусто" }
        if (currentTab == 1 && (renderedDropsVer != DropsStore.version || renderedInvVer != DropsStore.inventoryVersion)) {
            renderDrops()
        }
    }

    private fun checkAccount() {
        thread {
            val r = runCatching { Net.get(this, "/api/me") }.getOrNull()
            val pair = when {
                r == null -> "Нет сети" to ""
                r.code == 200 && r.json != null -> {
                    val j = r.json
                    val user = j.optString("username").ifEmpty { j.optString("name", "Игрок") }
                    val ps = j.optJSONObject("packState")
                    val packs = ps?.optInt("packs") ?: 0
                    val cap = ps?.optInt("cap") ?: 10
                    val bonus = ps?.optInt("bonus") ?: 0
                    val rank = firstPositive(j, "rank", "leaderboardRank", "position")
                    val pts = firstPositive(j, "points", "score", "rating", "xp")
                    val cards = firstPositive(j, "uniqueCards", "totalCards", "cardsCount", "collectionCount")
                    val parts = mutableListOf("Паки: $packs/$cap" + if (bonus > 0) " (+$bonus бонус)" else "")
                    if (rank > 0) parts.add("Ранг: #$rank")
                    if (pts > 0) parts.add("Очки: $pts")
                    if (cards > 0) parts.add("Карт: $cards")
                    user to parts.joinToString("  •  ")
                }
                r.code == 403 -> "Cloudflare 403" to "Нажми Войти (Discord)"
                else -> "Не авторизован" to "Нажми Войти (Discord)"
            }
            runOnUiThread {
                profileNameTv.text = pair.first
                profileStatsTv.text = pair.second
            }
        }
    }

    private fun redeemPromo() {
        val code = promoEt.text.toString().trim()
        if (code.isEmpty()) {
            Toast.makeText(this, "Введи промокод", Toast.LENGTH_SHORT).show()
            return
        }
        thread {
            val payload = JSONObject().put("code", code)
            var r = runCatching { Net.post(this, "/api/redeem", payload) }.getOrNull()
            if (r?.code == 403) {
                runCatching { Net.refreshCloudflare(this) }
                r = runCatching { Net.post(this, "/api/redeem", payload) }.getOrNull()
            }
            val msg = when {
                r == null -> "Ошибка сети"
                r.code in 200..299 -> {
                    val ok = r.json?.optString("message").orEmpty()
                        .ifEmpty { r.json?.optString("reward").orEmpty() }
                        .ifEmpty { "Промокод активирован" }
                    BotState.log("Промокод $code: $ok")
                    checkAccount()
                    ok
                }
                else -> r.json?.optString("error").orEmpty()
                    .ifEmpty { r.json?.optString("message").orEmpty() }
                    .ifEmpty { "HTTP ${r.code}" }
            }
            runOnUiThread {
                if (r != null && r.code in 200..299) promoEt.setText("")
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun firstPositive(j: JSONObject, vararg keys: String): Int {
        for (k in keys) {
            val v = j.optInt(k, -1)
            if (v > 0) return v
        }
        val stats = j.optJSONObject("stats")
        if (stats != null) {
            for (k in keys) {
                val v = stats.optInt(k, -1)
                if (v > 0) return v
            }
        }
        return -1
    }

    private fun saveFields() {
        prefs.minBatch = minBatchEt.text.toString().toIntOrNull() ?: 1
        prefs.maxBatch = maxBatchEt.text.toString().toIntOrNull() ?: 4
        prefs.minJitter = minJitEt.text.toString().toIntOrNull() ?: 10
        prefs.maxJitter = maxJitEt.text.toString().toIntOrNull() ?: 60
        prefs.openBonus = bonusSw.isChecked
        prefs.autoStart = swAutoStart.isChecked
        prefs.sleepOn = sleepSw.isChecked
        prefs.sleepFrom = sleepFromEt.text.toString().toIntOrNull() ?: 1
        prefs.sleepTo = sleepToEt.text.toString().toIntOrNull() ?: 8
        prefs.notifyTier = tierSp.selectedItemPosition
        prefs.notifyHolo = holoSw.isChecked
        prefs.notifyNew = newSw.isChecked
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun wrapScroll(child: View) = ScrollView(this).apply {
        clipToPadding = false
        addView(child)
    }

    private fun pageContainer() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(24))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#181C25"))
            cornerRadius = dp(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) }
    }

    private fun row(topPad: Int = 6) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(topPad), 0, 0)
    }

    private fun weight(w: Float, start: Int = 0, end: Int = 0) =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w).apply {
            marginStart = dp(start)
            marginEnd = dp(end)
        }

    private fun sectionTitle(t: String) = TextView(this).apply {
        text = t
        textSize = 16f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.WHITE)
        setPadding(0, 0, 0, dp(4))
    }

    private fun label(t: String) = TextView(this).apply {
        text = t
        textSize = 14f
        setTextColor(Color.parseColor("#E5E7EB"))
    }

    private fun textEt(hintText: String) = EditText(this).apply {
        hint = hintText
        setHintTextColor(Color.parseColor("#6B7280"))
        setTextColor(Color.WHITE)
        textSize = 14f
        isSingleLine = true
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#232836"))
            cornerRadius = dp(8).toFloat()
        }
        setPadding(dp(10), dp(8), dp(10), dp(8))
    }

    private fun numEt(value: Int) = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        setText(value.toString())
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        minWidth = dp(56)
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#232836"))
            cornerRadius = dp(8).toFloat()
        }
        setPadding(dp(8), dp(6), dp(8), dp(6))
    }

    private fun rangeRow(title: String, a: EditText, b: EditText): View = row(topPad = 8).apply {
        addView(label(title), weight(1f))
        addView(a)
        addView(label(" – ").apply { setPadding(dp(6), 0, dp(6), 0) })
        addView(b)
    }

    private fun switchRow(title: String, checked: Boolean): Pair<View, Switch> {
        val sw = Switch(this).apply { isChecked = checked }
        val r = row(topPad = 10).apply {
            addView(label(title), weight(1f))
            addView(sw)
        }
        return r to sw
    }

    private fun smallBtn(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 12.5f
        setTextColor(Color.parseColor("#60A5FA"))
        setPadding(dp(8), dp(4), dp(8), dp(4))
        setOnClickListener { onClick() }
    }

    private fun pillBtn(text: String, hex: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(Color.parseColor(hex))
            cornerRadius = dp(10).toFloat()
        }
        setOnClickListener { onClick() }
    }
}
