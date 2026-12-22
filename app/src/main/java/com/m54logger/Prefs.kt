package com.m54logger

import android.content.Context

/** Choix de l'utilisateur, memorise entre deux lancements. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("fastlogcar", Context.MODE_PRIVATE)

    fun selected(): List<String>? =
        sp.getString("pids", null)?.split(",")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
    fun save(keys: List<String>) = sp.edit().putString("pids", keys.joinToString(",")).apply()
    fun editClear() = sp.edit().remove("pids").apply()

    fun mode(): Int = sp.getInt("mode", 0)
    fun saveMode(m: Int) = sp.edit().putInt("mode", m).apply()

    /** 0 = chiffres, 1 = compteurs a graduation, 2 = mixte */
    fun style(): Int = sp.getInt("style", 0)
    fun saveStyle(v: Int) = sp.edit().putInt("style", v).apply()

    fun e85(): Boolean = sp.getBoolean("e85", false)
    fun saveE85(v: Boolean) = sp.edit().putBoolean("e85", v).apply()

    /** 0 = essence, 1 = E85, 2 = diesel */
    fun carburant(): Int = sp.getInt("carburant", 0)
    fun saveCarburant(v: Int) = sp.edit().putInt("carburant", v).apply()

    fun nmMax(): Double = sp.getFloat("nmMax", 0f).toDouble()
    fun rpmNmMax(): Double = sp.getFloat("rpmNm", 0f).toDouble()
    fun saveBanc(nm: Double, rpm: Double) =
        sp.edit().putFloat("nmMax", nm.toFloat()).putFloat("rpmNm", rpm.toFloat()).apply()
    fun clearBanc() = sp.edit().remove("nmMax").remove("rpmNm").apply()
}
