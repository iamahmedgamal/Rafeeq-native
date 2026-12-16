package eg.rafeeq.app

import eg.rafeeq.app.ui.theme.RafeeqThemes
import eg.rafeeq.app.ui.theme.action
import eg.rafeeq.app.ui.theme.destructive
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.premium
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedOnFill
import eg.rafeeq.app.ui.theme.withDarkWash
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.statusBadgeBorder
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import eg.rafeeq.app.ui.theme.warningTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The roles are the contract screens write against, so they have to stay separate: a chosen chip must not be the
 * action colour, and a failure must not be either. Every theme is checked, light and dark, because a role that
 * collapses in one palette is how the five-jobs green started.
 */
class ThemeRolesTest {

    private fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        fun lum(c: androidx.compose.ui.graphics.Color): Double {
            fun ch(v: Float) = if (v <= 0.03928f) v / 12.92 else Math.pow(((v + 0.055) / 1.055).toDouble(), 2.4)
            return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
        }
        val l1 = lum(a); val l2 = lum(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    @Test fun everyThemeKeepsTheRolesApart() {
        for ((name, light) in RafeeqThemes.all) for ((variant, p) in listOf("light" to light, "dark" to light.forDark().withDarkWash())) {
            assertNotEquals("$name/$variant: a chosen chip must not be the action colour", p.action, p.selectedFill)
            assertNotEquals("$name/$variant: a failure must not be the action colour", p.action, p.failure)
            assertNotEquals("$name/$variant: destructive must not be the action colour", p.action, p.destructive)
            assertNotEquals("$name/$variant: premium must not be the action colour", p.action, p.premium)
        }
    }

    @Test fun aChosenChipIsReadable() {
        for ((name, light) in RafeeqThemes.all) for ((variant, p) in listOf("light" to light, "dark" to light.forDark().withDarkWash())) {
            val ratio = contrast(p.selectedText, p.selectedFill)
            assertTrue("$name/$variant: selected label on the selected wash is $ratio, needs 4.5", ratio >= 4.5)
        }
    }

    @Test fun aSegmentedChoiceIsReadableOnItsFill() {
        for ((name, light) in RafeeqThemes.all) for ((variant, p) in listOf("light" to light, "dark" to light.forDark().withDarkWash())) {
            // The segmented control fills with mint on light and with night2 on dark (NotifSheet:121,
            // ProfileParts:69), so the label is measured on the fill that theme actually draws.
            val fill = if (variant == "dark") p.night2 else p.selectedOnFill
            val ratio = contrast(p.selectedText, fill)
            assertTrue("$name/$variant: chosen segment label on its fill is $ratio, needs 4.5", ratio >= 4.5)
        }
    }

    @Test fun aRepeatedStatusBadgeIsReadable() {
        // «غير رسمي» and the transit pills: mint wash, teal edge, nile text. Gold is reserved for
        // the next prayer and its progress bar, so this badge must clear AA on its own wash and
        // its edge must clear the 3:1 non-text floor against the wash in every theme.
        for ((name, light) in RafeeqThemes.all) for ((variant, p) in listOf("light" to light, "dark" to light.forDark().withDarkWash())) {
            val text = contrast(p.statusBadgeText, p.statusBadgeFill)
            assertTrue("$name/$variant: badge text on mint wash is $text, needs 4.5", text >= 4.5)
            val edge = contrast(p.statusBadgeBorder, p.statusBadgeFill)
            assertTrue("$name/$variant: badge teal edge on mint wash is $edge, needs 3", edge >= 3.0)
        }
    }

    @Test fun failureAndWarningAreDifferentJobs() {
        for ((name, light) in RafeeqThemes.all) for ((variant, p) in listOf("light" to light, "dark" to light.forDark().withDarkWash())) {
            assertNotEquals("$name/$variant: urgency is not failure", p.failure, p.warningTime)
        }
    }

    @Test fun actionIsStillTheThemesBrand() {
        assertEquals(RafeeqThemes.all.getValue("classic").brand, RafeeqThemes.all.getValue("classic").action)
        // The border of a chosen chip belongs to the state family, not to the action colour: the whole point is that
        // a state never borrows the colour of a button.
        assertEquals(RafeeqThemes.all.getValue("classic").selectedBorder, RafeeqThemes.all.getValue("classic").selectedText)
    }
}
