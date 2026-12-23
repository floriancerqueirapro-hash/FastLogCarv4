package com.m54logger

class Pid(val key: String, val cmd: String, val label: String, val unit: String, val dec: (IntArray) -> Double)

object Pids {
    val RPM  = Pid("rpm",  "010C", "Régime",   "tr/min") { (it[0] * 256 + it[1]) / 4.0 }
    val LOAD = Pid("load", "0104", "Charge",   "%")      { it[0] * 100.0 / 255 }
    val IAT  = Pid("iat",  "010F", "IAT",      "°C")     { it[0] - 40.0 }
    val ECT  = Pid("ect",  "0105", "ECT",      "°C")     { it[0] - 40.0 }
    val MAF  = Pid("maf",  "0110", "MAF",      "g/s")    { (it[0] * 256 + it[1]) / 100.0 }
    val TPS  = Pid("tps",  "0111", "Papillon", "%")      { it[0] * 100.0 / 255 }
    val ADV  = Pid("adv",  "010E", "Avance",   "°")      { it[0] / 2.0 - 64 }
    val SPD  = Pid("spd",  "010D", "Vitesse",  "km/h")   { it[0].toDouble() }
    val STFT = Pid("stft", "0106", "STFT",     "%")      { (it[0] - 128) * 100.0 / 128 }
    val LTFT = Pid("ltft", "0107", "LTFT",     "%")      { (it[0] - 128) * 100.0 / 128 }
    val LAMB = Pid("lamb", "0124", "Lambda",   "λ")      { (it[0] * 256 + it[1]) / 32768.0 }
    val MAP  = Pid("map",  "010B", "Pression", "kPa")    { it[0].toDouble() }
    val THR  = Pid("thr",  "0145", "Papillon rel.", "%") { it[0] * 100.0 / 255 }
    val FP   = Pid("fp",   "010A", "Pression carb.", "kPa") { it[0] * 3.0 }
    // Consommation instantanee ESTIMEE depuis le MAF et la vitesse (voir Conso)
    val LHK  = Pid("lhk",  "0110", "Conso inst.", "L/100") { (it[0] * 256 + it[1]) / 100.0 }
    val LIT  = Pid("lit",  "0110", "Litres brûlés", "L")     { (it[0] * 256 + it[1]) / 100.0 }
    val GAL  = Pid("gal",  "010D", "G moyen",   "m/s²")  { it[0].toDouble() }

    /** Tous les PID proposés au choix de l'utilisateur. */
    val ALL = listOf(RPM, LOAD, ECT, IAT, MAF, TPS, ADV, SPD, STFT, LTFT, LAMB, MAP, THR, FP, LHK, LIT)

    fun byKey(k: String): Pid? = ALL.firstOrNull { it.key == k }

    /** Jeux prédéfinis (bouton Mode). */
    val BASIC    = listOf(RPM, LOAD, ECT, IAT)
    val E85      = listOf(RPM, LOAD, STFT, LTFT, LAMB, ECT)
    val EXTENDED = listOf(RPM, LOAD, MAF, TPS, ADV, SPD, STFT, LTFT, IAT, ECT)

    // ---- Décodage : logique simple et tolérante, identique à la v1 ----
    private fun twoByte(cmd: String) = cmd == "010C" || cmd == "0110" || cmd == "0124" || cmd == "0144"

    fun parse(p: Pid, raw: String): Double? {
        val s = raw.replace(" ", "").replace("\n", "").replace("\r", "").uppercase()
        if (s.isEmpty()) return null
        val head = "41" + p.cmd.substring(2)
        var i = s.indexOf(head)
        if (i < 0) {
            // Certains clones renvoient la reponse sans le "41" ou avec un en-tete
            // different : on retente en se calant sur la position du PID seul.
            i = s.indexOf(p.cmd.substring(2))
            if (i < 0) return null
            i -= 2
            if (i < 0) return null
            i += 2
        }
        val n = if (twoByte(p.cmd)) 2 else 1
        val start = s.indexOf(head).let { if (it >= 0) it + 4 else s.indexOf(p.cmd.substring(2)) + 2 }
        if (start < 0 || start + n * 2 > s.length) return null
        return try {
            p.dec(IntArray(n) { s.substring(start + it * 2, start + it * 2 + 2).toInt(16) })
        } catch (e: Exception) { null }
    }
}

/**
 * Consommation ESTIMEE a partir du debit d'air et de la vitesse.
 * MAF (g/s) / 14.7 = g d'essence par seconde, / 750 g/L = L/s, x 3600 / vitesse.
 * Ce n'est PAS une mesure : c'est un calcul sur des valeurs lues. Affiche comme estimation.
 */
object Conso {
    private const val AFR = 14.7        // essence
    private const val AFR_E85 = 9.8     // E85
    private const val AFR_DIESEL = 14.5 // diesel
    private const val DENSITE_ESSENCE = 745.0
    private const val DENSITE_DIESEL = 832.0

    /** 0 = essence, 1 = E85, 2 = diesel */
    private fun afr(c: Int) = when (c) { 1 -> AFR_E85; 2 -> AFR_DIESEL; else -> AFR }
    private fun densite(c: Int) = if (c == 2) DENSITE_DIESEL else DENSITE_ESSENCE

    /** Litres par 100 km. Renvoie null si la vitesse est trop basse (au ralenti, le chiffre n'a pas de sens). */
    fun l100(mafGps: Double?, vitesseKmh: Double?, carburant: Int = 0): Double? {
        if (mafGps == null || vitesseKmh == null) return null
        if (vitesseKmh < 5.0) return null
        val lParSec = mafGps / afr(carburant) / densite(carburant)
        return lParSec * 3600.0 / vitesseKmh * 100.0
    }

    /** Litres par heure (utile a l'arret ou pour un total). */
    fun lh(mafGps: Double?, carburant: Int = 0): Double? {
        if (mafGps == null) return null
        return mafGps / afr(carburant) / densite(carburant) * 3600.0
    }
}

/**
 * ESTIMATION du couple : charge x courbe pleine charge. Pas une mesure.
 * Multi-marques : la courbe est choisie dans une petite base, ou saisie
 * depuis un relevé au banc (couple max + regime du couple max).
 */
object TorqueModel {

    /** Courbe d'origine : M54B30 (BMW 330i E46). */
      val BASE = listOf(
        1000.0 to 220.0, 1500.0 to 260.0, 2000.0 to 285.0, 3000.0 to 295.0,
        3500.0 to 300.0, 4500.0 to 300.0, 5500.0 to 285.0, 6000.0 to 270.0,
        6500.0 to 245.0
    )
    var curve = BASE.toMutableList()

    /** Relevé au banc : un seul couple max à un régime donné. */
    fun fromBench(nmMax: Double, rpmMax: Double) {
        if (nmMax <= 0.0 || rpmMax <= 0.0) return
        val r0 = (rpmMax * 0.30).coerceAtLeast(900.0)
        val r1 = rpmMax
        val r2 = (rpmMax * 1.22).coerceAtMost(7000.0)
        val r3 = (rpmMax * 1.55).coerceAtMost(7200.0)
        curve = mutableListOf(
            r0.toInt().toDouble() to nmMax * 0.45,
            (r0 * 1.4).toInt().toDouble() to nmMax * 0.72,
            (r0 * 1.9).toInt().toDouble() to nmMax * 0.90,
            r1 to nmMax,
            r2 to nmMax * 0.93,
            r3 to nmMax * 0.78
        ).sortedBy { it.first }.toMutableList()
    }

    fun resetCurve() { curve = BASE.toMutableList() }
    fun fullLoad(rpm: Double): Double {
        if (rpm <= curve.first().first) return curve.first().second
        if (rpm >= curve.last().first)  return curve.last().second
        for (i in 0 until curve.size - 1) {
            val (r0, t0) = curve[i]; val (r1, t1) = curve[i + 1]
            if (rpm >= r0 && rpm <= r1) return t0 + (t1 - t0) * (rpm - r0) / (r1 - r0)
        }
        return curve.last().second
    }
    fun nm(rpm: Double, loadPct: Double) = fullLoad(rpm) * (loadPct / 100.0)
    fun ch(rpm: Double, nm: Double) = nm * rpm / 7121.0
}

/** Interprétation des adaptations pour le suivi E85. */
object E85 {
    fun verdict(ltft: Double?): Pair<String, Int> {
        if (ltft == null) return "adaptations indisponibles" to 0xFF9E9E9E.toInt()
        return when {
            ltft > 32  -> "SATURATION : mélange trop pauvre, E85 non compensé" to 0xFFFF5252.toInt()
            ltft > 25  -> "Riche en E85 : proche de la limite de correction"   to 0xFFFFB300.toInt()
            ltft > 12  -> "Compensation E85 en cours"                          to 0xFF4CAF50.toInt()
            ltft > -8  -> "Mélange nominal (essence)"                          to 0xFF8BC34A.toInt()
            else       -> "Correction négative : mélange riche"                to 0xFF29B6F6.toInt()
        }
    }
}
