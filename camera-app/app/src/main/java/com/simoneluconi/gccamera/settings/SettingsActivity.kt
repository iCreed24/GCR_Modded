package com.simoneluconi.gccamera.settings

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.simoneluconi.gccamera.ui.CameraMenu
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import android.graphics.Typeface
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.camera.CameraModel
import com.simoneluconi.gccamera.storage.StorageTarget
import java.io.File

/**
 * Everything that is not a shooting control lives here, off the viewfinder, grouped in categories
 * along the thumb side like a camera's own menu. Each tab is one nested screen of preferences.xml.
 */
class SettingsActivity : AppCompatActivity() {

    private var tab = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        tab = (savedInstanceState?.getInt(STATE_TAB) ?: 0).coerceIn(TABS.indices)
        val tabs = findViewById<LinearLayout>(R.id.tabs)
        val heading=findViewById<TextView>(R.id.settings_heading)
        fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
        fun select(index:Int) {
            tab=index
            heading.setText(TABS[tab].second)
            for(i in 0 until tabs.childCount) {
                val v=tabs.getChildAt(i) as TextView
                v.isSelected=i==tab
                v.setTextColor(getColor(if(i==tab)R.color.slr_amber else R.color.slr_ink))
            }
        }
        TABS.forEachIndexed { index, (_, title) ->
            val item=TextView(this).apply {
                setText(title);textSize=13f
                gravity=Gravity.CENTER_VERTICAL
                typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
                setPadding(dp(12),0,dp(8),0)
                setBackgroundResource(R.drawable.camera_nav_button)
                isFocusable=true
                setOnClickListener { if(tab!=index) {select(index);show(index)} }
            }
            tabs.addView(item,LinearLayout.LayoutParams(-1,dp(43)).apply {bottomMargin=dp(4)})
        }
        select(tab)
        if(supportFragmentManager.findFragmentById(R.id.content)==null)show(tab)
    }

    override fun onWindowFocusChanged(hasFocus:Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus)window.insetsController?.let {
            it.hide(android.view.WindowInsets.Type.systemBars())
            it.systemBarsBehavior=android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, tab)
    }

    private fun show(index: Int) {
        val f = SettingsFragment().apply {
            arguments = Bundle().apply { putString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, TABS[index].first) }
        }
        supportFragmentManager.beginTransaction().replace(R.id.content, f).commit()
    }

    companion object {
        private const val STATE_TAB = "tab"

        /** Nested screen key in preferences.xml, the category title. */
        private val TABS = listOf(
            Pair("tab_storage", R.string.tab_storage),
            Pair("tab_image", R.string.tab_image),
            Pair("tab_display", R.string.tab_display),
            Pair("tab_sound", R.string.tab_sound),
            Pair("tab_location", R.string.tab_location),
            Pair("tab_system", R.string.tab_system),
        )
    }

    class SettingsFragment : PreferenceFragmentCompat(), SharedPreferences.OnSharedPreferenceChangeListener {

        private lateinit var prefs: Prefs

        private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
                findPreference<SwitchPreferenceCompat>(Prefs.GEOTAG)?.isChecked = true
            } else {
                Toast.makeText(requireContext(), R.string.geotag_permission_denied, Toast.LENGTH_LONG).show()
            }
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.preferences, rootKey)
            prefs = Prefs(requireContext())
            // The default folder is the model's name (GC100, GC200), so it cannot sit in the XML
            findPreference<EditTextPreference>(Prefs.FOLDER_NAME)?.let { if (it.text.isNullOrBlank()) it.text = prefs.folderName }

            findPreference<ListPreference>(Prefs.STORAGE_LOCATION)?.setOnPreferenceChangeListener { pref, value ->
                if (value != "internal") return@setOnPreferenceChangeListener true
                CameraMenu(requireContext())
                    .setTitle(R.string.storage_internal)
                    .setMessage(R.string.storage_internal_warning)
                    .setPositiveButton(R.string.storage_internal_confirm) { _, _ -> (pref as ListPreference).value = "internal" }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                false
            }
            click("roll_reset") {
                CameraMenu(requireContext())
                    .setMessage(R.string.roll_reset_confirm)
                    .setPositiveButton(android.R.string.ok) { _,_ -> prefs.resetRoll() }
                    .setNegativeButton(android.R.string.cancel,null)
                    .show()
            }
            click(Prefs.FORMAT_SD) {
                // Formatting needs MOUNT_FORMAT_FILESYSTEMS (privileged): Android's own screen does it
                startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            }
            click(Prefs.FILE_COUNTER_RESET) {
                CameraMenu(requireContext())
                    .setMessage(R.string.file_counter_reset_confirm)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        prefs.sp.edit().putInt(Prefs.FILE_COUNTER, 0).apply()
                        refreshSummaries()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
            findPreference<SwitchPreferenceCompat>(Prefs.GEOTAG)?.setOnPreferenceChangeListener { _, value ->
                val granted = requireContext().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (value == true && !granted) {
                    locationPermission.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                    false
                } else {
                    true
                }
            }
            for (key in listOf(Prefs.ARTIST, Prefs.COPYRIGHT)) {
                findPreference<EditTextPreference>(key)?.summaryProvider = Preference.SummaryProvider<EditTextPreference> {
                    it.text?.takeIf(String::isNotBlank) ?: getString(R.string.not_set)
                }
            }
            click(Prefs.ANDROID_SETTINGS) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            click(Prefs.RESET) {
                CameraMenu(requireContext())
                    .setMessage(R.string.reset_confirm)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        prefs.sp.edit().clear().apply()
                        prefs.applyTheme()
                        requireActivity().recreate()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
            val version = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0).versionName
            val ispFirmware = runCatching { File("/sys/class/camera/rear/rear_camfw").readText().trim() }
                .getOrNull()?.ifEmpty { null } ?: getString(R.string.unknown_value)
            findPreference<Preference>(Prefs.ABOUT)?.summary = getString(R.string.about_summary, version, ispFirmware)
        }

        override fun onResume() {
            super.onResume()
            preferenceManager.sharedPreferences?.registerOnSharedPreferenceChangeListener(this)
            refreshSummaries()
        }

        override fun onPause() {
            preferenceManager.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(this)
            super.onPause()
        }

        override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
            when (key) {
                Prefs.THEME -> prefs.applyTheme()
                Prefs.STORAGE_LOCATION -> refreshSummaries()
                "roll_length" -> prefs.resetRoll()
            }
        }

        private fun refreshSummaries() {
            val ctx = requireContext()
            val t = StorageTarget(ctx).current(prefs.saveToInternal)
            val free = t?.freeBytes()
            findPreference<Preference>(Prefs.STORAGE_INFO)?.summary = if (free == null) {
                getString(R.string.storage_info_none)
            } else {
                // JPEG-only estimate here; the viewfinder adds the DNG when RAW is on
                getString(R.string.storage_info_summary, Formatter.formatShortFileSize(ctx, free), (free / prefs.averageShotBytes).toInt())
            }
            findPreference<Preference>(Prefs.FILE_COUNTER_RESET)?.summary =
                getString(R.string.pref_file_counter_summary, "${CameraModel.shortName}_%04d.jpg".format(prefs.peekFileNumber()))
        }

        private fun click(key: String, action: () -> Unit) {
            findPreference<Preference>(key)?.setOnPreferenceClickListener {
                action()
                true
            }
        }
    }
}
