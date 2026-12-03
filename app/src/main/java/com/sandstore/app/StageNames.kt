package com.sandstore.app

/* Arabic customer-facing order stage names, same wording as the store site. */
object StageNames {
    private val NAMES = mapOf(
        "new" to "تم استلام الطلب",
        "payment_review" to "مراجعة الدفع",
        "confirmed" to "جاري التجهيز",
        "ready" to "جاهز للاستلام",
        "shipped" to "تم الشحن",
        "out_for_delivery" to "خرج للتوصيل",
        "delivered" to "تم التسليم",
        "cancelled" to "ملغي",
        "refused" to "مرفوض"
    )

    fun of(status: String): String = NAMES[status] ?: status
}
