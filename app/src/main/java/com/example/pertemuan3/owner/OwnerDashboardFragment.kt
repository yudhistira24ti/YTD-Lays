package com.example.pertemuan3.owner

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.pertemuan3.R
import com.example.pertemuan3.project.ProductQrHelper
import com.example.pertemuan3.service.SupabaseService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OwnerDashboardFragment : Fragment() {

    private lateinit var pbLoading: ProgressBar
    private lateinit var tvActiveOrdersCount: TextView
    private lateinit var tvCompletedOrdersCount: TextView
    private lateinit var tvTotalRevenue: TextView
    private lateinit var tvTodayOrdersCount: TextView
    private lateinit var tvPendingOrdersCount: TextView
    private lateinit var tvTotalProductsCount: TextView
    private lateinit var tvLowStockProductsCount: TextView
    private lateinit var tvStoreName: TextView
    private lateinit var tvStoreHours: TextView
    private lateinit var containerRecentOrders: LinearLayout

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_owner_dashboard, container, false)

        pbLoading = view.findViewById(R.id.pbDashboardLoading)
        tvActiveOrdersCount = view.findViewById(R.id.tvActiveOrdersCount)
        tvCompletedOrdersCount = view.findViewById(R.id.tvCompletedOrdersCount)
        tvTotalRevenue = view.findViewById(R.id.tvTotalRevenue)
        tvTodayOrdersCount = view.findViewById(R.id.tvTodayOrdersCount)
        tvPendingOrdersCount = view.findViewById(R.id.tvPendingOrdersCount)
        tvTotalProductsCount = view.findViewById(R.id.tvTotalProductsCount)
        tvLowStockProductsCount = view.findViewById(R.id.tvLowStockProductsCount)
        tvStoreName = view.findViewById(R.id.tvDashboardStoreName)
        tvStoreHours = view.findViewById(R.id.tvDashboardStoreHours)
        containerRecentOrders = view.findViewById(R.id.containerRecentOrders)

        loadDashboardData()
        return view
    }

    override fun onResume() {
        super.onResume()
        loadDashboardData()
    }

    private fun loadDashboardData() {
        pbLoading.visibility = View.VISIBLE
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        val storePrefs = requireContext().getSharedPreferences("store_location", Context.MODE_PRIVATE)
        tvStoreName.text = storePrefs.getString("store_name", "Toko Herbal HPAI")
        tvStoreHours.text = "${storePrefs.getString("open_time", "08:00")} – ${storePrefs.getString("close_time", "20:00")}"

        lifecycleScope.launch {
            SupabaseService.getStoreSettings { obj ->
                if (!isAdded || obj == null) return@getStoreSettings
                val name = obj.optString("store_name", "").trim().ifEmpty { "Toko Herbal HPAI" }
                val open = obj.optString("open_time", "").trim().ifEmpty { "08:00" }
                val close = obj.optString("close_time", "").trim().ifEmpty { "20:00" }
                tvStoreName.text = name
                tvStoreHours.text = "$open – $close"
            }

            SupabaseService.getProducts { productsArr ->
                if (!isAdded) return@getProducts
                if (productsArr != null) {
                    tvTotalProductsCount.text = productsArr.length().toString()
                    var lowStock = 0
                    for (i in 0 until productsArr.length()) {
                        val stock = productsArr.getJSONObject(i).optInt("stock", 0)
                        if (stock < 5) lowStock++
                    }
                    tvLowStockProductsCount.text = lowStock.toString()
                }
            }

            SupabaseService.getOrders { ordersArr ->
                if (!isAdded) return@getOrders
                pbLoading.visibility = View.GONE

                if (ordersArr == null) {
                    Toast.makeText(requireContext(), "Gagal memuat ringkasan pesanan dari Supabase", Toast.LENGTH_SHORT).show()
                    return@getOrders
                }

                var activeCount = 0
                var completedCount = 0
                var pendingCount = 0
                var todayCount = 0
                var totalRevenue = 0.0

                containerRecentOrders.removeAllViews()
                val inflater = LayoutInflater.from(requireContext())

                for (i in 0 until ordersArr.length()) {
                    val obj = ordersArr.getJSONObject(i)
                    val status = obj.optString("status", "pending").lowercase()
                    val price = obj.optDouble("total_price", obj.optString("total_price", "0").toDoubleOrNull() ?: 0.0)
                    val createdAt = obj.optString("created_at", "")

                    if (createdAt.startsWith(todayDate)) {
                        todayCount++
                    }
                    when (status) {
                        "pending" -> {
                            pendingCount++
                            activeCount++
                        }
                        "diproses", "dikirim" -> activeCount++
                        "selesai" -> {
                            completedCount++
                            totalRevenue += price
                        }
                    }

                    if (i < 5) {
                        val card = inflater.inflate(R.layout.item_order_card, containerRecentOrders, false)
                        card.findViewById<TextView>(R.id.tvOrderItemName).text = obj.optString("item_name", "Produk")
                        card.findViewById<TextView>(R.id.tvOrderCustomer).text = obj.optString("customer_email", "-")
                        val qty = obj.optInt("quantity", 1)
                        val paymentMethod = obj.optString("payment_method", "").trim()
                        card.findViewById<TextView>(R.id.tvOrderQtyAndDate).text =
                            if (paymentMethod.isNotBlank()) "Jumlah: $qty • $paymentMethod" else "Jumlah: $qty"
                        card.findViewById<TextView>(R.id.tvOrderTotalPrice).text = ProductQrHelper.formatRupiah(price)
                        val tvBadge = card.findViewById<TextView>(R.id.tvOrderStatusBadge)
                        tvBadge.text = status.uppercase()
                        if (status == "selesai") {
                            tvBadge.setBackgroundResource(R.drawable.bg_badge_green)
                            tvBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.simaju_green))
                        }
                        containerRecentOrders.addView(card)
                    }
                }

                if (ordersArr.length() == 0) {
                    val emptyTv = TextView(requireContext()).apply {
                        text = "Belum ada pesanan masuk."
                        textSize = 13f
                        setTextColor(ContextCompat.getColor(requireContext(), R.color.simaju_text_secondary))
                    }
                    containerRecentOrders.addView(emptyTv)
                }

                tvActiveOrdersCount.text = activeCount.toString()
                tvCompletedOrdersCount.text = completedCount.toString()
                tvPendingOrdersCount.text = pendingCount.toString()
                tvTodayOrdersCount.text = todayCount.toString()
                tvTotalRevenue.text = ProductQrHelper.formatRupiah(totalRevenue)
            }
        }
    }
}
