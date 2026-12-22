package com.m54logger

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*

/** Ecran Power : deux cadrans (puissance et couple) + saisie du relevé au banc. */
class PowerActivity : Activity() {

    companion object {
        /** Alimenté par la boucle de lecture du tableau de bord. */
        @Volatile var ch: Double? = null
        @Volatile var nm: Double? = null
    }

    private lateinit var gCh: Gauge
    private lateinit var gNm: Gauge
    private lateinit var info: TextView
    private var ticker: Thread? = null
    @Volatile private var live = true

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun fond(bg: Int, r: Int): GradientDrawable =
        GradientDrawable().apply { cornerRadius = r.toFloat(); setColor(bg) }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prefs = Prefs(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0A0C0F.toInt())
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        root.addView(TextView(this).apply {
            text = "POWER"
            setTextColor(0xFFFF6D00.toInt()); textSize = 18f
            letterSpacing = 0.18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })

        val rang = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            weightSum = 2f
        }

        gCh = Gauge(this).apply {
            label = "Puissance"; unit = "ch"; min = 0.0; max = 350.0
            zones = listOf(
                Triple(0.0, 200.0, 0xFF4CAF50.toInt()),
                Triple(200.0, 280.0, 0xFFFFB300.toInt()),
                Triple(280.0, 350.0, 0xFFFF5252.toInt()))
        }
        gNm = Gauge(this).apply {
            label = "Couple"; unit = "Nm"; min = 0.0; max = 400.0
            zones = listOf(
                Triple(0.0, 220.0, 0xFF4CAF50.toInt()),
                Triple(220.0, 320.0, 0xFFFFB300.toInt()),
                Triple(320.0, 400.0, 0xFFFF5252.toInt()))
        }
        rang.addView(gCh, LinearLayout.LayoutParams(0, -1, 1f))
        rang.addView(gNm, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(rang, LinearLayout.LayoutParams(-1, 0, 1f))

        info = TextView(this).apply {
            text = "ESTIMATION — non mesuré. Charge × courbe de couple."
            setTextColor(0xFFFFB300.toInt()); textSize = 12f
            typeface = Typeface.MONOSPACE; gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(info)

        fun bt(t: String, bg: Int, fg: Int, size: Float = 14f): Button = Button(this).apply {
            text = t; setTextColor(fg); textSize = size; isAllCaps = false
            background = fond(bg, dp(8)); setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bBanc = bt("Relevé banc", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        val bOrig = bt("Courbe d'origine", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        val bRet = bt("Retour", 0xFFFF6D00.toInt(), Color.BLACK, 15f)
        for (v in listOf(bBanc, bOrig, bRet))
            bar.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        root.addView(bar)

        bRet.setOnClickListener { finish() }
        bBanc.setOnClickListener { saisirBanc(prefs) }
        bOrig.setOnClickListener {
            prefs.clearBanc(); TorqueModel.resetCurve()
            Toast.makeText(this, "Courbe d'origine (M54B30) restaurée", Toast.LENGTH_SHORT).show()
            majInfo(prefs)
        }

        setContentView(root)
        majInfo(prefs)

        // Rafraichissement des deux cadrans
        ticker = Thread {
            while (live) {
                val c = ch; val n = nm
                runOnUiThread { gCh.set(c); gNm.set(n) }
                try { Thread.sleep(150) } catch (_: InterruptedException) { return@Thread }
            }
        }.also { it.start() }
    }

    override fun onDestroy() {
        live = false
        super.onDestroy()
    }

    private fun majInfo(prefs: Prefs) {
        val nmMax = prefs.nmMax(); val rpm = prefs.rpmNmMax()
        info.text = if (nmMax > 0.0)
            "Courbe relevée : %.0f Nm à %.0f tr/min  ·  ESTIMATION (non mesuré)".format(nmMax, rpm)
        else
            "Courbe d'origine (M54B30)  ·  ESTIMATION (non mesuré)"
    }

    private fun saisirBanc(prefs: Prefs) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        box.addView(TextView(this).apply {
            text = "Couple max relevé au banc (Nm)"
            setTextColor(0xFF8A939E.toInt()); textSize = 14f
        })
        val eNm = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(if (prefs.nmMax() > 0) "%.0f".format(prefs.nmMax()) else "300")
            setTextColor(Color.WHITE)
        }
        box.addView(eNm)
        box.addView(TextView(this).apply {
            text = "Régime du couple max (tr/min)"
            setTextColor(0xFF8A939E.toInt()); textSize = 14f
            setPadding(0, dp(10), 0, 0)
        })
        val eRpm = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(if (prefs.rpmNmMax() > 0) "%.0f".format(prefs.rpmNmMax()) else "3500")
            setTextColor(Color.WHITE)
        }
        box.addView(eRpm)

        android.app.AlertDialog.Builder(this)
            .setTitle("Relevé au banc")
            .setView(box)
            .setPositiveButton("Enregistrer") { _, _ ->
                val nm = eNm.text.toString().toDoubleOrNull() ?: 0.0
                val rpm = eRpm.text.toString().toDoubleOrNull() ?: 0.0
                if (nm <= 0.0 || rpm <= 0.0) {
                    Toast.makeText(this, "Valeurs invalides", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.saveBanc(nm, rpm)
                    TorqueModel.fromBench(nm, rpm)
                    majInfo(prefs)
                    Toast.makeText(this, "Courbe mise à jour", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }
}
