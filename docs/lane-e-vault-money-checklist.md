# Lane E - Vault and money: per-screen checklist

Source of truth: legacy repo `iamahmedgamal/Rafeeq` at 2.10.53: `src/components/Vault.jsx` (698),
`Expenses.jsx` (269), `BudgetPanel.jsx` (225), `Goals.jsx`, `utils/expensesStore.js`,
`utils/expensesCsv.js`, `utils/expensesReport.js`, `utils/vaultCrypto.js`, `utils/vaultRestore.js`.
A screen counts closed only with: every row matched, string diff 0, parity cases for its logic,
light/dark renders checked. DEVICE-ONLY items are never reported done.

Entry files: `lanes/VaultLane.kt` (tabId `vault`, Ask FAB hidden), `lanes/ExpensesLane.kt`
(tabId `expenses`), `lanes/GoalsLane.kt` (tabId `goals`).

## 1. الخزنة (vault)

| # | Item | Legacy |
|---|------|--------|
| 1.1 | First-run welcome «أهلاً بيك في الخزنة المحلية» + «مكان آمن لحفظ صور مستنداتك المهمة على جهازك فقط», shown once (`rfq_vault_intro`) | 546-547, 179 |
| 1.2 | Locked state «الخزنة مقفولة» + PIN field (numeric, centred, tracked) + unlock; wrong PIN error | 558-575 |
| 1.3 | Set PIN: «عيّن رقم سري للخزنة (6+ أرقام)» + «حفظ القفل»; key derivation PBKDF2-SHA256, salt stored, PIN never stored | 591-592 |
| 1.4 | Biometric unlock when `rfq_vault_bio` is set; falls back to PIN. DEVICE-ONLY | 178 |
| 1.5 | Restore backup: «استيراد نسخة» file picker (.json) + «الرقم السري الأصلي للنسخة» + validation errors (invalid file, bad lock, duplicate doc, encrypted doc without a lock, wrong PIN) | 596-610, vaultRestore.js |
| 1.6 | Documents list, category filter chips (Pro, only when more than one doc) | 642-651 |
| 1.7 | Add/edit sheet: title (required for «أوراق أخرى»), category, expiry, images; save/cancel | 615-640 |
| 1.8 | Document viewer dialog «عرض المستند» | 668-672 |
| 1.9 | Scan/crop dialog «ماسح صفحة المستند» with corner drag, rotation, enhance, queue counter «باقي {n}». DEVICE-ONLY for gestures | 674-690 |
| 1.10 | Print / save as PDF per document | 85-98 |
| 1.11 | Free-tier limits: `policy.freeDocuments` / `proDocuments`, `policy.documentMiB`, `policy.vaultMiB`; over-limit message | Vault.jsx:29-66, validateVaultBackup |
| 1.12 | Keys: `rfq_vault_active`, `rfq_vault_meta` (VAULT_META_KEY), legacy PIN hash, `rfq_vault_bio`, `rfq_vault_intro`, `rfq_vault_restore_v1` | 174-187 |

States: intro, locked, unlocked+empty (no documents), list, over-limit, restore in progress,
restore failed, wrong PIN. Offline: fully local, nothing leaves the device.

## 2. مصروفاتك (expenses)

| # | Item | Legacy |
|---|------|--------|
| 2.1 | Month summary card «ملخص الشهر»: spent, today, count, «راحت فين؟» category bars, start-day settings toggle | Expenses.jsx:156-217 |
| 2.2 | Add form: amount (decimal, Latin digits, «المبلغ بالجنيه»), date (max today), kind (expense/income), note (80 chars), submit; edit mode changes the heading to «تعديل مصروف» | 180-203 |
| 2.3 | Validation errors for amount / amount_too_large / date | makeExpense |
| 2.4 | «آخر المصروفات» list with edit and two-tap delete confirm | 218-250 |
| 2.5 | Settings: month start day 1..28 | loadStartDay/saveStartDay |
| 2.6 | CSV export «تصدير CSV» (Pro): file `rafeeq-expenses-{today}.csv`, UTF-8 BOM, formula guard | 68, expensesCsv.js |
| 2.7 | Monthly PDF report «تقرير المصروفات الشهري PDF» (Pro): period, count, total, vs previous period, by category, top 5, print button | 264, expensesReport.js |
| 2.8 | Free-tier line «تصدير CSV وتقرير PDF شهري متاحين في رفيق برو.» | 266 |
| 2.9 | Legacy merge from `rfq_smart_expenses` behind `rfq_expenses_merged_v1`, ids `lg_…`, income and categoryLabel preserved | migrateLegacyExpenses |
| 2.10 | Widget data: `expTitle`, `expMain`, `expSub`, `expToday`, `expPeriodEnd/Start`, `expSpentNum`, `expTodayNum`, `expStartDay` | expensesWidgetData |
| 2.11 | Home-screen widget queue drain (native plugin), ids kept, acked once | widgetExpenseQueue.js |

States: empty (no rows), rows without categories, form error, saved toast, share/export busy,
export error, offline (all local).

## 3. ميزانيتك (budget panel)

| # | Item | Legacy |
|---|------|--------|
| 3.1 | Monthly limit input (min 500, step 500), usage bar with `aria-valuenow` pct, alert toggle `rfq_budget_alert` | BudgetPanel.jsx:97,136 |
| 3.2 | Add transaction (expense/income), category picker + custom categories (`rfq_budget_categories`) | 28-31, 106 |
| 3.3 | Smart text entry «مثال: 150 جنيه بنزين، أو الصق رسالة خصم البنك / إنستا باي...» (parses amount + note) | 112 |
| 3.4 | Household bills: internet + mobile (`rfq_net_bill`, `rfq_mob_bill`) | 18-19, 176-180 |
| 3.5 | Month totals: spending = expenses + transit trips, income separate | monthBudget |
| 3.6 | History of saved months (`rfq_household_budget_history`), visible rows stepper | 20, 27 |

## 4. أهدافك (goals)

`Goals.jsx` - goals with target amount, saved amount, progress, add/contribute/delete. Checklist
filled when the screen work starts (the legacy file is short; read it before building).

## Closed so far

Logic only (0 screens closed, no build box on this machine):
`ExpensesLog` (full port: make/update/clean/sort/summarize/migrate/widget data), `BudgetTotals`,
`ExpensesCsv`, `ExpensesReport` - 127 parity cases green against the legacy JS
(`native/parity/run-expenses-parity.sh`).

Not started: vault crypto/Keystore, vault restore journal, goals, budget panel logic.

## Open decisions for the foundation

1. `eg.rafeeq.app.expenses.ExpensesStore` already exists in the foundation tree as a read-side copy
   (`ExpenseRow`, `Period`, `Summary`, `periodFor`, `parseRows`). My parity-tested port is
   `ExpensesLog` in the same package. Two implementations of the same rules will drift; the foundation
   should either point Home at `ExpensesLog` and delete the read-side copy, or tell me which file owns it.
2. Vault encryption on Android should use Keystore-backed AES-GCM instead of the WebCrypto PBKDF2 path.
   The backup *validation* rules (lock shape, document shape, limits) are portable and worth porting;
   the key handling is device-only and needs a decision before the vault screen is built.

## Vault strings already captured verbatim (for the list/add/backup screens)

Categories (Vault.jsx:17-23): بطاقة الرقم القومي (وجه وظهر) · جواز السفر · رخصة القيادة · رخصة السيارة ·
شهادة الميلاد · كارنيه التأمين الصحي / النقابة · أوراق أخرى

Lock/unlock: «أهلاً بيك في الخزنة المحلية» · «الخزنة مقفولة» · «مستنداتك محفوظة ومشفّرة بخصوصية تامة.» ·
«جاري التحقق…» · «فتح الخزنة» · «نسيت الرقم السري؟» · «اختر رقم سري من 6 أرقام على الأقل» ·
«الرقم السري غير صحيح» · «محاولات خاطئة كتير. استنى N ثانية وجرّب تاني.» · «تعذر تفعيل القفل» ·
«بصمة الجهاز غير مفعلة في إعدادات الهاتف» · «البصمة محتاجة إعادة تفعيل. افتح بالرقم السري.» ·
«فشل التحقق بالبصمة، استخدم الرقم السري» · «بنراجع حالة استعادة الخزنة…»

List/add: «الخزنة المحلية» · «محفوظة بخصوصية تامة · …» · «إضافة مستند» · «مستند جديد» / «تعديل المستند» ·
«اسم المستند» / «اسم المستند (إجباري)» · «تاريخ الانتهاء للتذكير (اختياري):» ·
«رفع صور المستند (صورة أو أكثر)» / «إضافة صورة أخرى (تم اختيار N)» · «صوّر صفحة» ·
«حفظ في الخزنة» / «جاري الحفظ...» / «إلغاء» · «{cat} · N صورة» + « · ينتهي {dd/mm/yyyy}» ·
«حذف المستند من الجهاز؟» · «عرض» · «مشاركة صورة» · «مشاركة PDF» · «تحميل PDF» ·
«قفل الآن» · «تفعيل البصمة» · «إلغاء القفل» · «اختار كمستند نشط»

Save-path errors: «عيّن رقم سري للخزنة عشان الصور تتحفظ مشفّرة» · «أضف صورة واحدة على الأقل» ·
«اكتب اسم المستند (إجباري عند اختيار أوراق أخرى)» · «اختار لحد 24 صفحة صور، كل صورة أقل من 12 ميجابايت» ·
«الصور المختارة ما اتقرتش.» · «تعذر الحفظ على الجهاز.» · «حجم المستند أو مساحة الخزنة تجاوزوا الحد.»

Still to capture with an exact grep before writing: the empty-vault sentence, the export-backup button label,
the restore card sentences («النسخة: {name}. …», «لو النسخة مشفرة…», «التحقق والاستيراد…»), and the
expiring-documents banner line. Do not paraphrase any of them.
