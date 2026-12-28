package eg.rafeeq.app.i18n

/**
 * The suggestion queue's English dictionary (19 Dec 2026), keyed by the Arabic source string like every other
 * chrome dictionary in the app: a missing key stays visibly Arabic instead of quietly printing nothing.
 *
 * The four type names, the five statuses and the problem lines are the web queue's own words
 * (`src/utils/suggestions.js`), so the reviewer's dashboard and the phone read the same row the same way.
 */
object SuggestionsChrome {
    val en: Map<String, String> = mapOf(
        "نوع طلب المراجعة" to "Review request type",
        "مراجعة المقاطعة" to "Review for boycott",
        "اقتراح بديل" to "Suggest an alternative",
        "مش متأكد" to "Not sure",
        "بديل عن أي منتج؟" to "Alternative for which product?",
        "اختار نوع مراجعة المنتج" to "Choose the product review type",
        "اكتب اسم المنتج اللي البديل مقترح ليه" to "Enter the product this is an alternative for",
        // ---- The four kinds ----
        "منتج ناقص" to "Missing product",
        "تعديل على بيانات موجودة" to "Correction to existing data",
        "معلومة غلط" to "Wrong information",
        "اقتراح عام" to "General suggestion",
        "اقتراح" to "Suggestion",
        // ---- What a suggestion can be about ----
        "منتج" to "Product",
        "خط مواصلات" to "Transit line",
        "خدمة" to "Service",
        "مدرسة" to "School",
        "التطبيق" to "The app",
        // ---- The reviewer's statuses ----
        "مستني المراجعة" to "Waiting for review",
        "مقبول" to "Accepted",
        "مرفوض" to "Rejected",
        "مشطوب" to "Discarded",
        // ---- The barcode tally ----
        "بلاغ واحد" to "One report",
        "بلاغين" to "Two reports",
        "{n} بلاغات" to "{n} reports",
        // ---- What the sheet says ----
        "اقترح أو بلّغ" to "Suggest or report",
        "منتج ناقص، تعديل على خط أو خدمة، معلومة غلط، أو فكرة." to "A missing product, a correction to a line or a service, a wrong fact, or an idea.",
        "اقتراح جديد" to "New suggestion",
        "عن: {name}" to "About: {name}",
        "كل اقتراح بيتراجع قبل ما يتحط، ولو اتقبل بتاخد نقاط." to "Every suggestion is reviewed before it goes in, and an accepted one earns points.",
        "الباركود (اختياري)" to "Barcode (optional)",
        "إيه المنتج اللي ناقص؟ ولو تعرف البديل اكتبه." to "Which product is missing? Add the alternative if you know one.",
        "اكتب الاقتراح بالتفصيل" to "Write the suggestion",
        "إرسال الاقتراح" to "Send suggestion",
        "جارٍ الإرسال…" to "Sending…",
        "وصلنا اقتراحك واتحفظ على السيرفر. فريق رفيق بيراجعه، ولو اتقبل بتاخد نقاط على حسابك." to "Your suggestion reached us and is saved. Our team reviews it, and an accepted one earns you points.",
        "تمام" to "Done",
        "سجّل دخولك بحساب Google الأول عشان الاقتراح يتحسب لصاحب حساب." to "Sign in with Google first so the suggestion belongs to an account.",
        "الاقتراح ده وصلنا قبل كده النهاردة." to "This suggestion already reached us today.",
        "الاقتراح ما وصلش للسيرفر. اللي كتبته لسه عندك، جرّب تاني." to "It did not reach the server. Your words are still here, try again.",
        "مش بنطلبش منك بيانات زيادة عن حسابك، ومفيش حاجة بتتنشر باسمك." to "Nothing beyond your account is asked for, and nothing is published under your name.",
        // ---- The person's own rows ----
        "اقتراحاتك" to "Your suggestions",
        "مفيش اقتراحات لسه." to "No suggestions yet.",
        "اقتراحاتك من الجهاز ده بتظهر هنا مع حالتها." to "The suggestions you send show here with their status.",
        "+{points} نقطة" to "+{points} points",
        // ---- The barcode line ----
        "الباركود ده اتسجل للمراجعة." to "This barcode is now in the review queue.",
        "بلّغت عن باركودات كتير في وقت قصير. جرّب بعد شوية." to "You reported a lot of barcodes in a short time. Try again in a while.",
        // ---- The draft's own problems ----
        "اختار نوع الاقتراح الأول" to "Choose the kind of suggestion first",
        "اكتب الاقتراح في سطر واضح" to "Write the suggestion in one clear line",
        "الاقتراح أطول من {max} حرف" to "Your suggestion is longer than {max} characters",
        "الاقتراح أطول من 1000 حرف" to "The suggestion is longer than 1000 characters",
        "حدّد الاقتراح عن إيه" to "Say what the suggestion is about",
        "اختار الحاجة اللي عايز تعدّلها" to "Choose what you want to correct",
        "مرجع الحاجة اللي بتتكلم عنها طويل" to "The reference for what you are talking about is too long",
        "اسم الحاجة اللي بتتكلم عنها طويل" to "The name of what you are talking about is too long",
        "الاسم أطول من الحد" to "The name is longer than the limit",
        "فيه قيمة في الاقتراح طويلة عن الحد" to "One value in the suggestion is longer than the limit",
        "اسم المنتج" to "Product name",
        "اكتب اسم المنتج أو الباركود" to "Enter the product name or barcode",
        "اسم الخدمة أو الخط أو الحاجة اللي بتتكلم عنها" to "Name of the service, route, or item you mean",
        "إيه المعلومة الغلط؟ والصحيح إيه؟" to "What is incorrect, and what is the correct information?",
        "مصدر أو تاريخ ومكان التجربة (اختياري)" to "Source or date and place of your experience (optional)",
        "ماتكتبش رقم قومي أو تليفون أو أي بيانات شخصية." to "Do not include a national ID, phone number, or personal data.",
        "لسه ماجاش تأكيد من السيرفر. ممكن الاقتراح يوصل لما النت يرجع؛ اللي كتبته لسه هنا." to "The server has not confirmed delivery yet. It may arrive when you reconnect; your text is still here.",
        "الباركود ده مبلغ عنه قبل كده وهو في قائمة المراجعة." to "This barcode was reported before and is already in the review queue.",
        // The sheet spells it «قايمة» and the dictionary only had «قائمة», so the English lookup missed and the
        // Arabic showed through in the English build (main, 22 Dec).
        "الباركود ده مبلغ عنه قبل كده وهو في قايمة المراجعة." to "This barcode was reported before and is already in the review queue.",
    )

    /** One Arabic line with `{name}` placeholders filled, in the interface language. */
    fun tr(source: String, values: Map<String, String> = emptyMap()): String {
        val template = if (Strings.lang == "en") en[source] ?: source else source
        if (values.isEmpty()) return template
        var out = template
        for ((key, value) in values) out = out.replace("{$key}", value)
        return out
    }
}
