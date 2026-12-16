package com.example.pertemuan3.owner

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.pertemuan3.R
import com.example.pertemuan3.project.MainActivity
import com.example.pertemuan3.project.StoreMapActivity
import com.example.pertemuan3.service.SupabaseService
import kotlinx.coroutines.launch

class OwnerSettingsFragment : Fragment() {

    private lateinit var etStoreName: EditText
    private lateinit var etOpenTime: EditText
    private lateinit var etCloseTime: EditText
    private lateinit var btnSaveStoreSettings: Button

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_owner_settings, container, false)

        val switchDarkMode: SwitchCompat = view.findViewById(R.id.switchDarkMode)
        etStoreName = view.findViewById(R.id.etStoreName)
        etOpenTime = view.findViewById(R.id.etOpenTime)
        etCloseTime = view.findViewById(R.id.etCloseTime)
        btnSaveStoreSettings = view.findViewById(R.id.btnSaveStoreSettings)
        val btnOpenMap: Button = view.findViewById(R.id.btnOpenMapOwner)
        val btnLogout: Button = view.findViewById(R.id.btnOwnerLogout)

        val prefs = requireContext().getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
        val isDark = prefs.getBoolean("dark_mode", false)
        switchDarkMode.isChecked = isDark

        switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("dark_mode", isChecked).apply()
            if (isChecked) {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            } else {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }
        }

        val storePrefs = requireContext().getSharedPreferences("store_location", Context.MODE_PRIVATE)
        etStoreName.setText(storePrefs.getString("store_name", "Toko Herbal HPAI"))
        etOpenTime.setText(storePrefs.getString("open_time", "08:00"))
        etCloseTime.setText(storePrefs.getString("close_time", "20:00"))

        loadStoreSettingsFromSupabase()

        btnSaveStoreSettings.setOnClickListener {
            val name = etStoreName.text.toString().trim()
            val open = etOpenTime.text.toString().trim()
            val close = etCloseTime.text.toString().trim()

            if (name.isEmpty()) {
                etStoreName.error = "Nama toko wajib diisi"
                etStoreName.requestFocus()
                return@setOnClickListener
            }
            if (open.isEmpty() || close.isEmpty()) {
                Toast.makeText(requireContext(), "Jam buka dan jam tutup wajib diisi", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            btnSaveStoreSettings.isEnabled = false
            btnSaveStoreSettings.text = "Menyimpan..."

            lifecycleScope.launch {
                SupabaseService.saveStoreSettings(name, open, close) { success, error ->
                    if (!isAdded) return@saveStoreSettings
                    btnSaveStoreSettings.isEnabled = true
                    btnSaveStoreSettings.text = "Simpan Pengaturan Toko"

                    storePrefs.edit().apply {
                        putString("store_name", name)
                        putString("open_time", open)
                        putString("close_time", close)
                        apply()
                    }

                    if (success) {
                        Toast.makeText(requireContext(), "Pengaturan toko tersinkron ke Supabase!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            requireContext(),
                            "Gagal sinkron ke Supabase (${error ?: "offline"}), tersimpan lokal",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }

        btnOpenMap.setOnClickListener {
            val intent = Intent(requireContext(), StoreMapActivity::class.java).apply {
                putExtra("is_owner_mode", true)
            }
            startActivity(intent)
        }

        btnLogout.setOnClickListener {
            val intent = Intent(requireContext(), MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
        }

        return view
    }

    override fun onResume() {
        super.onResume()
        loadStoreSettingsFromSupabase()
    }

    private fun loadStoreSettingsFromSupabase() {
        lifecycleScope.launch {
            SupabaseService.getStoreSettings { obj ->
                if (!isAdded || obj == null) return@getStoreSettings
                val name = obj.optString("store_name", "").trim()
                val open = obj.optString("open_time", "").trim()
                val close = obj.optString("close_time", "").trim()
                if (name.isNotEmpty()) etStoreName.setText(name)
                if (open.isNotEmpty()) etOpenTime.setText(open)
                if (close.isNotEmpty()) etCloseTime.setText(close)

                requireContext().getSharedPreferences("store_location", Context.MODE_PRIVATE).edit()
                    .putString("store_name", name.ifEmpty { "Toko Herbal HPAI" })
                    .putString("open_time", open.ifEmpty { "08:00" })
                    .putString("close_time", close.ifEmpty { "20:00" })
                    .apply()
            }
        }
    }
}
