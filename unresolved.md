# Arabic review — unresolved native mirrors

Accepted input: 169 of 179 suggestions; 10 explicitly rejected and unchanged.
Web base f5cbf5be11411e2bbc5be1e903befe6f86e776b3; Native base 23d55080aac1c8a8b9853ce9acf58b61c6b5718c.

Web: 169/169 primary source keys applied. Native: 104 accepted source strings with exact current literal matches updated; 4 already match the approved suggested literal (47, 82, 83, 143); 61 no exact current or suggested literal in the inspected Native Kotlin/res string source. These may be Web-only or use different Native wording/placeholder representation. No location or new copy was invented.

The following rows are unresolved for Native only; their Web source changes are complete.

- #1 — `src/components/AdhanPicker.jsx:AdhanPicker` — current: إيقاف معاينة ${label(sound)}
- #2 — `src/components/AdhanPicker.jsx:AdhanPicker` — current: الأذان بيشتغل من خدمة صوت في التطبيق، بيبان في شريط الإشعارات وعلى شاشة القفل وفيه زرار إيقاف. المعاينة بتتقص على ${PREVIEW_SECONDS} ثانية.
- #3 — `src/App.jsx:App` — current: لازم ${minL} حروف إنجليزي أو أرقام على الأقل بدون مسافات.
- #6 — `src/components/BrandMark.jsx:BrandMark` — current: اسم ${brand}، لا يتوفر شعار مراجع
- #7 — `src/utils/brandOverlay.js:brandOverlay` — current: الصف ${index + 1}: العلامة ${row.brand} مكررة في نفس اللصق.
- #13 — `src/utils/contentContradictions.js:contentContradictions` — current: الصف بيقول إن ${field} مش موجود وهو مكتوب فيه.
- #14 — `src/utils/contentContradictions.js:contentContradictions` — current: النص بيقول ${written.join('، ')} والحقل فيه ${structured.join('، ')}.
- #15 — `src/utils/dailyCardPersonal.js:dailyCardPersonal` — current: ${month} — ${parts.join(' · ')} ج.م من صف سجل حاسبتك.
- #16 — `src/utils/dailyCardPersonal.js:dailyCardPersonal` — current: ${where}: ناقص ${list}${more}. علّم اللي معاك في «مشاويري» والناقص بيقل.
- #17 — `src/utils/dailyCardPersonal.js:dailyCardPersonal` — current: علّمت ${marked} من آخر 7 أيام على ورد الختمة.
- #18 — `src/utils/dailyCardPersonal.js:dailyCardPersonal` — current: من بياناتك على الجهاز · قراءة ${verifiedOn}
- #20 — `src/utils/enrSample.js:enrSample` — current: رحلات ${join(trips)}، اتراجعت ${join(reads)}.
- #21 — `src/utils/enrSample.js:enrSample` — current: رحلة ${arDate(trips[0])}، اتراجعت ${arDate(reads[0])}.
- #22 — `src/utils/enrSample.js:enrSample` — current: يوم ${arDate(p.observedOn)} لرحلة ${arDate(p.tripDate)}
- #25 — `src/utils/expensesI18n.js:expensesI18n` — current: الفترة: {start} إلى {end} (النهاية غير شاملة)
- #32 — `src/utils/feeState.js:feeState` — current: السعر ده منشور على صفحة الجهة نفسها، والصفحة منزّلة تاريخ تحديث ${d}.
- #33 — `src/utils/feeState.js:feeState` — current: قرأناه في ${read}، والصفحة محدّثة بتاريخ ${page.text}، والصفحة مش مفتوحة عندنا دلوقتي نتأكد منه تاني.
- #34 — `src/utils/feeState.js:feeState` — current: قرأناه في ${read}، والصفحة مش مفتوحة عندنا دلوقتي نتأكد منه تاني.
- #37 — `src/utils/homeProfileI18n.js:homeProfileI18n` — current: اضغط مطولاً على شاشة الموبايل الرئيسية ← الويدجت (Widgets) ← رفيق لإضافة أي من الـ {WIDGET_DEFS_length} ويدجت:
- #42 — `src/utils/homeProfileI18n.js:homeProfileI18n` — current: بينعرض آخر {count} تذاكر بس، والأقدم من كده مش ظاهر هنا.
- #43 — `src/utils/homeProfileI18n.js:homeProfileI18n` — current: بينعرض آخر {count} رد بس، والردود الأقدم من كده مش ظاهرة هنا.
- #51 — `src/utils/i18nContent.js:i18nContent` — current: ابحث عن {label}
- #53 — `src/utils/i18nContent.js:i18nContent | src/utils/transitServicesI18n.js:transitServicesI18n` — current: {date} (النهاردة) (ناقصة)
- #56 — `src/utils/i18nContent.js:i18nContent | src/utils/transitServicesI18n.js:transitServicesI18n` — current: داتا يوم {date} لسه ناقصة — مش كل الرحلات اتقرت، فالأرقام أقل من يوم كامل. اختار يوم تاني من «يوم السفر» لو عايز يوم كامل.
- #58 — `src/components/LifeTimeline.jsx:LifeTimeline` — current: متبقي ${arabicCount(days, DAY_COUNT, { dropDigitForOneTwo: true })} على الانتهاء
- #59 — `src/utils/liveBusTrips.js:liveBusTrips` — current: ${unknown} مقعد حالتهم مش واضحة
- #60 — `src/utils/liveLine.js:liveLine` — current: غدًا ${occasion.tomorrow}
- #61 — `src/components/NotificationHealth.jsx:NotificationHealth` — current: قنوات إشعارات مقفولة (${blocked})
- #62 — `src/utils/notificationTemplates.js:notificationTemplates` — current: ${tpl.label}: النص كله متغيرات، لازم تفضل فيه جملة.
- #63 — `src/utils/officeCatalogSource.js:officeCatalogSource` — current: ${loaded} مكتب في الشريحة دي${more ? ' · فيه دفعة تانية' : ''}
- #64 — `src/utils/officeCatalogSource.js:officeCatalogSource` — current: ${total} مكتب على الخادم
- #65 — `src/utils/paperGuide.js:paperGuide` — current: الصفحة اللي قريناها: {url}
- #66 — `src/utils/paperGuide.js:paperGuide` — current: اللي اتقرا منها: {evidence}
- #68 — `src/utils/placesSchema.js:placesSchema` — current: مراجعة قريبة (${daysOld} يوم)
- #69 — `src/utils/placesSchema.js:placesSchema` — current: يحتاج مراجعة (${daysOld} يوم)
- #70 — `src/utils/productRights.js:productRights` — current: بعدها قدّم شكوى لجهاز حماية المستهلك (الخط الساخن ${CPA_HOTLINE}) وارفق صورة من الفاتورة.
- #73 — `src/utils/proNotices.js:proNotices` — current: باقي ${days} على انتهاء Pro. راجع حالة التجديد من حسابك.
- #78 — `src/utils/proTravelI18n.js:proTravelI18n` — current: تأكد استبدال {cost} نقطة بـ«{title}»؟
- #93 — `src/utils/reminders.js:reminders` — current: تمت جدولة ${countText} على الجهاز.
- #94 — `src/utils/reminders.js:reminders` — current: هتوصلك ${countText} وانت فاتح التطبيق.
- #95 — `src/utils/routePlanner.js:routePlanner` — current: «${latinDigits(shown)}» محطاتها على ${where} لسه ما اتفتحتش، فمش هنقدر نحسب مسار عليها.${hubText}
- #96 — `src/utils/routePlanner.js:routePlanner` — current: أرخص حاجة لقيتها: ${railAnswer.sentence} وفيه كمان أتوبيس ${bus.legs[0].line} بـ${busFare} ج.م بس مفيش مواعيد منشورة.
- #97 — `src/utils/routePlanner.js:routePlanner` — current: الاسم ده ينفع أكتر من حاجة: ${list.join('، ')}. تقصد أنهي واحدة؟
- #98 — `src/utils/routePlanner.js:routePlanner` — current: الزمن مش معروف بالكامل${fareLine ? '، و' + fareLine : ''}.
- #99 — `src/utils/routePlanner.js:routePlanner` — current: بينهم ${km.toFixed(1)} كم على الخط المستقيم، ومفيش خط نعرفه بيربطهم.
- #100 — `src/utils/routePlanner.js:routePlanner` — current: شرائح المترو من صفحة تذاكر المترو على بوابة محافظة القاهرة (آخر تحديث على الصفحة: ${METRO_FARE_SOURCE.sourceStamp}، اتقرأت ${readOn})
- #101 — `src/utils/routePlanner.js:routePlanner` — current: غيّر في ${leg.to}${walk}
- #102 — `src/utils/routePlanner.js:routePlanner` — current: وانزل مشي ${minutesText(leg.minutes)}
- #103 — `src/components/Schools.jsx:Schools` — current: · تاريخ قديم في الدليل (${arDate(SCHOOLS_META.legacyVerifiedAt)}) وده مش تحقق من الصفحات الرسمية، راجع بوابة الجهة قبل التقديم
- #104 — `src/components/SectionTutorial.jsx:SectionTutorial` — current: الخزنة بتاخد ${p.freeDocuments} مستند على الباقة المجانية. مع Pro لحد ${p.proDocuments} مستند، وتقدر تنزّل أو تحذف أي مستند محفوظ.
- #105 — `src/utils/shareCard.js:shareCard` — current: لقيتلك مسار من ${from} لـ ${to} في رفيق: ${SHARE_SITE}
- #106 — `src/utils/shareCardSpecs.js:shareCardSpecs` — current: آخر تحديث ${cairoStamp(oldest)}
- #107 — `src/utils/shareCardSpecs.js:shareCardSpecs` — current: آخر تحديث ${clean(asOf)}
- #108 — `src/components/SubscriptionCard.jsx:SubscriptionCard` — current: اشتراكك قرب ينتهي خلال ${daysRemaining} أيام. جدّد أو مدّد من الباقات اللي تحت.
- #109 — `src/components/SubscriptionCard.jsx:SubscriptionCard` — current: بعد الضغط الإيصال لسه ${kb} كيلو، أكبر من السقف ${Math.round(MAX_RECEIPT_BYTES / 1024)} كيلو. اقصّ الجزء اللي فيه التحويل وجرّب تاني.
- #111 — `src/utils/suggestions.js:suggestions` — current: ${value} بلاغات
- #113 — `src/components/Transit.jsx:Transit | src/utils/i18nContent.js:i18nContent | src/utils/transitServicesI18n.js:transitServicesI18n` — current: بحث موقع الحجز الرسمي ليوم {travelDate} (اتقرا {readOn}) لكل وجهة لوحدها من نقطة القيام المعروفة: {parts}. النتيجة الفاضية مش دليل إن الخط موقوف، والسعر عينة يوم واحد.
- #124 — `src/utils/transitServicesI18n.js:transitServicesI18n` — current: اكتب أكتر عشان تضيّق النتايج ({count} مكان).
- #156 — `src/utils/worshipI18n.js:worshipI18n` — current: الـ{total} صفحة بيتحمّلوا تلقائياً أول ما تفتح المصحف (حوالي {size} ميجا، يُفضل على واي فاي) وبعدها القراءة من غير نت. المحفوظ عندك {saved} صفحة ومش بيضيع مع تحديث التطبيق.
- #172 — `src/utils/worshipI18n.js:worshipI18n` — current: جاري تحميل تفسير الصفحة {page}...
- #173 — `src/utils/worshipI18n.js:worshipI18n` — current: جاري تحميل صفحة {page} من مصحف المدينة...

## Verification

- Placeholder strings/expressions retained exactly in all 169 accepted rows; rejected exact literal occurrences unchanged. No source key left in the original reviewed Web files and scoped app source or exact Native Kotlin match.
- Existing duplicate approved keys: Web #82/#83/#143/#158 and Native #158. Old alias removed, existing accepted mapping retained. #143 retains the already existing English translation “Too many wrong tries…” (not new copy); corresponding literal-only test expectation updated.
- Exactly four Web test files changed only in literal inputs/expected strings (including the regex literal phrase for #113). The complete fourth file 41/41 passed; full targeted 11-file mirror suite 78 passed / 11 failed of 89; the 11 failing tests had identical assertion details on baseline before edits (existing source/mirror differences). Baseline initial run had an additional missing sparse fixture, subsequently materialized for the fourth-file and final run. No full Android build or Play release.
- No main, workflow, signing, package ID, version or release file modified. Review branches only.
