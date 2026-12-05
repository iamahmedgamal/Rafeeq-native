# First-aid and parenting Q&A: gap lists against Family.jsx

Read both sides on Dec 5 2026. Legacy blocks are Family.jsx 693 to 705 (first aid) and 707 to 719 (parenting Q&A).
Kotlin is FirstAidTab in family/ui/FamilyScreen.kt from line 430, and the qa tab.

## First aid

Already matching: the banner sentence verbatim (FIRST_AID_BANNER), the per-guide card, the title, the emergency
number always visible and a button only when a call can be placed, the numbered steps in order, and the source line.

Open gaps:
1. The banner is a plain tinted box here; legacy is an amber-bordered panel with the warning mark on its own
   surface, and a dark pair. This is the same shape as the vitals red alert, which is now done, so it should reuse
   that pattern rather than invent a second one.
2. The emergency number is a brand button here and a rose filled pill with a phone mark in legacy. That one is not
   cosmetic: it is the one control in the screen that has to read as urgent.
3. The steps are numbered by hand as "1. " inside the text, which in RTL puts the number on the wrong side of the
   line and mixes an LTR digit run into RTL prose. Legacy uses an ordered list, so the numbers sit in the list
   position. Either a real numbered row or an isolated prefix, decided by what the render shows at 320dp.
4. The source line uses the muted tone; legacy is a lighter slate. Since the muted tone moved to 7.0 for contrast,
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
