package com.via.turnero

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val currentCal: Calendar = Calendar.getInstance()
    private var shiftsMap: MutableMap<String, String> = mutableMapOf()
    private var tasksList: MutableList<ShiftTask> = mutableListOf()

    private var selectedBed = "General"
    private var selectedTag = "Control"
    private var selectedTimerMinutes = 0

    private lateinit var sectionTurnero: LinearLayout
    private lateinit var sectionCuaderno: LinearLayout
    private lateinit var sectionAjustes: LinearLayout

    private lateinit var tvMonthTitle: TextView
    private lateinit var tvTotalHours: TextView
    private lateinit var tvTotalGuards: TextView
    private lateinit var tvTotalFree: TextView
    private lateinit var calendarGrid: LinearLayout

    private lateinit var tvSelectedBed: TextView
    private lateinit var etTaskInput: EditText
    private lateinit var tvTasksHeader: TextView
    private lateinit var tasksContainer: LinearLayout

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                etTaskInput.setText(spoken)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val isDark = Prefs.isDarkMode(this)
        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        requestNotificationPermissionIfNeeded()

        shiftsMap = Prefs.getShifts(this)
        tasksList = Prefs.getTasks(this)

        sectionTurnero = findViewById(R.id.sectionTurnero)
        sectionCuaderno = findViewById(R.id.sectionCuaderno)
        sectionAjustes = findViewById(R.id.sectionAjustes)

        tvMonthTitle = findViewById(R.id.tvMonthTitle)
        tvTotalHours = findViewById(R.id.tvTotalHours)
        tvTotalGuards = findViewById(R.id.tvTotalGuards)
        tvTotalFree = findViewById(R.id.tvTotalFree)
        calendarGrid = findViewById(R.id.calendarGrid)

        tvSelectedBed = findViewById(R.id.tvSelectedBed)
        etTaskInput = findViewById(R.id.etTaskInput)
        tvTasksHeader = findViewById(R.id.tvTasksHeader)
        tasksContainer = findViewById(R.id.tasksContainer)

        setupTopThemeButton()
        setupBottomNav()
        setupWeekdaysHeader()
        setupTurneroControls()
        setupCuadernoControls()
        setupAjustesControls()

        renderCalendar()
        renderTasks()
    }

    private fun setupTopThemeButton() {
        val btn = findViewById<Button>(R.id.btnQuickTheme)
        btn.text = if (Prefs.isDarkMode(this)) "☀️" else "🌙"
        btn.setOnClickListener {
            val next = !Prefs.isDarkMode(this)
            Prefs.setDarkMode(this, next)
            AppCompatDelegate.setDefaultNightMode(
                if (next) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
    }

    private fun setupBottomNav() {
        val nav = findViewById<BottomNavigationView>(R.id.bottomNav)
        nav.setOnItemSelectedListener { item ->
            sectionTurnero.visibility = if (item.itemId == R.id.nav_turnero) View.VISIBLE else View.GONE
            sectionCuaderno.visibility = if (item.itemId == R.id.nav_cuaderno) View.VISIBLE else View.GONE
            sectionAjustes.visibility = if (item.itemId == R.id.nav_ajustes) View.VISIBLE else View.GONE
            true
        }
    }

    private fun setupWeekdaysHeader() {
        val row = findViewById<LinearLayout>(R.id.weekdaysRow)
        val days = listOf("L", "M", "X", "J", "V", "S", "D")
        days.forEach { d ->
            val tv = TextView(this).apply {
                text = d
                gravity = Gravity.CENTER
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.via_text_secondary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(tv)
        }
    }

    private fun setupTurneroControls() {
        findViewById<Button>(R.id.btnPrevMonth).setOnClickListener {
            currentCal.add(Calendar.MONTH, -1)
            renderCalendar()
        }
        findViewById<Button>(R.id.btnNextMonth).setOnClickListener {
            currentCal.add(Calendar.MONTH, 1)
            renderCalendar()
        }
        findViewById<Button>(R.id.btnShareMonth).setOnClickListener {
            shareMonthSummary()
        }
    }

    private fun renderCalendar() {
        val monthFmt = SimpleDateFormat("MMMM yyyy", Locale("es", "PE"))
        tvMonthTitle.text = monthFmt.format(currentCal.time).replaceFirstChar { it.uppercase() }

        calendarGrid.removeAllViews()

        val temp = currentCal.clone() as Calendar
        temp.set(Calendar.DAY_OF_MONTH, 1)
        val year = temp.get(Calendar.YEAR)
        val month = temp.get(Calendar.MONTH)
        val maxDay = temp.getActualMaximum(Calendar.DAY_OF_MONTH)

        var firstDayOfWeek = temp.get(Calendar.DAY_OF_WEEK) - 2
        if (firstDayOfWeek < 0) firstDayOfWeek = 6 // Lunes = 0

        var totalHours = 0
        var totalGuards = 0
        var totalFree = 0

        var dayCursor = 1
        val totalCells = ((firstDayOfWeek + maxDay + 6) / 7) * 7

        for (i in 0 until totalCells step 7) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 6, 0, 6) }
            }

            for (col in 0 until 7) {
                val cellIndex = i + col
                if (cellIndex < firstDayOfWeek || dayCursor > maxDay) {
                    val empty = View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 120, 1f)
                    }
                    row.addView(empty)
                } else {
                    val dayNum = dayCursor
                    val dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayNum)
                    val code = shiftsMap[dateKey] ?: ""

                    when (code) {
                        "M", "T" -> totalHours += 6
                        "N", "G12" -> { totalHours += 12; totalGuards += 1 }
                        "G24" -> { totalHours += 24; totalGuards += 1 }
                        "R" -> totalHours += 12
                        "L" -> totalFree += 1
                    }

                    val cell = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(0, 120, 1f).apply {
                            setMargins(4, 0, 4, 0)
                        }
                        background = GradientDrawable().apply {
                            cornerRadius = 18f
                            setColor(getShiftColor(code))
                            setStroke(2, ContextCompat.getColor(this@MainActivity, R.color.via_stroke))
                        }
                        setOnClickListener { showShiftPicker(dateKey, dayNum) }
                    }

                    val tvDay = TextView(this).apply {
                        text = dayNum.toString()
                        textSize = 14f
                        setTextColor(
                            if (code == "M" || code == "T" || code == "N" || code == "G12" || code == "G24")
                                Color.WHITE
                            else
                                ContextCompat.getColor(this@MainActivity, R.color.via_text_primary)
                        )
                        paint.isFakeBoldText = true
                    }

                    val tvCode = TextView(this).apply {
                        text = if (code.isEmpty()) "·" else code
                        textSize = 11f
                        setTextColor(
                            if (code == "M" || code == "T" || code == "N" || code == "G12" || code == "G24")
                                Color.WHITE
                            else
                                ContextCompat.getColor(this@MainActivity, R.color.via_text_secondary)
                        )
                    }

                    cell.addView(tvDay)
                    cell.addView(tvCode)
                    row.addView(cell)
                    dayCursor++
                }
            }
            calendarGrid.addView(row)
        }

        tvTotalHours.text = "${totalHours} h"
        tvTotalGuards.text = totalGuards.toString()
        tvTotalFree.text = totalFree.toString()
    }

    private fun getShiftColor(code: String): Int = when (code) {
        "M", "T" -> Color.parseColor("#16803C")
        "N", "G12" -> Color.parseColor("#F4A261")
        "G24" -> Color.parseColor("#E76F51")
        "L" -> Color.parseColor("#B8F26C")
        "R" -> Color.parseColor("#0D2818")
        else -> ContextCompat.getColor(this, R.color.via_surface_alt)
    }

    private fun showShiftPicker(dateKey: String, dayNum: Int) {
        val options = arrayOf(
            "M · Mañana (6h)",
            "T · Tarde (6h)",
            "N · Noche (12h)",
            "G12 · Guardia 12h",
            "G24 · Guardia 24h",
            "R · Retén",
            "L · Libre",
            "Borrar turno"
        )
        val codes = arrayOf("M", "T", "N", "G12", "G24", "R", "L", "")

        AlertDialog.Builder(this)
            .setTitle("Día $dayNum — Elegir turno")
            .setItems(options) { _, which ->
                val chosen = codes[which]
                if (chosen.isEmpty()) shiftsMap.remove(dateKey) else shiftsMap[dateKey] = chosen
                Prefs.saveShifts(this, shiftsMap)
                renderCalendar()
            }
            .show()
    }

    private fun shareMonthSummary() {
        val year = currentCal.get(Calendar.YEAR)
        val month = currentCal.get(Calendar.MONTH) + 1
        val prefix = String.format(Locale.US, "%04d-%02d-", year, month)
        val sb = StringBuilder()
        sb.append("∞ Vía — Mi rol de turnos (${tvMonthTitle.text})
")
        sb.append("Horas: ${tvTotalHours.text} · Guardias: ${tvTotalGuards.text} · Libres: ${tvTotalFree.text}

")

        shiftsMap.keys.filter { it.startsWith(prefix) }.sorted().forEach { key ->
            val day = key.substringAfterLast("-")
            sb.append("Día $day: ${shiftsMap[key]}
")
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        startActivity(Intent.createChooser(shareIntent, "Compartir mi mes"))
    }

    private fun setupCuadernoControls() {
        val bedRow = findViewById<LinearLayout>(R.id.bedSelectorRow)
        val beds = listOf("General") + (1..20).map { "Cama $it" }
        beds.forEach { bed ->
            val chip = Button(this).apply {
                text = bed
                textSize = 11f
                setPadding(24, 0, 24, 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, 92
                ).apply { setMargins(0, 0, 8, 0) }
                setOnClickListener {
                    selectedBed = bed
                    tvSelectedBed.text = "Cama seleccionada: $bed"
                }
            }
            bedRow.addView(chip)
        }

        val tagRow = findViewById<LinearLayout>(R.id.tagSelectorRow)
        val tags = listOf("Medicación", "Laboratorio", "Placa/IC", "Control")
        tags.forEach { tag ->
            val chip = Button(this).apply {
                text = tag
                textSize = 11f
                setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.via_forest))
                setTextColor(Color.WHITE)
                setPadding(28, 0, 28, 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, 88
                ).apply { setMargins(0, 0, 8, 0) }
                setOnClickListener {
                    selectedTag = tag
                    Toast.makeText(this@MainActivity, "Etiqueta: $tag", Toast.LENGTH_SHORT).show()
                }
            }
            tagRow.addView(chip)
        }

        findViewById<Button>(R.id.btnVoiceInput).setOnClickListener {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-PE")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Dicta tu pendiente de guardia...")
                }
                voiceLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "Micrófono de voz no disponible en este equipo", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnTimerNone).setOnClickListener { selectedTimerMinutes = 0; toastTimer() }
        findViewById<Button>(R.id.btnTimer15).setOnClickListener { selectedTimerMinutes = 15; toastTimer() }
        findViewById<Button>(R.id.btnTimer30).setOnClickListener { selectedTimerMinutes = 30; toastTimer() }
        findViewById<Button>(R.id.btnTimer60).setOnClickListener { selectedTimerMinutes = 60; toastTimer() }

        findViewById<Button>(R.id.btnAddTask).setOnClickListener {
            val txt = etTaskInput.text.toString().trim()
            if (txt.isEmpty()) {
                Toast.makeText(this, "Escribe o dicta un pendiente primero", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val remindAt = if (selectedTimerMinutes > 0) {
                System.currentTimeMillis() + selectedTimerMinutes * 60_000L
            } else 0L

            val task = ShiftTask(
                id = System.currentTimeMillis(),
                bed = selectedBed,
                tag = selectedTag,
                text = txt,
                done = false,
                remindAtMillis = remindAt
            )
            tasksList.add(0, task)
            Prefs.saveTasks(this, tasksList)

            if (remindAt > 0L) schedulePocketReminder(task)

            etTaskInput.setText("")
            selectedTimerMinutes = 0
            renderTasks()
            Toast.makeText(this, "Guardado en tu cuaderno", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnCloseShift).setOnClickListener {
            if (tasksList.isEmpty()) return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("Cerrar Guardia")
                .setMessage("¿Deseas limpiar todo tu cuaderno para dejarlo en blanco para el siguiente turno?")
                .setPositiveButton("Limpiar todo") { _, _ ->
                    tasksList.clear()
                    Prefs.saveTasks(this, tasksList)
                    renderTasks()
                }
                .setNeutralButton("Copiar relevo") { _, _ ->
                    val relay = tasksList.filter { !it.done }
                        .joinToString("
") { "• [${it.bed} · ${it.tag}] ${it.text}" }
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "∞ Relevo de guardia Vía:
$relay")
                    }
                    startActivity(Intent.createChooser(share, "Enviar relevo por WhatsApp"))
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun toastTimer() {
        val msg = if (selectedTimerMinutes == 0) "Sin recordatorio" else "Vibrará en bolsillo en $selectedTimerMinutes min"
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun renderTasks() {
        tasksContainer.removeAllViews()
        val pendingCount = tasksList.count { !it.done }
        tvTasksHeader.text = "Pendientes del turno ($pendingCount)"

        if (tasksList.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Tu cuaderno está limpio. Anota pendientes con voz o un toque."
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.via_text_secondary))
                setPadding(0, 16, 0, 16)
            }
            tasksContainer.addView(empty)
            return
        }

        tasksList.forEach { task ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 10, 0, 10)
            }

            val cb = CheckBox(this).apply {
                isChecked = task.done
                setOnCheckedChangeListener { _, checked ->
                    val idx = tasksList.indexOfFirst { it.id == task.id }
                    if (idx >= 0) {
                        tasksList[idx] = tasksList[idx].copy(done = checked)
                        Prefs.saveTasks(this@MainActivity, tasksList)
                        renderTasks()
                    }
                }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvMeta = TextView(this).apply {
                text = "${task.bed} · ${task.tag}"
                textSize = 11f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.via_emerald))
                paint.isFakeBoldText = true
            }

            val tvDesc = TextView(this).apply {
                text = task.text
                textSize = 14f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.via_text_primary))
                if (task.done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            }

            textCol.addView(tvMeta)
            textCol.addView(tvDesc)
            row.addView(cb)
            row.addView(textCol)
            tasksContainer.addView(row)
        }
    }

    private fun schedulePocketReminder(task: ShiftTask) {
        if (!Prefs.isPocketMode(this)) return
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, PocketAlertReceiver::class.java).apply {
            putExtra("title", "${task.bed} · ${task.tag}")
            putExtra("body", task.text)
        }
        val pi = PendingIntent.getBroadcast(
            this,
            (task.id % Int.MAX_VALUE).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.remindAtMillis, pi)
        } catch (_: Exception) {
            am.set(AlarmManager.RTC_WAKEUP, task.remindAtMillis, pi)
        }
    }

    private fun setupAjustesControls() {
        val cbPocket = findViewById<CheckBox>(R.id.cbPocketMode)
        cbPocket.isChecked = Prefs.isPocketMode(this)
        cbPocket.setOnCheckedChangeListener { _, checked ->
            Prefs.setPocketMode(this, checked)
        }

        findViewById<Button>(R.id.btnTestVibration).setOnClickListener {
            PocketAlertReceiver.triggerStrongPocketVibration(this)
            Toast.makeText(this, "Probando vibración fuerte de bolsillo...", Toast.LENGTH_SHORT).show()
        }

        val cbDark = findViewById<CheckBox>(R.id.cbDarkMode)
        cbDark.isChecked = Prefs.isDarkMode(this)
        cbDark.setOnCheckedChangeListener { _, checked ->
            Prefs.setDarkMode(this, checked)
            AppCompatDelegate.setDefaultNightMode(
                if (checked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 102)
            }
        }
    }
}
