package com.via.guardias

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private var turnoSeleccionado = "M"
    private val meses = listOf("Noviembre 2026", "Diciembre 2026", "Enero 2027")
    private var mesIndex = 1

    private val turnosPorDia = mutableMapOf(
        2 to "M / T", 4 to "G12", 5 to "L", 7 to "N", 8 to "L",
        10 to "M", 11 to "T", 12 to "M", 14 to "G12 / M", 16 to "T",
        18 to "N", 20 to "L", 22 to "G24", 26 to "M", 28 to "L"
    )

    private data class SedeItem(val nombre: String, val desc: String, val turnos: Int, val horas: Int, val guardias: Int, val colorHex: String)
    private val sedes = mutableListOf(
        SedeItem("Hospital Central", "Mañana, Guardia 12h y Noche", 8, 90, 5, "#16803C"),
        SedeItem("Clínica Norte", "Tarde y Retenes", 4, 24, 0, "#FB923C"),
        SedeItem("Posta Sur", "Turnos de apoyo", 1, 6, 0, "#A3E635")
    )

    private data class PaseItem(var texto: String, var hecho: Boolean)
    private val paseItems = mutableListOf(
        PaseItem("Cama 4: control de glucosa a las 4:00 p. m.", false),
        PaseItem("Cama 7: revisar resultado de laboratorio", false),
        PaseItem("Reponer insumos en tópico de guardia", true)
    )

    private data class CambioItem(val nombre: String, val detalle: String, var resuelto: Boolean)
    private val cambios = mutableListOf(
        CambioItem("Ana López", "Me cubrió la noche en UCI · Le debo 1 turno", false),
        CambioItem("Carlos Ruiz", "Le cubrí turno tarde · Ya devuelto", true)
    )

    private data class TimerItem(val nombre: String, val totalSec: Long, var remainSec: Long, var running: Boolean = false, var timer: CountDownTimer? = null)
    private val timers = mutableListOf(
        TimerItem("Control cama 4", 15 * 60L, 15 * 60L),
        TimerItem("Medicación", 30 * 60L, 30 * 60L),
        TimerItem("Pausa de agua", 120 * 60L, 120 * 60L)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        configurarPestanas()
        configurarBotonesTurno()
        configurarCalendarioControles()
        configurarEnGuardia()
        configurarSedes()
        configurarMas()

        dibujarCalendario()
        renderTimers()
        renderPase()
        renderSedes()
        renderCambios()
    }

    private fun configurarPestanas() {
        val tabs = listOf(
            findViewById<TextView>(R.id.tabRitmo) to findViewById<LinearLayout>(R.id.sectionRitmo),
            findViewById<TextView>(R.id.tabGuardia) to findViewById<LinearLayout>(R.id.sectionGuardia),
            findViewById<TextView>(R.id.tabSedes) to findViewById<LinearLayout>(R.id.sectionSedes),
            findViewById<TextView>(R.id.tabMas) to findViewById<LinearLayout>(R.id.sectionMas)
        )
        val primary = ContextCompat.getColor(this, R.color.via_primary)
        val muted = ContextCompat.getColor(this, R.color.via_text_muted)

        tabs.forEach { (tab, sec) ->
            tab.setOnClickListener {
                tabs.forEach { (t, s) ->
                    s.visibility = View.GONE
                    t.setBackgroundColor(Color.TRANSPARENT)
                    t.setTextColor(muted)
                }
                sec.visibility = View.VISIBLE
                tab.setBackgroundColor(Color.parseColor("#E8F5EC"))
                tab.setTextColor(primary)
            }
        }
    }

    private fun configurarBotonesTurno() {
        val map = mapOf(
            R.id.btnM to "M", R.id.btnT to "T", R.id.btnN to "N",
            R.id.btnG12 to "G12", R.id.btnG24 to "G24", R.id.btnL to "L", R.id.btnBorrar to ""
        )
        map.forEach { (id, code) ->
            findViewById<View>(id).setOnClickListener { turnoSeleccionado = code }
        }
    }

    private fun configurarCalendarioControles() {
        val title = findViewById<TextView>(R.id.tvMonthTitle)
        findViewById<View>(R.id.btnPrevMonth).setOnClickListener {
            mesIndex = (mesIndex - 1 + meses.size) % meses.size
            title.text = meses[mesIndex]
            dibujarCalendario()
        }
        findViewById<View>(R.id.btnNextMonth).setOnClickListener {
            mesIndex = (mesIndex + 1) % meses.size
            title.text = meses[mesIndex]
            dibujarCalendario()
        }
    }

    private fun dibujarCalendario() {
        val grid = findViewById<GridLayout>(R.id.gridCalendar)
        grid.removeAllViews()
        listOf("L", "M", "X", "J", "V", "S", "D").forEach { d ->
            grid.addView(TextView(this).apply {
                text = d; gravity = Gravity.CENTER; textSize = 12f
                setTextColor(Color.parseColor("#64748B"))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f); setMargins(2, 4, 2, 8)
                }
            })
        }
        grid.addView(View(this).apply {
            layoutParams = GridLayout.LayoutParams().apply { width = 0; height = 10; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f) }
        })
        for (dia in 1..31) {
            val turno = turnosPorDia[dia] ?: ""
            val bg = GradientDrawable().apply {
                cornerRadius = 14f
                setColor(when {
                    dia == 14 -> Color.parseColor("#FFF1F2")
                    turno.contains("G") -> Color.parseColor("#E8F5EC")
                    turno == "N" -> Color.parseColor("#FFF7ED")
                    turno == "L" -> Color.parseColor("#ECFCCB")
                    turno.isNotEmpty() -> Color.parseColor("#F1F5F9")
                    else -> Color.parseColor("#F8FAFC")
                })
                if (dia == 14) setStroke(3, Color.parseColor("#EF4444"))
            }
            grid.addView(TextView(this).apply {
                text = if (turno.isEmpty()) "$dia" else "$dia\n$turno"
                gravity = Gravity.CENTER; textSize = 11f
                setTextColor(if (dia == 14) Color.parseColor("#DC2626") else Color.parseColor("#0F172A"))
                background = bg; setPadding(2, 10, 2, 10)
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f); setMargins(3, 3, 3, 3)
                }
                setOnClickListener {
                    if (turnoSeleccionado.isEmpty()) turnosPorDia.remove(dia) else turnosPorDia[dia] = turnoSeleccionado
                    dibujarCalendario()
                }
            })
        }
    }

    private fun configurarEnGuardia() {
        findViewById<View>(R.id.btnAddTimer).setOnClickListener {
            val name = findViewById<EditText>(R.id.etTimerName).text.toString().trim().ifEmpty { "Nuevo aviso" }
            val mins = findViewById<EditText>(R.id.etTimerMin).text.toString().toLongOrNull() ?: 15L
            timers.add(TimerItem(name, mins * 60L, mins * 60L))
            findViewById<EditText>(R.id.etTimerName).setText("")
            renderTimers()
        }
        findViewById<View>(R.id.btnAddPase).setOnClickListener {
            val input = findViewById<EditText>(R.id.etPaseInput)
            val txt = input.text.toString().trim()
            if (txt.isNotEmpty()) {
                paseItems.add(PaseItem(txt, false))
                input.setText("")
                renderPase()
            }
        }
        findViewById<View>(R.id.btnCopiarWhatsapp).setOnClickListener {
            val txt = paseItems.joinToString("\n") { "${if (it.hecho) "✓" else "•"} ${it.texto}" }
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Pase de guardia", "Pase de guardia — Vía:\n$txt"))
            Toast.makeText(this, "Copiado para WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fmtSec(sec: Long): String {
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return if (h > 0) String.format("%02d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
    }

    private fun renderTimers() {
        val cont = findViewById<LinearLayout>(R.id.containerTimers)
        cont.removeAllViews()
        timers.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 8, 0, 8)
            }
            val tvInfo = TextView(this).apply {
                text = "${item.nombre}\n${fmtSec(item.remainSec)}"
                textSize = 14f; setTextColor(Color.parseColor("#0F172A"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val btnToggle = Button(this).apply {
                text = if (item.running) "Pausar" else "Iniciar"
                setBackgroundColor(Color.parseColor("#16803C")); setTextColor(Color.WHITE); textSize = 11f
                setOnClickListener {
                    if (item.running) {
                        item.timer?.cancel(); item.running = false
                    } else {
                        item.running = true
                        item.timer = object : CountDownTimer(item.remainSec * 1000, 1000) {
                            override fun onTick(ms: Long) { item.remainSec = ms / 1000; tvInfo.text = "${item.nombre}\n${fmtSec(item.remainSec)}" }
                            override fun onFinish() { item.running = false; item.remainSec = 0; tvInfo.text = "${item.nombre}\n00:00"; Toast.makeText(this@MainActivity, "¡Listo: ${item.nombre}!", Toast.LENGTH_LONG).show() }
                        }.start()
                    }
                    text = if (item.running) "Pausar" else "Iniciar"
                }
            }
            val btnReset = Button(this).apply {
                text = "↺"; textSize = 13f
                setOnClickListener {
                    item.timer?.cancel(); item.running = false; item.remainSec = item.totalSec
                    renderTimers()
                }
            }
            row.addView(tvInfo); row.addView(btnToggle); row.addView(btnReset)
            cont.addView(row)
        }
    }

    private fun renderPase() {
        val cont = findViewById<LinearLayout>(R.id.containerPase)
        cont.removeAllViews()
        paseItems.forEachIndexed { idx, item ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val cb = CheckBox(this).apply {
                text = item.texto; isChecked = item.hecho; textSize = 13f
                paintFlags = if (item.hecho) paintFlags or Paint.STRIKE_THRU_TEXT_FLAG else paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnCheckedChangeListener { _, checked -> item.hecho = checked; renderPase() }
            }
            val btnDel = TextView(this).apply {
                text = " ✕ "; textSize = 15f; setTextColor(Color.parseColor("#94A3B8")); setPadding(16, 8, 16, 8)
                setOnClickListener { paseItems.removeAt(idx); renderPase() }
            }
            row.addView(cb); row.addView(btnDel)
            cont.addView(row)
        }
    }

    private fun configurarSedes() {
        findViewById<View>(R.id.btnNuevaSede).setOnClickListener {
            sedes.add(SedeItem("Sede ${sedes.size + 1}", "Guardias de apoyo", 1, 12, 1, "#16803C"))
            renderSedes()
            Toast.makeText(this, "Sede agregada", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderSedes() {
        val cont = findViewById<LinearLayout>(R.id.containerSedes)
        cont.removeAllViews()
        sedes.forEach { s ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(24, 24, 24, 24)
                background = GradientDrawable().apply { cornerRadius = 28f; setColor(Color.WHITE) }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 20 }
            }
            val bar = View(this).apply {
                background = GradientDrawable().apply { cornerRadius = 12f; setColor(Color.parseColor(s.colorHex)) }
                layoutParams = LinearLayout.LayoutParams(16, 110).apply { rightMargin = 24 }
            }
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(TextView(this).apply { text = s.nombre; textSize = 16f; setTextColor(Color.parseColor("#0F172A")); paint.isFakeBoldText = true })
            info.addView(TextView(this).apply { text = s.desc; textSize = 12f; setTextColor(Color.parseColor("#64748B")) })
            info.addView(TextView(this).apply { text = "${s.horas} h acumuladas · ${s.guardias} guardias"; textSize = 12f; setTextColor(Color.parseColor("#16803C")) })
            val label = if (s.turnos == 1) "turno" else "turnos"
            val countTv = TextView(this).apply {
                text = "${s.turnos}\n$label"; gravity = Gravity.CENTER; textSize = 13f; setTextColor(Color.parseColor("#0F172A")); paint.isFakeBoldText = true
            }
            card.addView(bar); card.addView(info); card.addView(countTv)
            cont.addView(card)
        }
    }

    private fun configurarMas() {
        findViewById<SwitchCompat>(R.id.switchAlarmas).setOnCheckedChangeListener { _, on ->
            Toast.makeText(this, if (on) "Alarmas inteligentes activadas" else "Alarmas pausadas", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnAplicarRotacion).setOnClickListener {
            val patron = listOf("M", "T", "G12", "L")
            for (d in 1..31) turnosPorDia[d] = patron[(d - 1) % patron.size]
            dibujarCalendario()
            Toast.makeText(this, "Rotación M → T → G12 → L aplicada al mes", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnCompartirLibres).setOnClickListener {
            val libres = (1..31).filter { turnosPorDia[it] == "L" || !turnosPorDia.containsKey(it) }
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Días libres", "Mis días libres: ${libres.joinToString(", ")}"))
            Toast.makeText(this, "Días libres copiados para compartir", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnRegistrarCambio).setOnClickListener {
            cambios.add(0, CambioItem("Nuevo compañero", "Guardia por coordinar · Pendiente", false))
            renderCambios()
        }
    }

    private fun renderCambios() {
        val cont = findViewById<LinearLayout>(R.id.containerCambios)
        cont.removeAllViews()
        cambios.forEach { c ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(24, 20, 24, 20)
                background = GradientDrawable().apply { cornerRadius = 28f; setColor(Color.WHITE) }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 16 }
            }
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val estado = if (c.resuelto) "Resuelto" else "Pendiente"
            info.addView(TextView(this).apply { text = "${c.nombre}  ·  $estado"; textSize = 14f; setTextColor(Color.parseColor("#0F172A")); paint.isFakeBoldText = true })
            info.addView(TextView(this).apply { text = c.detalle; textSize = 12f; setTextColor(Color.parseColor("#64748B")) })
            val btn = Button(this).apply {
                text = if (c.resuelto) "Reabrir" else "Resuelto"; textSize = 11f
                setOnClickListener { c.resuelto = !c.resuelto; renderCambios() }
            }
            card.addView(info); card.addView(btn)
            cont.addView(card)
        }
    }
}
