package com.example.pertemuan3.project

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.pertemuan3.R
import com.example.pertemuan3.service.SupabaseService
import kotlinx.coroutines.launch

class ProductDetailActivity : AppCompatActivity() {

    private var quantity = 1
    private var productStock = 0
    private var productRawPrice = 0.0
    private var productId: String? = null
    private var productName: String = ""

    private lateinit var tvProductStockBadge: TextView
    private lateinit var tvQuantity: TextView
    private lateinit var btnAddToCart: Button
    private lateinit var btnBuyNow: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_product_detail)

        val headerView: View = findViewById(R.id.productDetailHeader)
        val bottomAction: View = findViewById(R.id.bottomActionLayout)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.productDetailRoot)) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            headerView.updatePadding(top = systemBars.top + 10)
            bottomAction.updatePadding(bottom = systemBars.bottom + 12)
            insets
        }

        val btnBack: ImageView = findViewById(R.id.btnBack)
        val btnShare: ImageView = findViewById(R.id.btnShare)
        val ivProductImage: ImageView = findViewById(R.id.ivProductImage)
        val tvProductName: TextView = findViewById(R.id.tvProductName)
        val tvProductPrice: TextView = findViewById(R.id.tvProductPrice)
        tvProductStockBadge = findViewById(R.id.tvProductStockBadge)
        tvQuantity = findViewById(R.id.tvQuantity)
        val btnMinus: Button = findViewById(R.id.btnMinus)
        val btnPlus: Button = findViewById(R.id.btnPlus)
        btnAddToCart = findViewById(R.id.btnAddToCart)
        btnBuyNow = findViewById(R.id.btnBuyNow)

        // Data asli produk dari Intent
        productId = intent.getStringExtra("product_id")
        productName = intent.getStringExtra("product_name") ?: "Produk Herbal"
        val productPriceFormatted = intent.getStringExtra("product_price")
        productRawPrice = intent.getDoubleExtra("product_raw_price", -1.0)
        if (productRawPrice < 0) {
            productRawPrice = parsePrice(productPriceFormatted)
        }
        productStock = intent.getIntExtra("product_stock", 0)
        val productImageUrl = intent.getStringExtra("product_image_url")
        val fallbackImageRes = intent.getIntExtra("product_image", R.drawable.images)

        tvProductName.text = productName
        tvProductPrice.text = productPriceFormatted ?: ProductQrHelper.formatRupiah(productRawPrice)

        val validUrl = productImageUrl?.takeIf { it.isNotBlank() }
        if (validUrl != null) {
            Glide.with(this)
                .load(validUrl)
                .placeholder(fallbackImageRes)
                .error(fallbackImageRes)
                .centerCrop()
                .into(ivProductImage)
        } else {
            ivProductImage.setImageResource(fallbackImageRes)
        }

        updateStockUi()

        btnBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        btnShare.setOnClickListener {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Cek produk $productName (${tvProductPrice.text}) di aplikasi Madu Herbal!"
                )
            }
            startActivity(Intent.createChooser(shareIntent, "Bagikan Produk"))
        }

        btnMinus.setOnClickListener {
            if (quantity > 1) {
                quantity--
                tvQuantity.text = quantity.toString()
            }
        }

        btnPlus.setOnClickListener {
            if (productStock <= 0) {
                Toast.makeText(this, "Stok produk habis", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (quantity < productStock) {
                quantity++
                tvQuantity.text = quantity.toString()
            } else {
                Toast.makeText(this, "Maksimal pembelian sesuai stok ($productStock)", Toast.LENGTH_SHORT).show()
            }
        }

        btnAddToCart.setOnClickListener {
            if (productStock <= 0) {
                Toast.makeText(this, "Maaf, stok produk habis", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (quantity > productStock) {
                Toast.makeText(this, "Jumlah melebihi stok tersedia ($productStock)", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val email = ProductQrHelper.getCurrentUserEmail(this)
            setActionsLoading(true, addingToCart = true)
            lifecycleScope.launch {
                SupabaseService.addToCart(
                    userEmail = email,
                    productId = productId,
                    productName = productName,
                    price = productRawPrice,
                    quantity = quantity
                ) { success, error ->
                    setActionsLoading(false, addingToCart = true)
                    if (success) {
                        Toast.makeText(
                            this@ProductDetailActivity,
                            "$quantity $productName ditambahkan ke keranjang",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            this@ProductDetailActivity,
                            "Gagal menambah ke keranjang: ${error ?: "kesalahan jaringan"}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }

        btnBuyNow.setOnClickListener {
            if (productStock <= 0) {
                Toast.makeText(this, "Maaf, stok produk habis", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (quantity > productStock) {
                Toast.makeText(this, "Jumlah melebihi stok tersedia ($productStock)", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val email = ProductQrHelper.getCurrentUserEmail(this)
            val totalPrice = productRawPrice * quantity
            setActionsLoading(true, addingToCart = false)
            lifecycleScope.launch {
                SupabaseService.addOrder(
                    email = email,
                    itemName = productName,
                    totalPrice = totalPrice,
                    status = "pending",
                    quantity = quantity,
                    productId = productId
                ) { success, error ->
                    setActionsLoading(false, addingToCart = false)
                    if (success) {
                        productStock = (productStock - quantity).coerceAtLeast(0)
                        if (quantity > productStock && productStock > 0) {
                            quantity = productStock
                            tvQuantity.text = quantity.toString()
                        }
                        updateStockUi()
                        Toast.makeText(
                            this@ProductDetailActivity,
                            "Pesanan $quantity $productName berhasil dibuat (Pending)!",
                            Toast.LENGTH_LONG
                        ).show()
                        finish()
                    } else {
                        Toast.makeText(
                            this@ProductDetailActivity,
                            "Gagal membuat pesanan: ${error ?: "kesalahan jaringan"}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    private fun updateStockUi() {
        if (productStock <= 0) {
            tvProductStockBadge.text = "● Stok Habis"
            tvProductStockBadge.setTextColor(ContextCompat.getColor(this, R.color.merah_tua))
            btnAddToCart.isEnabled = false
            btnBuyNow.isEnabled = false
            btnAddToCart.alpha = 0.5f
            btnBuyNow.alpha = 0.5f
        } else {
            tvProductStockBadge.text = "● Stok: $productStock"
            tvProductStockBadge.setTextColor(ContextCompat.getColor(this, R.color.simaju_green))
            btnAddToCart.isEnabled = true
            btnBuyNow.isEnabled = true
            btnAddToCart.alpha = 1.0f
            btnBuyNow.alpha = 1.0f
        }
    }

    private fun setActionsLoading(loading: Boolean, addingToCart: Boolean) {
        btnAddToCart.isEnabled = !loading && productStock > 0
        btnBuyNow.isEnabled = !loading && productStock > 0
        if (loading) {
            if (addingToCart) btnAddToCart.text = "Menyimpan..." else btnBuyNow.text = "Memproses..."
        } else {
            btnAddToCart.text = "+ Keranjang"
            btnBuyNow.text = "Beli Sekarang"
        }
    }

    private fun parsePrice(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val cleaned = raw.replace("Rp", "", ignoreCase = true)
            .replace(".", "")
            .replace(",", ".")
            .trim()
        return cleaned.toDoubleOrNull() ?: 0.0
    }
}
