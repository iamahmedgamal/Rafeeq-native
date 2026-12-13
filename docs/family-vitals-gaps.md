# Vitals tab: gap list against VitalsLog.jsx

Read both sides on Dec 5 2026. Legacy is `src/src/components/VitalsLog.jsx` (97 lines), Kotlin is
`family/ui/FamilyVitalsTab.kt` (210 lines). Behaviour that already matches: the six type cards in two columns, the
newest value with its verdict, the sparkline threshold of two readings, the red-flag line, the per-type log capped
at thirty rows, the two-step delete, the empty log line, and the future-time clamp at now plus sixty seconds.

Open gaps, in the order they should be taken:

1. Tone chips. Legacy draws every verdict as a filled chip: emerald-100/800, amber-100/900, orange-100/900,
   red-100/800 and slate-100/700 in light, each with a tinted dark pair. The Kotlin draws bare coloured text. This
   is the largest visual difference on the screen and it needs a tone table with both themes, measured.
2. Active type card. Legacy marks the selected type with a brand border, a mint-wash background and a 2px ring;
   the Kotlin card shows no selected state at all, so the form header is the only cue for which type is being
   entered. RfCard takes no colour or border, so this needs a local card rather than the kit one.
3. The header card. Legacy is a brand-to-emerald gradient with white text and the Activity icon. The Kotlin is a
   plain card. Either port the gradient or record it as a deliberate flattening; it has not been decided.
4. The red alert. Legacy wraps the red verdict in a bordered alert box with an AlertTriangle icon and its own
   surface. The Kotlin renders three lines in a plain card, so the one state that has to look different does not.
5. The date and time field. Legacy is a datetime-local input with a max of now plus sixty seconds. The Kotlin is a
   free text field with a format hint and a silent fallback to now when it cannot be parsed, which means a typo
   records the wrong time without saying so. This one is a behaviour difference, not a style one.
6. The note field has no maxLength of 120, which the legacy enforces on input.
7. The save button. Legacy is full width with a Plus icon; the Kotlin is the kit button. Cosmetic, record only.
8. The measurement context. Legacy uses a select, the Kotlin uses chips. Chips fit at 320dp for two or three
   options, so this stays unless the gate finds a wrap.

## Agreed order (main, Dec 5 2026)

Data correctness before look, and the pairs are the run boundaries:

Run A: item 5 and item 6 together. The date and time field becomes a real picker capped at now plus sixty seconds,
and a value that cannot be parsed refuses the save with a message instead of quietly writing now. The note gets its
120-character limit with a counter that shows the limit before it is reached, not only after.

Run B: items 1, 2, 4 and 3 together, and they do not cross a run boundary half applied. Tone chips, the selected
card state, the red verdict as a bordered alert with the icon, then the header gradient.

Item 3 is a port, not a flattening: restoring the legacy gradient is implementing what is already agreed, so it does
not go to Ahmed first. Record it here as ported when it lands.

Last, and only if the gate has not found something worse: items 7 and 8.

## Status, Dec 5 2026

Done: item 5 (a real date and time picker, no parsing, a time past now plus sixty refused with a message), item 6
(the 120-character note limit with a counter), item 1 (tone chips with legacy's five tones in both themes), item 2
(the selected type card's border and fill), item 4 (the red verdict as a bordered alert with the warning mark), and
item 3.

Item 3 was ported, not flattened: the header is the legacy brand-to-emerald gradient with white text and the
activity mark.

Two things the render caught that the tests could not: the field showed the date before the time until the string
was isolated for RTL, and the floating label drew the outline stroke through its own letters, so the label now sits
plain above the field. The field also shows dd/MM/yyyy to match FamilyDates, not ISO.

Still open: item 7 (full-width save with the plus icon) and item 8 (chips against the legacy select), both cosmetic.
