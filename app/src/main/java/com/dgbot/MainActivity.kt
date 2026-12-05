package com.dgbot

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var accountTv: TextView
    private lateinit var statusTv: TextView
    private lateinit var logTv: TextView
    private lateinit var toggleBtn: Button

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

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F1117"))
            clipToPadding = false
        }

        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(b.left, b.top, b.right, b.bottom)
                insets
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }

        root.addView(TextView(this).apply {
            text = "DG PackBot"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })

        root.addView(card().apply {
            accountTv = TextView(context).apply {
                text = "Проверяю аккаунт..."
                textSize = 14f
                setTextColor(Color.parseColor("#9CA3AF"))
            }
            addView(accountTv)

            statusTv = TextView(context).apply {
                textSize = 15f
                setTextColor(Color.WHITE)
                setPadding(0, dp(6), 0, dp(12))
            }
            addView(statusTv)

            toggleBtn = pillBtn("Запустить", "#22C55E") {
                saveFields()
                if (BotState.running) {
                    stopService(Intent(this@MainActivity, BotService::class.java))
                } else {
                    startForegroundService(Intent(this@MainActivity, BotService::class.java))
                }
            }
            addView(toggleBtn)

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
            addView(sectionTitle("Настройки"))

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
                ).apply { topMargin = dp(12) }
            })
        })

        root.addView(card().apply {
            addView(sectionTitle("Лог"))
            logTv = TextView(context).apply {
                typeface = Typeface.MONOSPACE
                textSize = 11.5f
                setTextColor(Color.parseColor("#D1D5DB"))
                setPadding(0, dp(6), 0, 0)
            }
            addView(logTv)
            addView(pillBtn("Очистить лог", "#374151") {
                BotState.clearLogs(resetOpened = false)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            })
        })

        scroll.addView(root)
        setContentView(scroll)
        Updater.checkAndUpdate(this, silent = true)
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
    }

    private fun checkAccount() {
        thread {
            val r = runCatching { Net.get(this, "/api/me") }.getOrNull()
            val text = when {
                r == null -> "Нет сети"
                r.code == 200 && r.json != null -> {
                    val user = r.json.optString("username")
                    val ps = r.json.optJSONObject("packState")
                    val packs = ps?.optInt("packs") ?: 0
                    val cap = ps?.optInt("cap") ?: 10
                    val bonus = ps?.optInt("bonus") ?: 0
                    "Аккаунт: $user ($packs/$cap${if (bonus > 0) " +$bonus" else ""})"
                }
                r.code == 403 -> "Cloudflare 403 — нажми Войти"
                else -> "Не авторизован"
            }
            runOnUiThread { accountTv.text = text }
        }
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
