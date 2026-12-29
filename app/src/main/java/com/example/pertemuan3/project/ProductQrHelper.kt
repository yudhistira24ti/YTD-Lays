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
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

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
        if (targetName.startsWith("{")) {
            try {
                val json = JSONObject(targetName)
                targetName = json.optString("name", targetName).trim()
            } catch (_: Exception) {
            }
        }

        val localMatch = loadedProducts.firstOrNull {
            it.name.equals(targetName, ignoreCase = true)
        }
        if (localMatch != null) {
            openProductDetail(context, localMatch)
            return
        }

        // Cari langsung di Supabase
        fragment.lifecycleScope.launch {
            SupabaseService.getProducts { jsonArray ->
                if (!fragment.isAdded) return@getProducts
                val ctx = fragment.requireContext()

                if (jsonArray != null) {
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val name = obj.optString("name", "").trim()
                        if (name.equals(targetName, ignoreCase = true)) {
                            val id = obj.opt("id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }
                            val rawPrice = obj.optDouble("price", obj.optString("price", "0").toDoubleOrNull() ?: 0.0)
                            val stock = obj.optInt("stock", obj.optString("stock", "0").toIntOrNull() ?: 0)
                            val category = obj.optString("category", "Herbal")
                            val imageUrl = obj.optString("image_url", "").takeIf { it != "null" && it.isNotBlank() }
                            val description = obj.optString("description", "").takeIf { it != "null" }?.trim().orEmpty()
                            val benefits = obj.optString("benefits", "").takeIf { it != "null" }?.trim().orEmpty()
                            val usage = obj.optString("usage_instructions", "").takeIf { it != "null" }?.trim().orEmpty()
                        val model = ProductModel(
                                name = name,
                                price = formatRupiah(rawPrice),
                                stock = stock.toString(),
                                imageRes = resolveProductDrawable(name, category),
                                id = id,
                                rawPrice = rawPrice,
                                rawStock = stock,
                                category = category,
                                imageUrl = imageUrl,
                                description = description,
                                benefits = benefits,
                                usageInstructions = usage
                            )
                            openProductDetail(ctx, model)
                            return@getProducts
                        }
                    }
                    Toast.makeText(ctx, "Produk '$targetName' tidak ditemukan di katalog", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, "Gagal terhubung ke server untuk mencari produk", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun openProductDetail(context: Context, product: ProductModel) {
        val intent = Intent(context, ProductDetailActivity::class.java).apply {
            putExtra("product_id", product.id)
            putExtra("product_name", product.name)
            putExtra("product_price", product.price)
            putExtra("product_raw_price", product.rawPrice)
            putExtra("product_stock", product.rawStock)
            putExtra("product_category", product.category)
            putExtra("product_image_url", product.imageUrl)
            putExtra("product_image", product.imageRes)
            putExtra("product_description", product.description)
            putExtra("product_benefits", product.benefits)
            putExtra("product_usage", product.usageInstructions)
        }
        context.startActivity(intent)
    }

    fun resolveProductDrawable(name: String, category: String = ""): Int {
        val text = "${name.lowercase()} ${category.lowercase()}"
        return when {
            text.contains("etta") || text.contains("goat") || text.contains("susu") || text.contains("egm") ->
                R.drawable.images_susu
            text.contains("coffee") || text.contains("kopi") || text.contains("sevel") || text.contains("coklat") || text.contains("teh") || text.contains("minuman") ->
                R.drawable.images_kopi
            text.contains("minyak") || text.contains("mhs") || text.contains("sinergi") || text.contains("zaitun") || text.contains("pasta") || text.contains("sabun") || text.contains("perawatan") ->
                R.drawable.images_minyak
            else ->
                R.drawable.images
        }
    }

    fun formatRupiah(price: Double): String {
        val formatter = NumberFormat.getNumberInstance(Locale("in", "ID"))
        formatter.maximumFractionDigits = 0
        return "Rp ${formatter.format(price)}"
    }

    fun getCurrentUserEmail(context: Context): String {
        val pref = context.getSharedPreferences("user_data", Context.MODE_PRIVATE)
        val email = pref.getString("email", "")?.trim().orEmpty()
        if (email.isNotEmpty()) return email
        val username = pref.getString("username", "")?.trim().orEmpty()
        return username.ifEmpty { "customer@maduherbal.com" }
    }
}
