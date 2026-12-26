package eg.rafeeq.app

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Static source/asset contract; actual screenshot render remains an independent QA gate. */
class RootHeaderBrandContractTest {
    private val source = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private val resources = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private fun read(path: String) = File(source, "eg/rafeeq/app/$path").readText()

    @Test fun homeAndSectionsUseOneBrandTileAndOnePageAxis() {
        val shared = read("ui/kit/HeaderBrand.kt")
        val home = read("ui/home/HomeScreen.kt")
        val kit = read("ui/kit/Kit.kt")
        val fallback = read("ui/home/AppBar.kt")
        assertTrue(shared.contains("R.drawable.ic_rafeeq_logo_dark else R.drawable.ic_rafeeq_logo_light"))
        assertTrue(shared.contains("Modifier.size(34.dp)"))
        assertTrue(shared.contains("Modifier.size(FusionTokens.logoSize)"))
        assertTrue(shared.contains("padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.xs)"))
        assertTrue(home.contains("HeaderBrandMark { onOpen(\"home\") }"))
        assertTrue(kit.contains("HeaderBrandMark(onHome = nav?.let"))
        assertTrue(home.contains(".headerBrandInsets()"))
        assertTrue(kit.contains(".headerBrandInsets()"))
        assertTrue(fallback.contains("HeaderBrandGlyph()"))
        assertFalse(home.contains("R.drawable.ic_rafeeq_logo"))
        assertFalse(kit.contains("R.drawable.ic_rafeeq_logo"))
        assertFalse(fallback.contains("R.drawable.ic_rafeeq_logo"))
        assertTrue(shared.contains("Role.Button"))
        assertTrue(shared.contains("if (onHome != null)"))
    }

    @Test fun authenticThemeAssetsUseIdenticalGeometryAndTheirOwnContrastColors() {
        val light = File(resources, "drawable/ic_rafeeq_logo_light.xml").readText()
        val dark = File(resources, "drawable/ic_rafeeq_logo_dark.xml").readText()
        val path = Regex("android:pathData=\"([^\"]+)\"")
        val lightPaths = path.findAll(light).map { it.groupValues[1] }.toList()
        val darkPaths = path.findAll(dark).map { it.groupValues[1] }.toList()
        assertEquals(4, lightPaths.size)
        assertEquals(lightPaths, darkPaths)
        assertTrue(light.contains("android:fillColor=\"#E4F2EE\""))
        assertTrue(light.contains("android:strokeColor=\"#123F46\""))
        assertTrue(dark.contains("android:fillColor=\"#091D20\""))
        assertTrue(dark.contains("android:strokeColor=\"#F7F8F4\""))
    }
}
