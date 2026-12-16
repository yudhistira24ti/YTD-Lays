package com.example.pertemuan3.owner

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.pertemuan3.R
import com.example.pertemuan3.project.ProductQrHelper
import com.example.pertemuan3.service.SupabaseService
import kotlinx.coroutines.launch

class OwnerOrdersFragment : Fragment() {

    private data class OrderItem(
        val id: String,
        val customerEmail: String,
        val itemName: String,
        val quantity: Int,
        val totalPrice: Double,
        val status: String,
        val createdAt: String,
        val paymentMethod: String = ""
    )

    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var containerFilters: LinearLayout
    private lateinit var containerOrders: LinearLayout
    private lateinit var pbLoading: ProgressBar
    private lateinit var tvEmpty: TextView

    private val allOrders = mutableListOf<OrderItem>()
    private val filterOptions = listOf("Semua", "pending", "diproses", "dikirim", "selesai", "dibatalkan")
    private var selectedFilter = "Semua"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_owner_orders, container, false)

        swipeRefresh = view.findViewById(R.id.swipeRefreshOwnerOrders)
        containerFilters = view.findViewById(R.id.containerOrderFilters)
        containerOrders = view.findViewById(R.id.containerOwnerOrders)
        pbLoading = view.findViewById(R.id.pbOwnerOrdersLoading)
        tvEmpty = view.findViewById(R.id.tvOwnerOrdersEmpty)

        swipeRefresh.setColorSchemeResources(R.color.simaju_green)
        swipeRefresh.setOnRefreshListener {
            loadOrders(fromPullToRefresh = true)
        }

        renderFilterChips()
        loadOrders(fromPullToRefresh = false)
        return view
    }

    override fun onResume() {
        super.onResume()
        loadOrders(fromPullToRefresh = false)
    }

    private fun renderFilterChips() {
        containerFilters.removeAllViews()
        val marginEnd = (8 * resources.displayMetrics.density).toInt()
        val padH = (16 * resources.displayMetrics.density).toInt()
        val heightPx = (36 * resources.displayMetrics.density).toInt()

        for (filter in filterOptions) {
            val isSelected = filter.equals(selectedFilter, ignoreCase = true)
            val chip = TextView(requireContext()).apply {
                text = filter.replaceFirstChar { it.uppercase() }
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(padH, 0, padH, 0)
                setBackgroundResource(if (isSelected) R.drawable.bg_primary_button else R.drawable.bg_tab_selected)
                setTextColor(
                    ContextCompat.getColor(
                        requireContext(),
                        if (isSelected) R.color.white else R.color.simaju_text_primary
                    )
                )
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, heightPx).apply {
                    this.marginEnd = marginEnd
                }
                setOnClickListener {
                    selectedFilter = filter
                    renderFilterChips()
                    renderOrders()
                }
            }
            containerFilters.addView(chip)
        }
    }

    private fun loadOrders(fromPullToRefresh: Boolean) {
        if (!fromPullToRefresh && allOrders.isEmpty()) {
            pbLoading.visibility = View.VISIBLE
            tvEmpty.visibility = View.GONE
        }

        lifecycleScope.launch {
            SupabaseService.getOrders { jsonArray ->
                if (!isAdded) return@getOrders
                pbLoading.visibility = View.GONE
                swipeRefresh.isRefreshing = false

                if (jsonArray == null) {
                    if (allOrders.isEmpty()) {
                        tvEmpty.visibility = View.VISIBLE
                        tvEmpty.text = "Gagal memuat pesanan dari Supabase. Tarik ke bawah untuk coba lagi."
                    } else {
                        Toast.makeText(requireContext(), "Gagal memperbarui pesanan", Toast.LENGTH_SHORT).show()
                    }
                    return@getOrders
                }

                allOrders.clear()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val id = obj.opt("id")?.toString().orEmpty()
                    val email = obj.optString("customer_email", "-")
                    val itemName = obj.optString("item_name", "Produk")
                    val qty = obj.optInt("quantity", 1)
                    val total = obj.optDouble("total_price", obj.optString("total_price", "0").toDoubleOrNull() ?: 0.0)
                    val status = obj.optString("status", "pending").lowercase()
                    val createdAt = obj.optString("created_at", "").take(10)
                    val paymentMethod = obj.optString("payment_method", "").trim()
                    if (id.isNotBlank()) {
                        allOrders.add(OrderItem(id, email, itemName, qty, total, status, createdAt, paymentMethod))
                    }
                }
                renderOrders()
            }
        }
    }

    private fun renderOrders() {
        if (!isAdded) return
        containerOrders.removeAllViews()

        val filtered = if (selectedFilter == "Semua") {
            allOrders
        } else {
            allOrders.filter { it.status.equals(selectedFilter, ignoreCase = true) }
        }

        if (filtered.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            tvEmpty.text = if (selectedFilter == "Semua") {
                "Belum ada pesanan masuk."
            } else {
                "Tidak ada pesanan dengan status '$selectedFilter'."
            }
            return
        }

        tvEmpty.visibility = View.GONE
        val inflater = LayoutInflater.from(requireContext())

        for (order in filtered) {
            val card = inflater.inflate(R.layout.item_order_card, containerOrders, false)
            card.findViewById<TextView>(R.id.tvOrderItemName).text = order.itemName
            card.findViewById<TextView>(R.id.tvOrderCustomer).text = "Pelanggan: ${order.customerEmail}"
            val infoParts = buildList {
                add("Jumlah: ${order.quantity}")
                if (order.paymentMethod.isNotBlank()) add(order.paymentMethod)
                if (order.createdAt.isNotBlank()) add(order.createdAt)
            }
            card.findViewById<TextView>(R.id.tvOrderQtyAndDate).text = infoParts.joinToString(" • ")
            card.findViewById<TextView>(R.id.tvOrderTotalPrice).text = ProductQrHelper.formatRupiah(order.totalPrice)

            val tvBadge: TextView = card.findViewById(R.id.tvOrderStatusBadge)
            applyStatusBadge(tvBadge, order.status)

            val layoutActions: View = card.findViewById(R.id.layoutOwnerOrderActions)
            val btnPrimary: Button = card.findViewById(R.id.btnOrderActionPrimary)
            val btnSecondary: Button = card.findViewById(R.id.btnOrderActionSecondary)

            when (order.status) {
                "pending" -> {
                    layoutActions.visibility = View.VISIBLE
                    btnPrimary.visibility = View.VISIBLE
                    btnSecondary.visibility = View.VISIBLE
                    btnPrimary.text = "Proses"
                    btnPrimary.setOnClickListener { changeStatus(order.id, "diproses") }
                    btnSecondary.text = "Batalkan"
                    btnSecondary.setOnClickListener { changeStatus(order.id, "dibatalkan") }
                }
                "diproses" -> {
                    layoutActions.visibility = View.VISIBLE
                    btnPrimary.visibility = View.VISIBLE
                    btnSecondary.visibility = View.VISIBLE
                    btnPrimary.text = "Kirim"
                    btnPrimary.setOnClickListener { changeStatus(order.id, "dikirim") }
                    btnSecondary.text = "Batalkan"
                    btnSecondary.setOnClickListener { changeStatus(order.id, "dibatalkan") }
                }
                "dikirim" -> {
                    layoutActions.visibility = View.VISIBLE
                    btnPrimary.visibility = View.VISIBLE
                    btnSecondary.visibility = View.GONE
                    btnPrimary.text = "Selesai"
                    btnPrimary.setOnClickListener { changeStatus(order.id, "selesai") }
                }
                else -> {
                    layoutActions.visibility = View.GONE
                }
            }

            containerOrders.addView(card)
        }
    }

    private fun changeStatus(orderId: String, newStatus: String) {
        pbLoading.visibility = View.VISIBLE
        lifecycleScope.launch {
            SupabaseService.updateOrderStatus(orderId, newStatus) { success, error ->
                if (!isAdded) return@updateOrderStatus
                pbLoading.visibility = View.GONE
                if (success) {
                    Toast.makeText(requireContext(), "Status diperbarui ke $newStatus", Toast.LENGTH_SHORT).show()
                    loadOrders(fromPullToRefresh = false)
                } else {
                    Toast.makeText(requireContext(), "Gagal update status: ${error ?: "kesalahan"}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun applyStatusBadge(badge: TextView, status: String) {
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
