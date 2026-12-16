package com.example.pertemuan3.project

import android.content.Intent
import android.graphics.Typeface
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
        val tvProductDescription: TextView = findViewById(R.id.tvProductDescription)
        val tabManfaat: View = findViewById(R.id.tabManfaat)
        val tvTabManfaat: TextView = findViewById(R.id.tvTabManfaat)
        val indicatorManfaat: View = findViewById(R.id.indicatorManfaat)
        val tabCaraPakai: View = findViewById(R.id.tabCaraPakai)
        val tvTabCaraPakai: TextView = findViewById(R.id.tvTabCaraPakai)
        val indicatorCaraPakai: View = findViewById(R.id.indicatorCaraPakai)
        val tvTabContent: TextView = findViewById(R.id.tvTabContent)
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
        val productCategory = intent.getStringExtra("product_category")?.takeIf { it.isNotBlank() } ?: "Herbal"
        val productImageUrl = intent.getStringExtra("product_image_url")
        val fallbackImageRes = intent.getIntExtra("product_image", R.drawable.images)
        val rawDescription = intent.getStringExtra("product_description")?.trim().orEmpty()
        val rawBenefits = intent.getStringExtra("product_benefits")?.trim().orEmpty()
        val rawUsage = intent.getStringExtra("product_usage")?.trim().orEmpty()

        tvProductName.text = productName
        tvProductPrice.text = productPriceFormatted ?: ProductQrHelper.formatRupiah(productRawPrice)

        tvProductDescription.text = rawDescription.ifBlank {
            "$productName merupakan produk kategori $productCategory berkualitas yang tersedia di toko kami untuk mendukung kesehatan dan kebutuhan harian Anda."
        }

        val benefitsText = rawBenefits.ifBlank {
            "• Membantu menjaga stamina dan daya tahan tubuh secara alami\n" +
                "• Mendukung pemulihan tubuh dan kebugaran harian\n" +
                "• Praktis dikonsumsi sebagai bagian dari pola hidup sehat"
        }
        val usageText = rawUsage.ifBlank {
            "• Gunakan atau konsumsi sesuai aturan pakai pada kemasan $productName\n" +
                "• Simpan di tempat sejuk, kering, dan terhindar dari sinar matahari langsung\n" +
                "• Konsultasikan ke admin toko jika membutuhkan anjuran pemakaian khusus"
        }

        fun selectTab(showBenefits: Boolean) {
            val activeColor = ContextCompat.getColor(this, R.color.simaju_green)
            val inactiveColor = ContextCompat.getColor(this, R.color.simaju_text_secondary)
            if (showBenefits) {
                tvTabManfaat.setTextColor(activeColor)
                tvTabManfaat.setTypeface(null, Typeface.BOLD)
                indicatorManfaat.visibility = View.VISIBLE

                tvTabCaraPakai.setTextColor(inactiveColor)
                tvTabCaraPakai.setTypeface(null, Typeface.NORMAL)
                indicatorCaraPakai.visibility = View.INVISIBLE

                tvTabContent.text = benefitsText
            } else {
                tvTabManfaat.setTextColor(inactiveColor)
                tvTabManfaat.setTypeface(null, Typeface.NORMAL)
                indicatorManfaat.visibility = View.INVISIBLE

                tvTabCaraPakai.setTextColor(activeColor)
                tvTabCaraPakai.setTypeface(null, Typeface.BOLD)
                indicatorCaraPakai.visibility = View.VISIBLE

                tvTabContent.text = usageText
            }
        }

        selectTab(showBenefits = true)
        tabManfaat.setOnClickListener { selectTab(showBenefits = true) }
        tabCaraPakai.setOnClickListener { selectTab(showBenefits = false) }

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

            val confirmItem = OrderConfirmationHelper.ConfirmItem(
                productId = productId,
                productName = productName,
                unitPrice = productRawPrice,
                quantity = quantity,
                maxStock = productStock
            )
            OrderConfirmationHelper.show(
                context = this,
                scope = lifecycleScope,
                items = listOf(confirmItem)
            ) { updatedItems, paymentMethod ->
                val confirmedQty = updatedItems.firstOrNull()?.quantity ?: quantity
                quantity = confirmedQty
                tvQuantity.text = quantity.toString()

                val email = ProductQrHelper.getCurrentUserEmail(this)
                val totalPrice = productRawPrice * confirmedQty
                setActionsLoading(true, addingToCart = false)
                lifecycleScope.launch {
                    SupabaseService.addOrder(
                        email = email,
                        itemName = productName,
                        totalPrice = totalPrice,
                        status = "pending",
                        quantity = confirmedQty,
                        productId = productId,
                        paymentMethod = paymentMethod
                    ) { success, error ->
                        setActionsLoading(false, addingToCart = false)
                        if (success) {
                            productStock = (productStock - confirmedQty).coerceAtLeast(0)
                            if (quantity > productStock && productStock > 0) {
                                quantity = productStock
                                tvQuantity.text = quantity.toString()
                            }
                            updateStockUi()
                            Toast.makeText(
                                this@ProductDetailActivity,
                                "Pesanan $confirmedQty $productName berhasil dibuat (Pending • $paymentMethod)!",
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
