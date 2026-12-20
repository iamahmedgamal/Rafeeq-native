# تغطية المزامنة (20 Dec 2026)

القاعدة من أحمد (فويس ٢٠ ديسمبر ١١:٥٥): كل حاجة عن المستخدم تتزامن على حسابه — «كل حاجة حرفيا تانية» — ما عدا سجل البحث والريسنتس. والجهاز مش مستخدم: منبّه أو تذكير متظبّط على تليفون مش بيانات شخص.

المكان الوحيد اللي بيحدد ده: `SyncPayloads` (المفاتيح) + `SyncDocs.ALL` (المستندات). الشكل: `users/{uid}/sync/{docId}`، `{v, updatedAt, payload}`، والنص **صريح** (الختم المحلي تحت المزامنة، مش فوقها).

## اللي بيتزامن

| المجموعة | المفاتيح | المستند |
| --- | --- | --- |
| مصاريف | `rfq_expenses_v1`, `rfq_expenses_settings_v1`, `rfq_smart_expenses`, مفاتيح الحذف, `rfq_monthly_budget_limit`, `rfq_budget_categories`, `rfq_net_bill`, `rfq_mob_bill`, `rfq_household_budget_history`, `rfq_transit_expense_log`, `rfq_trip_logs` | `expenses` |
| أهداف | `rafeeq_life_goals_v1`, `rfq_goals*`, مفاتيح الحذف | `goals` |
| إعدادات | `theme`, `rfq_app_theme`, `rfq_haptic_level`, `rfq_lang`, `rfq_notif_prefs`, صوت الأذان, نسخة قفل الخزنة (`rfq_vault_recovery`) | `settings` |
| صلاة وعبادة | `rfq_prayer_log`, `rfq_khatmah_done`, `rfq_khatmah_days`, `rfq_wird_last_read`, `rafeeq_last_mushaf_page`, `rafeeq_last_mushaf_surah`, `rafeeq_mushaf_bookmarks`, `rfq_tasbeeh_count`, `rfq_tasbeeh_target`, `rfq_dhikr_counts` | `worship` |
| ورقك | `rfq_svc_have`, `rfq_svc_checklist_case` | `papers` |
| إنبوكس | `rfq_inbox`, `rfq_seen_inbox` | `inbox` |
| مشاوير | `rfq_metro_saved` | `trips` |
| اسأل رفيق | `rfq_ai_chats_v1` (أحدث ١٥) | `chats` |
| ترتيب الرئيسية | `rfq_home_order` | `homeOrder` |
| بروفايل/نقاط/كوميونيتي | — | `users/{uid}` + `communityPosts` + `users/{uid}/bookmarks` |
| مستندات الخزنة | — | درايف المستخدم (مشفّرة بالباسورد) |

## اللي بيفضل على الجهاز — ولازم يفضل

| المفتاح | ليه |
| --- | --- |
| `rfq_recent_services`, `rfq_metro_recent` | قرار أحمد: الريسنتس مش لازم تتزامن |
| `rfq_service_reminders` | سجل المنبّهات وأرقام إشعاراتها — بتاعة تليفون واحد |
| `rfq_khatmah_remind` | منبّه |
| `rfq_quran_audio_resume` | موضع تشغيل صوتي، مش موضع قراءة |
| `rfq_prayer_calendar`, `rafeeq_prayer_times` | كاش مواقيت عامة |
| `rafeeq_products` (`rfq_bc_miss_sent`, `rfq_chg_rep`) | البلاغات نفسها بتتبعت لـFirestore (`barcodeMisses`)؛ المحلي بس «اتبعت قبل كده» والحد اليومي |
| `rfq_perms_done`, `rfq_home_order_hint_seen`, `rfq_update_*` | حالة جهاز/جلسة |
| مفاتيح «بيتك» والطب | القسم ملغي (١٢–١٣ ديسمبر)، والاختبارات بتثبت إنها مابتروحش لأي مستند |

## قبل ما تنزل

1. **`firestore.rules` لازم تتنشر** بالمعرّفات الجديدة (`papers`, `inbox`) — الملف في الريبو لسه «staged» حسب تعليقه، والقواعد المنشورة هي بتاعة مستودع الويب. لو مش منشورة، كل مستند بيرجع `permission-denied` في السكوت.
2. **أول تشغيل بعد التحديث:** المحرّك بيرفع المحلي في أول دورة (قاعدة «الجهاز اللي في الإيد يكسب»)، فمصاريف وصلوات المستخدم الحالية تطلع لحسابه بدل ما تفضل محلية. **مش متجرّب على جهاز.**
3. **القراءات:** الدورة بقت قراءة واحدة (مستند `sync/meta`) بدل واحدة لكل مستند، والاستئناف مرة كل ١٥ دقيقة كحد أقصى. المستندات الصغيرة الجديدة مابتزوّدش قراءات، بس بتزوّد كتابات أول مرة لكل مستخدم.
4. **مفيش تعارض مع الويب:** الويب مش بيكتب في `sync/*` خالص، وعلى `users/{uid}` النيتف بيكتب بـ`merge`.
