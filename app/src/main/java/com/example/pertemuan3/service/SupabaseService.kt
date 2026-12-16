package com.example.pertemuan3.service

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

object SupabaseService {
    // URL Supabase yang sudah diperbaiki sesuai project dashboard
    private const val SUPABASE_URL = "https://xwlrkphhpcrbyhqefnnm.supabase.co"
    private const val SUPABASE_KEY = "sb_publishable_FBBb1DNVaWBsTVLq9Q4MOQ_0OgWSYLU"

    private const val TAG = "SupabaseService"

    private fun openConnection(endpoint: String, method: String, hasBody: Boolean = false): HttpURLConnection {
        val url = URL(endpoint)
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("apikey", SUPABASE_KEY)
            // Header Authorization: Bearer hanya dipakai jika key berbentuk JWT (eyJ...)
            if (SUPABASE_KEY.startsWith("eyJ")) {
                setRequestProperty("Authorization", "Bearer $SUPABASE_KEY")
            }
            if (hasBody) {
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
        }
    }

    private fun formatExceptionMessage(e: Exception): String {
        return when (e) {
            is UnknownHostException -> "Host Supabase tidak ditemukan (cek SUPABASE_URL)"
            else -> e.message ?: "Koneksi ke Supabase gagal"
        }
    }

    // 1. REGISTER: Insert ke tabel 'users' (dengan field role)
    suspend fun registerUser(
        name: String,
        email: String,
        pass: String,
        role: String = "customer",
        onResult: (Boolean, String) -> Unit
    ) {
        val userObj = JSONObject().apply {
            put("name", name)
            put("email", email)
            put("password", pass)
            put("role", role)
        }
        val body = JSONArray().put(userObj).toString()
        executeMutation("POST", "$SUPABASE_URL/rest/v1/users", body) { success, error ->
            if (success) {
                onResult(true, "Registrasi berhasil ke Supabase!")
            } else {
                onResult(false, "Gagal: $error")
            }
        }
    }

    // 1B. LOGIN: Verifikasi user dari tabel 'users' berdasarkan email atau name/username
    suspend fun loginUser(identifier: String, pass: String, onResult: (Boolean, JSONObject?, String?) -> Unit) {
        withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(identifier, "UTF-8").replace("+", "%20")
                // Query: cari user di mana email == identifier ATAU name == identifier
                val endpoint = "$SUPABASE_URL/rest/v1/users?or=(email.eq.$encoded,name.eq.$encoded)&select=*"
                val conn = openConnection(endpoint, "GET")
                val responseCode = conn.responseCode
                if (responseCode == 200) {
                    val res = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                    val array = JSONArray(res)
                    var matchedUser: JSONObject? = null
                    for (i in 0 until array.length()) {
                        val user = array.getJSONObject(i)
                        val storedPass = user.optString("password", "")
                        if (storedPass == pass) {
                            matchedUser = user
                            break
                        }
                    }
                    withContext(Dispatchers.Main) {
                        if (matchedUser != null) {
                            onResult(true, matchedUser, null)
                        } else {
                            onResult(false, null, "Email/Username atau Kata Sandi salah")
                        }
                    }
                } else {
                    val err = conn.errorStream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }
                    withContext(Dispatchers.Main) { onResult(false, null, err ?: "Gagal terhubung ke database") }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onResult(false, null, formatExceptionMessage(e)) }
            }
        }
    }

    // 2. PRODUCTS CRUD: Get Products
    suspend fun getProducts(onResult: (JSONArray?) -> Unit) {
        executeGet("$SUPABASE_URL/rest/v1/products?select=*", "get products", onResult)
    }

    // 2. PRODUCTS CRUD: Add Product
    private suspend fun mutateProductWithOptionalDetails(
        method: String,
        url: String,
        isArrayBody: Boolean,
        name: String,
        price: Double,
        stock: Int,
        category: String,
        imageUrl: String,
        description: String,
        benefits: String,
        usageInstructions: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            fun buildPayload(includeDetails: Boolean): String {
                val obj = JSONObject().apply {
                    put("name", name)
                    put("price", price)
                    put("stock", stock)
                    put("category", category)
                    put("image_url", imageUrl)
                    if (includeDetails) {
                        put("description", description)
                        put("benefits", benefits)
                        put("usage_instructions", usageInstructions)
                    }
                }
                return if (isArrayBody) JSONArray().put(obj).toString() else obj.toString()
            }

            val hasDetails = description.isNotBlank() || benefits.isNotBlank() || usageInstructions.isNotBlank()
            val (ok, err) = executeMutationSync(method, url, buildPayload(includeDetails = hasDetails))
            if (!ok && hasDetails && err != null &&
                (err.contains("description", ignoreCase = true) ||
                    err.contains("benefits", ignoreCase = true) ||
                    err.contains("usage_instructions", ignoreCase = true))
            ) {
                val (fallbackOk, fallbackErr) = executeMutationSync(method, url, buildPayload(includeDetails = false))
                withContext(Dispatchers.Main) { onResult(fallbackOk, fallbackErr) }
                return@withContext
            }
            withContext(Dispatchers.Main) { onResult(ok, err) }
        }
    }

    suspend fun addProduct(
        name: String,
        price: Double,
        stock: Int,
        category: String,
        imageUrl: String,
        description: String = "",
        benefits: String = "",
        usageInstructions: String = "",
        onResult: (Boolean, String?) -> Unit
    ) {
        mutateProductWithOptionalDetails(
            method = "POST",
            url = "$SUPABASE_URL/rest/v1/products",
            isArrayBody = true,
            name = name,
            price = price,
            stock = stock,
            category = category,
            imageUrl = imageUrl,
            description = description,
            benefits = benefits,
            usageInstructions = usageInstructions,
            onResult = onResult
        )
    }

    // 2B. PRODUCTS CRUD: Update Product
    suspend fun updateProduct(
        id: String?,
        originalName: String,
        name: String,
        price: Double,
        stock: Int,
        category: String,
        imageUrl: String = "",
        description: String = "",
        benefits: String = "",
        usageInstructions: String = "",
        onResult: (Boolean, String?) -> Unit
    ) {
        val filter = buildFilter("id", id, "name", originalName)
        mutateProductWithOptionalDetails(
            method = "PATCH",
            url = "$SUPABASE_URL/rest/v1/products?$filter",
            isArrayBody = false,
            name = name,
            price = price,
            stock = stock,
            category = category,
            imageUrl = imageUrl,
            description = description,
            benefits = benefits,
            usageInstructions = usageInstructions,
            onResult = onResult
        )
    }

    // 2C. PRODUCTS CRUD: Delete Product
    suspend fun deleteProduct(id: String?, name: String, onResult: (Boolean, String?) -> Unit) {
        val filter = buildFilter("id", id, "name", name)
        executeMutation("DELETE", "$SUPABASE_URL/rest/v1/products?$filter", null, onResult)
    }

    // 3. ORDERS CRUD: Get Orders
    suspend fun getOrders(onResult: (JSONArray?) -> Unit) {
        executeGet("$SUPABASE_URL/rest/v1/orders?select=*&order=created_at.desc", "get orders", onResult)
    }

    // 3B. ORDERS CRUD: Get Orders by Customer Email
    suspend fun getOrdersByEmail(email: String, onResult: (JSONArray?) -> Unit) {
        val encoded = URLEncoder.encode(email, "UTF-8").replace("+", "%20")
        executeGet(
            "$SUPABASE_URL/rest/v1/orders?customer_email=eq.$encoded&select=*&order=created_at.desc",
            "get orders by email",
            onResult
        )
    }

    // 3C. ORDERS CRUD: Update Order Status
    suspend fun updateOrderStatus(id: String, status: String, onResult: (Boolean, String?) -> Unit) {
        val encoded = URLEncoder.encode(id, "UTF-8").replace("+", "%20")
        val payload = JSONObject().apply {
            put("status", status)
        }.toString()
        executeMutation("PATCH", "$SUPABASE_URL/rest/v1/orders?id=eq.$encoded", payload, onResult)
    }

    // 3D. ORDERS CRUD: Add Order (with stock check & deduction)
    private suspend fun insertOrderSync(
        email: String,
        itemName: String,
        quantity: Int,
        totalPrice: Double,
        status: String,
        paymentMethod: String
    ): Pair<Boolean, String?> {
        val payloadWithPayment = JSONArray().put(JSONObject().apply {
            put("customer_email", email)
            put("item_name", itemName)
            put("quantity", quantity)
            put("total_price", totalPrice)
            put("status", status)
            if (paymentMethod.isNotBlank()) {
                put("payment_method", paymentMethod)
            }
        }).toString()
        val (ok, err) = executeMutationSync("POST", "$SUPABASE_URL/rest/v1/orders", payloadWithPayment)
        if (!ok && err != null && err.contains("payment_method", ignoreCase = true)) {
            // Fallback if the orders table has not yet added the payment_method column
            val fallbackPayload = JSONArray().put(JSONObject().apply {
                put("customer_email", email)
                put("item_name", itemName)
                put("quantity", quantity)
                put("total_price", totalPrice)
                put("status", status)
            }).toString()
            return executeMutationSync("POST", "$SUPABASE_URL/rest/v1/orders", fallbackPayload)
        }
        return ok to err
    }

    suspend fun addOrder(
        email: String,
        itemName: String,
        totalPrice: Double,
        status: String = "pending",
        quantity: Int = 1,
        productId: String? = null,
        paymentMethod: String = "Cash",
        onResult: (Boolean, String?) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            val stockCheck = checkAndDeductStockSync(productId, itemName, quantity)
            if (!stockCheck.first) {
                withContext(Dispatchers.Main) { onResult(false, stockCheck.second) }
                return@withContext
            }

            val (ok, err) = insertOrderSync(email, itemName, quantity, totalPrice, status, paymentMethod)
            withContext(Dispatchers.Main) { onResult(ok, err) }
        }
    }

    // Backward-compatible overload
    suspend fun addOrder(email: String, itemName: String, totalPrice: Double, status: String, onResult: (Boolean) -> Unit) {
        addOrder(email, itemName, totalPrice, status, 1, null) { success, _ ->
            onResult(success)
        }
    }

    data class CheckoutItem(
        val cartItemId: String,
        val productId: String?,
        val productName: String,
        val price: Double,
        val quantity: Int
    )

    suspend fun checkoutCart(
        email: String,
        items: List<CheckoutItem>,
        paymentMethod: String = "Cash",
        onResult: (Boolean, String?) -> Unit
    ) {
        if (items.isEmpty()) {
            onResult(false, "Keranjang kosong")
            return
        }
        withContext(Dispatchers.IO) {
            // 1. Validate stock for all items first
            val resolvedProducts = mutableListOf<Triple<CheckoutItem, String, Int>>()
            for (item in items) {
                val prod = fetchProductSync(item.productId, item.productName)
                if (prod == null) {
                    withContext(Dispatchers.Main) {
                        onResult(false, "Produk '${item.productName}' tidak ditemukan di katalog")
                    }
                    return@withContext
                }
                val prodId = prod.opt("id")?.toString().orEmpty()
                val currentStock = prod.optInt("stock", 0)
                if (currentStock < item.quantity) {
                    withContext(Dispatchers.Main) {
                        onResult(false, "Stok '${item.productName}' tidak cukup (tersisa $currentStock)")
                    }
                    return@withContext
                }
                resolvedProducts.add(Triple(item, prodId, currentStock))
            }

            // 2. Deduct stock and insert orders
            for ((item, prodId, currentStock) in resolvedProducts) {
                val newStock = currentStock - item.quantity
                val patchBody = JSONObject().apply { put("stock", newStock) }.toString()
                val encodedId = URLEncoder.encode(prodId, "UTF-8").replace("+", "%20")
                val (stockOk, stockErr) = executeMutationSync("PATCH", "$SUPABASE_URL/rest/v1/products?id=eq.$encodedId", patchBody)
                if (!stockOk) {
                    withContext(Dispatchers.Main) { onResult(false, stockErr ?: "Gagal memperbarui stok") }
                    return@withContext
                }

                val (orderOk, orderErr) = insertOrderSync(
                    email = email,
                    itemName = item.productName,
                    quantity = item.quantity,
                    totalPrice = item.price * item.quantity,
                    status = "pending",
                    paymentMethod = paymentMethod
                )
                if (!orderOk) {
                    withContext(Dispatchers.Main) { onResult(false, orderErr ?: "Gagal membuat pesanan") }
                    return@withContext
                }
            }

            // 3. Clear cart
            val encodedEmail = URLEncoder.encode(email, "UTF-8").replace("+", "%20")
            executeMutationSync("DELETE", "$SUPABASE_URL/rest/v1/cart_items?user_email=eq.$encodedEmail", null)
            withContext(Dispatchers.Main) { onResult(true, null) }
        }
    }

    // 5. CART CRUD
    suspend fun getCart(userEmail: String, onResult: (JSONArray?) -> Unit) {
        val encoded = URLEncoder.encode(userEmail, "UTF-8").replace("+", "%20")
        executeGet("$SUPABASE_URL/rest/v1/cart_items?user_email=eq.$encoded&select=*&order=id.asc", "get cart", onResult)
    }

    suspend fun addToCart(
        userEmail: String,
        productId: String?,
        productName: String,
        price: Double,
        quantity: Int,
        onResult: (Boolean, String?) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            val encodedEmail = URLEncoder.encode(userEmail, "UTF-8").replace("+", "%20")
            val encodedName = URLEncoder.encode(productName, "UTF-8").replace("+", "%20")
            val existingArr = executeGetSync("$SUPABASE_URL/rest/v1/cart_items?user_email=eq.$encodedEmail&product_name=eq.$encodedName&select=*")

            if (existingArr != null && existingArr.length() > 0) {
                val existing = existingArr.getJSONObject(0)
                val cartId = existing.opt("id")?.toString().orEmpty()
                val oldQty = existing.optInt("quantity", 1)
                val newQty = oldQty + quantity
                val payload = JSONObject().apply {
                    put("quantity", newQty)
                    put("price", price)
                }.toString()
                val encodedId = URLEncoder.encode(cartId, "UTF-8").replace("+", "%20")
                val (ok, err) = executeMutationSync("PATCH", "$SUPABASE_URL/rest/v1/cart_items?id=eq.$encodedId", payload)
                withContext(Dispatchers.Main) { onResult(ok, err) }
            } else {
                val body = JSONArray().put(JSONObject().apply {
                    put("user_email", userEmail)
                    if (!productId.isNullOrBlank()) put("product_id", productId)
                    put("product_name", productName)
                    put("price", price)
                    put("quantity", quantity)
                }).toString()
                val (ok, err) = executeMutationSync("POST", "$SUPABASE_URL/rest/v1/cart_items", body)
                withContext(Dispatchers.Main) { onResult(ok, err) }
            }
        }
    }

    suspend fun updateCartQty(cartItemId: String, quantity: Int, onResult: (Boolean, String?) -> Unit) {
        val encodedId = URLEncoder.encode(cartItemId, "UTF-8").replace("+", "%20")
        val payload = JSONObject().apply {
            put("quantity", quantity)
        }.toString()
        executeMutation("PATCH", "$SUPABASE_URL/rest/v1/cart_items?id=eq.$encodedId", payload, onResult)
    }

    suspend fun removeFromCart(cartItemId: String, onResult: (Boolean, String?) -> Unit) {
        val encodedId = URLEncoder.encode(cartItemId, "UTF-8").replace("+", "%20")
        executeMutation("DELETE", "$SUPABASE_URL/rest/v1/cart_items?id=eq.$encodedId", null, onResult)
    }

    suspend fun clearCart(userEmail: String, onResult: (Boolean, String?) -> Unit) {
        val encodedEmail = URLEncoder.encode(userEmail, "UTF-8").replace("+", "%20")
        executeMutation("DELETE", "$SUPABASE_URL/rest/v1/cart_items?user_email=eq.$encodedEmail", null, onResult)
    }

    // 6. STORE SETTINGS
    suspend fun getStoreSettings(onResult: (JSONObject?) -> Unit) {
        executeGet("$SUPABASE_URL/rest/v1/store_settings?id=eq.1&select=*", "get store settings") { arr ->
            val obj = if (arr != null && arr.length() > 0) arr.optJSONObject(0) else null
            onResult(obj)
        }
    }

    suspend fun saveStoreSettings(
        storeName: String,
        openTime: String,
        closeTime: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            val body = JSONArray().put(JSONObject().apply {
                put("id", 1)
                put("store_name", storeName)
                put("open_time", openTime)
                put("close_time", closeTime)
            }).toString()
            val (ok, err) = executeMutationSync(
                "POST",
                "$SUPABASE_URL/rest/v1/store_settings",
                body,
                prefer = "resolution=merge-duplicates,return=minimal"
            )
            withContext(Dispatchers.Main) { onResult(ok, err) }
        }
    }

    private fun fetchProductSync(productId: String?, itemName: String): JSONObject? {
        val filter = buildFilter("id", productId, "name", itemName)
        val arr = executeGetSync("$SUPABASE_URL/rest/v1/products?$filter&select=*")
        if (arr != null && arr.length() > 0) return arr.optJSONObject(0)
        if (!productId.isNullOrBlank()) {
            val fallbackFilter = buildFilter("id", null, "name", itemName)
            val fallbackArr = executeGetSync("$SUPABASE_URL/rest/v1/products?$fallbackFilter&select=*")
            if (fallbackArr != null && fallbackArr.length() > 0) return fallbackArr.optJSONObject(0)
        }
        return null
    }

    private fun checkAndDeductStockSync(productId: String?, itemName: String, quantity: Int): Pair<Boolean, String?> {
        val prod = fetchProductSync(productId, itemName)
            ?: return false to "Produk '$itemName' tidak ditemukan"
        val resolvedId = prod.opt("id")?.toString().orEmpty()
        val currentStock = prod.optInt("stock", 0)
        if (currentStock < quantity) {
            return false to "Stok '$itemName' tidak cukup (tersisa $currentStock)"
        }
        val newStock = currentStock - quantity
        val payload = JSONObject().apply { put("stock", newStock) }.toString()
        val filter = buildFilter("id", resolvedId.takeIf { it.isNotBlank() }, "name", itemName)
        return executeMutationSync("PATCH", "$SUPABASE_URL/rest/v1/products?$filter", payload)
    }

    private fun executeGetSync(endpoint: String): JSONArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openConnection(endpoint, "GET")
            if (conn.responseCode == 200) {
                val response = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                JSONArray(response)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error sync GET $endpoint", e)
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun executeMutationSync(
        method: String,
        endpoint: String,
        jsonBody: String?,
        prefer: String = "return=minimal"
    ): Pair<Boolean, String?> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openConnection(endpoint, method, hasBody = jsonBody != null).apply {
                setRequestProperty("Prefer", prefer)
            }
            if (jsonBody != null) {
                conn.outputStream.use { os ->
                    os.write(jsonBody.toByteArray(Charsets.UTF_8))
                }
            }
            val responseCode = conn.responseCode
            if (responseCode in 200..299) {
                true to null
            } else {
                val errorMsg = conn.errorStream?.let {
                    BufferedReader(InputStreamReader(it)).use { reader -> reader.readText() }
                } ?: "HTTP $responseCode"
                Log.e(TAG, "Error $method $endpoint: $errorMsg")
                false to errorMsg
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error $method $endpoint", e)
            false to formatExceptionMessage(e)
        } finally {
            conn?.disconnect()
        }
    }

    // 4. CATEGORIES CRUD: Get Categories
    suspend fun getCategories(onResult: (JSONArray?) -> Unit) {
        executeGet("$SUPABASE_URL/rest/v1/categories?select=*", "get categories", onResult)
    }

    // 4. CATEGORIES CRUD: Add Category
    suspend fun addCategory(name: String, description: String, onResult: (Boolean, String?) -> Unit) {
        val body = JSONArray().put(JSONObject().apply {
            put("name", name)
            put("description", description)
        }).toString()
        executeMutation("POST", "$SUPABASE_URL/rest/v1/categories", body, onResult)
    }

    // 4B. CATEGORIES CRUD: Update Category
    suspend fun updateCategory(
        id: String?,
        originalName: String,
        name: String,
        description: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val filter = buildFilter("id", id, "name", originalName)
        val payload = JSONObject().apply {
            put("name", name)
            put("description", description)
        }.toString()
        executeMutation("PATCH", "$SUPABASE_URL/rest/v1/categories?$filter", payload, onResult)
    }

    // 4C. CATEGORIES CRUD: Delete Category
    suspend fun deleteCategory(id: String?, name: String, onResult: (Boolean, String?) -> Unit) {
        val filter = buildFilter("id", id, "name", name)
        executeMutation("DELETE", "$SUPABASE_URL/rest/v1/categories?$filter", null, onResult)
    }

    private fun buildFilter(idKey: String, idVal: String?, fallbackKey: String, fallbackVal: String): String {
        val (key, value) = if (!idVal.isNullOrBlank()) idKey to idVal else fallbackKey to fallbackVal
        val encoded = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        return "$key=eq.$encoded"
    }

    private suspend fun executeGet(endpoint: String, label: String, onResult: (JSONArray?) -> Unit) {
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = openConnection(endpoint, "GET")
                val responseCode = conn.responseCode
                if (responseCode == 200) {
                    val response = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                    val jsonArray = JSONArray(response)
                    withContext(Dispatchers.Main) { onResult(jsonArray) }
                } else {
                    val err = conn.errorStream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }
                    Log.e(TAG, "Error $label HTTP $responseCode: $err")
                    withContext(Dispatchers.Main) { onResult(null) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error $label", e)
                withContext(Dispatchers.Main) { onResult(null) }
            } finally {
                conn?.disconnect()
            }
        }
    }

    private suspend fun executeMutation(
        method: String,
        endpoint: String,
        jsonBody: String?,
        onResult: (Boolean, String?) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = openConnection(endpoint, method, hasBody = jsonBody != null).apply {
                    setRequestProperty("Prefer", "return=minimal")
                }

                if (jsonBody != null) {
                    conn.outputStream.use { os ->
                        os.write(jsonBody.toByteArray(Charsets.UTF_8))
                    }
                }

                val responseCode = conn.responseCode
                if (responseCode in 200..299) {
                    withContext(Dispatchers.Main) { onResult(true, null) }
                } else {
                    val errorMsg = conn.errorStream?.let {
                        BufferedReader(InputStreamReader(it)).use { reader -> reader.readText() }
                    } ?: "HTTP $responseCode"
                    Log.e(TAG, "Error $method $endpoint: $errorMsg")
                    withContext(Dispatchers.Main) { onResult(false, errorMsg) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error $method $endpoint", e)
                withContext(Dispatchers.Main) { onResult(false, formatExceptionMessage(e)) }
            } finally {
                conn?.disconnect()
            }
        }
    }
}
