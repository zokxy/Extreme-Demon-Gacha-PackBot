package com.dgbot

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class ApkProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri) = "application/vnd.android.package-archive"
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = File(context!!.cacheDir, "update.apk")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}

object Updater {
    private const val REPO = "zokxy/Extreme-Demon-Gacha-PackBot"

    private fun parseVer(v: String): Int {
        val p = v.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        return p.getOrElse(0) { 0 } * 10000 + p.getOrElse(1) { 0 } * 100 + p.getOrElse(2) { 0 }
    }

    private fun curVersion(ctx: Context): String {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return pi.versionName.orEmpty().ifEmpty { "0.0.0" }
    }

    fun checkAndUpdate(act: Activity, silent: Boolean = false) {
        thread {
            runCatching {
                val conn = (URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "DG-PackBot")
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()

                if (code == 404) {
                    if (!silent) toast(act, "Релизов пока нет")
                    return@thread
                }
                if (code != 200) {
                    if (!silent) toast(act, "Не удалось проверить: HTTP $code")
                    return@thread
                }

                val json = JSONObject(body)
                val tag = json.optString("tag_name")
                val localVer = curVersion(act)
                if (parseVer(tag) <= parseVer(localVer)) {
                    if (!silent) toast(act, "Уже стоит последняя версия ($localVer)")
                    return@thread
                }

                val assets = json.optJSONArray("assets") ?: return@thread
                var apkUrl = ""
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) {
                        apkUrl = a.optString("browser_download_url")
                        break
                    }
                }
                if (apkUrl.isEmpty()) {
                    if (!silent) toast(act, "В релизе $tag ещё собирается APK")
                    return@thread
                }

                val notes = json.optString("body").trim().ifEmpty { "Доступна новая версия $tag (текущая: $localVer)." }
                act.runOnUiThread {
                    if (act.isFinishing || act.isDestroyed) return@runOnUiThread
                    AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle("Обновление $tag")
                        .setMessage(notes)
                        .setPositiveButton("Обновить сейчас") { _, _ -> downloadAndInstall(act, tag, apkUrl) }
                        .setNegativeButton("Позже", null)
                        .show()
                }
            }.onFailure {
                if (!silent) toast(act, "Ошибка обновления: ${it.message}")
            }
        }
    }

    private fun downloadAndInstall(act: Activity, tag: String, apkUrl: String) {
        val pad = (18 * act.resources.displayMetrics.density).toInt()
        val pb = ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 100
        }
        val info = TextView(act).apply {
            text = "Подключаюсь..."
            setPadding(0, pad / 2, 0, 0)
        }
        val box = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad / 2)
            addView(pb)
            addView(info)
        }
        val dlg = AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Загрузка $tag")
            .setView(box)
            .setCancelable(false)
            .show()

        thread {
            runCatching {
                val dl = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    setRequestProperty("User-Agent", "DG-PackBot")
                }
                val total = dl.contentLengthLong
                val outFile = File(act.cacheDir, "update.apk")
                dl.inputStream.use { inp ->
                    outFile.outputStream().use { out ->
                        val buf = ByteArray(8192)
                        var read = 0L
                        var lastUi = 0L
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            read += n
                            val now = System.currentTimeMillis()
                            if (now - lastUi > 120) {
                                lastUi = now
                                act.runOnUiThread {
                                    if (total > 0) {
                                        pb.isIndeterminate = false
                                        val pct = ((read * 100) / total).toInt().coerceIn(0, 100)
                                        pb.progress = pct
                                        info.text = "$pct%  (${read / 1024} / ${total / 1024} КБ)"
                                    } else {
                                        info.text = "Загружено ${read / 1024} КБ..."
                                    }
                                }
                            }
                        }
                    }
                }
                dl.disconnect()
                act.runOnUiThread {
                    runCatching { dlg.dismiss() }
                    install(act)
                }
            }.onFailure {
                act.runOnUiThread {
                    runCatching { dlg.dismiss() }
                    Toast.makeText(act, "Ошибка загрузки: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun install(act: Activity) {
        if (!act.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(act, "Разреши установку из этого приложения и нажми ещё раз", Toast.LENGTH_LONG).show()
            act.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${act.packageName}"))
            )
            return
        }
        val uri = Uri.parse("content://com.dgbot.apk/update.apk")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        act.startActivity(intent)
    }

    private fun toast(act: Activity, msg: String) {
        act.runOnUiThread { Toast.makeText(act, msg, Toast.LENGTH_SHORT).show() }
    }
}
