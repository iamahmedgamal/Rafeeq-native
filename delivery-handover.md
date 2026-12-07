# سجل التسليم — رفيق (R64)

قاعدة هذا السجل: **إذا فشلت قاعدة واحدة، يُرفض التسليم كله.** لا قبول جزئي لشاشات منفصلة داخل التسليم الواحد.

كل خلية مكتوبة `—` معناها أن الدليل غير موجود عند كاتب السجل، ولم تُملأ بالتخمين. الخلايا تُملأ فقط من دليل مسجَّل: أرشيف موقّع، سجل بناء، تقرير اختبار، أو حكم مراجعة منشور.

المصدر الأول للمراجعات: شات المراجعة `chatgpt.com/c/6b15ff60-3fdc-83ea-b2d8-d52fd7538749`.

---

## D-2026-12-07-1443

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-tree-20261207-1443.tar.gz` — 705 ملفًا |
| Archive SHA-256 | `4441b7714e42b107f2c915549983557e830a03ab81b4def4ac741268e7203288` |
| Commit | — |
| Build variant | — |
| Build result | لا بناء ناجح. التطبيق لم يُصرَّف ولا مرة في هذا اليوم |
| Test counts | — |
| Failed rules | لم يُعتمد حكم نهائي على هذه الشجرة. أُرسلت للمراجعة، ثم استُبدلت بـ1448 قبل أن تُحسم القواعد الاثنتا عشرة |
| Measurements | — |
| Evidence | أُلغيت المراجعة عليها؛ الفرق المسجَّل الوحيد مقابل 1448 هو R46 الذي كان FAIL هنا وصار PASS على 1448 |
| Decision | **REJECTED** — استُبدلت بـ1448 |
| Fix reference | 10 ملفات تغيّرت بين 1443 و1448 |
| Retest result | 1448 |

---

## D-2026-12-07-1448

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-tree-20261207-1448.tar.gz` — 715 ملفًا، 1,707,072 بايت |
| Archive SHA-256 | `27cd7023fa6e5b701a5cd8d61ec2c786d3d962e25baca9141cb2d7e520df6385` |
| Commit | — |
| Build variant | — |
| Build result | لا بناء ناجح |
| Test counts | — |
| Failed rules | R0.11، R19، R24، R35، R41، R48، R53، R54، R55 |
| Passed | R46، R52 |
| Not applicable | RD10 — لا يوجد Reader |
| Measurements | لا شيء: مراجعة مصدر فقط |
| Evidence | سجل الاثنتي عشرة قاعدة المنشور في شات المراجعة 15:30 |
| Decision | **REJECTED** — تسع قواعد فاشلة |
| Fix reference | المسار الأصلي، دفعة الإصلاحات الموجّهة 15:21 |
| Retest result | 1528 |

---

## D-2026-12-07-1528

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1528.tar.gz` — 969 ملفًا، 3,679,749 بايت مضغوطة، 17,854,833 بايت غير مضغوطة |
| Archive SHA-256 | `544dbb1c53077e6ae2d1adee915fd99c64d8e19aedb0d7317708c4e9f0b3ece2` |
| Commit | `b92d224e5a55c12a516535ed82a8a275f84ee54f` — فرع `native-tree-2026-12-07` |
| Build variant | debug (`assembleDebug`) |
| Build result | **نجح** `assembleDebug` على `b92d224` في التشغيل 47832035155، ورُفع الـAPK. ثم فشل `:app:compileDebugUnitTestKotlin`، فصار خط حكم الاختبارات أحمر. صفر أخطاء تصريف في كود الإنتاج |
| Test counts | — (اختبارات الوحدة لم تُشغَّل: فشل تصريفها. السبب ملف واحد، `AndroidHttpTest.kt`، كان يستورد `com.sun.net.httpserver` وهو خارج مسار اختبارات الوحدة على أندرويد) |
| Failed rules | R35، R41، R48، R53، R55 ما زالت فاشلة. R66 فشل مثبت من المصدر (أحجام خطوط أقل من 12sp). R24 غير محسوم ويحتاج تشغيلًا |
| Passed | R0.11، R19، R54 (جديدة على هذه الشجرة)، R46، R52 |
| Needs a run | R0.10، R7، R18، R20، R31، R32، R59 |
| Not applicable | RD6، RC8 — لا يوجد تطبيق Reader ولا CV |
| Measurements | لا شيء: لا بناء ولا تشغيل |
| Evidence | مراجعة 15:40 في شات المراجعة. الأرشيف تحقق 969/969 مقابل الـmanifest بصفر اختلاف في الهاش |
| Decision | **REJECTED** — ست قواعد فاشلة |
| Fix reference | المسار الأصلي، بالترتيب: R66، R41، R35، R48، R53، R55، ثم R24 بالقياس |
| Retest result | في انتظار البناء القادم |

**تحديث 15:43:** خليتا `Build variant` و`Build result` أعلاه مصدرهما سجل البناء الخام للتشغيل 47832035155، وقد حلّتا محلّ «FAILED مرتين» التي كُتبت قبل وصول السجل. الحكم على الشجرة لم يتغيّر: ست قواعد فاشلة ترفض التسليم مهما نجح البناء.

---

## D-2026-12-07-1542

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1542.tar.gz` — 969 ملفًا، 3,679,780 بايت |
| Archive SHA-256 | `ae754b304cf874ec78e08551ab9bef8ff6376e2f166608e5c1538393146ae4e6` |
| Commit | — |
| Build variant | — |
| Build result | — (لم يُبنَ شيء على هذه الشجرة) |
| Test counts | — |
| Failed rules | لم تُراجَع |
| Passed | — |
| Measurements | — |
| Evidence | تغيير مصدر واحد فقط فوق 1528: ثلاثة عناوين `maxLines = 1` صار لها سطر ثانٍ (سجل الصلوات، معاينة التذكرة، ترويسة المصحف) |
| Decision | **REJECTED** — استُبدلت بالتسليم التالي قبل أي حكم عليها |
| Fix reference | مسار التطبيق الأصلي، إصلاح «غرفة» العناوين بعد R66 |
| Retest result | D-2026-12-07-1544 |

---

## D-2026-12-07-1544

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1544.tar.gz` — 971 ملفًا |
| Archive SHA-256 | — (الأرشيف لا يستطيع أن يحمل هاش نفسه؛ الهاش مُسجَّل في رسالة التسليم المرافقة) |
| Commit | — |
| Build variant | — |
| Build result | — (لم يُبنَ شيء على هذه الشجرة. البناء الوحيد المسجَّل اليوم هو 47832035155 على 1528) |
| Test counts | — |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | — |
| Evidence | فوق 1542: `AndroidHttpTest.kt` أُعيد بناؤه على `ServerSocket` عادي بدلًا من `com.sun.net.httpserver`، مع الحفاظ على الاختبارات الأربعة وعلى تأكيداتها. وأُضيف إلى جذر المستودع سجلَا R64 وR65 |
| Decision | في انتظار المراجعة |
| Fix reference | المسار الأصلي: `app/src/test/java/eg/rafeeq/app/core/AndroidHttpTest.kt` |
| Retest result | — |

---

## D-2026-12-07-1556

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1556.tar.gz` — 979 ملفًا |
| Archive SHA-256 | `7672efc5533e8b01837d62e7973ba7d6eddedc6ab115aeb8dffa730adcd702d3` |
| Commit | — |
| Build variant | — |
| Build result | — (لم يُبنَ شيء على هذه الشجرة. آخر بناء مسجَّل اليوم هو 47832035155 على 1528) |
| Test counts | — (لم تُشغَّل اختبارات: لا Gradle ولا Kotlin في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | — |
| Evidence | فوق 1544: مسار برو اليدوي كاملًا (خمسة ملفات جديدة: `ProManual.kt`, `ProConfigSource.kt`, `AndroidPaymentScreenshot.kt`, `FirestoreEntitlements.kt`, `ManualProBlock.kt`، وتعديل `SubscriptionCard` و`ProfileLane` و`TicketStore` و`TicketDoc` و`MainActivity`)، والاستحقاق الحقيقي من الحساب بدل `Flags.pro` في خمسة مواضع (`MainActivity`, `FamilyScreen`, `VaultScreen`, `CommunityFeedScreen`, `ProfileLane`)، وأسماء الرتب الأربعة، وإعادة رسم شارة 500، وتسمية المتجرَين بحسب اللمعة، ومساحة `maxLines` في ثلاثة مواضع، و`RankSvgTest` موجَّه إلى الـ drawables التي يرسمها التطبيق، و`docs/pro-config-seed.json` لمستند `settings/pro` |
| Decision | في انتظار المراجعة |
| Fix reference | `app/src/main/java/eg/rafeeq/app/pro/`, `app/src/main/java/eg/rafeeq/app/core/Entitlements.kt`, `app/src/test/java/eg/rafeeq/app/community/RankSvgTest.kt`, `docs/pro-config-seed.md` |
| Retest result | — |

---

## D-2026-12-07-1700

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1700.tar.gz` — 995 مدخلًا، 994 ملفًا و18017624 بايت بدون هذا البيان |
| Archive SHA-256 | يُذكر في رسالة التسليم: الملف لا يستطيع أن يحمل بصمة نفسه |
| Commit | — |
| Build variant | — (لم يُبنَ شيء على هذه الشجرة) |
| Build result | — (لم تُبنَ بعد: مفيش Gradle ولا JDK 17 ولا Android SDK في بيئة العمل) |
| Test counts | — (لم تُشغَّل، لنفس السبب) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | 14 ملفًا معدَّلًا و8 مضافًا وملف واحد محذوف مقابل 1628: المحذوف هو `parity/family/FamilyFeverTest.kt` وبديله `eg/rafeeq/app/family/FamilyFeverTest.kt`، يعني نقل بيت الاختبار مش فقد اختبار |
| Evidence | ثلاث دفعات في شجرة واحدة. **الأذان:** التسجيلات الخمسة كانت جوه التطبيق من 1517 ومفيش سطر واحد بيشغّلها — `R.raw.prayer_*` مكانش ليه أي مرجع في أي ملف Kotlin، والقنوات كانت بتتفتح من غير `setSound`، فالإشعار كان بيرن بنغمة الموبايل والورقة بتقول «صوت». دلوقتي كل صلاة ليها قناة `_v7` بتشغّل تسجيلها من نسخة في `filesDir/adhan` عن طريق FileProvider مخصص مساره ملف واحد `adhan/`، وأي alarm قديم شايل `_v6` بيتحوّل لـ`_v7` في `NotifReceiver` قبل النشر، والقنوات القديمة بتتشال بعد ما الجديدة تبقى موجودة، و«اسمع» بقى بيشغّل نفس التسجيل بدل نغمة النظام. اختيار المؤذن ماكانش معروض في الورقة أصلًا، والقيمة المخزّنة سايبة في `rfq_notif_prefs` زي ما هي ومفيش حاجة بتقراها. **الخزنة:** حالة المخزن بقت قرار واحد في `VaultMigration.state` بأربع حالات — فاضي، قفل قديم ببصمة SHA-256، مستندات من غير قفل، ومستندات مشفّرة من غير بيانات قفل — بدل سؤال واحد («فيه meta؟») كان بيجاوب أربع حالات بكارت واحد؛ والاستيراد بقى بيحفظ المستندات مشفّرة (كان بيحفظها ساذجة حتى لو النسخة مشفّرة، وده كان بيسيب كل مستند مقروء على الجهاز جوه خزنة مقفولة)، وفتح الخزنة بيكمّل تشفير أي صف لسه ساذج. **فواصل/التحاليل:** `FamilySeriesChart` مشترك بـ`minimumSpan`، و`labFlag` بينادي `parseReportNumber` فالأرقام العربية بقت بتتقرأ |
| Decision | في انتظار المراجعة |

---

## D-2026-12-07-1628

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1628.tar.gz` — 988 مدخلًا، 987 ملفًا و17961383 بايت بدون هذا البيان |
| Archive SHA-256 | يُذكر في رسالة التسليم: الملف لا يستطيع أن يحمل بصمة نفسه |
| Commit | — |
| Build variant | — (لم يُبنَ شيء على هذه الشجرة) |
| Build result | — (لم تُبنَ بعد) |
| Test counts | — (لم تُشغَّل: لا Gradle ولا Kotlin في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | 42 ملفًا معدَّلًا و19 مضافًا مقابل 1528، وصفر محذوف |
| Evidence | فوق 1610: ملف واحد جديد في الـscreenshotTest — `ServicesShotTest.kt` — لأن «ورقك» كانت الشاشة الوحيدة من الخمس اللي ملهاش لقطة أصلًا: لقطتان، فاتح وغامق، لـ`ServicesScreen` بدليل الخدمات من `assets/data/services.json`. صفر تغيير في كود الشحن: الـsource set ده مش داخل أي بناء، والشاشة بتتنده بالـAPI العام اللي لقطات المواصلات والمجتمع بتستخدمه أصلًا |
| Decision | في انتظار المراجعة |

---

## D-2026-12-07-1610

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1627.tar.gz` — 987 مدخلًا، 986 ملفًا و17,959,985 بايت بدون هذا البيان |
| Archive SHA-256 | يُذكر في رسالة التسليم: الملف لا يستطيع أن يحمل بصمة نفسه |
| Commit | — |
| Build variant | — (لم يُبنَ شيء على هذه الشجرة) |
| Build result | — (لم تُبنَ بعد) |
| Test counts | — (لم تُشغَّل: لا Gradle ولا Kotlin في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | 42 ملفًا معدَّلًا و18 مضافًا مقابل 1528، وصفر محذوف |
| Evidence | فوق 1609: `SessionWipe.kt` كان بينادي `NotifPrefs.KEY` و`REMOTE_AUDIO_KEY` و`MIGRATION_KEY` وهم معرَّفين على `NotifPrefsStore` في نفس الملف، فرجع البناء بأشهر «unresolved reference» — التصحيح مرجع صحّ مش نسخة من الحروف. وبعد كده كل اسم في قائمتي الحفظ بقى بيشاور على الثابت اللي صاحبه معرّفه: `NotifPrefsStore.*` و`ScheduleState.KEY` و`PermsGate.KEY` و`TourData.KEY` في `SessionWipe.kt`، و`VaultCrypto.*` و`VaultRestore.JOURNAL_KEY` و`PermsGate.KEY` و`TourData.KEY` في `AccountDeletion.KEEP`؛ والسبب مكتوب في تعليق جنب كل قائمة: نسخة من الحروف تفضل شغّالة لحد ما حد يغيّر الاسم، وبعدها القائمة تحفظ اسمًا مفيش حاجة بتكتبه والعلم الحقيقي يتمسح |
| Decision | في انتظار المراجعة |

---

## D-2026-12-07-1609

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1609.tar.gz` — 987 مدخلًا، 986 ملفًا و17,914,346 بايت بدون هذا البيان |
| Archive SHA-256 | يُذكر في رسالة التسليم: الملف لا يستطيع أن يحمل بصمة نفسه |
| Commit | — |
| Build variant | — (لم يُبنَ شيء على هذه الشجرة) |
| Build result | — (لم تُبنَ بعد) |
| Test counts | — (لم تُشغَّل: لا Gradle ولا Kotlin في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | 42 ملفًا معدَّلًا و18 مضافًا مقابل 1528، وصفر محذوف |
| Evidence | فوق 1608: حراسة نية قبل أي مطابقة اسم في `AssistantGuidance.localSmartAnswer` — اسم المحطة أو الخط أو المدرسة مبقاش يجاوب غير على سؤال بيخص قسمه، وإلا الإجابة بقت «مش لاقي إجابة محفوظة للسؤال ده»؛ و`TRANSIT_PLACES` و`TRANSIT_ROUTE` (من … ل…، والسهم) بيحافظوا على كل سؤال مواصلات كان بيتجاوب؛ والكرة القديمة (31 حالة من الـJS) لسه زي ما هي؛ وفي الشيت: «حاول تاني» لأي إجابة محفوظة، و«إبلاغ عن الإجابة» بقى متاح عليها كمان |
| Decision | في انتظار المراجعة |

## D-2026-12-07-1608

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1608.tar.gz` — 986 مدخلًا، 985 ملفًا و17,907,940 بايت بدون هذا البيان |
| Archive SHA-256 | يُذكر في رسالة التسليم: الملف لا يستطيع أن يحمل بصمة نفسه |
| Commit | — |
| Build variant | — (لم يُبنَ شيء على هذه الشجرة) |
| Build result | — (لم تُبنَ بعد) |
| Test counts | — (لم تُشغَّل: لا Gradle ولا Kotlin في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | 40 ملفًا معدَّلًا و17 مضافًا مقابل 1528، وصفر محذوف |
| Evidence | فوق 1607: مسار حذف الحساب — الطلب بيتكتب الأول كتذكرة في نفس مصدر بوابة الدعم (`AccountDeletion.request`) وهو لسه مسجّل الدخول، ثم يتمسح مخزن الجهاز، ثم تنتهي الجلسة؛ وشاشة النتيجة بتقول الحقيقة نصفين: اللي حصل على الجهاز، والطلب وصل ولا لأ. والعنوان `AccountDeletion.EMAIL` ظاهر وقابل للتحديد على «حسابي» بجانب صف الحذف |
| Decision | في انتظار المراجعة |

## D-2026-12-07-1607

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1607.tar.gz` — 985 مدخلًا، 984 ملفًا و17,899,239 بايت بدون هذا البيان |
| Archive SHA-256 | يُذكر في رسالة التسليم: الملف لا يستطيع أن يحمل بصمة نفسه |
| Commit | — |
| Build variant | — (لم يُبنَ شيء على هذه الشجرة) |
| Build result | — (لم تُبنَ بعد؛ 1606 في CI عند القطع) |
| Test counts | — (لم تُشغَّل: لا Gradle ولا Kotlin في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | 39 ملفًا معدَّلًا و16 مضافًا مقابل 1528، وصفر محذوف |
| Evidence | فوق 1606: شاشة «امسح كل حاجة على الجهاز ده» — صف في «حسابي» داخل مجموعة «الجهاز» يظهر حتى بدون تسجيل دخول، وتأكيد في `ProfileHost` يقول إن المستندات مش هترجع وإن الحساب نفسه مش هيتأثر، والتنفيذ في `ProfileLane` يمسح المخزن ثم ملف `vault_docs.json` وكاش المصحف من نفس المدخل؛ والكوتلن غير مُتحقَّق منه ببناء |
| Decision | في انتظار المراجعة |

## D-2026-12-07-1606

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1606.tar.gz` — 985 مدخلًا، 984 ملفًا و17,894,388 بايت بدون هذا البيان |
| Archive SHA-256 | يُذكر في رسالة التسليم: الملف لا يستطيع أن يحمل بصمة نفسه |
| Commit | — |
| Build variant | — (لم يُبنَ شيء على هذه الشجرة) |
| Build result | — (آخر بناء مسجَّل 47838491219 على 587c7a5 سقط على `ProConfigSource.kt:34 await`؛ هذا الشجرة تحمل إصلاحه ولم تُبنَ بعد) |
| Test counts | — (لم تُشغَّل: لا Gradle ولا Kotlin في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | 38 ملفًا معدَّلًا و16 مضافًا مقابل 1528، وصفر محذوف |
| Evidence | إصلاح سطر واحد في `ProConfigSource.kt`: `import kotlinx.coroutines.tasks.await` (الخطأان في 34 و35 كانا خطأً واحدًا، و`it` سقط تابعًا لغياب نوع `snap`)؛ و`core/SessionWipe.kt` مع ربط الخروج في `ProfileLane` وخمسة اختبارات؛ ونص الخصوصية كاملًا بستة بنود بعبارة النسخة الاحتياطية «في حسابك» وبعبارة المساعد التي تسمّي المعالِج ولا تدّعي شيئًا عن الفئة المجانية، وجملة التصدير السحابي مُعادة بعبارة صريحة، والعنوان من `AccountDeletion.EMAIL` مع `PrivacyCopyGuardTest`؛ وحالة الفراغ في أهدافك مرة واحدة؛ وجملة المراجعة قبل إرسال طلب برو |
| Decision | في انتظار المراجعة |

## D-2026-12-07-1605

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1605.tar.gz` — 983 مدخلًا، 982 ملفًا و17,885,731 بايت بدون هذا البيان |
| Archive SHA-256 | يُذكر في رسالة التسليم: الملف لا يستطيع أن يحمل بصمة نفسه. بصمة 1604 كانت لنسخة سبقت كتابة سطره، وهذا هو سبب الاختلاف |
| Commit | — |
| Build variant | — (لم يُبنَ شيء على هذه الشجرة) |
| Build result | — (آخر بناء مسجَّل هو 47832035155 على 1528، و1604 في CI عند القطع) |
| Test counts | — (لم تُشغَّل: لا Gradle ولا Kotlin ولا JDK كامل في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | 38 ملفًا معدَّلًا و14 مضافًا مقابل 1528، وصفر محذوف |
| Evidence | فوق 1604: نص الخصوصية مطبَّق يدويًا هنا لأن المولِّد خارج هذه الشجرة، بعبارة النسخة الاحتياطية في حساب المستخدم لا على الجهاز، وبعبارة المساعد التي تسمّي المعالِج ولا تدّعي شيئًا عن الفئة المجانية، وبالعنوان من `AccountDeletion.EMAIL` لا مكتوبًا مرتين، مع `PrivacyCopyGuardTest`؛ وحالة الفراغ في أهدافك صارت مرة واحدة؛ وجملة المراجعة قبل زر إرسال طلب برو؛ ومسح الرموز غير المحلولة نظيف |
| Decision | في انتظار المراجعة |

## D-2026-12-07-1604

| الحقل | القيمة |
|---|---|
| Archive | `rafeeq-native-tree-20261207-1604.tar.gz` — 982 ملفًا، 3,693,158 بايت |
| Archive SHA-256 | `6cc1bdcffd798130e26b985d770b6a925ca9a5953eb05bba8fc3624e328f7123` |
| Commit | — |
| Build variant | — |
| Build result | — (لم يُبنَ شيء على هذه الشجرة. آخر بناء مسجَّل اليوم هو 47832035155 على 1528) |
| Test counts | — (لم تُشغَّل اختبارات: لا Gradle ولا Kotlin في بيئة العمل) |
| Failed rules | لم تُراجَع بعد |
| Passed | — |
| Measurements | — |
| Evidence | فوق 1556: `ManualPro.TOO_BIG` و`ManualPro.PICK_FAILED` معرَّفان (كانا مرجعين غير معرَّفين، وهما سبب رفض 1556 للبناء)، وحراسة حجم الصورة قبل الكتابة في `rememberProRequest`، وجدار Pro في ثلاثة مواضع (أطفال الأسرة، استيراد نسخة أكبر من الباقة، الثيمات المقفولة) بالبطاقة نفسها التي في «حسابي» عبر `ProWall` و`rememberProRequest`، وتمييز النسخة الأكبر من الباقة عن النسخة التالفة في `VaultRestore`، وخمس صور Paparazzi للجدار في `ProWallShots`، ومسح رموز غير محلولة على الشجرة كلها |
| Decision | في انتظار المراجعة |
| Fix reference | `app/src/main/java/eg/rafeeq/app/pro/ui/ProWall.kt`, `app/src/main/java/eg/rafeeq/app/pro/ui/ProRequest.kt`, `app/src/screenshotTest/kotlin/eg/rafeeq/app/ProWallShots.kt` |
| Retest result | — |

---

## التسليم القادم

| الحقل | القيمة |
|---|---|
| Archive | |
| Archive SHA-256 | |
| Commit | |
| Build variant | |
| Build result | |
| Test counts | passed / failed / skipped |
| Failed rules | أرقام القواعد فقط |
| Measurements | القياسات الفعلية بالأرقام |
| Evidence | صور أو فيديو أو سجلات |
| Decision | ACCEPTED / REJECTED |
| Fix reference | |
| Retest result | |
