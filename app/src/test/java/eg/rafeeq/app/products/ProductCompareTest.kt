package eg.rafeeq.app.products

import org.junit.Assert.*
import org.junit.Test

class ProductCompareTest {
    private fun sample(name: String, parent: String?, origin: String?, verdict: String) = Product(
        id = name, name = name, nameEn = null, gtin = null, brand = name,
        parent = parent, origin = origin, manufacture = null, ownership = null,
        classification = "listed", verdict = verdict, campaign = null, reason = null,
        campaignSource = null, source = "src", verifiedAt = "2026-12-20",
        category = "", alternatives = emptyList(), aliases = emptyList(),
    )

    @Test fun comparesWithAlternativeAndDropsEmptyRows() {
        val left = sample("منتج أ", "شركة عالمية", "أمريكا", "yes")
        val alt = ProductAlternative("بديل مصري", "مصدر موثق", "شركة مصرية")
        val cmp = ProductCompare.compareWithAlternative(left, alt)
        assertEquals("منتج أ", cmp.leftTitle)
        assertEquals("بديل مصري", cmp.rightTitle)
        assertTrue(cmp.rows.any { it.labelKey == "الشركة الأم" && it.left == "شركة عالمية" && it.right == "—" })
        assertFalse(cmp.rows.any { it.left == "—" && it.right == "—" })
    }

    @Test fun comparesTwoCatalogProductsSideBySide() {
        val a = sample("أ", "شركة 1", "مصر", "no")
        val b = sample("ب", "شركة 2", "فرنسا", "yes")
        val cmp = ProductCompare.compareProducts(a, b)
        assertEquals("مصر", cmp.rows.first { it.labelKey == "بلد المنشأ" }.left)
        assertEquals("فرنسا", cmp.rows.first { it.labelKey == "بلد المنشأ" }.right)
    }
}
