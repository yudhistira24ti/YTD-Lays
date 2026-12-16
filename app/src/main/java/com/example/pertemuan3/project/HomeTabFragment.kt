package com.example.pertemuan3.project

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.pertemuan3.R
import com.example.pertemuan3.service.SupabaseService
import com.journeyapps.barcodescanner.ScanContract
import kotlinx.coroutines.launch

class HomeTabFragment : Fragment() {

    private lateinit var tvStoreName: TextView
    private lateinit var tvStoreHours: TextView

    private val qrScannerLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents != null) {
            ProductQrHelper.handleScannedContent(this, result.contents)
        } else if (isAdded) {
            Toast.makeText(requireContext(), "Scan QR dibatalkan", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_home_tab, container, false)

        tvStoreName = view.findViewById(R.id.tvStoreName)
        tvStoreHours = view.findViewById(R.id.tvStoreHours)
        val btnLihatLokasi: TextView = view.findViewById(R.id.btnLihatLokasi)
        val btnScanQr: View = view.findViewById(R.id.btnScanQrHome)

        btnScanQr.setOnClickListener {
            qrScannerLauncher.launch(ProductQrHelper.buildScanOptions())
        }

        renderLocalStoreSettings()
        loadStoreSettingsFromSupabase()

        btnLihatLokasi.setOnClickListener {
            val intent = Intent(requireContext(), StoreMapActivity::class.java).apply {
                putExtra("is_owner_mode", false)
            }
            startActivity(intent)
        }

        return view
    }

    override fun onResume() {
        super.onResume()
        loadStoreSettingsFromSupabase()
    }

    private fun renderLocalStoreSettings() {
        val prefs = requireContext().getSharedPreferences("store_location", Context.MODE_PRIVATE)
        val storeName = prefs.getString("store_name", "Toko Herbal HPAI")
        val openTime = prefs.getString("open_time", "08:00")
        val closeTime = prefs.getString("close_time", "20:00")

        tvStoreName.text = storeName
        tvStoreHours.text = "Buka • $openTime–$closeTime"
    }

    private fun loadStoreSettingsFromSupabase() {
        lifecycleScope.launch {
            SupabaseService.getStoreSettings { obj ->
                if (!isAdded || obj == null) return@getStoreSettings
                val storeName = obj.optString("store_name", "").trim().ifEmpty { "Toko Herbal HPAI" }
                val openTime = obj.optString("open_time", "").trim().ifEmpty { "08:00" }
                val closeTime = obj.optString("close_time", "").trim().ifEmpty { "20:00" }

                tvStoreName.text = storeName
                tvStoreHours.text = "Buka • $openTime–$closeTime"

                requireContext().getSharedPreferences("store_location", Context.MODE_PRIVATE).edit()
                    .putString("store_name", storeName)
                    .putString("open_time", openTime)
                    .putString("close_time", closeTime)
                    .apply()
            }
        }
    }
}
