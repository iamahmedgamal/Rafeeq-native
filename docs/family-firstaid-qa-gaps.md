# First-aid and parenting Q&A: gap lists against Family.jsx

Read both sides on Dec 5 2026. Legacy blocks are Family.jsx 693 to 705 (first aid) and 707 to 719 (parenting Q&A).
Kotlin is FirstAidTab in family/ui/FamilyScreen.kt from line 430, and the qa tab.

## First aid

Already matching: the banner sentence verbatim (FIRST_AID_BANNER), the per-guide card, the title, the emergency
number always visible and a button only when a call can be placed, the numbered steps in order, and the source line.

Closed in this pass (numbered rows, amber panel, rose pill):
1. DONE. The banner is now legacy's amber panel: border-amber-300/70 on bg-amber-50 with amber-950 text in light,
   border-amber-600/40 on amber-950/30 with amber-100 text in dark, warning mark with the text. Measured on the
   render: 14.44:1 light (#451A03 on #FFFBEB), 15.52:1 dark (#FEF3C7 on #1B1B16).
2. DONE. The number is legacy's rose-600 pill with white text and the phone mark. White on #E11D48 = 4.70:1, which
   clears 4.5 for 11sp bold. The no-dialer path still shows the number as plain danger text.
3. DONE. Each step is a row: the numeral in its own 18dp column on the start side (the right in RTL) in an LTR
   isolate, then the text. Step body is legacy's slate-600 in light (#475569, 7.58:1 on white) and slate-300 in dark
   (#CBD5E1, 10.28:1 on night-2). The 320dp renders show the numerals in the list position in both themes.
4. RECORDED, NOT CHANGED. The source line uses the muted tone; legacy is a lighter slate. Since the muted tone moved to 7.0 for contrast,
   this should stay as it is and the difference recorded, not reverted.

## Parenting Q&A

Read but not yet diffed line by line; what the legacy block carries:
- a remote-status row (RefStatus) that refreshes the guides and reports what came back;
- a row of age chips, the selected one filled (navy in light, emerald in dark);
- one card per item with an age pill, the question, the answer, and then either the "edited by hand and not yet
  confirmed" line with its source date, source link and the note that the review covers the edited text only, or a
  plain source line.

Open work: confirm the Kotlin tab carries the remote-status row at all, whether the age pill and the unconfirmed
line render with their own surfaces, and that the unconfirmed line's wording matches the legacy sentence word for
word. That wording is a claim about verification, so it is not a place to paraphrase.

## Content check: the burns cooling time

The card says cool under cool running water for 10 to 15 minutes, and cites the Egyptian Red Crescent and the
Ministry of Health. The Egyptian Ministry of Health and Population portal says the same thing:

  "تبريد الحرق للمساعدة في تهدئة الألم وذلك بوضع المنطقة المصابة تحت الماء الجاري من الصنبور لمدة 10 إلى 15 دقيقة
   لتخفف الألم."
  https://eha.gov.eg/ar/medical-info/first-aid-for-burns/first-aid-for-burns/

The WHO burns fact sheet says longer:

  "Cool a thermal burn promptly with cool running water; approximately 20 minutes is commonly advised for smaller
   burns where this can be done safely. Keep the rest of the person warm and avoid delaying urgent treatment."
  https://www.who.int/news-room/fact-sheets/detail/burns

So the string is legacy verbatim and the Egyptian source it cites does say 10 to 15. It is not a porting error, and
it is not unsourced. It is below current WHO advice, and the two sources disagree. Left as is pending a decision;
recorded here with both quotes so the decision is made on the sentences rather than on memory.

## Parenting Q&A: what closed and what is recorded

Closed: the unverified-edit sentence matches legacy word for word (FamilyText.qaEditLine against Family.jsx:716-717),
the date inside it is wrapped in an isolate pair the way legacy wraps it in <bdi>, and the words "مصدر التعديل" are
now the link inside the sentence rather than a URL printed under it (QaEditNotice in FamilyScreen.kt). The URL is
never printed, as in legacy. The age pill is brand on the mint wash: 4.75:1 in both themes, which passes but with
little room, so it is on the same list as the first-aid pill - any change to its size or shade means the measurement
is redone.

Recorded, not built: legacy's tab opens with a remote-status row (RefStatus) that refreshes the family guides and
merges what comes back into the list. This tree has no remote config path at all, so the row is a feature, not a
missing view: it waits on the remote config work and its security rules. When that lands the row and the merge go in
together, and until then the tab reads the bundled guides only.

Also recorded: BudgetScreen.kt:116 shows "اكتب أو انطق المصروف وهيتسجل لوحده" where legacy BudgetPanel.jsx:42 says
"اكتب أو انطق المبلغ والسبب (مثال: 150 جنيه بنزين أو الصق رسالة البنك)". The port rewrote the helper line. Not
changed during the design pass; it is a parity difference, not a typo.
