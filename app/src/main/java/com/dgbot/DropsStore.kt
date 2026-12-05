package com.dgbot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.webkit.CookieManager
import android.widget.ImageView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

data class DropItem(
    val name: String,
    val rank: Int,
    val tier: String,
    val holo: Boolean,
    val isNew: Boolean,
    val thumb: String,
    val time: Long
)

object DropsStore {
    private val io = Executors.newSingleThreadExecutor()
    private val thumbExec = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private val items = ArrayDeque<DropItem>(200)
    private val memCache = object : LruCache<String, Bitmap>(6 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private var file: File? = null
    private var thumbDir: File? = null
    private var initialized = false

    @Volatile var version = 0

    @Synchronized
    fun init(ctx: Context) {
        if (initialized) return
        initialized = true
        val app = ctx.applicationContext
        file = File(app.filesDir, "drops.json")
        thumbDir = File(app.cacheDir, "thumbs").apply { mkdirs() }
        val f = file ?: return
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText())
            synchronized(items) {
                items.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    items.addLast(
                        DropItem(
                            name = o.optString("name"),
                            rank = o.optInt("rank"),
                            tier = o.optString("tier", "Common"),
                            holo = o.optBoolean("holo"),
                            isNew = o.optBoolean("isNew"),
                            thumb = o.optString("thumb"),
                            time = o.optLong("time")
                        )
                    )
                }
            }
            version++
        }
    }

    fun addCards(cards: JSONArray) {
        if (cards.length() == 0) return
        val now = System.currentTimeMillis()
        val parsed = ArrayList<DropItem>(cards.length())
        for (i in 0 until cards.length()) {
            val c = cards.getJSONObject(i)
            val rawNew = c.opt("isNew")
            val isNew = rawNew != null && rawNew != JSONObject.NULL && rawNew != false && rawNew != ""
            parsed.add(
                DropItem(
                    name = c.optString("name", "Unknown"),
                    rank = c.optInt("rank"),
                    tier = c.optString("tier", "Common"),
                    holo = c.optBoolean("holo", false),
                    isNew = isNew,
                    thumb = extractThumb(c),
                    time = now
                )
            )
        }
        val snapshot: String
        synchronized(items) {
            for (item in parsed) {
                items.addFirst(item)
                while (items.size > 200) items.removeLast()
            }
            snapshot = toJson(items)
        }
        version++
        io.execute { runCatching { file?.writeText(snapshot) } }
    }

    fun all(): List<DropItem> = synchronized(items) { items.toList() }

    fun clear() {
        synchronized(items) { items.clear() }
        version++
        io.execute { runCatching { file?.delete() } }
    }

    fun loadThumb(ctx: Context, url: String, iv: ImageView, onResult: (Boolean) -> Unit) {
        iv.tag = url
        if (url.isBlank()) {
            onResult(false)
            return
        }
        memCache.get(url)?.let {
            iv.setImageBitmap(it)
            onResult(true)
            return
        }
        val app = ctx.applicationContext
        thumbExec.execute {
            val bmp = fetchBitmap(app, url)
            if (bmp != null) memCache.put(url, bmp)
            main.post {
                if (iv.tag == url && bmp != null) {
                    iv.setImageBitmap(bmp)
                    onResult(true)
                } else if (iv.tag == url) {
                    onResult(false)
                }
            }
        }
    }

    private fun fetchBitmap(ctx: Context, url: String): Bitmap? {
        val dir = thumbDir ?: File(ctx.cacheDir, "thumbs").apply { mkdirs() }
        val cacheFile = File(dir, md5(url))
        if (cacheFile.exists() && cacheFile.length() > 0) {
            runCatching { decodeSampled(cacheFile.readBytes(), 240, 140) }.getOrNull()?.let { return it }
        }
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", Net.ua(ctx))
                if (url.contains("demongacha.com")) {
                    val ck = CookieManager.getInstance().getCookie("https://demongacha.com")
                    if (!ck.isNullOrEmpty()) setRequestProperty("Cookie", ck)
                }
            }
            val code = conn.responseCode
            val bytes = if (code in 200..299) conn.inputStream.use { it.readBytes() } else null
            conn.disconnect()
            if (bytes != null && bytes.isNotEmpty()) {
                runCatching { cacheFile.writeBytes(bytes) }
                decodeSampled(bytes, 240, 140)
            } else null
        }.getOrNull()
    }

    private fun decodeSampled(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > reqW * 2 || opts.outHeight / sample > reqH * 2) {
            sample *= 2
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
        })
    }

    private fun extractThumb(c: JSONObject): String {
        val imgKeys = arrayOf("thumbnail", "thumb", "thumbnailUrl", "image", "imageUrl", "img", "cover")
        for (k in imgKeys) {
            val v = c.optString(k)
            if (v.isNotBlank() && v != "null") {
                return when {
                    v.startsWith("http") -> v
                    v.startsWith("/") -> "https://demongacha.com$v"
                    else -> "https://demongacha.com/$v"
                }
            }
        }
        val ytKeys = arrayOf("youtubeId", "videoId", "ytId", "video", "youtube")
        for (k in ytKeys) {
            val v = c.optString(k)
            if (v.isNotBlank() && v != "null") {
                val id = v.substringAfter("v=").substringAfter("youtu.be/").substringBefore("&").substringBefore("?")
                if (id.isNotBlank()) return "https://i.ytimg.com/vi/$id/mqdefault.jpg"
            }
        }
        return ""
    }

    private fun toJson(list: Collection<DropItem>): String {
        val arr = JSONArray()
        for (d in list) {
            arr.put(
                JSONObject()
                    .put("name", d.name)
                    .put("rank", d.rank)
                    .put("tier", d.tier)
                    .put("holo", d.holo)
                    .put("isNew", d.isNew)
                    .put("thumb", d.thumb)
                    .put("time", d.time)
            )
        }
        return arr.toString()
    }

    private fun md5(s: String): String {
        val d = MessageDigest.getInstance("MD5").digest(s.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }
}
