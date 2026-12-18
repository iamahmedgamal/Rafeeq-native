# js.json — مصدره ومحدوديته

`js.json` هو ناتج الويب (`src/utils/prayerCalendar.js` وما حولها) على نفس حالات
`WorshipCases.kt`، و`WorshipParityTest` بيقارن الكوتلن بيه حالة بحالة.

**تحذير قبل أي إعادة توليد كاملة:** الويب الحالي **مفيهوش** دوال المصحف بالصور
(`mushafPngPageCandidates` · `mushafPngWidth` · `MUSHAF_IMAGE_SOURCE`) — صفر فرع في
`iamahmedgamal/Rafeeq`. عائلات `pngUrl` (١٧ حالة) و`pngCandidates`/`pngWidth` في هذا
الملف جاية من نسخة ويب أقدم/متفرّعة، والتطبيق بيعتمد عليها. **لو حد أعاد توليد الملف
كامل من الويب الحالي، الـ١٧ حالة دول هيختفوا والمصحف هيفقد مساره.** زوّدهم بدل ما تشيلهم.

**والملف مش بيغطي كل عائلات الويب:** نسخة الويب الحالية (١٦٤٦ حالة) فيها ٢٠ عائلة
مش عندنا مدخلاتها في `WorshipCases.kt` (`arDate` · `arTime` · `mushafInkBox` ·
`wirdResumePage` · `surahAudioUrls` …). **الفيكستشر ما بيقدرش ياخد ناتج من غير مدخل**،
فالعائلات دي مستنّية حد يبعت الحالات نفسها مش النواتج بس.

## عائلات مستثناة عن قصد (مش ناقصة)

- **`mushafFrameAspect`:** حماية ويب من قص مزدوج مش موجود في النيتف. الويب بيقص الـSVG ويكتب
  `data-mushaf-frame` عشان ما يقصّهوش تاني؛ التطبيق بيرسم من صندوق الحبر مباشرة و`cropMushafSvg`
  صفر نداءات فيه، فمفيش قص مزدوج ومفيش حاجة تستاهل حماية.
- **`pngCandidates` · `pngCandidates1024` · `pngWidth` · `pngCacheKey` · `pngPageUrl` · `mushafImageSource` (١٥ حالة، `source` = «الفرع»):**
  الويب بيحل مرشّحي صورة الصفحة في المتصفح؛ النيتف بيبني URLين مباشرين (`mushafPngUrl` ·
  `mushafCacheKeyUrl`) وده تصميمه. الـURL نفسه متغطّي في `pngUrl`.
- **`arDateTime` · `arDateTimeNoTime` · `dateFieldError` (١٠ حالات):** أدوات ويب (تنسيق تاريخ+وقت،
  ورسالة خطأ تحت حقل تاريخ) — التطبيق مالوش حقل تاريخ مستخدم بيحتاجها.
