package com.example.pertemuan3.project

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.pertemuan3.R
import com.example.pertemuan3.service.SupabaseService
import kotlinx.coroutines.launch

class ProfileTabFragment : Fragment() {

    private lateinit var pbOrders: ProgressBar
    private lateinit var tvOrdersEmpty: TextView
    private lateinit var containerOrders: LinearLayout

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_profile_tab, container, false)

        val userPrefs = requireContext().getSharedPreferences("user_data", Context.MODE_PRIVATE)
        val userName = userPrefs.getString("username", "Customer")?.ifBlank { "Customer" } ?: "Customer"
        val userEmail = ProductQrHelper.getCurrentUserEmail(requireContext())

        view.findViewById<TextView>(R.id.tvProfileBannerName).text = userName
        view.findViewById<TextView>(R.id.tvProfileBannerEmail).text = userEmail
        view.findViewById<TextView>(R.id.tvProfileFieldName).text = userName
        view.findViewById<TextView>(R.id.tvProfileFieldEmail).text = userEmail

        pbOrders = view.findViewById(R.id.pbCustomerOrders)
        tvOrdersEmpty = view.findViewById(R.id.tvCustomerOrdersEmpty)
        containerOrders = view.findViewById(R.id.containerCustomerOrderHistory)

        view.findViewById<View>(R.id.btnRefreshCustomerOrders).setOnClickListener {
            loadCustomerOrders()
        }

        val switchDarkMode: SwitchCompat = view.findViewById(R.id.switchCustomerDarkMode)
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

        val btnLogout: Button = view.findViewById(R.id.btnLogoutAccount)
        btnLogout.setOnClickListener {
            val intent = Intent(requireContext(), MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
        }

        loadCustomerOrders()
        return view
    }

    override fun onResume() {
        super.onResume()
        loadCustomerOrders()
    }

    private fun loadCustomerOrders() {
        val email = ProductQrHelper.getCurrentUserEmail(requireContext())
        pbOrders.visibility = View.VISIBLE
        tvOrdersEmpty.visibility = View.GONE

        lifecycleScope.launch {
            SupabaseService.getOrdersByEmail(email) { jsonArray ->
                if (!isAdded) return@getOrdersByEmail
                pbOrders.visibility = View.GONE
                containerOrders.removeAllViews()

                if (jsonArray == null) {
                    tvOrdersEmpty.visibility = View.VISIBLE
                    tvOrdersEmpty.text = "Gagal memuat riwayat pesanan. Ketuk Muat Ulang."
                    return@getOrdersByEmail
                }

                if (jsonArray.length() == 0) {
                    tvOrdersEmpty.visibility = View.VISIBLE
                    tvOrdersEmpty.text = "Belum ada riwayat pesanan."
                    return@getOrdersByEmail
                }

                tvOrdersEmpty.visibility = View.GONE
                val inflater = LayoutInflater.from(requireContext())
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val itemName = obj.optString("item_name", "Produk")
                    val qty = obj.optInt("quantity", 1)
                    val totalPrice = obj.optDouble("total_price", obj.optString("total_price", "0").toDoubleOrNull() ?: 0.0)
                    val status = obj.optString("status", "pending").lowercase()
                    val createdAt = obj.optString("created_at", "").take(10)
                    val paymentMethod = obj.optString("payment_method", "").trim()

                    val card = inflater.inflate(R.layout.item_order_card, containerOrders, false)
                    card.findViewById<TextView>(R.id.tvOrderItemName).text = itemName
                    card.findViewById<TextView>(R.id.tvOrderCustomer).visibility = View.GONE
                    val infoParts = buildList {
                        add("Jumlah: $qty")
                        if (paymentMethod.isNotBlank()) add(paymentMethod)
                        if (createdAt.isNotBlank()) add(createdAt)
                    }
                    card.findViewById<TextView>(R.id.tvOrderQtyAndDate).text = infoParts.joinToString(" • ")
                    card.findViewById<TextView>(R.id.tvOrderTotalPrice).text = ProductQrHelper.formatRupiah(totalPrice)

                    val tvBadge: TextView = card.findViewById(R.id.tvOrderStatusBadge)
                    applyStatusStyle(tvBadge, status)
                    containerOrders.addView(card)
                }
            }
        }
    }

    private fun applyStatusStyle(badge: TextView, status: String) {
        badge.text = status.uppercase()
        when (status) {
            "selesai" -> {
                badge.setBackgroundResource(R.drawable.bg_badge_green)
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.simaju_green))
            }
            "dibatalkan" -> {
                badge.setBackgroundResource(R.drawable.bg_badge_danger)
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.merah_tua))
            }
            "diproses", "dikirim" -> {
                badge.setBackgroundResource(R.drawable.bg_badge_neutral)
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.simaju_green))
            }
            else -> {
                badge.setBackgroundResource(R.drawable.bg_badge_orange)
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.simaju_orange_text))
            }
        }
    }
}
