package com.example.pertemuan3.project

data class ProductModel(
    val name: String,
    val price: String,
    val stock: String,
    val imageRes: Int,
    val rating: String = "4.8",
    val id: String? = null,
    val rawPrice: Double = 0.0,
    val rawStock: Int = 0,
    val category: String = "Herbal",
    val imageUrl: String? = null,
    val description: String = "",
    val benefits: String = "",
    val usageInstructions: String = ""
)
