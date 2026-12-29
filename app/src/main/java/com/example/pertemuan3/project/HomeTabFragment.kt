package com.example.pertemuan3.project

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.pertemuan3.R
import com.example.pertemuan3.service.SupabaseService
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.journeyapps.barcodescanner.ScanContract
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.Calendar

class HomeTabFragment : Fragment() {

    private data class CustomerNotification(
        val key: String,
        val icon: String,
        val title: String,
        val message: String,
        val tag: String,
        val statusType: String,
        val date: String
    )

    private lateinit var nestedScrollView: NestedScrollView
    private lateinit var tvAvatarInitial: TextView
    private lateinit var tvGreetingTime: TextView
    private lateinit var tvUserName: TextView
    private lateinit var btnNotification: View
    private lateinit var tvNotificationBadge: TextView
    private lateinit var etSearchHome: EditText
    private lateinit var ivClearSearchHome: ImageView
    private lateinit var cardPromoBanner: View
    private lateinit var containerCategories: LinearLayout
    private lateinit var tvStoreName: TextView
    private lateinit var tvStoreHours: TextView
    private lateinit var tvProductsTitle: TextView
    private lateinit var tvProductsSubtitle: TextView
    private lateinit var tvSeeAllCatalog: TextView
    private lateinit var pbProductsLoading: ProgressBar
    private lateinit var layoutProductsStatus: View
    private lateinit var tvProductsStatus: TextView
    private lateinit var btnRetryProducts: Button
    private lateinit var rvHomeProducts: RecyclerView

    private val allProducts = mutableListOf<ProductModel>()
    private val displayedProducts = mutableListOf<ProductModel>()
    private lateinit var productAdapter: ProductAdapter

    private val categoryList = mutableListOf("Semua", "Madu", "Minuman", "Suplemen")
    private var selectedCategory: String = "Semua"
    private var currentSearchQuery: String = ""

    private val notificationsList = mutableListOf<CustomerNotification>()

    private val qrScannerLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents != null) {
            ProductQrHelper.handleScannedContent(this, result.contents, allProducts)
        } else if (isAdded) {
            Toast.makeText(requireContext(), "Scan QR dibatalkan", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_home_tab, container, false)

        nestedScrollView = view.findViewById(R.id.homeNestedScrollView)
        tvAvatarInitial = view.findViewById(R.id.tvHomeAvatarInitial)
        tvGreetingTime = view.findViewById(R.id.tvHomeGreetingTime)
        tvUserName = view.findViewById(R.id.tvHomeUserName)
        btnNotification = view.findViewById(R.id.btnHomeNotification)
        tvNotificationBadge = view.findViewById(R.id.tvNotificationBadge)
        etSearchHome = view.findViewById(R.id.etSearchHome)
        ivClearSearchHome = view.findViewById(R.id.ivClearSearchHome)
        cardPromoBanner = view.findViewById(R.id.cardPromoBanner)
        containerCategories = view.findViewById(R.id.containerHomeCategories)
        tvStoreName = view.findViewById(R.id.tvStoreName)
        tvStoreHours = view.findViewById(R.id.tvStoreHours)
        tvProductsTitle = view.findViewById(R.id.tvHomeProductsTitle)
        tvProductsSubtitle = view.findViewById(R.id.tvHomeProductsSubtitle)
        tvSeeAllCatalog = view.findViewById(R.id.tvSeeAllCatalog)
        pbProductsLoading = view.findViewById(R.id.pbHomeProductsLoading)
        layoutProductsStatus = view.findViewById(R.id.layoutHomeProductsStatus)
        tvProductsStatus = view.findViewById(R.id.tvHomeProductsStatus)
        btnRetryProducts = view.findViewById(R.id.btnRetryHomeProducts)
        rvHomeProducts = view.findViewById(R.id.rvHomeProducts)

        val btnLihatLokasi: TextView = view.findViewById(R.id.btnLihatLokasi)
        val btnScanQr: View = view.findViewById(R.id.btnScanQrHome)

        rvHomeProducts.layoutManager = GridLayoutManager(requireContext(), 2)
        productAdapter = ProductAdapter(displayedProducts)
        rvHomeProducts.adapter = productAdapter

        renderUserHeader()
        renderLocalStoreSettings()
        loadCachedCategories()
        renderCategoryChips()

        btnScanQr.setOnClickListener {
            qrScannerLauncher.launch(ProductQrHelper.buildScanOptions())
        }

        btnLihatLokasi.setOnClickListener {
            val intent = Intent(requireContext(), StoreMapActivity::class.java).apply {
                putExtra("is_owner_mode", false)
            }
            startActivity(intent)
        }

        btnNotification.setOnClickListener {
            showNotificationsBottomSheet()
        }

        tvSeeAllCatalog.setOnClickListener {
            activity?.findViewById<BottomNavigationView>(R.id.bottomNavigationView)?.selectedItemId = R.id.nav_katalog
        }

        cardPromoBanner.setOnClickListener {
            filterByMaduPromo()
        }

        btnRetryProducts.setOnClickListener {
            loadProductsFromSupabase()
        }

        etSearchHome.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentSearchQuery = s?.toString()?.trim().orEmpty()
                ivClearSearchHome.visibility = if (currentSearchQuery.isEmpty()) View.GONE else View.VISIBLE
                applyProductFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        ivClearSearchHome.setOnClickListener {
            etSearchHome.text.clear()
        }

        loadStoreSettingsFromSupabase()
        loadCategoriesFromSupabase()
        loadProductsFromSupabase()
        refreshCustomerNotifications()

        return view
    }

    override fun onResume() {
        super.onResume()
        renderUserHeader()
        loadStoreSettingsFromSupabase()
        loadCategoriesFromSupabase()
        loadProductsFromSupabase()
        refreshCustomerNotifications()
    }

    private fun renderUserHeader() {
        val userPrefs = requireContext().getSharedPreferences("user_data", Context.MODE_PRIVATE)
        val rawName = userPrefs.getString("username", "")?.trim().orEmpty()
        val displayName = rawName.ifEmpty { "Yudhis" }
        val firstName = displayName.substringBefore(' ').ifEmpty { displayName }
        val initial = firstName.firstOrNull()?.uppercaseChar()?.toString() ?: "Y"

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 4..10 -> "Selamat pagi,"
            in 11..14 -> "Selamat siang,"
            in 15..17 -> "Selamat sore,"
            else -> "Selamat malam,"
        }

        tvAvatarInitial.text = initial
        tvGreetingTime.text = greeting
        tvUserName.text = "Halo, $firstName 👋"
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

    // ===================== DYNAMIC CATEGORIES =====================

    private fun stripEmojiPrefix(raw: String): String {
        val trimmed = raw.trim()
        val spaceIdx = trimmed.indexOf(' ')
        if (spaceIdx > 0) {
            val prefix = trimmed.substring(0, spaceIdx)
            val rest = trimmed.substring(spaceIdx + 1).trim()
            if (prefix.any { it.code > 127 } && rest.isNotEmpty()) {
                return rest
            }
        }
        return trimmed
    }

    private fun normalizeCategoryKey(raw: String): String {
        return stripEmojiPrefix(raw).lowercase()
    }

    private fun loadCachedCategories() {
        val prefs = requireContext().getSharedPreferences("categories_prefs", Context.MODE_PRIVATE)
        val names = mutableListOf<String>()
        val rawDetailJson = prefs.getString("categories_detail_json", null)
        if (!rawDetailJson.isNullOrBlank()) {
            try {
                val arr = JSONArray(rawDetailJson)
                for (i in 0 until arr.length()) {
                    val name = arr.getJSONObject(i).optString("name", "").trim()
                    if (name.isNotEmpty()) names.add(name)
                }
            } catch (_: Exception) {
            }
        }
        if (names.isEmpty()) {
            val set = prefs.getStringSet("categories_list", emptySet()) ?: emptySet()
            names.addAll(set)
        }
        if (names.isNotEmpty()) {
            rebuildCategoryList(names)
        }
    }

    private fun loadCategoriesFromSupabase() {
        lifecycleScope.launch {
            SupabaseService.getCategories { jsonArray ->
                if (!isAdded || jsonArray == null) return@getCategories
                val remoteNames = mutableListOf<String>()
                for (i in 0 until jsonArray.length()) {
                    val name = jsonArray.getJSONObject(i).optString("name", "").trim()
                    if (name.isNotEmpty()) {
                        remoteNames.add(name)
                    }
                }
                if (remoteNames.isNotEmpty()) {
                    val prefs = requireContext().getSharedPreferences("categories_prefs", Context.MODE_PRIVATE)
                    prefs.edit().putStringSet("categories_list", LinkedHashSet(remoteNames)).apply()
                    rebuildCategoryList(remoteNames)
                    renderCategoryChips()
                }
            }
        }
    }

    private fun rebuildCategoryList(primaryCategories: List<String>) {
        val keyToLabel = LinkedHashMap<String, String>()
        for (cat in primaryCategories) {
            val cleanKey = normalizeCategoryKey(cat)
            if (cleanKey.isNotBlank() && cleanKey != "semua") {
                keyToLabel[cleanKey] = cat.trim()
            }
        }
        for (product in allProducts) {
            val cleanKey = normalizeCategoryKey(product.category)
            if (cleanKey.isNotBlank() && cleanKey != "semua" && !keyToLabel.containsKey(cleanKey)) {
                keyToLabel[cleanKey] = product.category.trim()
            }
        }

        categoryList.clear()
        categoryList.add("Semua")
        if (keyToLabel.isEmpty()) {
            categoryList.addAll(listOf("Madu", "Minuman", "Suplemen"))
        } else {
            categoryList.addAll(keyToLabel.values)
        }

        val currentKey = normalizeCategoryKey(selectedCategory)
        val matched = categoryList.firstOrNull { normalizeCategoryKey(it) == currentKey }
        selectedCategory = matched ?: "Semua"
    }

    private fun renderCategoryChips() {
        if (!isAdded) return
        containerCategories.removeAllViews()

        val density = resources.displayMetrics.density
        val heightPx = (38 * density).toInt()
        val padHorizontal = (20 * density).toInt()
        val marginEndPx = (8 * density).toInt()

        for (index in categoryList.indices) {
            val category = categoryList[index]
            val isSelected = normalizeCategoryKey(category) == normalizeCategoryKey(selectedCategory)

            val chip = TextView(requireContext()).apply {
                text = category
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(padHorizontal, 0, padHorizontal, 0)
                setBackgroundResource(if (isSelected) R.drawable.bg_primary_button else R.drawable.bg_tab_selected)
                setTextColor(
                    ContextCompat.getColor(
                        requireContext(),
                        if (isSelected) R.color.white else R.color.simaju_text_primary
                    )
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    heightPx
                ).apply {
                    if (index < categoryList.lastIndex) {
                        marginEnd = marginEndPx
                    }
                }
                setOnClickListener {
                    selectedCategory = category
                    renderCategoryChips()
                    applyProductFilter()
                }
            }
            containerCategories.addView(chip)
        }
    }

    private fun filterByMaduPromo() {
        val maduChip = categoryList.firstOrNull { normalizeCategoryKey(it).contains("madu") }
        if (maduChip != null) {
            selectedCategory = maduChip
            renderCategoryChips()
            applyProductFilter()
        } else {
            etSearchHome.setText("Madu")
            etSearchHome.setSelection(etSearchHome.text.length)
        }
        nestedScrollView.post {
            nestedScrollView.smoothScrollTo(0, tvProductsTitle.top)
        }
        Toast.makeText(requireContext(), "Menampilkan produk Promo Madu HPAI", Toast.LENGTH_SHORT).show()
    }

    // ===================== PRODUCTS ON CUSTOMER HOME =====================

    private fun loadProductsFromSupabase() {
        if (allProducts.isEmpty()) {
            pbProductsLoading.visibility = View.VISIBLE
            layoutProductsStatus.visibility = View.GONE
        }

        lifecycleScope.launch {
            SupabaseService.getProducts { jsonArray ->
                if (!isAdded) return@getProducts
                pbProductsLoading.visibility = View.GONE

                if (jsonArray == null) {
                    if (allProducts.isEmpty()) {
                        val fallbackLoaded = loadLocalFallbackProducts()
                        if (!fallbackLoaded) {
                            layoutProductsStatus.visibility = View.VISIBLE
                            tvProductsStatus.text = "Gagal memuat produk dari Supabase. Periksa koneksi internet Anda."
                            btnRetryProducts.visibility = View.VISIBLE
                        }
                    }
                    return@getProducts
                }

                val imagePrefs = requireContext().getSharedPreferences("product_images_prefs", Context.MODE_PRIVATE)
                allProducts.clear()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val id = obj.opt("id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }
                    val name = obj.optString("name", "Produk Herbal").trim()
                    val rawPrice = obj.optDouble("price", obj.optString("price", "0").toDoubleOrNull() ?: 0.0)
                    val rawStock = obj.optInt("stock", obj.optString("stock", "0").toIntOrNull() ?: 0)
                    val category = obj.optString("category", "Herbal").trim().ifEmpty { "Herbal" }
                    val remoteImage = obj.optString("image_url", "").takeIf { it != "null" && it.isNotBlank() }
                    val imageUrl = remoteImage ?: imagePrefs.getString(name, null)
                    val description = obj.optString("description", "").takeIf { it != "null" }?.trim().orEmpty()
                    val benefits = obj.optString("benefits", "").takeIf { it != "null" }?.trim().orEmpty()
                    val usage = obj.optString("usage_instructions", "").takeIf { it != "null" }?.trim().orEmpty()

                    allProducts.add(
                        ProductModel(
                            name = name,
                            price = ProductQrHelper.formatRupiah(rawPrice),
                            stock = rawStock.toString(),
                            imageRes = ProductQrHelper.resolveProductDrawable(name, category),
                            id = id,
                            rawPrice = rawPrice,
                            rawStock = rawStock,
                            category = category,
                            imageUrl = imageUrl,
                            description = description,
                            benefits = benefits,
                            usageInstructions = usage
                        )
                    )
                }

                // Pastikan kategori dari produk juga muncul di deretan chip kategori
                val currentPrimary = categoryList.filter { normalizeCategoryKey(it) != "semua" }
                rebuildCategoryList(currentPrimary)
                renderCategoryChips()
                applyProductFilter()
            }
        }
    }

    private fun loadLocalFallbackProducts(): Boolean {
        val prefs = requireContext().getSharedPreferences("products_prefs", Context.MODE_PRIVATE)
        val rawJson = prefs.getString("local_products_json", null) ?: return false
        return try {
            val arr = JSONArray(rawJson)
            if (arr.length() == 0) return false
            allProducts.clear()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                val rawPrice = obj.optString("price", "0").replace("Rp", "", true).trim().toDoubleOrNull() ?: 0.0
                val rawStock = obj.optString("stock", "0").toDoubleOrNull()?.toInt() ?: 0
                val category = obj.optString("category", "Herbal").trim().ifEmpty { "Herbal" }
                val imageUri = obj.optString("imageUri", "").takeIf { it.isNotBlank() }

                allProducts.add(
                    ProductModel(
                        name = name,
                        price = ProductQrHelper.formatRupiah(rawPrice),
                        stock = rawStock.toString(),
                        imageRes = ProductQrHelper.resolveProductDrawable(name, category),
                        id = obj.optString("id", "").takeIf { it.isNotBlank() },
                        rawPrice = rawPrice,
                        rawStock = rawStock,
                        category = category,
                        imageUrl = imageUri,
                        description = obj.optString("description", ""),
                        benefits = obj.optString("benefits", ""),
                        usageInstructions = obj.optString("usageInstructions", "")
                    )
                )
            }
            if (allProducts.isNotEmpty()) {
                val currentPrimary = categoryList.filter { normalizeCategoryKey(it) != "semua" }
                rebuildCategoryList(currentPrimary)
                renderCategoryChips()
                applyProductFilter()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun applyProductFilter() {
        val selectedKey = normalizeCategoryKey(selectedCategory)
        val isAllCategories = selectedKey == "semua" || selectedKey.isBlank()

        val filtered = allProducts.filter { product ->
            val productCatKey = normalizeCategoryKey(product.category)
            val categoryMatches = isAllCategories ||
                productCatKey == selectedKey ||
                productCatKey.contains(selectedKey) ||
                selectedKey.contains(productCatKey)

            val queryMatches = currentSearchQuery.isEmpty() ||
                product.name.contains(currentSearchQuery, ignoreCase = true) ||
                product.category.contains(currentSearchQuery, ignoreCase = true) ||
                product.description.contains(currentSearchQuery, ignoreCase = true)

            categoryMatches && queryMatches
        }

        displayedProducts.clear()
        displayedProducts.addAll(filtered)
        productAdapter.notifyDataSetChanged()

        // Update section header
        tvProductsTitle.text = when {
            currentSearchQuery.isNotEmpty() -> "Hasil Pencarian"
            !isAllCategories -> "Produk ${stripEmojiPrefix(selectedCategory)}"
            else -> "Produk Pilihan Untukmu"
        }

        tvProductsSubtitle.text = if (displayedProducts.isNotEmpty()) {
            "Menampilkan ${displayedProducts.size} produk herbal HPAI siap dipesan"
        } else {
            "Pilih kategori lain atau ubah kata kunci pencarian"
        }

        if (displayedProducts.isEmpty() && pbProductsLoading.visibility != View.VISIBLE) {
            layoutProductsStatus.visibility = View.VISIBLE
            btnRetryProducts.visibility = if (allProducts.isEmpty()) View.VISIBLE else View.GONE
            tvProductsStatus.text = when {
                allProducts.isEmpty() -> "Belum ada produk tersedia di toko saat ini."
                currentSearchQuery.isNotEmpty() -> "Produk \"$currentSearchQuery\" tidak ditemukan."
                else -> "Belum ada produk untuk kategori \"${stripEmojiPrefix(selectedCategory)}\"."
            }
        } else {
            layoutProductsStatus.visibility = View.GONE
        }
    }

    // ===================== CUSTOMER NOTIFICATIONS =====================

    private fun getReadNotificationKeys(): MutableSet<String> {
        val email = ProductQrHelper.getCurrentUserEmail(requireContext()).lowercase()
        val prefs = requireContext().getSharedPreferences("customer_notifications_prefs", Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("read_keys_$email", emptySet()) ?: emptySet()
        return LinkedHashSet(saved)
    }

    private fun saveReadNotificationKeys(keys: Set<String>) {
        val email = ProductQrHelper.getCurrentUserEmail(requireContext()).lowercase()
        val prefs = requireContext().getSharedPreferences("customer_notifications_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("read_keys_$email", LinkedHashSet(keys)).apply()
    }

    private fun updateNotificationBadgeUI() {
        if (!isAdded) return
        val readKeys = getReadNotificationKeys()
        val unreadCount = notificationsList.count { !readKeys.contains(it.key) }
        if (unreadCount > 0) {
            tvNotificationBadge.visibility = View.VISIBLE
            tvNotificationBadge.text = if (unreadCount > 9) "9+" else unreadCount.toString()
        } else {
            tvNotificationBadge.visibility = View.GONE
        }
    }

    private fun buildPromoNotification(): CustomerNotification {
        return CustomerNotification(
            key = "promo_madu_hpai_25",
            icon = "🏷️",
            title = "Promo Spesial Madu HPAI",
            message = "Nikmati diskon hingga 25% untuk produk pilihan Madu HPAI. Ketuk untuk melihat produk promo!",
            tag = "PROMO",
            statusType = "promo",
            date = "Promo Aktif"
        )
    }

    private fun refreshCustomerNotifications(onComplete: (() -> Unit)? = null) {
        val email = ProductQrHelper.getCurrentUserEmail(requireContext())
        lifecycleScope.launch {
            SupabaseService.getOrdersByEmail(email) { jsonArray ->
                if (!isAdded) return@getOrdersByEmail

                val freshList = mutableListOf<CustomerNotification>()
                if (jsonArray != null) {
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val id = obj.opt("id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }
                            ?: "${obj.optString("item_name")}_$i"
                        val itemName = obj.optString("item_name", "Produk Herbal")
                        val qty = obj.optInt("quantity", 1)
                        val totalPrice = obj.optDouble("total_price", obj.optString("total_price", "0").toDoubleOrNull() ?: 0.0)
                        val status = obj.optString("status", "pending").lowercase()
                        val createdAt = obj.optString("created_at", "").take(10).ifBlank { "Terbaru" }
                        val formattedTotal = ProductQrHelper.formatRupiah(totalPrice)

                        val (icon, title, message) = when (status) {
                            "diproses" -> Triple(
                                "📦",
                                "Pesanan Sedang Diproses",
                                "Pesanan $itemName ($qty item • $formattedTotal) sedang disiapkan oleh toko."
                            )
                            "dikirim" -> Triple(
                                "🚚",
                                "Pesanan Sedang Dikirim",
                                "Pesanan $itemName ($qty item • $formattedTotal) sedang dalam pengiriman."
                            )
                            "selesai" -> Triple(
                                "✅",
                                "Pesanan Selesai",
                                "Pesanan $itemName ($qty item • $formattedTotal) telah selesai. Terima kasih telah berbelanja!"
                            )
                            "dibatalkan" -> Triple(
                                "❌",
                                "Pesanan Dibatalkan",
                                "Pesanan $itemName ($qty item • $formattedTotal) telah dibatalkan."
                            )
                            else -> Triple(
                                "⏳",
                                "Pesanan Menunggu Konfirmasi",
                                "Pesanan $itemName ($qty item • $formattedTotal) berhasil dibuat & menunggu konfirmasi toko."
                            )
                        }

                        freshList.add(
                            CustomerNotification(
                                key = "order_${id}_$status",
                                icon = icon,
                                title = title,
                                message = message,
                                tag = status.uppercase(),
                                statusType = status,
                                date = createdAt
                            )
                        )
                    }
                }

                freshList.add(buildPromoNotification())

                notificationsList.clear()
                notificationsList.addAll(freshList)
                updateNotificationBadgeUI()
                onComplete?.invoke()
            }
        }
    }

    private fun showNotificationsBottomSheet() {
        val ctx = requireContext()
        val sheetDialog = BottomSheetDialog(ctx)
        val sheetView = LayoutInflater.from(ctx).inflate(R.layout.dialog_customer_notifications, null)
        sheetDialog.setContentView(sheetView)

        val tvMarkAllRead: TextView = sheetView.findViewById(R.id.tvMarkAllNotificationsRead)
        val btnClose: View = sheetView.findViewById(R.id.btnCloseNotifications)
        val tvSubtitle: TextView = sheetView.findViewById(R.id.tvNotifSubtitle)
        val pbLoading: ProgressBar = sheetView.findViewById(R.id.pbNotificationsLoading)
        val tvEmpty: TextView = sheetView.findViewById(R.id.tvNotificationsEmpty)
        val containerItems: LinearLayout = sheetView.findViewById(R.id.containerNotificationItems)

        fun renderSheetItems() {
            if (!isAdded) return
            containerItems.removeAllViews()
            val readKeys = getReadNotificationKeys()
            val unreadCount = notificationsList.count { !readKeys.contains(it.key) }

            tvSubtitle.text = if (unreadCount > 0) {
                "$unreadCount notifikasi belum dibaca"
            } else {
                "Semua notifikasi sudah dibaca"
            }
            tvMarkAllRead.visibility = if (unreadCount > 0) View.VISIBLE else View.GONE

            if (notificationsList.isEmpty()) {
                tvEmpty.visibility = View.VISIBLE
                return
            }

            tvEmpty.visibility = View.GONE
            val itemInflater = LayoutInflater.from(ctx)

            for (notif in notificationsList) {
                val card = itemInflater.inflate(R.layout.item_customer_notification, containerItems, false)
                val tvIcon: TextView = card.findViewById(R.id.tvNotifIcon)
                val tvTitle: TextView = card.findViewById(R.id.tvNotifTitle)
                val viewUnreadDot: View = card.findViewById(R.id.viewNotifUnreadDot)
                val tvMessage: TextView = card.findViewById(R.id.tvNotifMessage)
                val tvBadgeTag: TextView = card.findViewById(R.id.tvNotifBadgeTag)
                val tvDate: TextView = card.findViewById(R.id.tvNotifDate)

                val isUnread = !readKeys.contains(notif.key)
                tvIcon.text = notif.icon
                tvTitle.text = notif.title
                tvMessage.text = notif.message
                tvBadgeTag.text = notif.tag
                tvDate.text = notif.date
                viewUnreadDot.visibility = if (isUnread) View.VISIBLE else View.GONE

                applyNotificationTagStyle(tvIcon, tvBadgeTag, notif.statusType)

                card.setOnClickListener {
                    val updatedRead = getReadNotificationKeys().apply { add(notif.key) }
                    saveReadNotificationKeys(updatedRead)
                    updateNotificationBadgeUI()
                    sheetDialog.dismiss()

                    if (notif.statusType == "promo") {
                        filterByMaduPromo()
                    } else {
                        activity?.findViewById<BottomNavigationView>(R.id.bottomNavigationView)?.selectedItemId = R.id.nav_profil
                        Toast.makeText(ctx, "Membuka Riwayat Pesanan", Toast.LENGTH_SHORT).show()
                    }
                }

                containerItems.addView(card)
            }
        }

        btnClose.setOnClickListener { sheetDialog.dismiss() }

        tvMarkAllRead.setOnClickListener {
            val allKeys = getReadNotificationKeys().apply {
                notificationsList.forEach { add(it.key) }
            }
            saveReadNotificationKeys(allKeys)
            updateNotificationBadgeUI()
            renderSheetItems()
            Toast.makeText(ctx, "Semua notifikasi ditandai sudah dibaca", Toast.LENGTH_SHORT).show()
        }

        if (notificationsList.isEmpty()) {
            pbLoading.visibility = View.VISIBLE
        } else {
            renderSheetItems()
        }

        refreshCustomerNotifications {
            pbLoading.visibility = View.GONE
            if (sheetDialog.isShowing) {
                renderSheetItems()
            }
        }

        sheetDialog.setOnShowListener {
            val bottomSheet = sheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (bottomSheet != null) {
                BottomSheetBehavior.from(bottomSheet).state = BottomSheetBehavior.STATE_EXPANDED
            }
        }

        sheetDialog.show()
    }

    private fun applyNotificationTagStyle(iconView: TextView, badgeView: TextView, statusType: String) {
        val ctx = requireContext()
        when (statusType) {
            "selesai" -> {
                iconView.setBackgroundResource(R.drawable.bg_badge_green)
                badgeView.setBackgroundResource(R.drawable.bg_badge_green)
                badgeView.setTextColor(ContextCompat.getColor(ctx, R.color.simaju_green))
            }
            "dibatalkan" -> {
                iconView.setBackgroundResource(R.drawable.bg_badge_danger)
                badgeView.setBackgroundResource(R.drawable.bg_badge_danger)
                badgeView.setTextColor(ContextCompat.getColor(ctx, R.color.merah_tua))
            }
            "diproses", "dikirim" -> {
                iconView.setBackgroundResource(R.drawable.bg_badge_neutral)
                badgeView.setBackgroundResource(R.drawable.bg_badge_neutral)
                badgeView.setTextColor(ContextCompat.getColor(ctx, R.color.simaju_green))
            }
            else -> {
                // pending or promo
                iconView.setBackgroundResource(R.drawable.bg_badge_orange)
                badgeView.setBackgroundResource(R.drawable.bg_badge_orange)
                badgeView.setTextColor(ContextCompat.getColor(ctx, R.color.simaju_orange_text))
            }
        }
    }
}
