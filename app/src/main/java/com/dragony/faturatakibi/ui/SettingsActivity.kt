package com.dragony.faturatakibi.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.alarm.Notifier
import com.dragony.faturatakibi.alarm.Scheduler
import com.dragony.faturatakibi.data.Settings
import com.dragony.faturatakibi.data.Store
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.LocalDate

class SettingsActivity : AppCompatActivity() {

    companion object {
        private const val REPO_URL = "https://github.com/dragony1905/fatura-takibi"
        private const val RELEASES_URL = "https://github.com/dragony1905/fatura-takibi/releases"
        private val CURRENCY_SYMBOLS = mapOf("TRY" to "₺", "USD" to "$", "EUR" to "€", "GBP" to "£")
        /** Pil tasarrufu bildirimleri sıkça engelleyen üreticiler. */
        private val AGGRESSIVE_OEMS = setOf(
            "xiaomi", "redmi", "poco", "huawei", "honor", "oppo", "realme", "vivo", "oneplus", "meizu", "tecno", "infinix",
        )
    }

    private lateinit var swNotifications: MaterialSwitch
    private lateinit var swOverdue: MaterialSwitch
    private lateinit var rowTime: View
    private lateinit var rowOverdue: View
    private lateinit var tvTime: TextView

    /** İzin sonucu gelince deneme bildirimi gönderilsin mi? */
    private var testAfterGrant = false

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                if (testAfterGrant) sendTest()
            } else {
                showNotificationsOff()
            }
            testAfterGrant = false
        }

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) export(uri)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) confirmImport(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        applyEdgeToEdge(this, findViewById(R.id.app_bar), findViewById(R.id.settings_content))

        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }

        setupLanguage()
        setupCurrency()
        setupReminders()
        setupBackup()
        setupBattery()
        setupAbout()
    }

    // ---------- Dil ----------

    private fun setupLanguage() {
        val group = findViewById<ChipGroup>(R.id.cg_language)
        group.check(
            when (Settings.language(this)) {
                "tr" -> R.id.chip_lang_tr
                "en" -> R.id.chip_lang_en
                else -> R.id.chip_lang_system
            }
        )
        group.setOnCheckedStateChangeListener { _, ids ->
            val tag = when (ids.firstOrNull()) {
                R.id.chip_lang_tr -> "tr"
                R.id.chip_lang_en -> "en"
                else -> ""
            }
            if (tag == Settings.language(this)) return@setOnCheckedStateChangeListener
            Settings.setLanguage(this, tag)
            Notifier.ensureChannels(applicationContext)
            // Uygulama dilini değiştirir; açık ekranlar kendiliğinden yeniden oluşturulur
            AppCompatDelegate.setApplicationLocales(
                if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
            )
        }
    }

    // ---------- Para birimi ----------

    private fun setupCurrency() {
        val group = findViewById<ChipGroup>(R.id.cg_currency)
        val current = Settings.currency(this)
        for (code in Settings.CURRENCIES) {
            val chip = layoutInflater.inflate(R.layout.chip_choice, group, false) as Chip
            chip.id = View.generateViewId()
            chip.text = "${CURRENCY_SYMBOLS[code] ?: ""}  $code".trim()
            chip.tag = code
            chip.isCheckable = true
            group.addView(chip)
            if (code == current) group.check(chip.id)
        }
        group.setOnCheckedStateChangeListener { g, ids ->
            val id = ids.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val code = g.findViewById<Chip>(id)?.tag as? String ?: return@setOnCheckedStateChangeListener
            Settings.setCurrency(this, code)
        }
    }

    // ---------- Hatırlatmalar ----------

    private fun setupReminders() {
        swNotifications = findViewById(R.id.sw_notifications)
        swOverdue = findViewById(R.id.sw_overdue)
        rowTime = findViewById(R.id.row_time)
        rowOverdue = findViewById(R.id.row_overdue)
        tvTime = findViewById(R.id.tv_time_value)

        swNotifications.isChecked = Settings.notificationsOn(this)
        swOverdue.isChecked = Settings.overdueDaily(this)
        tvTime.text = Dates.fmtMinute(Settings.reminderMinute(this))
        updateReminderRows()

        swNotifications.setOnCheckedChangeListener { _, on ->
            Settings.setNotificationsOn(this, on)
            Scheduler.schedule(this)
            updateReminderRows()
            if (on && needsPermission()) {
                testAfterGrant = false
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        findViewById<View>(R.id.row_notifications).setOnClickListener { swNotifications.toggle() }

        swOverdue.setOnCheckedChangeListener { _, on -> Settings.setOverdueDaily(this, on) }
        rowOverdue.setOnClickListener { if (swOverdue.isEnabled) swOverdue.toggle() }

        rowTime.setOnClickListener { pickTime() }

        findViewById<View>(R.id.btn_test_notification).setOnClickListener {
            if (needsPermission()) {
                testAfterGrant = true
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                sendTest()
            }
        }
    }

    private fun updateReminderRows() {
        val on = swNotifications.isChecked
        rowTime.isEnabled = on
        rowTime.alpha = if (on) 1f else 0.45f
        rowOverdue.isEnabled = on
        rowOverdue.alpha = if (on) 1f else 0.45f
        swOverdue.isEnabled = on
    }

    private fun pickTime() {
        if (!rowTime.isEnabled || supportFragmentManager.isStateSaved) return
        if (supportFragmentManager.findFragmentByTag("time") != null) return
        val minute = Settings.reminderMinute(this)
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(minute / 60)
            .setMinute(minute % 60)
            .setTitleText(R.string.b_set_time)
            .build()
        picker.addOnPositiveButtonClickListener {
            val m = picker.hour * 60 + picker.minute
            Settings.setReminderMinute(this, m)
            tvTime.text = Dates.fmtMinute(m)
            Scheduler.schedule(this)
        }
        picker.show(supportFragmentManager, "time")
    }

    private fun needsPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    private fun sendTest() {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            showNotificationsOff()
            return
        }
        Notifier.ensureChannels(this)
        Notifier.test(this)
        Toast.makeText(this, R.string.b_test_sent, Toast.LENGTH_SHORT).show()
    }

    private fun showNotificationsOff() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.b_notif_off_title)
            .setMessage(R.string.b_notif_off_text)
            .setPositiveButton(R.string.b_open_settings) { _, _ ->
                val i = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                if (!tryStart(i)) openAppDetails()
            }
            .setNegativeButton(R.string.b_cancel, null)
            .show()
    }

    // ---------- Yedekleme ----------

    private fun setupBackup() {
        findViewById<View>(R.id.btn_export).setOnClickListener {
            try {
                exportLauncher.launch("fatura-yedek-${LocalDate.now()}.json")
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.b_no_app, Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<View>(R.id.btn_import).setOnClickListener {
            try {
                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.b_no_app, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun export(uri: Uri) {
        val ok = try {
            val out = contentResolver.openOutputStream(uri)
            if (out == null) {
                false
            } else {
                out.use { it.write(Store.exportJson(this).toByteArray(Charsets.UTF_8)) }
                true
            }
        } catch (e: Exception) {
            false
        }
        Toast.makeText(this, if (ok) R.string.b_export_done else R.string.b_export_failed, Toast.LENGTH_SHORT).show()
    }

    private fun confirmImport(uri: Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.b_import_title)
            .setMessage(R.string.b_import_message)
            .setPositiveButton(R.string.b_import_confirm) { _, _ -> restoreBackup(uri) }
            .setNegativeButton(R.string.b_cancel, null)
            .show()
    }

    private fun restoreBackup(uri: Uri) {
        val text = try {
            contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
        } catch (e: Exception) {
            null
        }
        val ok = text != null && Store.importJson(this, text)
        if (ok) Scheduler.schedule(this)
        Toast.makeText(this, if (ok) R.string.b_import_done else R.string.b_import_failed, Toast.LENGTH_LONG).show()
    }

    // ---------- Pil ----------

    private fun setupBattery() {
        val maker = (Build.MANUFACTURER ?: "").lowercase()
        val brand = (Build.BRAND ?: "").lowercase()
        val show = AGGRESSIVE_OEMS.any { maker.contains(it) || brand.contains(it) }
        findViewById<View>(R.id.card_battery).visibility = if (show) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btn_battery).setOnClickListener { openAppDetails() }
    }

    private fun openAppDetails() {
        val i = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", packageName, null))
        if (!tryStart(i)) Toast.makeText(this, R.string.b_no_app, Toast.LENGTH_SHORT).show()
    }

    // ---------- Hakkında ----------

    private fun setupAbout() {
        val version = try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            info.versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        findViewById<TextView>(R.id.tv_version).text = getString(R.string.b_version, version)

        findViewById<View>(R.id.btn_github).setOnClickListener { openUrl(REPO_URL) }
        findViewById<View>(R.id.btn_download).setOnClickListener { openUrl(RELEASES_URL) }
    }

    private fun openUrl(url: String) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        if (!tryStart(i)) Toast.makeText(this, R.string.b_no_app, Toast.LENGTH_SHORT).show()
    }

    private fun tryStart(i: Intent): Boolean = try {
        startActivity(i)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
