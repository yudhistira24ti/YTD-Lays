package com.example.pertemuan3.project

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.pertemuan3.R
import com.example.pertemuan3.service.SupabaseService
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

object ProductQrHelper {

    fun buildScanOptions(): ScanOptions {
        return ScanOptions().apply {
            setCaptureActivity(PortraitCaptureActivity::class.java)
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Arahkan kamera ke QR Code produk HPAI")
            setCameraId(0)
            setBeepEnabled(true)
            setBarcodeImageEnabled(false)
            setOrientationLocked(true)
        }
    }

    fun handleScannedContent(
        fragment: Fragment,
        rawContent: String,
        loadedProducts: List<ProductModel> = emptyList()
    ) {
        if (!fragment.isAdded) return
        val context = fragment.requireContext()

        var targetName = rawContent.trim()
        var fallbackPrice: String? = null

        if (targetName.startsWith("{")) {
            try {
                val json = JSONObject(targetName)
                targetName = json.optString("name", targetName).trim()
                fallbackPrice = json.optString("price", "").takeIf { it.isNotBlank() }
            } catch (_: Exception) {
            }
        }

        val localMatch = loadedProducts.firstOrNull {
            it.name.equals(targetName, ignoreCase = true)
        }
        if (localMatch != null) {
            openProductDetail(context, localMatch.name, localMatch.price, localMatch.imageRes)
            return
        }

        // Cari di Supabase + cache lokal jika belum dimuat (misal dari tab Beranda)
        fragment.lifecycleScope.launch {
            SupabaseService.getProducts { jsonArray ->
                if (!fragment.isAdded) return@getProducts
                val ctx = fragment.requireContext()

                if (jsonArray != null) {
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val name = obj.optString("name", "").trim()
                        if (name.equals(targetName, ignoreCase = true)) {
                            val price = "Rp " + obj.optString("price", "0")
                            openProductDetail(ctx, name, price, R.drawable.images)
                            return@getProducts
                        }
                    }
                }

                val prefs = ctx.getSharedPreferences("products_prefs", Context.MODE_PRIVATE)
                val rawJson = prefs.getString("local_products_json", "[]") ?: "[]"
                val localArray = JSONArray(rawJson)
                for (i in 0 until localArray.length()) {
                    val obj = localArray.getJSONObject(i)
                    val name = obj.optString("name", "").trim()
                    if (name.equals(targetName, ignoreCase = true)) {
                        val price = "Rp " + obj.optString("price", "0")
                        openProductDetail(ctx, name, price, R.drawable.images)
                        return@getProducts
                    }
                }

                if (!fallbackPrice.isNullOrBlank()) {
                    openProductDetail(ctx, targetName, fallbackPrice, R.drawable.images)
                } else {
                    Toast.makeText(ctx, "Produk '$targetName' tidak ditemukan di katalog", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun openProductDetail(context: Context, name: String, price: String, imageRes: Int) {
        val intent = Intent(context, ProductDetailActivity::class.java).apply {
            putExtra("product_name", name)
            putExtra("product_price", price)
            putExtra("product_image", imageRes)
        }
        context.startActivity(intent)
    }
}
