package com.example.pertemuan3.project

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.pertemuan3.R

data class CartItemModel(
    val id: String,
    val productId: String?,
    val productName: String,
    val price: Double,
    val quantity: Int
)

class CartAdapter(
    private val items: List<CartItemModel>,
    private val onQtyChange: (CartItemModel, Int) -> Unit,
    private val onRemove: (CartItemModel) -> Unit
) : RecyclerView.Adapter<CartAdapter.CartViewHolder>() {

    class CartViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvName: TextView = itemView.findViewById(R.id.tvCartItemName)
        val tvPrice: TextView = itemView.findViewById(R.id.tvCartItemPrice)
        val tvSubtotal: TextView = itemView.findViewById(R.id.tvCartItemSubtotal)
        val tvQty: TextView = itemView.findViewById(R.id.tvCartItemQty)
        val btnMinus: Button = itemView.findViewById(R.id.btnCartMinus)
        val btnPlus: Button = itemView.findViewById(R.id.btnCartPlus)
        val btnDelete: ImageView = itemView.findViewById(R.id.btnCartDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CartViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_cart, parent, false)
        return CartViewHolder(view)
    }

    override fun onBindViewHolder(holder: CartViewHolder, position: Int) {
        val item = items[position]
        holder.tvName.text = item.productName
        holder.tvPrice.text = "${ProductQrHelper.formatRupiah(item.price)} x ${item.quantity}"
        holder.tvSubtotal.text = ProductQrHelper.formatRupiah(item.price * item.quantity)
        holder.tvQty.text = item.quantity.toString()

        holder.btnMinus.setOnClickListener {
            if (item.quantity > 1) {
                onQtyChange(item, item.quantity - 1)
            } else {
                onRemove(item)
            }
        }
        holder.btnPlus.setOnClickListener {
            onQtyChange(item, item.quantity + 1)
        }
        holder.btnDelete.setOnClickListener {
            onRemove(item)
        }
    }

    override fun getItemCount(): Int = items.size
}
