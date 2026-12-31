package com.via.guardias

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import com.google.android.material.button.MaterialButton
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private var turnoSeleccionado = "M"
    private var sedeSeleccionada = "Hospital Central"
    private val meses = listOf("Noviembre 2026", "Diciembre 2026", "Enero 2027")
    private var mesIndex = 1

    private val turnosPorDia = mutableMapOf(
        1 to "M / N",
        4 to "G12",
        5 to "L",
        7 to "N",
        8 to "L",
        10 to "M",
        11 to "T",
        14 to "G12",
        18 to "N",
        22 to "G24",
        26 to "M",
        28 to "L"
    )

    private data class SedeItem(
        var nombre: String,
        var desc: String,
        var turnos: Int,
        var horas: Int,
        var guardias: Int,
        var colorHex: String
    )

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

    private data class TimerItem(
        val nombre: String,
        val totalSec: Long,
        var remainSec: Long,
        var running: Boolean = false,
        var timer: CountDownTimer? = null
    )

    private val timers = mutableListOf(
        TimerItem("Control cama 4", 15 * 60L, 15 * 60L),
        TimerItem("Medicación", 30 * 60L, 30 * 60L),
        TimerItem("Pausa de agua", 120 * 60L, 120 * 60L)
    )

    private val pickHorarioImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            Toast.makeText(
                this,
                "Imagen cargada. Toca cualquier día para ajustar sus horas y sede.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(this, "No se seleccionó ninguna imagen", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        cargarDatosPersistentes()

        configurarPestanas()
        configurarBotonesSedeRitmo()
        configurarBotonesTurno()
        configurarCalendarioControles()
        configurarEnGuardia()
        configurarSedes()
        configurarMas()

        dibujarCalendario()
        actualizarMetricas()
        renderTimers()
        renderPase()
        renderSedes()
        renderCambios()
    }

    private fun cargarDatosPersistentes() {
        sedeSeleccionada = ViaStorage.loadSedeActiva(this)

        ViaStorage.loadTurnos(this)?.let {
            turnosPorDia.clear()
            turnosPorDia.putAll(it)
        }

        ViaStorage.loadSedes(this)?.let { arr ->
            sedes.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                sedes.add(
                    SedeItem(
                        o.optString("nombre"),
                        o.optString("desc"),
                        o.optInt("turnos"),
                        o.optInt("horas"),
                        o.optInt("guardias"),
                        o.optString("colorHex", "#16803C")
                    )
                )
            }
        }

        ViaStorage.loadPase(this)?.let { arr ->
            paseItems.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                paseItems.add(PaseItem(o.optString("texto"), o.optBoolean("hecho")))
            }
        }

        ViaStorage.loadCambios(this)?.let { arr ->
            cambios.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                cambios.add(CambioItem(o.optString("nombre"), o.optString("detalle"), o.optBoolean("resuelto")))
            }
        }

        ViaStorage.loadTimers(this)?.let { arr ->
            timers.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val tot = o.optLong("totalSec", 900L)
                timers.add(TimerItem(o.optString("nombre"), tot, tot))
            }
        }
    }

    private fun guardarSedes() {
        val arr = JSONArray()
        sedes.forEach {
            arr.put(JSONObject().apply {
                put("nombre", it.nombre); put("desc", it.desc)
                put("turnos", it.turnos); put("horas", it.horas)
                put("guardias", it.guardias); put("colorHex", it.colorHex)
            })
        }
        ViaStorage.saveSedes(this, arr)
    }

    private fun guardarPase() {
        val arr = JSONArray()
        paseItems.forEach {
            arr.put(JSONObject().apply { put("texto", it.texto); put("hecho", it.hecho) })
        }
        ViaStorage.savePase(this, arr)
    }

    private fun guardarCambios() {
        val arr = JSONArray()
        cambios.forEach {
            arr.put(JSONObject().apply {
                put("nombre", it.nombre); put("detalle", it.detalle); put("resuelto", it.resuelto)
            })
        }
        ViaStorage.saveCambios(this, arr)
    }

    private fun guardarTimers() {
        val arr = JSONArray()
        timers.forEach {
            arr.put(JSONObject().apply { put("nombre", it.nombre); put("totalSec", it.totalSec) })
        }
        ViaStorage.saveTimers(this, arr)
    }

    // Detecta cruce SOLO si se repiten exactamente el mismo turno (ej. M y M) o dos G24,
    // permitiendo Mañana (M) en un lugar y Noche (N) en otro sin falsa alerta de cruce.
    private fun hayCruceReal(valorDia: String): Boolean {
        val partes = valorDia.split("/").map { it.trim().uppercase() }.filter { it.isNotEmpty() && it != "L" }
        if (partes.size < 2) return false
        return partes.size != partes.toSet().size || partes.count { it == "G24" } > 1
    }

    private fun actualizarMetricas() {
        var totalHoras = 0
        var totalTurnos = 0
        var totalGuardias = 0
        var diasConTurno = 0

        turnosPorDia.values.forEach { valor ->
            val partes = valor.split("/").map { it.trim() }.filter { it.isNotEmpty() && it != "L" }
            if (partes.isNotEmpty()) diasConTurno++
            partes.forEach { t ->
                totalTurnos++
                when (t) {
                    "M", "T" -> totalHoras += 6
                    "N", "G12" -> { totalHoras += 12; totalGuardias++ }
                    "G24" -> { totalHoras += 24; totalGuardias++ }
                    else -> totalHoras += 6
                }
            }
        }

        val diasLibres = (31 - diasConTurno).coerceAtLeast(0)
        val energia = (100 - (totalGuardias * 5) - (if (diasConTurno > 15) 10 else 0)).coerceIn(20, 100)

        findViewById<TextView?>(R.id.tvTotalHoras)?.text = "$totalHoras h\nHoras"
        findViewById<TextView?>(R.id.tvTotalTurnos)?.text = "$totalTurnos\nTurnos"
        findViewById<TextView?>(R.id.tvTotalGuardias)?.text = "$totalGuardias\nGuardias"
        findViewById<TextView?>(R.id.tvDiasTurno)?.text = "Días con turno: $diasConTurno días"
        findViewById<TextView?>(R.id.tvDiasLibres)?.text = "Días libres reales: $diasLibres días"
        findViewById<TextView?>(R.id.tvEnergiaPct)?.text = "$energia%"
        findViewById<ProgressBar?>(R.id.pbEnergia)?.progress = energia
        findViewById<ProgressBar?>(R.id.pbDiasTurno)?.progress = diasConTurno
        findViewById<ProgressBar?>(R.id.pbDiasLibres)?.progress = diasLibres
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
                    TextViewCompat.setCompoundDrawableTintList(t, ColorStateList.valueOf(muted))
                }
                sec.visibility = View.VISIBLE
                tab.setBackgroundColor(Color.parseColor("#E8F5EC"))
                tab.setTextColor(primary)
                TextViewCompat.setCompoundDrawableTintList(tab, ColorStateList.valueOf(primary))
            }
        }
    }

    private fun configurarBotonesSedeRitmo() {
        val b1 = findViewById<MaterialButton>(R.id.btnSede1)
        val b2 = findViewById<MaterialButton>(R.id.btnSede2)
        val b3 = findViewById<MaterialButton>(R.id.btnSede3)
        val botones = listOf(b1 to "Hospital Central", b2 to "Clínica Norte", b3 to "Posta Sur")

        fun actualizarEstilo(nombreActivo: String) {
            botones.forEach { (btn, nombre) ->
                if (nombre == nombreActivo) {
                    btn.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#16803C"))
                    btn.setTextColor(Color.WHITE)
                } else {
                    btn.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E2E8F0"))
                    btn.setTextColor(Color.parseColor("#0F172A"))
                }
            }
        }

        actualizarEstilo(sedeSeleccionada)
        botones.forEach { (btn, nombre) ->
            btn.setOnClickListener {
                sedeSeleccionada = nombre
                ViaStorage.saveSedeActiva(this, nombre)
                actualizarEstilo(nombre)
                Toast.makeText(this, "Sede activa: $nombre", Toast.LENGTH_SHORT).show()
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

    // Ventana interactiva al tocar cualquier fecha del calendario
    private fun mostrarDialogoDia(dia: Int) {
        val actual = turnosPorDia[dia] ?: ""
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 24, 44, 12)
        }

        val tvActual = TextView(this).apply {
            text = if (actual.isEmpty()) "Sin turnos registrados" else "Turnos actuales: $actual"
            textSize = 14f
            setTextColor(Color.parseColor("#16803C"))
            paint.isFakeBoldText = true
            setPadding(0, 0, 0, 16)
        }
        layout.addView(tvActual)

        val lblSede = TextView(this).apply {
            text = "Sede:"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
        }
        layout.addView(lblSede)

        val sedeNames = sedes.map { it.nombre }.ifEmpty { listOf("Hospital Central") }
        val spSede = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, sedeNames)
            val idx = sedeNames.indexOf(sedeSeleccionada)
            if (idx >= 0) setSelection(idx)
        }
        layout.addView(spSede)

        val lblTipo = TextView(this).apply {
            text = "Horario / Tipo de turno:"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 16, 0, 4)
        }
        layout.addView(lblTipo)

        val opciones = listOf(
            "M (Mañana · 07:00 - 13:00)" to "M",
            "T (Tarde · 13:00 - 19:00)" to "T",
            "N (Noche · 19:00 - 07:00)" to "N",
            "G12 (Guardia 12h)" to "G12",
            "G24 (Guardia 24h)" to "G24",
            "L (Día Libre)" to "L"
        )
        val spTipo = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, opciones.map { it.first })
        }
        layout.addView(spTipo)

        val etHorasCustom = EditText(this).apply {
            hint = "O escribe horario personalizado (Ej: 08:00 - 14:00)"
            textSize = 13f
        }
        layout.addView(etHorasCustom)

        AlertDialog.Builder(this)
            .setTitle("Día $dia · ${meses[mesIndex]}")
            .setView(layout)
            .setPositiveButton("Agregar / Guardar") { _, _ ->
                val custom = etHorasCustom.text.toString().trim()
                val codigo = if (custom.isNotEmpty()) custom else opciones[spTipo.selectedItemPosition].second
                val sedeElegida = spSede.selectedItem?.toString() ?: sedeSeleccionada

                if (codigo == "L") {
                    turnosPorDia[dia] = "L"
                } else {
                    val prev = turnosPorDia[dia].orEmpty()
                    turnosPorDia[dia] = when {
                        prev.isEmpty() || prev == "L" -> codigo
                        prev.split("/").map { it.trim() }.contains(codigo) -> prev
                        else -> "$prev / $codigo"
                    }
                }
                ViaStorage.saveTurnos(this, turnosPorDia)
                dibujarCalendario()
                actualizarMetricas()
                Toast.makeText(this, "Guardado día $dia: $codigo ($sedeElegida)", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Borrar día") { _, _ ->
                turnosPorDia.remove(dia)
                ViaStorage.saveTurnos(this, turnosPorDia)
                dibujarCalendario()
                actualizarMetricas()
                Toast.makeText(this, "Día $dia borrado", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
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
            val cruceReal = hayCruceReal(turno)
            val bg = GradientDrawable().apply {
                cornerRadius = 14f
                setColor(when {
                    cruceReal -> Color.parseColor("#FFF1F2")
                    turno.contains("G") -> Color.parseColor("#E8F5EC")
                    turno.contains("N") -> Color.parseColor("#FFF7ED")
                    turno == "L" -> Color.parseColor("#ECFCCB")
                    turno.isNotEmpty() -> Color.parseColor("#F1F5F9")
                    else -> Color.parseColor("#F8FAFC")
                })
                if (cruceReal) setStroke(3, Color.parseColor("#EF4444"))
            }
            grid.addView(TextView(this).apply {
                text = if (turno.isEmpty()) "$dia" else "$dia\n$turno"
                gravity = Gravity.CENTER; textSize = 11f
                setTextColor(if (cruceReal) Color.parseColor("#DC2626") else Color.parseColor("#0F172A"))
                background = bg; setPadding(2, 10, 2, 10)
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f); setMargins(3, 3, 3, 3)
                }
                setOnClickListener {
                    mostrarDialogoDia(dia)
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
            guardarTimers()
            renderTimers()
        }
        findViewById<View>(R.id.btnAddPase).setOnClickListener {
            val input = findViewById<EditText>(R.id.etPaseInput)
            val txt = input.text.toString().trim()
            if (txt.isNotEmpty()) {
                paseItems.add(PaseItem(txt, false))
                input.setText("")
                guardarPase()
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
        timers.forEachIndexed { idx, item ->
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
                setPadding(16, 4, 16, 4)
                setOnClickListener {
                    if (item.running) {
                        item.timer?.cancel(); item.timer = null; item.running = false; text = "Iniciar"
                    } else {
                        if (item.remainSec <= 0L) item.remainSec = item.totalSec
                        item.running = true; text = "Pausar"
                        item.timer = object : CountDownTimer(item.remainSec * 1000, 1000) {
                            override fun onTick(ms: Long) {
                                item.remainSec = ms / 1000
                                tvInfo.text = "${item.nombre}\n${fmtSec(item.remainSec)}"
                            }
                            override fun onFinish() {
                                item.running = false; item.remainSec = 0L; item.timer = null
                                tvInfo.text = "${item.nombre}\n00:00"; text = "Iniciar"
                                Toast.makeText(this@MainActivity, "¡Listo: ${item.nombre}!", Toast.LENGTH_LONG).show()
                            }
                        }.start()
                    }
                }
            }
            val btnReset = TextView(this).apply {
                text = " ↺ "; textSize = 18f; setTextColor(Color.parseColor("#16803C")); setPadding(14, 8, 10, 8)
                setOnClickListener {
                    item.timer?.cancel(); item.timer = null; item.running = false; item.remainSec = item.totalSec
                    renderTimers()
                }
            }
            val btnDelete = TextView(this).apply {
                text = " ✕ "; textSize = 16f; setTextColor(Color.parseColor("#EF4444")); setPadding(10, 8, 10, 8)
                setOnClickListener {
                    item.timer?.cancel(); item.timer = null
                    if (idx < timers.size) timers.removeAt(idx)
                    guardarTimers()
                    renderTimers()
                    Toast.makeText(this@MainActivity, "Temporizador eliminado", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(tvInfo); row.addView(btnToggle); row.addView(btnReset); row.addView(btnDelete)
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
                setOnCheckedChangeListener { _, checked ->
                    item.hecho = checked
                    guardarPase()
                    renderPase()
                }
            }
            val btnDel = TextView(this).apply {
                text = " ✕ "; textSize = 15f; setTextColor(Color.parseColor("#94A3B8")); setPadding(16, 8, 16, 8)
                setOnClickListener {
                    paseItems.removeAt(idx)
                    guardarPase()
                    renderPase()
                }
            }
            row.addView(cb); row.addView(btnDel)
            cont.addView(row)
        }
    }

    private fun configurarSedes() {
        findViewById<View>(R.id.btnNuevaSede).setOnClickListener {
            val layout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10)
            }
            val etNombre = EditText(this).apply { hint = "Nombre de la sede (Ej: Clínica Sur)" }
            val etDesc = EditText(this).apply { hint = "Turnos (Ej: Mañana y Noche)" }
            layout.addView(etNombre); layout.addView(etDesc)

            AlertDialog.Builder(this)
                .setTitle("Nueva sede")
                .setView(layout)
                .setPositiveButton("Agregar") { _, _ ->
                    val nombre = etNombre.text.toString().trim().ifEmpty { "Sede ${sedes.size + 1}" }
                    val desc = etDesc.text.toString().trim().ifEmpty { "Guardias y turnos" }
                    val colors = listOf("#16803C", "#FB923C", "#A3E635", "#0EA5E9")
                    sedes.add(SedeItem(nombre, desc, 0, 0, 0, colors[sedes.size % colors.size]))
                    guardarSedes()
                    renderSedes()
                    Toast.makeText(this, "Sede agregada: $nombre", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun renderSedes() {
        val cont = findViewById<LinearLayout>(R.id.containerSedes)
        cont.removeAllViews()
        sedes.forEachIndexed { idx, s ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(24, 24, 24, 24)
                background = GradientDrawable().apply { cornerRadius = 28f; setColor(Color.WHITE) }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 20 }
            }
            val bar = View(this).apply {
                background = GradientDrawable().apply { cornerRadius = 12f; setColor(Color.parseColor(s.colorHex)) }
                layoutParams = LinearLayout.LayoutParams(16, 110).apply { rightMargin = 20 }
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
                text = "${s.turnos}\n$label"; gravity = Gravity.CENTER; textSize = 13f
                setTextColor(Color.parseColor("#0F172A")); paint.isFakeBoldText = true; setPadding(12, 0, 12, 0)
            }
            val btnResetSede = TextView(this).apply {
                text = "↺"; textSize = 18f; setTextColor(Color.parseColor("#16803C")); setPadding(10, 8, 10, 8)
                setOnClickListener {
                    s.turnos = 0; s.horas = 0; s.guardias = 0
                    guardarSedes()
                    renderSedes()
                    Toast.makeText(this@MainActivity, "${s.nombre} reiniciada a 0", Toast.LENGTH_SHORT).show()
                }
            }
            val btnDeleteSede = TextView(this).apply {
                text = "✕"; textSize = 16f; setTextColor(Color.parseColor("#EF4444")); setPadding(10, 8, 10, 8)
                setOnClickListener {
                    if (idx < sedes.size) sedes.removeAt(idx)
                    guardarSedes()
                    renderSedes()
                    Toast.makeText(this@MainActivity, "Sede eliminada", Toast.LENGTH_SHORT).show()
                }
            }
            card.addView(bar); card.addView(info); card.addView(countTv); card.addView(btnResetSede); card.addView(btnDeleteSede)
            cont.addView(card)
        }
    }

    private fun configurarMas() {
        findViewById<View>(R.id.btnEscanearHorario).setOnClickListener {
            pickHorarioImage.launch("image/*")
        }
        val sw = findViewById<SwitchCompat>(R.id.switchAlarmas)
        sw.isChecked = ViaStorage.loadAlarmas(this)
        sw.setOnCheckedChangeListener { _, on ->
            ViaStorage.saveAlarmas(this, on)
            Toast.makeText(this, if (on) "Alarmas inteligentes activadas" else "Alarmas pausadas", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnAplicarRotacion).setOnClickListener {
            val patron = listOf("M", "T", "G12", "L")
            for (d in 1..31) turnosPorDia[d] = patron[(d - 1) % patron.size]
            ViaStorage.saveTurnos(this, turnosPorDia)
            dibujarCalendario()
            actualizarMetricas()
            Toast.makeText(this, "Rotación M → T → G12 → L aplicada al mes", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnCompartirLibres).setOnClickListener {
            val libres = (1..31).filter { turnosPorDia[it] == "L" || !turnosPorDia.containsKey(it) }
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Días libres", "Mis días libres: ${libres.joinToString(", ")}"))
            Toast.makeText(this, "Días libres copiados para compartir", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnRegistrarCambio).setOnClickListener {
            val layout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10)
            }
            val etNombre = EditText(this).apply { hint = "Nombre del compañero" }
            val etDetalle = EditText(this).apply { hint = "Detalle (Ej: Noche UCI · Le debo 1 turno)" }
            layout.addView(etNombre); layout.addView(etDetalle)

            AlertDialog.Builder(this)
                .setTitle("Registrar cambio de guardia")
                .setView(layout)
                .setPositiveButton("Guardar") { _, _ ->
                    val n = etNombre.text.toString().trim().ifEmpty { "Nuevo compañero" }
                    val d = etDetalle.text.toString().trim().ifEmpty { "Guardia por coordinar · Pendiente" }
                    cambios.add(0, CambioItem(n, d, false))
                    guardarCambios()
                    renderCambios()
                }
                .setNegativeButton("Cancelar", null)
                .show()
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
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 16 }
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
                setOnClickListener {
                    c.resuelto = !c.resuelto
                    guardarCambios()
                    renderCambios()
                }
            }
            card.addView(info); card.addView(btn)
            cont.addView(card)
        }
    }
}
