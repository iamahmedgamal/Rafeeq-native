package eg.rafeeq.app.tutorial

/** One section guide: title, one-line subtitle, at most two short steps. No rambling. */
data class Tutorial(val tab: String, val title: String, val subtitle: String, val steps: List<String>, val about: String)

object TutorialData {
    val ALL: Map<String, Tutorial> = linkedMapOf(
        "expenses" to Tutorial("expenses", "مصروفاتك", "سجّل مصروفك في ثواني", listOf("اضغط إضافة، اكتب المبلغ واختار التصنيف."), "سجّل مصروفك في ثواني"),
        "products" to Tutorial("products", "بدّل منتجك", "ابحث بالاسم أو الباركود", listOf("اكتب اسم المنتج أو امسح الباركود، وهتشوف البدائل لو موجودة."), "ابحث بالاسم أو الباركود"),
        "services" to Tutorial("services", "خلص ورقك", "الأوراق والرسوم قبل ما تنزل", listOf("ابحث عن الخدمة واختار حالتك، وهتظهر الأوراق المطلوبة."), "الأوراق والرسوم وأقرب مكتب"),
        "transit" to Tutorial("transit", "المواصلات", "مترو وقطارات وسوبر جيت", listOf("اختار منين لفين، وهتشوف السعر والمواعيد."), "مترو، ترددي، وقطارات"),
        "worship" to Tutorial("worship", "صلاتك", "المواقيت والمصحف والأذكار", listOf("المصحف بيتحمّل أول مرة وبعدها يشتغل أوفلاين."), "مصحف أوفلاين، مواقيت، وأذكار"),
        "community" to Tutorial("community", "اسأل مجرب", "اسأل ناس جرّبت قبلك", listOf("اختار الغرفة واكتب سؤالك."), "غرف نقاش ونقاط وبادجات"),
        "abroad" to Tutorial("abroad", "سفر وفلوس", "عملات ودهب", listOf("تابع سعر الصرف وحوّل من الحاسبة."), "عملات ودهب"),
        "schools" to Tutorial("schools", "المدارس", "ابحث بالمحافظة والمنطقة", listOf("فلتر بالمحافظة والنوع، واضغط أي مدرسة لتفاصيلها."), "بوابات ومواقع"),
        "vault" to Tutorial("vault", "الخزنة", "مستنداتك على جهازك بس", listOf("احفظ صور مستنداتك برقم سري أو بصمة."), "مستنداتك بقفل"),
        "bills" to Tutorial("bills", "فواتيرك بكام؟", "كهرباء ومياه", listOf("ادخل الاستهلاك وهتعرف التكلفة التقديرية."), "حاسبة شرائح الكهرباء والمياه"),
        "emergency" to Tutorial("emergency", "أرقام الطوارئ", "اتصال بضغطة واحدة", listOf("اضغط على الرقم للاتصال فورًا."), "أرقام ساخنة"),
    )

    fun all(healthFeatures: Boolean): Map<String, Tutorial> = ALL

    fun get(tab: String?, healthFeatures: Boolean): Tutorial? =
        tab?.let { all(healthFeatures)[it] }

    fun has(tab: String?) = tab != null && ALL.containsKey(tab)
}
