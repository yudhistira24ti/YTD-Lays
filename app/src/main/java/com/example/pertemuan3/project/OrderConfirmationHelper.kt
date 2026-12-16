package com.example.pertemuan3.project

import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.LifecycleCoroutineScope
import com.example.pertemuan3.R
import com.example.pertemuan3.service.SupabaseService
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

object OrderConfirmationHelper {

    data class ConfirmItem(
        val cartItemId: String = "",
        val productId: String? = null,
        val productName: String,
        val unitPrice: Double,
        var quantity: Int,
        val maxStock: Int? = null
    )

    private const val DEFAULT_LAT = -7.7956
    private const val DEFAULT_LNG = 110.3695

    fun show(
        context: Context,
        scope: LifecycleCoroutineScope,
        items: List<ConfirmItem>,
        onConfirmed: (updatedItems: List<ConfirmItem>, paymentMethod: String) -> Unit
    ) {
        if (items.isEmpty()) return

        val mutableItems = items.map { it.copy() }
        val dialog = BottomSheetDialog(context)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_order_confirmation, null)
        dialog.setContentView(view)

        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                BottomSheetBehavior.from(it).state = BottomSheetBehavior.STATE_EXPANDED
            }
        }

        val tvStoreName: TextView = view.findViewById(R.id.tvConfirmStoreName)
        val tvStoreHours: TextView = view.findViewById(R.id.tvConfirmStoreHours)
        val tvStoreAddress: TextView = view.findViewById(R.id.tvConfirmStoreAddress)
        val tvViewMap: TextView = view.findViewById(R.id.tvConfirmViewMap)
        val containerItems: LinearLayout = view.findViewById(R.id.containerConfirmItems)
        val rgPayment: RadioGroup = view.findViewById(R.id.rgPaymentMethod)
        val tvTransferNote: TextView = view.findViewById(R.id.tvTransferNote)
        val tvTotalPrice: TextView = view.findViewById(R.id.tvConfirmTotalPrice)
        val btnCancel: Button = view.findViewById(R.id.btnConfirmCancel)
        val btnSubmit: Button = view.findViewById(R.id.btnConfirmSubmit)

        // 1. Load store info from SharedPreferences (same source as StoreMapActivity & HomeTabFragment)
        val prefs = context.getSharedPreferences("store_location", Context.MODE_PRIVATE)
        val storeName = prefs.getString("store_name", "Toko Herbal HPAI") ?: "Toko Herbal HPAI"
        val openTime = prefs.getString("open_time", "08:00") ?: "08:00"
        val closeTime = prefs.getString("close_time", "20:00") ?: "20:00"
        val lat = prefs.getFloat("store_lat", DEFAULT_LAT.toFloat()).toDouble()
        val lng = prefs.getFloat("store_lng", DEFAULT_LNG.toFloat()).toDouble()

        tvStoreName.text = storeName
        tvStoreHours.text = "Buka • $openTime–$closeTime"
        tvStoreAddress.text = "Koordinat: ${String.format(Locale.US, "%.4f, %.4f", lat, lng)}"

        // Refresh store settings from Supabase if available
        scope.launch {
            SupabaseService.getStoreSettings { obj ->
                if (!dialog.isShowing || obj == null) return@getStoreSettings
                val remoteName = obj.optString("store_name", "").trim()
                val remoteOpen = obj.optString("open_time", "").trim()
                val remoteClose = obj.optString("close_time", "").trim()
                if (remoteName.isNotEmpty()) tvStoreName.text = remoteName
                if (remoteOpen.isNotEmpty() && remoteClose.isNotEmpty()) {
                    tvStoreHours.text = "Buka • $remoteOpen–$remoteClose"
                }
            }
        }

        // Resolve human-readable address from Google Maps coordinates
        scope.launch {
            val resolved = resolveAddress(context, lat, lng)
            if (dialog.isShowing && !resolved.isNullOrBlank()) {
                tvStoreAddress.text = resolved
            }
        }

        tvViewMap.setOnClickListener {
            val intent = Intent(context, StoreMapActivity::class.java).apply {
                putExtra("is_owner_mode", false)
            }
            context.startActivity(intent)
        }

        // 2. Render items with quantity controls
        fun updateTotal() {
            val total = mutableItems.sumOf { it.unitPrice * it.quantity }
            tvTotalPrice.text = ProductQrHelper.formatRupiah(total)
        }

        val inflater = LayoutInflater.from(context)
        for (item in mutableItems) {
            val row = inflater.inflate(R.layout.item_checkout_confirm, containerItems, false)
            val tvName: TextView = row.findViewById(R.id.tvConfirmItemName)
            val tvUnitPrice: TextView = row.findViewById(R.id.tvConfirmItemUnitPrice)
            val btnMinus: Button = row.findViewById(R.id.btnConfirmMinus)
            val tvQty: TextView = row.findViewById(R.id.tvConfirmQty)
            val btnPlus: Button = row.findViewById(R.id.btnConfirmPlus)
            val tvSubtotal: TextView = row.findViewById(R.id.tvConfirmItemSubtotal)

            fun refreshRow() {
                tvQty.text = item.quantity.toString()
                tvSubtotal.text = "Subtotal: ${ProductQrHelper.formatRupiah(item.unitPrice * item.quantity)}"
                updateTotal()
            }

            tvName.text = item.productName
            tvUnitPrice.text = "${ProductQrHelper.formatRupiah(item.unitPrice)} / pcs"
            refreshRow()

            btnMinus.setOnClickListener {
                if (item.quantity > 1) {
                    item.quantity--
                    refreshRow()
                }
            }

            btnPlus.setOnClickListener {
                val max = item.maxStock
                if (max != null && item.quantity >= max) {
                    Toast.makeText(context, "Maksimal pembelian sesuai stok ($max)", Toast.LENGTH_SHORT).show()
                } else {
                    item.quantity++
                    refreshRow()
                }
            }

            containerItems.addView(row)
        }

        updateTotal()

        // 3. Payment method selection (Cash / Transfer)
        rgPayment.setOnCheckedChangeListener { _, checkedId ->
            tvTransferNote.visibility = if (checkedId == R.id.rbPaymentTransfer) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSubmit.setOnClickListener {
            val paymentMethod = if (rgPayment.checkedRadioButtonId == R.id.rbPaymentTransfer) {
                "Transfer (TF)"
            } else {
                "Cash"
            }
            dialog.dismiss()
            onConfirmed(mutableItems, paymentMethod)
        }

        dialog.show()
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveAddress(context: Context, lat: Double, lng: Double): String? {
        return withContext(Dispatchers.IO) {
            try {
                if (!Geocoder.isPresent()) return@withContext null
                val geocoder = Geocoder(context, Locale("id", "ID"))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lng, 1) { addresses ->
                            val line = addresses.firstOrNull()?.getAddressLine(0)
                            if (cont.isActive) cont.resume(line)
                        }
                    }
                } else {
                    geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()?.getAddressLine(0)
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
