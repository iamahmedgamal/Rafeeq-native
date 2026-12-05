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
