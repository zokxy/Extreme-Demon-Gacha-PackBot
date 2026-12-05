package com.dgbot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.webkit.CookieManager
import android.widget.ImageView
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors

data class DropItem(
    val id: String = "",
    val levelId: Long = 0L,
    val name: String,
    val rank: Int,
    val tier: String,
    val holo: Boolean,
    val isNew: Boolean,
    val thumb: String,
    val time: Long,
    val verifier: String = "",
    val publisher: String = "",
    val scoreValue: Int = 0,
    val holoScoreValue: Int = 0,
    val aredlPoints: Double = 0.0,
    val yourScore: Int = 0,
    val dropChance: String = "",
    val holoChance: String = "",
    val normalCount: Int = 0,
    val holoCount: Int = 0,
    val favorite: Boolean = false,
    val tags: List<String> = emptyList(),
    val description: String = "",
    val videoUrl: String = "",
    val aredlUrl: String = ""
)

object DropsStore {
    private val io = Executors.newSingleThreadExecutor()
    private val thumbExec = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private val recentItems = ArrayDeque<DropItem>(200)
    private val inventoryItems = ArrayList<DropItem>()
    private val catalogById = HashMap<String, JSONObject>()
    private val catalogByName = HashMap<String, JSONObject>()
    private val memCache = object : LruCache<String, Bitmap>(8 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private var file: File? = null
    private var thumbDir: File? = null
    private var initialized = false
    private var catalogLoaded = false

    @Volatile var version = 0
    @Volatile var inventoryVersion = 0
    @Volatile var inventoryLoading = false
    @Volatile var inventoryError = ""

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
            synchronized(recentItems) {
                recentItems.clear()
                for (i in 0 until arr.length()) {
                    recentItems.addLast(fromSavedJson(arr.getJSONObject(i)))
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
            parsed.add(parseApiItem(cards.getJSONObject(i), now))
        }
        val snapshot: String
        synchronized(recentItems) {
            for (item in parsed) {
                recentItems.addFirst(item)
                while (recentItems.size > 200) recentItems.removeLast()
            }
            snapshot = toJson(recentItems)
        }
        version++
        io.execute { runCatching { file?.writeText(snapshot) } }
    }

    fun all(): List<DropItem> = synchronized(recentItems) { recentItems.toList() }

    fun inventory(): List<DropItem> = synchronized(inventoryItems) { inventoryItems.toList() }

    fun clear() {
        synchronized(recentItems) { recentItems.clear() }
        version++
        io.execute { runCatching { file?.delete() } }
    }

    fun fetchInventory(ctx: Context, onDone: (() -> Unit)? = null) {
        if (inventoryLoading) return
        inventoryLoading = true
        inventoryError = ""
        val app = ctx.applicationContext
        io.execute {
            try {
                if (!catalogLoaded) loadCatalog(app)
                var res = rawGet(app, "/api/collection")
                if (res.first == 403) {
                    runCatching { Net.refreshCloudflare(app) }
                    res = rawGet(app, "/api/collection")
                }
                if (res.first == 404) res = rawGet(app, "/api/inventory")
                if (res.first == 404) res = rawGet(app, "/api/me/collection")

                if (res.first == 401) {
                    inventoryError = "Нужна авторизация через Discord"
                } else if (res.first !in 200..299 || res.second.isBlank()) {
                    inventoryError = if (res.first == 0) "Ошибка сети" else "HTTP ${res.first}"
                } else {
                    val parsed = parseCollectionBody(res.second)
                    synchronized(inventoryItems) {
                        inventoryItems.clear()
                        inventoryItems.addAll(parsed)
                    }
                    inventoryError = ""
                }
            } catch (e: Throwable) {
                inventoryError = e.message ?: "Ошибка загрузки"
            } finally {
                inventoryLoading = false
                inventoryVersion++
                main.post { onDone?.invoke() }
            }
        }
    }

    fun toggleFavorite(ctx: Context, item: DropItem, onDone: (Boolean, Boolean, String) -> Unit) {
        val app = ctx.applicationContext
        val wantFav = !item.favorite
        io.execute {
            val payload = JSONObject().put("favorite", wantFav)
            if (item.levelId > 0L) payload.put("levelId", item.levelId)
            if (item.id.isNotBlank()) {
                payload.put("cardId", item.id)
                payload.put("id", item.id)
            } else if (item.levelId > 0L) {
                payload.put("cardId", item.levelId)
                payload.put("id", item.levelId)
            }
            if (item.rank > 0) payload.put("rank", item.rank)

            var r = runCatching { Net.post(app, "/api/collection/favorite", payload) }.getOrNull()
            if (r?.code == 403) {
                runCatching { Net.refreshCloudflare(app) }
                r = runCatching { Net.post(app, "/api/collection/favorite", payload) }.getOrNull()
            }
            val ok = r != null && r.code in 200..299
            val finalFav = if (ok) r?.json?.optBoolean("favorite", wantFav) ?: wantFav else item.favorite
            if (ok) {
                updateFavoriteLocal(item, finalFav)
            }
            val msg = when {
                ok -> if (finalFav) "Добавлено в избранное" else "Убрано из избранного"
                r == null -> "Ошибка сети"
                else -> r.json?.optString("error").orEmpty().ifEmpty { "HTTP ${r.code}" }
            }
            main.post { onDone(ok, finalFav, msg) }
        }
    }

    private fun updateFavoriteLocal(target: DropItem, fav: Boolean) {
        synchronized(inventoryItems) {
            for (i in inventoryItems.indices) {
                val cur = inventoryItems[i]
                if (sameCard(cur, target)) inventoryItems[i] = cur.copy(favorite = fav)
            }
        }
        synchronized(recentItems) {
            val copy = recentItems.map { if (sameCard(it, target)) it.copy(favorite = fav) else it }
            recentItems.clear()
            recentItems.addAll(copy)
        }
        inventoryVersion++
        version++
    }

    private fun sameCard(a: DropItem, b: DropItem): Boolean {
        if (a.levelId > 0L && b.levelId > 0L) return a.levelId == b.levelId
        if (a.id.isNotBlank() && b.id.isNotBlank()) return a.id == b.id
        return a.rank == b.rank && a.name.equals(b.name, ignoreCase = true)
    }

    private fun loadCatalog(ctx: Context) {
        val endpoints = arrayOf("/api/levels", "/api/cards", "/api/catalog")
        for (ep in endpoints) {
            val res = rawGet(ctx, ep)
            if (res.first in 200..299 && res.second.isNotBlank()) {
                val arr = extractArray(res.second)
                if (arr != null && arr.length() > 0) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = firstStr(o, "levelId", "level_id", "gdId", "id")
                        val name = firstStr(o, "name", "title").lowercase(Locale.getDefault())
                        if (id.isNotBlank()) catalogById[id] = o
                        if (name.isNotBlank()) catalogByName[name] = o
                    }
                    catalogLoaded = true
                    return
                }
            }
        }
    }

    private fun parseCollectionBody(body: String): List<DropItem> {
        val out = ArrayList<DropItem>()
        val root = runCatching { JSONTokener(body).nextValue() }.getOrNull() ?: return out
        val now = System.currentTimeMillis()

        when (root) {
            is JSONArray -> {
                for (i in 0 until root.length()) {
                    root.optJSONObject(i)?.let { out.add(parseApiItem(it, now)) }
                }
            }
            is JSONObject -> {
                val arr = firstArray(root, "collection", "cards", "items", "inventory", "entries", "owned", "data")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { out.add(parseApiItem(it, now)) }
                    }
                } else {
                    val mapObj = root.optJSONObject("collection")
                        ?: root.optJSONObject("cards")
                        ?: root.optJSONObject("inventory")
                        ?: root
                    val keys = mapObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = mapObj.optJSONObject(k) ?: continue
                        if (!v.has("id") && !v.has("levelId")) v.put("id", k)
                        out.add(parseApiItem(v, now))
                    }
                }
            }
        }
        return out.filter { it.name.isNotBlank() && (it.normalCount + it.holoCount > 0 || it.rank > 0) }
    }

    private fun parseApiItem(raw: JSONObject, fallbackTime: Long): DropItem {
        val nested = raw.optJSONObject("level") ?: raw.optJSONObject("card")
        val merged = JSONObject()
        if (nested != null) copyInto(nested, merged)
        copyInto(raw, merged)

        val rawId = firstStr(merged, "levelId", "level_id", "gdId", "cardId", "id")
        val rawName = firstStr(merged, "name", "title")
        val meta = catalogById[rawId] ?: catalogByName[rawName.lowercase(Locale.getDefault())]
        if (meta != null) {
            val full = JSONObject()
            copyInto(meta, full)
            copyInto(merged, full)
            copyInto(full, merged)
        }

        val id = firstStr(merged, "id", "cardId", "levelId", "level_id")
        val levelId = firstLong(merged, "levelId", "level_id", "gdId", "gdLevelId", "id")
        val name = firstStr(merged, "name", "title").ifEmpty { "Level #$levelId" }
        val rank = firstInt(merged, "rank", "position", "aredlRank", "place")
        val tier = firstStr(merged, "tier", "rarity").ifEmpty { "Common" }
        val normalCnt = firstInt(merged, "normal", "normalCount", "normalCopies", "regular", "regularCount")
        val holoCnt = firstInt(merged, "holoCount", "holoCopies", "holos", "foilCount")
        val totalCnt = firstInt(merged, "count", "copies", "owned", "quantity", "amount")
        val isHoloFlag = merged.optBoolean("holo", false) || holoCnt > 0
        val finalNormal = when {
            normalCnt > 0 -> normalCnt
            totalCnt > 0 -> (totalCnt - holoCnt).coerceAtLeast(0)
            !isHoloFlag -> 1
            else -> 0
        }
        val finalHolo = when {
            holoCnt > 0 -> holoCnt
            isHoloFlag && normalCnt == 0 -> maxOf(1, totalCnt)
            else -> 0
        }

        val rawNew = merged.opt("isNew")
        val isNew = rawNew != null && rawNew != JSONObject.NULL && rawNew != false && rawNew != ""
        val scoreVal = firstInt(merged, "scoreValue", "score", "baseScore", "value", "cardScore")
        val holoScore = firstInt(merged, "holoScoreValue", "holoScore").let { if (it > 0) it else scoreVal * 3 }
        val aredlPts = firstDouble(merged, "aredlPoints", "aredl_points", "points", "listPoints")
        val yourScore = firstInt(merged, "yourScore", "userScore", "totalScore").let {
            if (it > 0) it else finalNormal * scoreVal + finalHolo * holoScore
        }

        val dropStr = formatChance(merged, "dropChance", "dropRate", "chance", "cardChance", perPack = true)
        val holoStr = formatChance(merged, "holoChance", "holoRate", "holoDropChance", perPack = false)

        val tags = ArrayList<String>()
        val tagsArr = merged.optJSONArray("tags")
        if (tagsArr != null) {
            for (i in 0 until tagsArr.length()) {
                val t = tagsArr.optString(i).trim()
                if (t.isNotEmpty()) tags.add(t)
            }
        } else {
            val tagsStr = merged.optString("tags").trim()
            if (tagsStr.isNotEmpty() && tagsStr != "null") {
                tagsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { tags.add(it) }
            }
        }

        val videoUrl = extractVideoUrl(merged)
        val aredlUrl = firstStr(merged, "aredlUrl", "aredlLink", "aredl").ifEmpty {
            if (levelId > 0L) "https://aredl.net/list/$levelId" else ""
        }
        val time = firstLong(merged, "obtainedAt", "createdAt", "updatedAt", "time", "timestamp").let {
            if (it > 0L) it else fallbackTime
        }

        return DropItem(
            id = id,
            levelId = levelId,
            name = name,
            rank = rank,
            tier = tier,
            holo = isHoloFlag,
            isNew = isNew,
            thumb = extractThumb(merged),
            time = time,
            verifier = firstStr(merged, "verifier", "verifiedBy", "verifierName"),
            publisher = firstStr(merged, "publisher", "publishedBy", "creator", "author"),
            scoreValue = scoreVal,
            holoScoreValue = holoScore,
            aredlPoints = aredlPts,
            yourScore = yourScore,
            dropChance = dropStr,
            holoChance = holoStr,
            normalCount = finalNormal,
            holoCount = finalHolo,
            favorite = merged.optBoolean("favorite", false) || merged.optBoolean("isFavorite", false) || merged.optBoolean("starred", false),
            tags = tags,
            description = firstStr(merged, "description", "desc", "info", "lore"),
            videoUrl = videoUrl,
            aredlUrl = aredlUrl
        )
    }

    private fun formatChance(o: JSONObject, vararg keys: String, perPack: Boolean): String {
        for (k in keys) {
            val raw = o.opt(k) ?: continue
            if (raw == JSONObject.NULL) continue
            if (raw is String && raw.isNotBlank()) return raw
            if (raw is Number) {
                val v = raw.toDouble()
                if (v <= 0.0) continue
                val pct = if (v > 1.0) v else v * 100.0
                val p = pct / 100.0
                val oneIn = if (p > 0) (1.0 / p).toLong() else 0L
                val pctTxt = String.format(Locale.US, "%.5f%%", pct).trimEnd('0').trimEnd('.')
                val base = if (oneIn > 1) "$pctTxt per card (1 in ${formatSpaced(oneIn)})" else "$pctTxt per card"
                if (perPack) {
                    val packPct = (1.0 - Math.pow(1.0 - p.coerceAtMost(1.0), 5.0)) * 100.0
                    val packTxt = String.format(Locale.US, "%.4f%%", packPct).trimEnd('0').trimEnd('.')
                    return "$base · $packTxt per pack"
                }
                return base
            }
        }
        return ""
    }

    fun formatSpaced(n: Long): String {
        val s = n.toString()
        val sb = StringBuilder()
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append(' ')
            sb.append(s[i])
        }
        return sb.toString()
    }

    fun tierColor(tier: String): Int = when (tier.lowercase(Locale.getDefault())) {
        "common" -> Color.parseColor("#9CA3AF")
        "uncommon" -> Color.parseColor("#4ADE80")
        "rare" -> Color.parseColor("#60A5FA")
        "epic" -> Color.parseColor("#C084FC")
        "legendary" -> Color.parseColor("#FBBF24")
        "mythic" -> Color.parseColor("#FB3B5B")
        "extreme", "apex", "divine", "godlike" -> Color.parseColor("#F87171")
        else -> Color.parseColor("#E5E7EB")
    }

    private fun rawGet(ctx: Context, path: String): Pair<Int, String> {
        return runCatching {
            val url = if (path.startsWith("http")) path else "https://demongacha.com$path"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", Net.ua(ctx))
                setRequestProperty("Accept", "application/json")
                val ck = CookieManager.getInstance().getCookie("https://demongacha.com")
                if (!ck.isNullOrEmpty()) setRequestProperty("Cookie", ck)
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            code to body
        }.getOrElse { 0 to "" }
    }

    private fun extractArray(body: String): JSONArray? {
        val v = runCatching { JSONTokener(body).nextValue() }.getOrNull() ?: return null
        return when (v) {
            is JSONArray -> v
            is JSONObject -> firstArray(v, "levels", "cards", "items", "data", "list")
            else -> null
        }
    }

    private fun firstArray(o: JSONObject, vararg keys: String): JSONArray? {
        for (k in keys) o.optJSONArray(k)?.let { return it }
        return null
    }

    private fun firstStr(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = o.opt(k)
            if (v != null && v != JSONObject.NULL) {
                val s = v.toString().trim()
                if (s.isNotEmpty() && s != "null") return s
            }
        }
        return ""
    }

    private fun firstInt(o: JSONObject, vararg keys: String): Int {
        for (k in keys) {
            val v = o.opt(k)
            if (v is Number) {
                val n = v.toInt()
                if (n > 0) return n
            } else if (v is String) {
                val n = v.toIntOrNull()
                if (n != null && n > 0) return n
            }
        }
        return 0
    }

    private fun firstLong(o: JSONObject, vararg keys: String): Long {
        for (k in keys) {
            val v = o.opt(k)
            if (v is Number) {
                val n = v.toLong()
                if (n > 0L) return n
            } else if (v is String) {
                val n = v.toLongOrNull()
                if (n != null && n > 0L) return n
            }
        }
        return 0L
    }

    private fun firstDouble(o: JSONObject, vararg keys: String): Double {
        for (k in keys) {
            val v = o.opt(k)
            if (v is Number) {
                val d = v.toDouble()
                if (d > 0.0) return d
            } else if (v is String) {
                val d = v.replace(',', '.').toDoubleOrNull()
                if (d != null && d > 0.0) return d
            }
        }
        return 0.0
    }

    private fun copyInto(src: JSONObject, dst: JSONObject) {
        val keys = src.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = src.opt(k)
            if (v != null && v != JSONObject.NULL) dst.put(k, v)
        }
    }

    private fun extractVideoUrl(c: JSONObject): String {
        val keys = arrayOf("verificationVideo", "videoUrl", "video", "youtube", "youtubeUrl", "ytUrl")
        for (k in keys) {
            val v = firstStr(c, k)
            if (v.startsWith("http")) return v
            if (v.isNotEmpty() && !v.contains(" ")) return "https://www.youtube.com/watch?v=$v"
        }
        val id = firstStr(c, "youtubeId", "videoId", "ytId")
        return if (id.isNotEmpty()) "https://www.youtube.com/watch?v=$id" else ""
    }

    private fun extractThumb(c: JSONObject): String {
        val imgKeys = arrayOf("thumbnail", "thumb", "thumbnailUrl", "image", "imageUrl", "img", "cover")
        for (k in imgKeys) {
            val v = firstStr(c, k)
            if (v.isNotBlank()) {
                return when {
                    v.startsWith("http") -> v
                    v.startsWith("/") -> "https://demongacha.com$v"
                    else -> "https://demongacha.com/$v"
                }
            }
        }
        val ytKeys = arrayOf("youtubeId", "videoId", "ytId", "verificationVideo", "videoUrl", "video", "youtube")
        for (k in ytKeys) {
            val v = firstStr(c, k)
            if (v.isNotBlank()) {
                val id = v.substringAfter("v=").substringAfter("youtu.be/").substringBefore("&").substringBefore("?")
                if (id.isNotBlank() && !id.contains("/")) return "https://i.ytimg.com/vi/$id/mqdefault.jpg"
            }
        }
        return ""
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
            runCatching { decodeSampled(cacheFile.readBytes(), 360, 220) }.getOrNull()?.let { return it }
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
                decodeSampled(bytes, 360, 220)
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

    private fun fromSavedJson(o: JSONObject): DropItem {
        val tags = ArrayList<String>()
        o.optJSONArray("tags")?.let { arr ->
            for (i in 0 until arr.length()) tags.add(arr.optString(i))
        }
        return DropItem(
            id = o.optString("id"),
            levelId = o.optLong("levelId"),
            name = o.optString("name"),
            rank = o.optInt("rank"),
            tier = o.optString("tier", "Common"),
            holo = o.optBoolean("holo"),
            isNew = o.optBoolean("isNew"),
            thumb = o.optString("thumb"),
            time = o.optLong("time"),
            verifier = o.optString("verifier"),
            publisher = o.optString("publisher"),
            scoreValue = o.optInt("scoreValue"),
            holoScoreValue = o.optInt("holoScoreValue"),
            aredlPoints = o.optDouble("aredlPoints", 0.0),
            yourScore = o.optInt("yourScore"),
            dropChance = o.optString("dropChance"),
            holoChance = o.optString("holoChance"),
            normalCount = o.optInt("normalCount", 1),
            holoCount = o.optInt("holoCount"),
            favorite = o.optBoolean("favorite"),
            tags = tags,
            description = o.optString("description"),
            videoUrl = o.optString("videoUrl"),
            aredlUrl = o.optString("aredlUrl")
        )
    }

    private fun toJson(list: Collection<DropItem>): String {
        val arr = JSONArray()
        for (d in list) {
            val t = JSONArray()
            d.tags.forEach { t.put(it) }
            arr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("levelId", d.levelId)
                    .put("name", d.name)
                    .put("rank", d.rank)
                    .put("tier", d.tier)
                    .put("holo", d.holo)
                    .put("isNew", d.isNew)
                    .put("thumb", d.thumb)
                    .put("time", d.time)
                    .put("verifier", d.verifier)
                    .put("publisher", d.publisher)
                    .put("scoreValue", d.scoreValue)
                    .put("holoScoreValue", d.holoScoreValue)
                    .put("aredlPoints", d.aredlPoints)
                    .put("yourScore", d.yourScore)
                    .put("dropChance", d.dropChance)
                    .put("holoChance", d.holoChance)
                    .put("normalCount", d.normalCount)
                    .put("holoCount", d.holoCount)
                    .put("favorite", d.favorite)
                    .put("tags", t)
                    .put("description", d.description)
                    .put("videoUrl", d.videoUrl)
                    .put("aredlUrl", d.aredlUrl)
            )
        }
        return arr.toString()
    }

    private fun md5(s: String): String {
        val d = MessageDigest.getInstance("MD5").digest(s.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }
}
