package com.example.pertemuan3.project

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.pertemuan3.R
import com.example.pertemuan3.service.SupabaseService
import kotlinx.coroutines.launch

class CartTabFragment : Fragment() {

    private lateinit var rvCartItems: RecyclerView
    private lateinit var pbLoading: ProgressBar
    private lateinit var layoutEmpty: View
    private lateinit var tvEmptyTitle: TextView
    private lateinit var tvEmptyDesc: TextView
    private lateinit var btnRetry: Button
    private lateinit var layoutFooter: View
    private lateinit var tvCartTotal: TextView
    private lateinit var btnCheckout: Button

    private val cartItems = mutableListOf<CartItemModel>()
    private lateinit var cartAdapter: CartAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_cart_tab, container, false)

        rvCartItems = view.findViewById(R.id.rvCartItems)
        pbLoading = view.findViewById(R.id.pbCartLoading)
        layoutEmpty = view.findViewById(R.id.layoutEmptyCart)
        tvEmptyTitle = view.findViewById(R.id.tvEmptyCartTitle)
        tvEmptyDesc = view.findViewById(R.id.tvEmptyCartDesc)
        btnRetry = view.findViewById(R.id.btnRetryCart)
        layoutFooter = view.findViewById(R.id.layoutCartFooter)
        tvCartTotal = view.findViewById(R.id.tvCartTotal)
        btnCheckout = view.findViewById(R.id.btnCheckout)

        rvCartItems.layoutManager = LinearLayoutManager(requireContext())
        cartAdapter = CartAdapter(
            items = cartItems,
            onQtyChange = { item, newQty -> updateItemQty(item, newQty) },
            onRemove = { item -> removeItem(item) }
        )
        rvCartItems.adapter = cartAdapter

        btnRetry.setOnClickListener { loadCart() }
        btnCheckout.setOnClickListener { performCheckout() }

        loadCart()
        return view
    }

    override fun onResume() {
        super.onResume()
        loadCart()
    }

    private fun loadCart() {
        val email = ProductQrHelper.getCurrentUserEmail(requireContext())
        if (cartItems.isEmpty()) {
            pbLoading.visibility = View.VISIBLE
            layoutEmpty.visibility = View.GONE
        }

        lifecycleScope.launch {
            SupabaseService.getCart(email) { jsonArray ->
                if (!isAdded) return@getCart
                pbLoading.visibility = View.GONE

                if (jsonArray == null) {
                    if (cartItems.isEmpty()) {
                        showEmptyOrError(
                            title = "Gagal memuat keranjang",
                            desc = "Periksa koneksi internet Anda lalu coba lagi.",
                            showRetry = true
                        )
                    } else {
                        Toast.makeText(requireContext(), "Gagal memperbarui keranjang", Toast.LENGTH_SHORT).show()
                    }
                    return@getCart
                }

                cartItems.clear()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val id = obj.opt("id")?.toString().orEmpty()
                    val productId = obj.opt("product_id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }
                    val name = obj.optString("product_name", "Produk Herbal")
                    val price = obj.optDouble("price", obj.optString("price", "0").toDoubleOrNull() ?: 0.0)
                    val qty = obj.optInt("quantity", 1)
                    if (id.isNotBlank()) {
                        cartItems.add(CartItemModel(id, productId, name, price, qty))
                    }
                }
                updateCartUi()
            }
        }
    }

    private fun updateItemQty(item: CartItemModel, newQty: Int) {
        pbLoading.visibility = View.VISIBLE
        lifecycleScope.launch {
            SupabaseService.updateCartQty(item.id, newQty) { success, error ->
                if (!isAdded) return@updateCartQty
                pbLoading.visibility = View.GONE
                if (success) {
                    loadCart()
                } else {
                    Toast.makeText(requireContext(), "Gagal ubah jumlah: ${error ?: "kesalahan"}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun removeItem(item: CartItemModel) {
        pbLoading.visibility = View.VISIBLE
        lifecycleScope.launch {
            SupabaseService.removeFromCart(item.id) { success, error ->
                if (!isAdded) return@removeFromCart
                pbLoading.visibility = View.GONE
                if (success) {
                    Toast.makeText(requireContext(), "${item.productName} dihapus", Toast.LENGTH_SHORT).show()
                    loadCart()
                } else {
                    Toast.makeText(requireContext(), "Gagal menghapus item: ${error ?: "kesalahan"}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun performCheckout() {
        if (cartItems.isEmpty()) {
            Toast.makeText(requireContext(), "Keranjang masih kosong", Toast.LENGTH_SHORT).show()
            return
        }

        val confirmItems = cartItems.map {
            OrderConfirmationHelper.ConfirmItem(
                cartItemId = it.id,
                productId = it.productId,
                productName = it.productName,
                unitPrice = it.price,
                quantity = it.quantity
            )
        }

        OrderConfirmationHelper.show(
            context = requireContext(),
            scope = viewLifecycleOwner.lifecycleScope,
            items = confirmItems
        ) { updatedItems, paymentMethod ->
            if (!isAdded) return@show
            val email = ProductQrHelper.getCurrentUserEmail(requireContext())
            val checkoutList = updatedItems.map {
                SupabaseService.CheckoutItem(
                    cartItemId = it.cartItemId,
                    productId = it.productId,
                    productName = it.productName,
                    price = it.unitPrice,
                    quantity = it.quantity
                )
            }

            btnCheckout.isEnabled = false
            btnCheckout.text = "Memproses Checkout..."
            pbLoading.visibility = View.VISIBLE

            lifecycleScope.launch {
                SupabaseService.checkoutCart(email, checkoutList, paymentMethod) { success, error ->
                    if (!isAdded) return@checkoutCart
                    pbLoading.visibility = View.GONE
                    btnCheckout.isEnabled = true
                    btnCheckout.text = "Checkout Sekarang"

                    if (success) {
                        Toast.makeText(
                            requireContext(),
                            "Checkout berhasil! Pesanan berstatus Pending ($paymentMethod).",
                            Toast.LENGTH_LONG
                        ).show()
                        loadCart()
                    } else {
                        Toast.makeText(requireContext(), error ?: "Checkout gagal", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun updateCartUi() {
        cartAdapter.notifyDataSetChanged()
        if (cartItems.isEmpty()) {
            showEmptyOrError(
                title = "Keranjang Anda masih kosong",
                desc = "Tambahkan produk herbal dari katalog untuk mulai berbelanja.",
                showRetry = false
            )
        } else {
            layoutEmpty.visibility = View.GONE
            rvCartItems.visibility = View.VISIBLE
            layoutFooter.visibility = View.VISIBLE
            val total = cartItems.sumOf { it.price * it.quantity }
            tvCartTotal.text = ProductQrHelper.formatRupiah(total)
        }
    }

    private fun showEmptyOrError(title: String, desc: String, showRetry: Boolean) {
        rvCartItems.visibility = View.GONE
        layoutFooter.visibility = View.GONE
        layoutEmpty.visibility = View.VISIBLE
        tvEmptyTitle.text = title
        tvEmptyDesc.text = desc
        btnRetry.visibility = if (showRetry) View.VISIBLE else View.GONE
    }
}
