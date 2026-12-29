package eg.rafeeq.app.products.brands

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The brand key the published brand-reference document merges on, held to the web's own answers.
 *
 * Every expected value on the right was produced by running the live `canonicalBrandKey` from
 * `src/data/brandAliases.js` (29 Dec 2026) over the same string, not by reading the table: a key that is merely
 * similar to the web's would put two rows for one brand in the list, or split one brand into two, and neither
 * shows up as a crash.
 */
class BrandAliasesTest {

    @Test
    fun theKeyIsTheWebsKeyForEnglishArabicAndMixedBrands() {
        val expected = listOf(
            "Dove" to "dove",
            "دوف" to "dove",
            "دوف " to "dove",
            "Molfix" to "molfix",
            "مولفيكس" to "molfix",
            "Philips Avent" to "philipsavent",
            "فيلبس ايفنت" to "philipsavent",
            "Dr. Brown's" to "drbrowns",
            "OMO" to "omo",
            "أومو" to "omo",
            "Chicco" to "chicco",
            "كيكو" to "chicco",
            "Nivea cream" to "كريمنيفياniveacream",
            "كريم نيفيا Nivea cream" to "كريمنيفياniveacream",
            "Fair & Lovely" to "فيراندلفليfairlovely",
            "Coca-Cola" to "cocacola",
            "كوكاكولا" to "cocacola",
            "Sprite" to "sprite",
            "سبرايت" to "sprite",
            "Pepsi" to "pepsi",
            "بيبسي" to "pepsi",
            "McVitie's Digestive" to "mcvitiesdigestive",
            "Digestive" to "mcvitiesdigestive"
        )
        for ((brand, key) in expected) assertEquals("key of «$brand»", key, BrandAliases.canonicalBrandKey(brand))
    }

    @Test
    fun aBrandTheTableNeverHeardOfKeepsItsOwnNormalisedForm() {
        // The web's fallback is the normalised string itself, which is why «x y z» answers «xyz» and not «».
        assertEquals("xyz", BrandAliases.canonicalBrandKey("x y z"))
        assertEquals("", BrandAliases.canonicalBrandKey("  "))
        assertEquals("", BrandAliases.canonicalBrandKey(null))
        // `+` reads as «plus» before anything else is stripped.
        assertEquals("plusplus", BrandAliases.canonicalBrandKey("+plus"))
    }

    @Test
    fun theSeatsTheWebFoldsAreFolded() {
        // أ إ آ ٱ to ا, ى to ي, ة to ه - the three lines that make «مصطفى» and «مصطفي» one brand.
        assertEquals(BrandAliases.canonicalBrandKey("مصطفى"), BrandAliases.canonicalBrandKey("مصطفي"))
        assertEquals(BrandAliases.canonicalBrandKey("أحمد"), BrandAliases.canonicalBrandKey("احمد"))
        assertEquals(BrandAliases.canonicalBrandKey("قهوة"), BrandAliases.canonicalBrandKey("قهوه"))
    }

    @Test
    fun theTableIsTheWholeWebTableAndNotASampleOfIt() {
        // 1718 canonical brands is the size of the live table; a partial port would still pass the cases above.
        assertEquals(1718, BrandAliases.TABLE.size)
        assertEquals(listOf("مولفيكس"), BrandAliases.TABLE["molfix"])
    }
}
