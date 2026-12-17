package eg.rafeeq.app.i18n

/**
 * The English dictionary for the screens the evening audit found still Arabic in EN
 * (Muse, 2026-12-17): the bill calculator, contact/support, today's card, and the offline
 * notice. Keyed by the Arabic source string, the same contract as the other *Chrome objects:
 * an untranslated string stays visibly Arabic instead of silently shipping, and the coverage
 * test fails on it. Templates use {name} placeholders filled by [tr] after lookup.
 * Entries: 82.
 */
object LanesChrome {
    val en: Map<String, String> = mapOf(
        "حاسبة الفواتير" to "Bill calculator",
        "احسبها قبل ما تدفع" to "Work it out before you pay",
        "اكتب التعريفة والرسوم من فاتورتك؛ رفيق مش بيفترض أسعار من عنده." to "Enter the tariff and fees from your bill; Rafeeq doesn't assume prices of its own.",
        "نوع الفاتورة" to "Bill type",
        "قراءة العداد" to "Meter reading",
        "القراءة السابقة" to "Previous reading",
        "القراءة الحالية" to "Current reading",
        "الاستهلاك = القراءة الحالية − القراءة السابقة ({unit})" to "Usage = current reading − previous reading ({unit})",
        "فاتورة شهرية" to "Monthly bill",
        "هتدخل قيمة الباقة كسعر الوحدة، والكمية محسوبة شهر واحد." to "Enter the plan price as the unit price; the quantity is one month.",
        "الأسعار والرسوم" to "Prices and fees",
        "سعر {unit} بالجنيه" to "Price per {unit} in EGP",
        "رسوم ثابتة" to "Fixed fees",
        "مبالغ إضافية" to "Extra charges",
        "خصم (لو موجود)" to "Discount (if any)",
        "احسب الفاتورة" to "Calculate the bill",
        "الإجمالي التقديري" to "Estimated total",
        "{amount} ج.م" to "{amount} EGP",
        "الاستهلاك ({amount} {unit})" to "Usage ({amount} {unit})",
        "الخصم" to "Discount",
        "ده حساب استرشادي بناءً على الأرقام اللي دخلتها، مش مطالبة سداد ولا تعريفة رسمية." to "This is an estimate from the numbers you entered, not a demand for payment or an official tariff.",
        "كهربا" to "Electricity",
        "كيلوواط ساعة" to "kWh",
        "مياه" to "Water",
        "متر مكعب" to "m³",
        "غاز" to "Gas",
        "وحدة استهلاك" to "usage unit",
        "إنترنت" to "Internet",
        "شهر" to "month",
        "موبايل" to "Mobile",
        "راجع الأرقام اللي كتبتها" to "Check the numbers you entered",
        "الأسعار والرسوم والخصم لازم تكون صفر أو أكتر" to "Prices, fees and the discount must be zero or more",
        "قراءات العداد ما ينفعش تكون بالسالب" to "Meter readings can't be negative",
        "القراءة الحالية أقل من القراءة السابقة" to "The current reading is lower than the previous one",
        "الخصم أكبر من قيمة الاستهلاك والرسوم" to "The discount is larger than the usage and fees",
        "تواصل معانا" to "Contact us",
        "اقتراح، مشكلة، أو سؤال؟ ابعت وهنرد عليك هنا في المحادثة." to "A suggestion, a problem, or a question? Send it and we'll reply here in the conversation.",
        "إلغاء" to "Cancel",
        "رسالة جديدة" to "New message",
        "رجوع" to "Back",
        "فريق رفيق" to "Rafeeq team",
        "أنت" to "You",
        "اكتب رسالتك..." to "Write your message...",
        "إرسال" to "Send",
        "اسمك" to "Your name",
        "البريد الإلكتروني" to "Email",
        "بنبعت…" to "Sending…",
        "تذاكرك" to "Your tickets",
        "جاري تحميل سجل المحادثات…" to "Loading the conversation history…",
        "حاول تاني" to "Try again",
        "لسه مفيش محادثات." to "No conversations yet.",
        "اضغط «رسالة جديدة» وابعتلنا أي حاجة على بالك." to "Tap «New message» and send us anything on your mind.",
        "محفوظة على الجهاز" to "Saved on this device",
        "المشاركة مش متاحة دلوقتي." to "Sharing isn't available right now.",
        "المشاركة ما تمتش. جرّب تاني." to "Sharing didn't work. Try again.",
        "اتحفظت صورة الستوري في معرض الصور." to "The story image was saved to your photos.",
        "الحفظ المباشر مش متاح على الجهاز ده. شارك الصورة واحفظها من هناك." to "Saving directly isn't available on this device. Share the image and save it from there.",
        "بطاقة اليوم" to "Today's card",
        "مفيش بطاقة النهاردة" to "No card today",
        "جرّب تفتح الشاشة تاني بعد شوية." to "Try opening the screen again in a bit.",
        "مشاركة ستوري" to "Share to story",
        "مشاركة مربعة" to "Share square",
        "حفظ الصورة" to "Save the image",
        "البطاقة اللي قبلها" to "Previous card",
        "بطاقة تانية" to "Another card",
        "ارجع لبطاقة النهاردة" to "Back to today's card",
        "مفيش نت دلوقتي. الأساسيات شغالة من المحفوظ على موبايلك." to "No internet right now. The essentials work from what's saved on your phone.",
        "إيه اللي شغال أوفلاين؟" to "What works offline?",
        "شغال دلوقتي" to "Works right now",
        "بيستنى رجوع النت" to "Waiting for the internet",
        "مواقيت الصلاة من آخر جدول محفوظ" to "Prayer times from the last saved table",
        "صفحات المصحف اللي نزّلتها قبل كده" to "The Mushaf pages you downloaded before",
        "الأذكار والمسبحة" to "Adhkar and the tasbih",
        "المواصلات: مترو وقطارات ومواقف وخطوط" to "Transit: metro, trains, stations and lines",
        "أدلة المصالح الحكومية والرسوم" to "Government services and fees guides",
        "دليل المنتجات" to "The products directory",
        "دليل المدارس" to "The schools directory",
        "اسأل مجرب" to "Ask someone who tried it",
        "اسأل رفيق" to "Ask Rafeeq",
        "أسعار العملات والدهب الحية" to "Live currency and gold prices",
        "تحديث المواقيت والطقس والبيانات الجديدة" to "Refreshing times, weather and new data",
        "بياناتك على الموبايل: مصروفاتك والخزنة" to "Your data on the phone: expenses and the vault",
    )

    /** Arabic source in, display text out: English only when the chosen language is English. */
    fun tr(ar: String, values: Map<String, Any?> = emptyMap()): String {
        var out = if (Strings.lang == "en") en[ar] ?: ar else ar
        for ((key, value) in values) out = out.replace("{$key}", value.toString())
        return out
    }
}
