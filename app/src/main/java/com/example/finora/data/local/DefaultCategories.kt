package com.example.finora.data.local

/**
 * Default system categories seeded on initial database creation.
 * NOTE: These are structural categories only — NO sample/dummy financial transactions or wallets are seeded.
 */
object DefaultCategories {
    val items: List<CategoryEntity> = listOf(
        // Income - Personal
        CategoryEntity(name = "Gaji", kind = CategoryKind.INCOME, scope = FinanceScope.PERSONAL, iconKey = "work", colorHex = 0xFF10B981, isSystem = true),
        CategoryEntity(name = "Bonus & THR", kind = CategoryKind.INCOME, scope = FinanceScope.PERSONAL, iconKey = "star", colorHex = 0xFF059669, isSystem = true),
        CategoryEntity(name = "Investasi", kind = CategoryKind.INCOME, scope = FinanceScope.PERSONAL, iconKey = "trending_up", colorHex = 0xFF0F766E, isSystem = true),
        CategoryEntity(name = "Hadiah", kind = CategoryKind.INCOME, scope = FinanceScope.PERSONAL, iconKey = "gift", colorHex = 0xFF0284C7, isSystem = true),
        // Income - Business
        CategoryEntity(name = "Penjualan", kind = CategoryKind.INCOME, scope = FinanceScope.BUSINESS, iconKey = "store", colorHex = 0xFF10B981, isSystem = true),
        CategoryEntity(name = "Jasa & Proyek", kind = CategoryKind.INCOME, scope = FinanceScope.BUSINESS, iconKey = "briefcase", colorHex = 0xFF0F766E, isSystem = true),
        CategoryEntity(name = "Komisi", kind = CategoryKind.INCOME, scope = FinanceScope.BUSINESS, iconKey = "percent", colorHex = 0xFFD97706, isSystem = true),
        CategoryEntity(name = "Pemasukan Lainnya", kind = CategoryKind.INCOME, scope = FinanceScope.COMBINED, iconKey = "add_circle", colorHex = 0xFF475569, isSystem = true),

        // Expense - Personal
        CategoryEntity(name = "Makanan & Minuman", kind = CategoryKind.EXPENSE, scope = FinanceScope.PERSONAL, iconKey = "restaurant", colorHex = 0xFFE11D48, isSystem = true),
        CategoryEntity(name = "Transportasi", kind = CategoryKind.EXPENSE, scope = FinanceScope.PERSONAL, iconKey = "directions_car", colorHex = 0xFF0284C7, isSystem = true),
        CategoryEntity(name = "Belanja Harian", kind = CategoryKind.EXPENSE, scope = FinanceScope.PERSONAL, iconKey = "shopping_bag", colorHex = 0xFF7C3AED, isSystem = true),
        CategoryEntity(name = "Tagihan & Utilitas", kind = CategoryKind.EXPENSE, scope = FinanceScope.PERSONAL, iconKey = "bolt", colorHex = 0xFFD97706, isSystem = true),
        CategoryEntity(name = "Kesehatan", kind = CategoryKind.EXPENSE, scope = FinanceScope.PERSONAL, iconKey = "medical", colorHex = 0xFFDC2626, isSystem = true),
        CategoryEntity(name = "Pendidikan", kind = CategoryKind.EXPENSE, scope = FinanceScope.PERSONAL, iconKey = "school", colorHex = 0xFF2563EB, isSystem = true),
        CategoryEntity(name = "Hiburan", kind = CategoryKind.EXPENSE, scope = FinanceScope.PERSONAL, iconKey = "movie", colorHex = 0xFF9333EA, isSystem = true),
        CategoryEntity(name = "Sewa & Rumah", kind = CategoryKind.EXPENSE, scope = FinanceScope.PERSONAL, iconKey = "home", colorHex = 0xFF0F766E, isSystem = true),
        // Expense - Business
        CategoryEntity(name = "Stok & Bahan Baku", kind = CategoryKind.EXPENSE, scope = FinanceScope.BUSINESS, iconKey = "inventory", colorHex = 0xFFD97706, isSystem = true),
        CategoryEntity(name = "Gaji Karyawan", kind = CategoryKind.EXPENSE, scope = FinanceScope.BUSINESS, iconKey = "groups", colorHex = 0xFF2563EB, isSystem = true),
        CategoryEntity(name = "Operasional Usaha", kind = CategoryKind.EXPENSE, scope = FinanceScope.BUSINESS, iconKey = "build", colorHex = 0xFF475569, isSystem = true),
        CategoryEntity(name = "Pemasaran & Iklan", kind = CategoryKind.EXPENSE, scope = FinanceScope.BUSINESS, iconKey = "campaign", colorHex = 0xFFE11D48, isSystem = true),
        CategoryEntity(name = "Sewa Tempat", kind = CategoryKind.EXPENSE, scope = FinanceScope.BUSINESS, iconKey = "store", colorHex = 0xFF0F766E, isSystem = true),
        CategoryEntity(name = "Internet & Listrik", kind = CategoryKind.EXPENSE, scope = FinanceScope.COMBINED, iconKey = "wifi", colorHex = 0xFF0284C7, isSystem = true),
        CategoryEntity(name = "Pengeluaran Lainnya", kind = CategoryKind.EXPENSE, scope = FinanceScope.COMBINED, iconKey = "receipt", colorHex = 0xFF64748B, isSystem = true)
    )
}
