package com.dgbot

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

object BotState {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val entries = ArrayDeque<String>(80)
    private var logFile: File? = null
    private var statePrefs: SharedPreferences? = null
    private var initialized = false

    @Volatile var running = false
    @Volatile var status = "Остановлен"
    @Volatile var opened = 0
    @Volatile var nextAt = 0L
    @Volatile var onUpdate: (() -> Unit)? = null

    @Synchronized
    fun init(ctx: Context) {
        DropsStore.init(ctx)
        if (initialized) return
        initialized = true
        val app = ctx.applicationContext
        val f = File(app.filesDir, "bot.log")
        val sp = app.getSharedPreferences("dgbot_state", Context.MODE_PRIVATE)
        logFile = f
        statePrefs = sp
        opened = sp.getInt("opened", 0)
        if (f.exists()) {
            runCatching {
                val lines = f.readLines().takeLast(80)
                synchronized(entries) {
                    entries.clear()
                    entries.addAll(lines)
                }
            }
        }
    }

    fun addOpened(count: Int) {
        opened += count
        val total = opened
        io.execute {
            statePrefs?.edit()?.putInt("opened", total)?.apply()
        }
        notifyUi()
    }

    fun log(msg: String) {
        val line = "${timeFmt.format(Date())}  $msg"
        val snapshot: String
        synchronized(entries) {
            if (entries.size >= 80) entries.removeFirst()
            entries.addLast(line)
            snapshot = entries.joinToString("\n")
        }
        io.execute {
            runCatching { logFile?.writeText(snapshot) }
        }
        notifyUi()
    }

    fun clearLogs(resetOpened: Boolean = false) {
        synchronized(entries) {
            entries.clear()
        }
        if (resetOpened) opened = 0
        io.execute {
            runCatching { logFile?.delete() }
            if (resetOpened) statePrefs?.edit()?.putInt("opened", 0)?.apply()
        }
        notifyUi()
    }

    fun dumpLogs(): String = synchronized(entries) { entries.joinToString("\n") }

    fun notifyUi() {
        main.post { onUpdate?.invoke() }
    }
}

class BotService : Service() {
    private val exec = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private lateinit var nm: NotificationManager
    private lateinit var am: AlarmManager
    private lateinit var pm: PowerManager
    private lateinit var cm: ConnectivityManager
    private var netCb: ConnectivityManager.NetworkCallback? = null
    private var targetBatch = 1
    private var dropNotifId = 100

    override fun onCreate() {
        super.onCreate()
        BotState.init(this)
        prefs = Prefs(this)
        nm = getSystemService(NotificationManager::class.java)
        am = getSystemService(AlarmManager::class.java)
        pm = getSystemService(PowerManager::class.java)
        cm = getSystemService(ConnectivityManager::class.java)
        Net.ua(this)
        setupChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val act = intent?.action
        if (act == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!BotState.running) {
            BotState.running = true
            BotState.status = "Запуск..."
            BotState.nextAt = 0L
            BotState.log("Бот запущен")
            rollTarget()
            val notif = buildStatusNotif("Подключаюсь...")
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(STATUS_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(STATUS_ID, notif)
            }
            runStep(forceOpen = act == ACTION_NOW)
        } else if (act == ACTION_NOW) {
            cancelScheduled()
            BotState.log("Принудительная проверка")
            runStep(forceOpen = true)
        } else if (act == ACTION_POKE) {
            cancelScheduled()
            rollTarget()
            runStep()
        } else if (act == ACTION_ALARM) {
            runStep()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        cancelScheduled()
        exec.shutdownNow()
        BotState.running = false
        BotState.nextAt = 0L
        BotState.status = "Остановлен"
        BotState.log("Бот остановлен")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun alarmPi(): PendingIntent {
        val intent = Intent(this, BotService::class.java).setAction(ACTION_ALARM)
        return PendingIntent.getForegroundService(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPi(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, BotService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @Synchronized
    private fun cancelNetWait() {
        netCb?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        netCb = null
    }

    private fun cancelScheduled() {
        cancelNetWait()
        am.cancel(alarmPi())
        mainHandler.removeCallbacksAndMessages(null)
    }

    private fun hasInternet(): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    @Synchronized
    private fun waitForNetwork() {
        cancelScheduled()
        if (!BotState.running) return
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                cancelNetWait()
                mainHandler.postDelayed({ runStep() }, 2_000L)
            }
        }
        netCb = cb
        runCatching { cm.registerNetworkCallback(req, cb) }.onFailure {
            netCb = null
            schedule(30_000)
        }
    }

    private fun rollTarget() {
        val lo = minOf(prefs.minBatch, prefs.maxBatch)
        val hi = maxOf(prefs.minBatch, prefs.maxBatch)
        targetBatch = (lo..hi).random()
    }

    private fun schedule(delayMs: Long) {
        cancelScheduled()
        if (!BotState.running) return
        if (delayMs <= 5_000L) {
            mainHandler.postDelayed({ runStep() }, delayMs)
        } else {
            val triggerAt = System.currentTimeMillis() + delayMs
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, alarmPi())
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, alarmPi())
            }
        }
    }

    private fun scheduleBackoff(reason: String, minMin: Int, maxMin: Int) {
        val waitMs = (minMin * 60..maxMin * 60).random() * 1000L
        BotState.nextAt = System.currentTimeMillis() + waitMs
        val at = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(BotState.nextAt))
        BotState.log("$reason, пауза до $at")
        setStatus("$reason, повтор в $at")
        schedule(waitMs)
    }

    private fun runStep(forceOpen: Boolean = false) {
        if (!BotState.running) return
        val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dgbot:step").apply {
            setReferenceCounted(false)
            acquire(35_000L)
        }
        exec.execute {
            try {
                runCatching { step(forceOpen) }.onFailure(::onError)
            } finally {
                if (wl.isHeld) wl.release()
            }
        }
    }

    private fun <T> withDnsRetry(block: () -> T): T {
        return try {
            block()
        } catch (e: UnknownHostException) {
            Thread.sleep(3_000L)
            block()
        }
    }

    private fun onError(e: Throwable) {
        if (!BotState.running) return
        BotState.nextAt = 0L
        BotState.log("Ошибка: ${e.message ?: e.javaClass.simpleName}")
        if (!hasInternet()) {
            setStatus("Нет сети, жду подключения...")
            waitForNetwork()
        } else {
            setStatus("Ошибка сети, повтор через 30с")
            schedule(30_000)
        }
    }

    private fun step(forceOpen: Boolean) {
        if (!BotState.running) return
        BotState.nextAt = 0L

        if (!forceOpen && prefs.inSleepWindow()) {
            setStatus("Ночная пауза до ${prefs.sleepTo}:00")
            schedule(5 * 60_000L)
            return
        }

        val lo = minOf(prefs.minBatch, prefs.maxBatch)
        val hi = maxOf(prefs.minBatch, prefs.maxBatch)
        if (targetBatch !in lo..hi) targetBatch = (lo..hi).random()

        var r = withDnsRetry { Net.get(this, "/api/packs") }
        if (r.code == 403) {
            BotState.log("Cloudflare 403, обновляю куку...")
            Net.refreshCloudflare(this)
            r = withDnsRetry { Net.get(this, "/api/packs") }
        }

        if (r.code == 401) {
            BotState.log("Сессия истекла — войди через Discord заново")
            setStatus("Нужна авторизация")
            stopSelf()
            return
        }

        if (r.code == 503 || r.json?.optBoolean("maintenance") == true) {
            scheduleBackoff("Техработы (503)", 5, 10)
            return
        }

        if (r.code == 429) {
            scheduleBackoff("Лимит запросов (429)", 5, 10)
            return
        }

        var ps = r.json
        if (r.code != 200 || ps == null) {
            BotState.log("/api/packs -> HTTP ${r.code}")
            setStatus("HTTP ${r.code}, повтор через 30с")
            schedule(30_000)
            return
        }

        val packs = ps.optInt("packs")
        val bonus = ps.optInt("bonus")
        val cap = ps.optInt("cap", 10)
        val avail = packs + if (prefs.openBonus) bonus else 0

        if (avail > 0 && (forceOpen || avail >= targetBatch || packs >= cap)) {
            val payload = JSONObject()
                .put("requestId", UUID.randomUUID().toString())
                .put("count", avail)
            var openResp = withDnsRetry { Net.post(this, "/api/packs/open", payload) }
            if (openResp.code == 403) {
                BotState.log("Cloudflare 403 при открытии, обновляю куку...")
                Net.refreshCloudflare(this)
                openResp = withDnsRetry { Net.post(this, "/api/packs/open", payload) }
            }
            if (openResp.code == 503 || openResp.json?.optBoolean("maintenance") == true) {
                scheduleBackoff("Техработы (503)", 5, 10)
                return
            }
            if (openResp.code == 429) {
                scheduleBackoff("Лимит запросов (429)", 5, 10)
                return
            }
            val data = openResp.json
            if (openResp.code == 200 && data != null) {
                val openedNow = data.optInt("opened", avail)
                val cards = data.optJSONArray("cards") ?: JSONArray()
                BotState.addOpened(openedNow)
                BotState.log("Открыто $openedNow пак. (${cards.length()} карт)")
                processDrops(cards)
                ps = data.optJSONObject("packState") ?: ps
                rollTarget()
            } else {
                val err = data?.optString("error").orEmpty().ifEmpty { "HTTP ${openResp.code}" }
                BotState.log("Не открылось: $err")
                setStatus("Ошибка открытия, повтор через 30с")
                schedule(30_000)
                return
            }
        }

        val curPacks = ps.optInt("packs")
        val curAvail = curPacks + if (prefs.openBonus) ps.optInt("bonus") else 0
        val nextAt = ps.optLong("nextPackAt", 0L)
        val serverNow = ps.optLong("serverNow", System.currentTimeMillis())
        val intervalMs = ps.optLong("intervalMs", 600_000L)
        val jLo = minOf(prefs.minJitter, prefs.maxJitter)
        val jHi = maxOf(prefs.minJitter, prefs.maxJitter)
        val jitterMs = (jLo..jHi).random() * 1000L

        val waitMs = if (nextAt == 0L) {
            jitterMs
        } else {
            val left = maxOf(0L, nextAt - serverNow)
            val need = maxOf(1, targetBatch - curAvail)
            maxOf(2_000L, left + (need - 1) * intervalMs + jitterMs)
        }

        BotState.nextAt = System.currentTimeMillis() + waitMs
        val at = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(BotState.nextAt))
        setStatus("Открою в $at (цель: $targetBatch, есть: $curAvail/$cap)")
        schedule(waitMs)
    }

    private fun processDrops(cards: JSONArray) {
        DropsStore.addCards(cards)
        val alerts = mutableListOf<String>()
        for (i in 0 until cards.length()) {
            val c = cards.getJSONObject(i)
            val tier = c.optString("tier", "Common")
            val tierIdx = Prefs.TIERS.indexOf(tier).coerceAtLeast(0)
            val holo = c.optBoolean("holo", false)
            val rawNew = c.opt("isNew")
            val isNew = rawNew != null && rawNew != JSONObject.NULL && rawNew != false && rawNew != ""
            val line = "#${c.optInt("rank")} ${c.optString("name")} [$tier${if (holo) " HOLO" else ""}${if (isNew) " NEW" else ""}]"

            if (tierIdx >= 3 || holo || isNew) BotState.log("  $line")

            val hit = tierIdx >= prefs.notifyTier || (prefs.notifyHolo && holo) || (prefs.notifyNew && isNew)
            if (hit) alerts.add(line)
        }

        if (alerts.isNotEmpty()) {
            val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val notif = Notification.Builder(this, CH_DROP)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle(if (alerts.size == 1) "Выпал дроп!" else "Выпало карт: ${alerts.size}")
                .setContentText(alerts.first())
                .setStyle(Notification.BigTextStyle().bigText(alerts.joinToString("\n")))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(dropNotifId++, notif)
        }
    }

    private fun setStatus(text: String) {
        BotState.status = text
        BotState.notifyUi()
        nm.notify(STATUS_ID, buildStatusNotif("$text • открыто: ${BotState.opened}"))
    }

    private fun buildStatusNotif(text: String): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val nowAct = Notification.Action.Builder(null as Icon?, "Открыть сейчас", actionPi(ACTION_NOW, 1)).build()
        val stopAct = Notification.Action.Builder(null as Icon?, "Стоп", actionPi(ACTION_STOP, 2)).build()
        return Notification.Builder(this, CH_STATUS)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("DG PackBot")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .addAction(nowAct)
            .addAction(stopAct)
            .build()
    }

    private fun setupChannels() {
        nm.createNotificationChannel(NotificationChannel(CH_STATUS, "Статус бота", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_DROP, "Редкий дроп", NotificationManager.IMPORTANCE_HIGH))
    }

    companion object {
        const val ACTION_POKE = "com.dgbot.POKE"
        const val ACTION_NOW = "com.dgbot.NOW"
        const val ACTION_STOP = "com.dgbot.STOP"
        private const val ACTION_ALARM = "com.dgbot.ALARM"
        private const val CH_STATUS = "bot_status"
        private const val CH_DROP = "bot_drop"
        private const val STATUS_ID = 1
    }
}
