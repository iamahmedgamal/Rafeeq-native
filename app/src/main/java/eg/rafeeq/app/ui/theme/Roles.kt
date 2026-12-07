package eg.rafeeq.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * What a colour means, separated from what it is.
 *
 * `Palettes.kt` is generated from the web app's `index.css`, so its names are colour names: `brand`, `brass`,
 * `dangerSoft`. A colour name invites use anywhere - `brand` ended up meaning "press this", "this is chosen",
 * "this failed" and "this is Pro" at the same time, which is why a failure could wear the primary green.
 *
 * Screens should use these roles instead. Each answers one question and no other:
 *
 *  - [action]      a control that does something when pressed. A filled action surface is the one thing to press.
 *  - [selectedFill] / [selectedText] / [selectedBorder]  a state: a chosen chip, the active tab, the active filter.
 *                  Tint, not fill; it has to read as "this is chosen", never as "press this".
 *  - [destructive] the fill on a delete or remove confirm, and nowhere else.
 *  - [failure]     text, icon or outline for anything that failed, including a retry that follows a failure.
 *  - [warning]     time pressure only (the prayer countdown's last quarter hour), not failure.
 *  - [premium]     Pro identity only: the Pro card edge and the Pro badge. Not general decoration.
 *
 * Success has no colour on purpose: a confirmation is normal ink with a check glyph, so the app has exactly two
 * coloured status families - failure and urgency - and neither competes with a button.
 */
val RafeeqPalette.action: Color get() = brand

/** A chosen chip, tab or filter: the wash, with [selectedText] on it and [selectedBorder] around it. */
val RafeeqPalette.selectedFill: Color get() = mintWash
val RafeeqPalette.selectedText: Color get() = nile
val RafeeqPalette.selectedBorder: Color get() = nile

/** A segmented control's chosen segment may fill solidly with this and set its label in [selectedOnFill]. */
val RafeeqPalette.selectedOnFill: Color get() = mint

/** The delete or remove confirm's fill. Nothing else. */
val RafeeqPalette.destructive: Color get() = danger

/** Anything that failed: message text, icon, outline, and a retry that follows a failure. */
val RafeeqPalette.failure: Color get() = dangerSoft

/** Time pressure, not failure. */
val RafeeqPalette.warningTime: Color get() = warning

/** Pro identity: the Pro edge and the Pro badge. The crown is the ambassador rank mark and appears only there. */
val RafeeqPalette.premium: Color get() = brass
