package com.dgbot

import android.content.Context
import java.util.Calendar

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("bot_cfg", Context.MODE_PRIVATE)

    var autoStart: Boolean
        get() = sp.getBoolean("auto_start", false)
        set(v) = sp.edit().putBoolean("auto_start", v).apply()

    var minBatch: Int
        get() = sp.getInt("minBatch", 1)
        set(v) = sp.edit().putInt("minBatch", v.coerceIn(1, 10)).apply()

    var maxBatch: Int
        get() = sp.getInt("maxBatch", 4)
        set(v) = sp.edit().putInt("maxBatch", v.coerceIn(1, 10)).apply()

    var minJitter: Int
        get() = sp.getInt("minJitter", 10)
        set(v) = sp.edit().putInt("minJitter", v.coerceIn(1, 600)).apply()

    var maxJitter: Int
        get() = sp.getInt("maxJitter", 60)
        set(v) = sp.edit().putInt("maxJitter", v.coerceIn(1, 600)).apply()

    var openBonus: Boolean
        get() = sp.getBoolean("openBonus", true)
        set(v) = sp.edit().putBoolean("openBonus", v).apply()

    var sleepOn: Boolean
        get() = sp.getBoolean("sleepOn", false)
        set(v) = sp.edit().putBoolean("sleepOn", v).apply()

    var sleepFrom: Int
        get() = sp.getInt("sleepFrom", 1)
        set(v) = sp.edit().putInt("sleepFrom", v.coerceIn(0, 23)).apply()

    var sleepTo: Int
        get() = sp.getInt("sleepTo", 8)
        set(v) = sp.edit().putInt("sleepTo", v.coerceIn(0, 23)).apply()

    var notifyTier: Int
        get() = sp.getInt("notifyTier", 3)
        set(v) = sp.edit().putInt("notifyTier", v).apply()

    var notifyHolo: Boolean
        get() = sp.getBoolean("notifyHolo", true)
        set(v) = sp.edit().putBoolean("notifyHolo", v).apply()

    var notifyNew: Boolean
        get() = sp.getBoolean("notifyNew", false)
        set(v) = sp.edit().putBoolean("notifyNew", v).apply()

    fun inSleepWindow(): Boolean {
        if (!sleepOn || sleepFrom == sleepTo) return false
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (sleepFrom < sleepTo) h in sleepFrom until sleepTo
        else h >= sleepFrom || h < sleepTo
    }

    companion object {
        val TIERS = listOf("Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic", "Apex")
        val NOTIFY_LABELS = listOf("Все", "Uncommon+", "Rare+", "Epic+", "Legendary+", "Mythic+", "Только Apex", "Выкл")
    }
}
