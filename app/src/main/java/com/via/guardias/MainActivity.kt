package com.via.guardias

import android.animation.ObjectAnimator
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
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
    private lateinit var tvTodayStatus: TextView
    private lateinit var tvSummaryStats: TextView
    private lateinit var tvRestAlert: TextView
    private lateinit var tvActiveSite: TextView
    private lateinit var tvBrushInfo: TextView
    private lateinit var progressBalance: ProgressBar
    private lateinit var calendarGrid: LinearLayout
    private lateinit var brushContainer: LinearLayout
    private lateinit var tvSitesList: TextView
    private lateinit var tvSwapsList: TextView
    private lateinit var tvTimerDisplay: TextView
    private lateinit var etHandoff: EditText

    private lateinit var tabRitmo: View
    private lateinit var tabGuardia: View
    private lateinit var tabSedes: View
    private lateinit var tabMas: View

    private lateinit var navRitmo: Button
    private lateinit var navGuardia: Button
    private lateinit var navSedes: Button
    private lateinit var navMas: Button

    private var currentCal: Calendar = Calendar.getInstance()
    private val monthNames = arrayOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    )
    private var selectedBrush = "M"
    private var activeSiteId: Long = -1L
    private var countDownTimer: CountDownTimer? = null

    private val pickRoleLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scanRoleImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = ViaDatabase(this)
        tvMonthTitle = findViewById(R.id.tvMonthTitle)
        tvTodayStatus = findViewById(R.id.tvTodayStatus)
        tvSummaryStats = findViewById(R.id.tvSummaryStats)
        tvRestAlert = findViewById(R.id.tvRestAlert)
        tvActiveSite = findViewById(R.id.tvActiveSite)
        tvBrushInfo = findViewById(R.id.tvBrushInfo)
        progressBalance = findViewById(R.id.progressBalance)
        calendarGrid = findViewById(R.id.calendarGrid)
        brushContainer = findViewById(R.id.brushContainer)
        tvSitesList = findViewById(R.id.tvSitesList)
        tvSwapsList = findViewById(R.id.tvSwapsList)
        tvTimerDisplay = findViewById(R.id.tvTimerDisplay)
        etHandoff = findViewById(R.id.etHandoff)

        tabRitmo = findViewById(R.id.tabRitmo)
        tabGuardia = findViewById(R.id.tabGuardia)
        tabSedes = findViewById(R.id.tabSedes)
        tabMas = findViewById(R.id.tabMas)

        navRitmo = findViewById(R.id.navRitmo)
        navGuardia = findViewById(R.id.navGuardia)
        navSedes = findViewById(R.id.navSedes)
        navMas = findViewById(R.id.navMas)

        activeSiteId = db.getSites().firstOrNull()?.id ?: -1L
        updateActiveSiteLabel()

        tvActiveSite.setOnClickListener { showPickActiveSiteDialog() }

        navRitmo.setOnClickListener { switchTab(0) }
        navGuardia.setOnClickListener { switchTab(1) }
        navSedes.setOnClickListener { switchTab(2) }
        navMas.setOnClickListener { switchTab(3) }

        findViewById<Button>(R.id.btnPrevMonth).setOnClickListener {
            vibrateShort()
            currentCal.add(Calendar.MONTH, -1)
            renderMonth()
        }
        findViewById<Button>(R.id.btnNextMonth).setOnClickListener {
            vibrateShort()
            currentCal.add(Calendar.MONTH, 1)
            renderMonth()
        }

        findViewById<Button>(R.id.btnTimer15).setOnClickListener {
            vibrateShort()
            startTimer(15 * 60_000L)
        }
        findViewById<Button>(R.id.btnTimer30).setOnClickListener {
            vibrateShort()
            startTimer(30 * 60_000L)
        }
        findViewById<Button>(R.id.btnTimerStop).setOnClickListener {
            countDownTimer?.cancel()
            tvTimerDisplay.text = "00:00"
        }

        findViewById<Button>(R.id.btnShareHandoff).setOnClickListener {
            val txt = etHandoff.text.toString().trim()
            if (txt.isEmpty()) {
                Toast.makeText(this, "Escribe primero tus pendientes de guardia", Toast.LENGTH_SHORT).show()
            } else {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "Pase de guardia (Vía):\n$txt")
                }
                startActivity(Intent.createChooser(intent, "Enviar pase de guardia"))
            }
        }

        findViewById<Button>(R.id.btnAddSite).setOnClickListener { showAddSiteDialog() }
        findViewById<Button>(R.id.btnAddSwap).setOnClickListener { showAddSwapDialog() }

        findViewById<Button>(R.id.btnShareFreeDays).setOnClickListener { shareFreeDaysOnly() }
        findViewById<Button>(R.id.btnScanRole).setOnClickListener { pickRoleLauncher.launch("image/*") }
        findViewById<Button>(R.id.btnExportImage).setOnClickListener {
            val (t, lines) = buildExportData()
            ExportHelper.shareMonthAsImage(this, t, lines)
        }
        findViewById<Button>(R.id.btnExportPdf).setOnClickListener {
            val (t, lines) = buildExportData()
            ExportHelper.shareMonthAsPdf(this, t, lines)
        }
        findViewById<Button>(R.id.btnScheduleAlarm).setOnClickListener { showAlarmDialog() }
        findViewById<Button>(R.id.btnRotation).setOnClickListener { applyQuickRotation() }

        buildBrushBar()
        renderMonth()
    }

    private fun vibrateShort() {
        try {
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(25L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(25L)
            }
        } catch (_: Exception) {
        }
    }

    private fun playFinishAlert() {
        try {
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(500L)
            }
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(applicationContext, uri)?.play()
        } catch (_: Exception) {
        }
    }

    private fun switchTab(idx: Int) {
        val tabs = listOf(tabRitmo, tabGuardia, tabSedes, tabMas)
        tabs.forEachIndexed { i, v ->
            if (i == idx) {
                v.alpha = 0f
                v.visibility = View.VISIBLE
                v.animate().alpha(1f).setDuration(180L).start()
            } else {
                v.visibility = View.GONE
            }
        }

        val buttons = listOf(navRitmo, navGuardia, navSedes, navMas)
        buttons.forEachIndexed { i, b ->
            if (i == idx) {
                b.setBackgroundColor(Color.parseColor("#EDF2EE"))
                b.setTextColor(Color.parseColor("#16803C"))
            } else {
                b.setBackgroundColor(Color.WHITE)
                b.setTextColor(Color.parseColor("#52635A"))
            }
        }
    }

    private fun updateActiveSiteLabel() {
        val sites = db.getSites()
        val current = sites.firstOrNull { it.id == activeSiteId } ?: sites.firstOrNull()
        if (current != null) {
            activeSiteId = current.id
            tvActiveSite.text = "Sede activa: ${current.name} (toca para cambiar)"
        } else {
            tvActiveSite.text = "Sin sedes registradas"
        }
    }

    private fun showPickActiveSiteDialog() {
        val sites = db.getSites()
        if (sites.isEmpty()) return
        val names = sites.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Elige la sede para pintar turnos")
            .setItems(names) { _, which ->
                activeSiteId = sites[which].id
                updateActiveSiteLabel()
                vibrateShort()
            }
            .show()
    }

    private fun buildBrushBar() {
        brushContainer.removeAllViews()
        val codes = listOf("M", "T", "N", "G12", "G24", "R", "L", "BORRAR")
        codes.forEach { code ->
            val btn = Button(this).apply {
                text = code
                textSize = 11f
                setPadding(18, 4, 18, 4)
                val isSel = selectedBrush == code
                setBackgroundColor(if (isSel) Color.parseColor("#16803C") else Color.parseColor("#EDF2EE"))
                setTextColor(if (isSel) Color.WHITE else Color.parseColor("#08130D"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, 90
                ).apply { setMargins(0, 0, 10, 0) }
                setOnClickListener {
                    vibrateShort()
                    selectedBrush = code
                    tvBrushInfo.text = "Pincel activo: $code · Toca un día para pintarlo"
                    buildBrushBar()
                }
            }
            brushContainer.addView(btn)
        }
    }

    private fun startTimer(durationMs: Long) {
        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(durationMs, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val sec = millisUntilFinished / 1000
                tvTimerDisplay.text = String.format("%02d:%02d", sec / 60, sec % 60)
            }
            override fun onFinish() {
                tvTimerDisplay.text = "¡Tiempo!"
                playFinishAlert()
                Toast.makeText(this@MainActivity, "Vía: Temporizador de guardia finalizado", Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun showAlarmDialog() {
        val options = arrayOf("Probar alarma en 10 segundos", "Recordarme en 1 hora", "Recordarme en 8 horas")
        val delays = longArrayOf(10_000L, 60 * 60_000L, 8 * 60 * 60_000L)
        AlertDialog.Builder(this)
            .setTitle("Alarma de Turno (Vía)")
            .setItems(options) { _, which ->
                scheduleShiftAlarm(delays[which], "Tu próximo turno está por empezar")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun scheduleShiftAlarm(delayMs: Long, message: String) {
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, ShiftAlarmReceiver::class.java).apply {
            putExtra("title", message)
        }
        val pi = PendingIntent.getBroadcast(
            this,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + delayMs
        try {
            am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            Toast.makeText(this, "Alarma programada en Vía", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo programar alarma: ${e.message}", Toast.LENGTH_SHORT).show()
        }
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
        var totalShifts = 0
        var totalGuards = 0
        var freeDays = 0
        val conflicts = mutableListOf<String>()
        val lowRest = mutableListOf<String>()

        val maxDays = currentCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (d in 1..maxDays) {
            val key = String.format("%s-%02d", prefix, d)
            val list = byDay[key].orEmpty()
            val active = list.filter { it.code != "L" }
            if (active.isEmpty() && list.any { it.code == "L" }) freeDays++
            for (s in active) {
                totalHours += s.hours
                totalShifts++
                if (s.code in setOf("N", "G12", "G24")) totalGuards++
            }
            if (active.size >= 2) {
                conflicts.add(String.format("%02d", d))
            }
            if (d < maxDays) {
                val nextKey = String.format("%s-%02d", prefix, d + 1)
                val nextList = byDay[nextKey].orEmpty()
                if (active.any { it.code in setOf("G24", "T") } && nextList.any { it.code == "M" }) {
                    lowRest.add(String.format("%02d", d))
                }
            }
        }

        val balancePct = if (totalShifts + freeDays == 0) 50 else (freeDays * 100 / (totalShifts + freeDays)).coerceIn(10, 95)
        ObjectAnimator.ofInt(progressBalance, "progress", progressBalance.progress, balancePct).apply {
            duration = 450L
            interpolator = DecelerateInterpolator()
            start()
        }
        tvSummaryStats.text = "${totalHours.toInt()} h trabajadas · $totalShifts turnos · $totalGuards guardias · $freeDays libres"

        when {
            conflicts.isNotEmpty() -> {
                tvRestAlert.text = "Cruce detectado en los días: ${conflicts.joinToString(", ")}. ¿Cuál ajustamos?"
                tvRestAlert.setTextColor(Color.parseColor("#E76F51"))
            }
            lowRest.isNotEmpty() -> {
                tvRestAlert.text = "Poco descanso tras los días: ${lowRest.joinToString(", ")}. Revisa tu pausa."
                tvRestAlert.setTextColor(Color.parseColor("#D97706"))
            }
            else -> {
                tvRestAlert.text = "Tu descanso y tus horarios están en orden."
                tvRestAlert.setTextColor(Color.parseColor("#16803C"))
            }
        }

        val todayKey = String.format("%04d-%02d-%02d",
            Calendar.getInstance().get(Calendar.YEAR),
            Calendar.getInstance().get(Calendar.MONTH) + 1,
            Calendar.getInstance().get(Calendar.DAY_OF_MONTH))
        val todayShifts = byDay[todayKey].orEmpty()
        tvTodayStatus.text = if (todayShifts.isEmpty()) {
            "Hoy estás libre de turnos registrados."
        } else {
            "Hoy te toca: " + todayShifts.joinToString(" + ") { it.code }
        }

        val sbSites = StringBuilder()
        for (site in sites.values) {
            val sList = shifts.filter { it.siteId == site.id && it.code != "L" }
            val hrs = sList.sumOf { it.hours }.toInt()
            sbSites.append("• ${site.name}: ${sList.size} turnos ($hrs h)\n")
        }
        tvSitesList.text = sbSites.toString().trim().ifEmpty { "Sin sedes registradas." }

        val swaps = db.getSwaps()
        tvSwapsList.text = if (swaps.isEmpty()) {
            "Aún no has registrado cambios de guardia."
        } else {
            swaps.joinToString("\n") { "• ${it.dateKey} — ${it.colleague}: ${it.note}" }
        }

        calendarGrid.removeAllViews()
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("L", "M", "X", "J", "V", "S", "D").forEach {
            header.addView(TextView(this).apply {
                text = it
                gravity = Gravity.CENTER
                textSize = 11f
                setTextColor(Color.parseColor("#52635A"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        calendarGrid.addView(header)

        val temp = currentCal.clone() as Calendar
        temp.set(Calendar.DAY_OF_MONTH, 1)
        val firstDow = (temp.get(Calendar.DAY_OF_WEEK) + 5) % 7

        var row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0 until firstDow) {
            row.addView(TextView(this).apply { layoutParams = LinearLayout.LayoutParams(0, 118, 1f) })
        }
        var col = firstDow
        for (day in 1..maxDays) {
            val dateKey = String.format("%s-%02d", prefix, day)
            val dayShifts = byDay[dateKey].orEmpty()
            val label = dayShifts.joinToString("\n") { it.code }.ifEmpty { "·" }
            val hasConflict = dayShifts.count { it.code != "L" } >= 2

            val bg = when {
                hasConflict -> "#FDE8E2"
                dayShifts.any { it.code in setOf("N", "G24") } -> "#FEF3C7"
                dayShifts.any { it.code == "L" } -> "#E8F9D4"
                dayShifts.isNotEmpty() -> "#E2F2E7"
                else -> "#F4F7F4"
            }
            val fg = when {
                hasConflict -> "#C44D2D"
                dayShifts.any { it.code == "L" } -> "#16803C"
                else -> "#08130D"
            }

            val cell = TextView(this).apply {
                text = "$day\n$label"
                gravity = Gravity.CENTER
                textSize = 10.5f
                setTextColor(Color.parseColor(fg))
                setBackgroundColor(Color.parseColor(bg))
                layoutParams = LinearLayout.LayoutParams(0, 118, 1f).apply { setMargins(3, 3, 3, 3) }
                setOnClickListener { view ->
                    vibrateShort()
                    view.animate().scaleX(0.9f).scaleY(0.9f).setDuration(70L).withEndAction {
                        view.animate().scaleX(1f).scaleY(1f).setDuration(90L).start()
                    }.start()
                    if (selectedBrush == "BORRAR") {
                        db.clearShiftsForDay(dateKey)
                    } else {
                        val targetId = if (activeSiteId > 0) activeSiteId else (db.getSites().firstOrNull()?.id ?: -1L)
                        if (targetId > 0) db.addShift(dateKey, targetId, selectedBrush)
                    }
                    renderMonth()
                }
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
                row.addView(TextView(this).apply { layoutParams = LinearLayout.LayoutParams(0, 118, 1f) })
                col++
            }
            calendarGrid.addView(row)
        }
    }

    private fun showAddSiteDialog() {
        val et = EditText(this).apply { hint = "Nombre de la sede (ej: Posta Norte)" }
        AlertDialog.Builder(this)
            .setTitle("Nueva Sede")
            .setView(et)
            .setPositiveButton("Guardar") { _, _ ->
                val name = et.text.toString().trim()
                if (name.isNotEmpty()) {
                    db.addSite(name, "#16803C")
                    updateActiveSiteLabel()
                    renderMonth()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showAddSwapDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val etCol = EditText(this).apply { hint = "Colega (ej: Ana)" }
        val etNote = EditText(this).apply { hint = "Ej: Me cubrió noche, le debo 1" }
        layout.addView(etCol)
        layout.addView(etNote)
        AlertDialog.Builder(this)
            .setTitle("Registrar Cambio")
            .setView(layout)
            .setPositiveButton("Guardar") { _, _ ->
                db.addSwap(yearMonthPrefix() + "-01", etCol.text.toString(), etNote.text.toString())
                renderMonth()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun applyQuickRotation() {
        val targetId = if (activeSiteId > 0) activeSiteId else (db.getSites().firstOrNull()?.id ?: return)
        val pattern = arrayOf("M", "T", "G12", "L")
        val prefix = yearMonthPrefix()
        val maxDays = currentCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (d in 1..maxDays) {
            db.addShift(String.format("%s-%02d", prefix, d), targetId, pattern[(d - 1) % pattern.size])
        }
        renderMonth()
        Toast.makeText(this, "Rotación aplicada en el mes", Toast.LENGTH_SHORT).show()
    }

    private fun shareFreeDaysOnly() {
        val prefix = yearMonthPrefix()
        val shifts = db.getShiftsForMonth(prefix).groupBy { it.dateKey }
        val maxDays = currentCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val free = (1..maxDays).filter { d ->
            val list = shifts[String.format("%s-%02d", prefix, d)].orEmpty()
            list.isEmpty() || list.all { it.code == "L" }
        }
        val msg = "Mis días libres en ${tvMonthTitle.text} (Vía):\n${free.joinToString(", ")}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, msg)
        }
        startActivity(Intent.createChooser(intent, "Compartir días libres"))
    }

    private fun scanRoleImage(uri: Uri) {
        try {
            val image = InputImage.fromFilePath(this, uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val found = Regex("\\b(G24|G12|M|T|N|R|L)\\b").findAll(visionText.text.uppercase()).map { it.value }.toList()
                    if (found.isEmpty()) {
                        Toast.makeText(this, "No se detectaron códigos (M, T, N, G12, G24, L).", Toast.LENGTH_LONG).show()
                        return@addOnSuccessListener
                    }
                    val targetId = if (activeSiteId > 0) activeSiteId else (db.getSites().firstOrNull()?.id ?: return@addOnSuccessListener)
                    AlertDialog.Builder(this)
                        .setTitle("Turnos detectados (${found.size})")
                        .setMessage("Se importarán al inicio del mes:\n${found.take(15).joinToString(", ")}")
                        .setPositiveButton("Importar") { _, _ ->
                            val prefix = yearMonthPrefix()
                            val maxDays = currentCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                            found.take(maxDays).forEachIndexed { idx, code ->
                                db.addShift(String.format("%s-%02d", prefix, idx + 1), targetId, code)
                            }
                            renderMonth()
                        }
                        .setNegativeButton("Cancelar", null)
                        .show()
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Error leyendo imagen: ${it.message}", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo abrir la imagen", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildExportData(): Pair<String, List<String>> {
        val title = tvMonthTitle.text.toString()
        val prefix = yearMonthPrefix()
        val sites = db.getSites().associateBy { it.id }
        val shifts = db.getShiftsForMonth(prefix)
        val lines = mutableListOf(tvSummaryStats.text.toString(), "")
        shifts.groupBy { it.dateKey }.toSortedMap().forEach { (date, list) ->
            val desc = list.joinToString(" + ") { "${it.code} (${sites[it.siteId]?.name ?: "Sede"})" }
            lines.add("$date : $desc")
        }
        return title to lines
    }
}
