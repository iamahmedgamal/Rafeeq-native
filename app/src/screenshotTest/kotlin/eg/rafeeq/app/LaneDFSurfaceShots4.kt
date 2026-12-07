package eg.rafeeq.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.ui.AddMemberForm
import eg.rafeeq.app.family.ui.DeleteMemberConfirm
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * 320dp renders, batch 4 of the lane D ledger: the three member-block states a tab render cannot show,
 * because each one needs a tap to open it. Same device config and the same build-box command as batch 1:
 *   ./gradlew :app:testDebugUnitTest --tests 'eg.rafeeq.app.LaneDFSurfaceShots4'
 *
 * Each state is drawn by the composable the screen itself calls, with the same words, so a render here is
 * evidence for the state and not for a copy of it.
 */
class LaneDFSurfaceShots4 {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2400, density = com.android.resources.Density.XHIGH
        )
    )

    private val child = FamilyMember("c1", "سلمى", "طفل", birthDate = "2026-10-01")

    // Family — Member block: add form, empty
    @Test fun addForm320() = formShot("b4_add_form_320", false, null)
    @Test fun addForm320Dark() = formShot("b4_add_form_320_dark", true, null)

    // Family — Member block: edit form, prefilled with the selected member
    @Test fun editForm320() = formShot("b4_edit_form_320", false, child)
    @Test fun editForm320Dark() = formShot("b4_edit_form_320_dark", true, child)

    // Family — Member block: delete confirm, naming the member
    @Test fun deleteConfirm320() = deleteShot("b4_delete_confirm_320", false)
    @Test fun deleteConfirm320Dark() = deleteShot("b4_delete_confirm_320_dark", true)

    private fun formShot(name: String, dark: Boolean, initial: FamilyMember?) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            val p = LocalRafeeq.current
            val isDark = LocalIsDark.current
            Column(Modifier.fillMaxSize().background(p.paper).padding(12.dp)) {
                RfCard(Modifier.fillMaxWidth()) {
                    AddMemberForm(ink = if (isDark) p.paper else p.ink, initial = initial, onSave = { _, _, _, _ -> })
                }
            }
        }
    }

    private fun deleteShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            val p = LocalRafeeq.current
            val isDark = LocalIsDark.current
            Column(Modifier.fillMaxSize().background(p.paper).padding(12.dp)) {
                DeleteMemberConfirm(
                    name = child.name,
                    ink = if (isDark) p.paper else p.ink,
                    onConfirm = {},
                    onCancel = {}
                )
            }
        }
    }
}
