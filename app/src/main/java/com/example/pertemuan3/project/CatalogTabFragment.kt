package com.example.pertemuan3.project

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.pertemuan3.R
import com.example.pertemuan3.service.SupabaseService
import com.journeyapps.barcodescanner.ScanContract
import kotlinx.coroutines.launch

class CatalogTabFragment : Fragment() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var pbLoading: ProgressBar
    private lateinit var layoutStatus: View
    private lateinit var tvStatus: TextView
    private lateinit var btnRetry: Button
    private lateinit var etSearch: EditText

    private val allProducts = mutableListOf<ProductModel>()
    private val displayedProducts = mutableListOf<ProductModel>()
    private lateinit var productAdapter: ProductAdapter
    private var currentQuery: String = ""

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
        val view = inflater.inflate(R.layout.fragment_catalog_tab, container, false)

        recyclerView = view.findViewById(R.id.recyclerViewProducts)
        pbLoading = view.findViewById(R.id.pbCatalogLoading)
        layoutStatus = view.findViewById(R.id.layoutCatalogStatus)
        tvStatus = view.findViewById(R.id.tvCatalogStatus)
        btnRetry = view.findViewById(R.id.btnRetryCatalog)
        etSearch = view.findViewById(R.id.etSearchCatalog)

        recyclerView.layoutManager = GridLayoutManager(requireContext(), 2)
        productAdapter = ProductAdapter(displayedProducts)
        recyclerView.adapter = productAdapter

        view.findViewById<View>(R.id.btnScanQrCatalog).setOnClickListener {
            qrScannerLauncher.launch(ProductQrHelper.buildScanOptions())
        }

        btnRetry.setOnClickListener {
            loadProductsFromSupabase()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentQuery = s?.toString()?.trim().orEmpty()
                applyFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        loadProductsFromSupabase()
        return view
    }

    override fun onResume() {
        super.onResume()
        loadProductsFromSupabase()
    }

    private fun loadProductsFromSupabase() {
        if (allProducts.isEmpty()) {
            pbLoading.visibility = View.VISIBLE
            layoutStatus.visibility = View.GONE
        }
        lifecycleScope.launch {
            SupabaseService.getProducts { jsonArray ->
                if (!isAdded) return@getProducts
                pbLoading.visibility = View.GONE

                if (jsonArray == null) {
                    if (allProducts.isEmpty()) {
                        layoutStatus.visibility = View.VISIBLE
                        tvStatus.text = "Gagal memuat katalog dari Supabase. Periksa koneksi internet Anda."
                        btnRetry.visibility = View.VISIBLE
                    } else {
                        Toast.makeText(requireContext(), "Gagal memperbarui katalog dari server", Toast.LENGTH_SHORT).show()
                    }
                    return@getProducts
                }

                allProducts.clear()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val id = obj.opt("id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }
                    val name = obj.optString("name", "Produk Herbal").trim()
                    val rawPrice = obj.optDouble("price", obj.optString("price", "0").toDoubleOrNull() ?: 0.0)
                    val rawStock = obj.optInt("stock", obj.optString("stock", "0").toIntOrNull() ?: 0)
                    val category = obj.optString("category", "Herbal").trim().ifEmpty { "Herbal" }
                    val imageUrl = obj.optString("image_url", "").takeIf { it != "null" && it.isNotBlank() }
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
                applyFilter()
            }
        }
    }

    private fun applyFilter() {
        displayedProducts.clear()
        if (currentQuery.isEmpty()) {
            displayedProducts.addAll(allProducts)
        } else {
            displayedProducts.addAll(
                allProducts.filter {
                    it.name.contains(currentQuery, ignoreCase = true) ||
                        it.category.contains(currentQuery, ignoreCase = true)
                }
            )
        }
        productAdapter.notifyDataSetChanged()

        if (displayedProducts.isEmpty()) {
            layoutStatus.visibility = View.VISIBLE
            btnRetry.visibility = View.GONE
            tvStatus.text = if (currentQuery.isEmpty()) {
                "Belum ada produk tersedia di toko."
            } else {
                "Produk \"$currentQuery\" tidak ditemukan."
            }
        } else {
            layoutStatus.visibility = View.GONE
        }
    }
}
