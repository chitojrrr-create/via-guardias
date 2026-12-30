package com.via.guardias

import android.app.AlertDialog
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var db: ViaDatabase
    private lateinit var tvMonthTitle: TextView
    private lateinit var tvSummaryTop: TextView
    private lateinit var tvConflictAlert: TextView
    private lateinit var tvSitesBreakdown: TextView
    private lateinit var calendarGrid: LinearLayout

    private var currentCal: Calendar = Calendar.getInstance()
    private val monthNames = arrayOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    )

    private val pickRoleLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scanRoleImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = ViaDatabase(this)
        tvMonthTitle = findViewById(R.id.tvMonthTitle)
        tvSummaryTop = findViewById(R.id.tvSummaryTop)
        tvConflictAlert = findViewById(R.id.tvConflictAlert)
        tvSitesBreakdown = findViewById(R.id.tvSitesBreakdown)
        calendarGrid = findViewById(R.id.calendarGrid)

        findViewById<Button>(R.id.btnPrevMonth).setOnClickListener {
            currentCal.add(Calendar.MONTH, -1)
            renderMonth()
        }
        findViewById<Button>(R.id.btnNextMonth).setOnClickListener {
            currentCal.add(Calendar.MONTH, 1)
            renderMonth()
        }
        findViewById<Button>(R.id.btnScanRole).setOnClickListener {
            pickRoleLauncher.launch("image/*")
        }
        findViewById<Button>(R.id.btnExportImage).setOnClickListener {
            val (title, lines) = buildExportData()
            ExportHelper.shareMonthAsImage(this, title, lines)
        }
        findViewById<Button>(R.id.btnExportPdf).setOnClickListener {
            val (title, lines) = buildExportData()
            ExportHelper.shareMonthAsPdf(this, title, lines)
        }
        findViewById<Button>(R.id.btnManageSites).setOnClickListener { showAddSiteDialog() }
        findViewById<Button>(R.id.btnRotation).setOnClickListener { showRotationDialog() }
        findViewById<Button>(R.id.btnSwaps).setOnClickListener { showSwapsDialog() }

        renderMonth()
    }

    private fun yearMonthPrefix(): String {
        val y = currentCal.get(Calendar.YEAR)
        val m = currentCal.get(Calendar.MONTH) + 1
        return String.format("%04d-%02d", y, m)
    }

    private fun renderMonth() {
        val y = currentCal.get(Calendar.YEAR)
        val m = currentCal.get(Calendar.MONTH)
        tvMonthTitle.text = "${monthNames[m]} $y"

        val prefix = yearMonthPrefix()
        val sites = db.getSites().associateBy { it.id }
        val shifts = db.getShiftsForMonth(prefix)
        val byDay = shifts.groupBy { it.dateKey }

        var totalHours = 0.0
        var totalGuards = 0
        var totalMoney = 0.0
        val conflicts = mutableListOf<String>()

        for ((dayKey, list) in byDay) {
            val active = list.filter { it.code != "L" }
            for (s in active) {
                totalHours += s.hours
                if (s.code in setOf("N", "G12", "G24")) totalGuards++
                val site = sites[s.siteId]
                if (site != null) {
                    totalMoney += when (site.rateType) {
                        "HORA" -> s.hours * site.rateAmount
                        else -> site.rateAmount
                    }
                }
            }
            if (active.size >= 2) {
                val sorted = active.sortedBy { it.startHour }
                if (sorted[0].endHour > sorted[1].startHour) {
                    conflicts.add(dayKey.takeLast(2))
                }
            }
        }

        tvSummaryTop.text = String.format("%.0f h · %d guardias · S/ %.2f", totalHours, totalGuards, totalMoney)
        if (conflicts.isEmpty()) {
            tvConflictAlert.text = "Sin cruces de horario este mes."
            tvConflictAlert.setTextColor(Color.parseColor("#9CB3A5"))
        } else {
            tvConflictAlert.text = "Tienes guardias cruzadas en los días: ${conflicts.joinToString(", ")}. ¿Cuál ajustamos?"
            tvConflictAlert.setTextColor(Color.parseColor("#E76F51"))
        }

        // Breakdown by site
        val sb = StringBuilder("Resumen por sede:
")
        for (site in sites.values) {
            val sList = shifts.filter { it.siteId == site.id && it.code != "L" }
            val hrs = sList.sumOf { it.hours }
            val pay = sList.sumOf { if (site.rateType == "HORA") it.hours * site.rateAmount else site.rateAmount }
            sb.append("• ${site.name}: ${sList.size} turnos (${hrs.toInt()} h) — S/ %.2f
".format(pay))
        }
        tvSitesBreakdown.text = sb.toString().trim()

        // Calendar grid
        calendarGrid.removeAllViews()
        val daysHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("L", "M", "X", "J", "V", "S", "D").forEach { d ->
            daysHeader.addView(TextView(this).apply {
                text = d
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#9CB3A5"))
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        calendarGrid.addView(daysHeader)

        val temp = currentCal.clone() as Calendar
        temp.set(Calendar.DAY_OF_MONTH, 1)
        val firstDow = ((temp.get(Calendar.DAY_OF_WEEK) + 5) % 7) // Monday = 0
        val maxDays = temp.getActualMaximum(Calendar.DAY_OF_MONTH)

        var row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0 until firstDow) {
            row.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 120, 1f)
            })
        }
        var col = firstDow
        for (day in 1..maxDays) {
            val dateKey = String.format("%s-%02d", prefix, day)
            val dayShifts = byDay[dateKey].orEmpty()
            val label = dayShifts.joinToString("
") { it.code }.ifEmpty { "·" }
            val hasConflict = day.toString().padStart(2, '0') in conflicts

            val cell = TextView(this).apply {
                text = "$day
$label"
                gravity = Gravity.CENTER
                textSize = 11f
                setTextColor(if (hasConflict) Color.parseColor("#E76F51") else if (dayShifts.any { it.code == "L" }) Color.parseColor("#B8F26C") else Color.WHITE)
                setBackgroundColor(if (hasConflict) Color.parseColor("#3B1C16") else if (dayShifts.isNotEmpty()) Color.parseColor("#123420") else Color.parseColor("#0D2818"))
                layoutParams = LinearLayout.LayoutParams(0, 124, 1f).apply { setMargins(2, 2, 2, 2) }
                setOnClickListener { showAddShiftDialog(dateKey) }
            }
            row.addView(cell)
            col++
            if (col == 7) {
                calendarGrid.addView(row)
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                col = 0
            }
        }
        if (col > 0) {
            while (col < 7) {
                row.addView(TextView(this).apply { layoutParams = LinearLayout.LayoutParams(0, 124, 1f) })
                col++
            }
            calendarGrid.addView(row)
        }
    }

    private fun showAddShiftDialog(dateKey: String) {
        val sites = db.getSites()
        val siteNames = sites.map { it.name }.toTypedArray()
        val codes = arrayOf("M", "T", "N", "G12", "G24", "R", "L")

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val spSite = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, siteNames)
        }
        val spCode = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, codes)
        }
        layout.addView(TextView(this).apply { text = "Sede:" })
        layout.addView(spSite)
        layout.addView(TextView(this).apply { text = "Turno (M, T, N, G12, G24, R, L):" })
        layout.addView(spCode)

        AlertDialog.Builder(this)
            .setTitle("Día $dateKey")
            .setView(layout)
            .setPositiveButton("Agregar") { _, _ ->
                db.addShift(dateKey, sites[spSite.selectedItemPosition].id, codes[spCode.selectedItemPosition])
                renderMonth()
            }
            .setNeutralButton("Limpiar día") { _, _ ->
                db.clearShiftsForDay(dateKey)
                renderMonth()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showAddSiteDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val etName = EditText(this).apply { hint = "Ej: Posta Norte / Consultorio" }
        val etRate = EditText(this).apply { hint = "Tarifa en S/ (ej. 180)" }
        val types = arrayOf("GUARDIA", "TURNO", "HORA")
        val spType = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, types)
        }
        layout.addView(etName)
        layout.addView(spType)
        layout.addView(etRate)

        AlertDialog.Builder(this)
            .setTitle("Nueva Sede")
            .setView(layout)
            .setPositiveButton("Guardar") { _, _ ->
                val name = etName.text.toString().trim()
                val rate = etRate.text.toString().toDoubleOrNull() ?: 0.0
                if (name.isNotEmpty()) {
                    db.addSite(name, "#16803C", types[spType.selectedItemPosition], rate)
                    renderMonth()
                }
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun showRotationDialog() {
        val sites = db.getSites()
        if (sites.isEmpty()) return
        val pattern = arrayOf("M", "T", "G12", "L")
        AlertDialog.Builder(this)
            .setTitle("Rotación rápida")
            .setMessage("Se aplicará el patrón M → T → G12 → L en todo el mes para ${sites[0].name}.")
            .setPositiveButton("Aplicar") { _, _ ->
                val prefix = yearMonthPrefix()
                val maxDays = currentCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                for (d in 1..maxDays) {
                    val key = String.format("%s-%02d", prefix, d)
                    db.addShift(key, sites[0].id, pattern[(d - 1) % pattern.size])
                }
                renderMonth()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showSwapsDialog() {
        val swaps = db.getSwaps()
        val msg = if (swaps.isEmpty()) "No tienes cambios registrados."
        else swaps.joinToString("
") { "• ${it.dateKey} — ${it.colleague}: ${it.note}" }

        AlertDialog.Builder(this)
            .setTitle("Cambios de Guardia")
            .setMessage(msg)
            .setPositiveButton("Registrar cambio") { _, _ ->
                val layout = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(40, 20, 40, 10)
                }
                val etCol = EditText(this).apply { hint = "Colega (ej. Ana)" }
                val etNote = EditText(this).apply { hint = "Ej. Me cubrió noche, le debo 1" }
                layout.addView(etCol)
                layout.addView(etNote)
                AlertDialog.Builder(this)
                    .setTitle("Nuevo cambio")
                    .setView(layout)
                    .setPositiveButton("Guardar") { _, _ ->
                        db.addSwap(yearMonthPrefix() + "-01", etCol.text.toString(), etNote.text.toString())
                    }
                    .show()
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun scanRoleImage(uri: Uri) {
        try {
            val image = InputImage.fromFilePath(this, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val raw = visionText.text
                    val foundCodes = Regex("\b(G24|G12|M|T|N|R|L)\b").findAll(raw.uppercase()).map { it.value }.toList()
                    if (foundCodes.isEmpty()) {
                        Toast.makeText(this, "No se detectaron códigos (M, T, N, G12, G24, L).", Toast.LENGTH_LONG).show()
                        return@addOnSuccessListener
                    }
                    val sites = db.getSites()
                    AlertDialog.Builder(this)
                        .setTitle("Turnos detectados (${foundCodes.size})")
                    .setMessage("Se importarán al inicio del mes en ${sites[0].name}:\n${foundCodes.take(15).joinToString(", ")}")   
${foundCodes.take(15).joinToString(", ")}")
                        .setPositiveButton("Importar") { _, _ ->
                            val prefix = yearMonthPrefix()
                            val maxDays = currentCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                            foundCodes.take(maxDays).forEachIndexed { idx, code ->
                                db.addShift(String.format("%s-%02d", prefix, idx + 1), sites[0].id, code)
                            }
                            renderMonth()
                        }
                        .setNegativeButton("Cancelar", null)
                        .show()
                }
                .addOnFailureListener {
                    Toast.makeText(this, "No se pudo leer la imagen: ${it.message}", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            Toast.makeText(this, "Error abriendo imagen", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildExportData(): Pair<String, List<String>> {
        val title = tvMonthTitle.text.toString()
        val prefix = yearMonthPrefix()
        val sites = db.getSites().associateBy { it.id }
        val shifts = db.getShiftsForMonth(prefix)
        val lines = mutableListOf(tvSummaryTop.text.toString(), "")
        shifts.groupBy { it.dateKey }.toSortedMap().forEach { (date, list) ->
            val desc = list.joinToString(" + ") { "${it.code} (${sites[it.siteId]?.name ?: "Sede"})" }
            lines.add("$date : $desc")
        }
        return title to lines
    }
}
