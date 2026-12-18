package eg.rafeeq.app.profile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The privacy sheet and the screens around it must not drift apart.
 *
 * Two things are pinned here: the deletion paragraph names the address through [AccountDeletion.EMAIL] rather than a
 * hand-typed copy, so changing the constant cannot leave the sheet pointing at an address that no longer exists; and
 * the two wording corrections that were made deliberately stay made, because both of them removed a sentence that was
 * not true rather than adding one that was.
 */
class PrivacyCopyGuardTest {

    private fun paragraphs() = ProfileStaticCopy.PRIVACY_SECTIONS_PLAY.flatMap { it.paragraphs }

    @Test fun theDeletionParagraphNamesTheAddressThroughTheConstant() {
        // The paragraph keeps the address as {AccountDeletion_EMAIL} so the line stays translatable;
        // ProfileSheets substitutes AccountDeletion.EMAIL back before the sheet is drawn, so the reader
        // still sees the address. Either form counts as «names it through the constant».
        val named = paragraphs().filter {
            it.contains(AccountDeletion.EMAIL) || it.contains("{AccountDeletion_EMAIL}")
        }
        assertTrue("no privacy paragraph names " + AccountDeletion.EMAIL, named.isNotEmpty())
        assertTrue("the deletion paragraph is the one that must name it", named.any { it.contains("حذف الحساب") || it.contains("اطلب الحذف") })
    }

    @Test fun theVaultLineNamesTheAutomaticBackupAndTheCopyTheyAskFor() {
        val vault = paragraphs().first { it.contains("الخزنة") }
        assertTrue("the automatic Google backup carries no copy", vault.contains("مفيش نسخة منها في النسخة الاحتياطية التلقائية بتاعة جوجل"))
        assertTrue("the Drive copy is made only when they ask for it", vault.contains("بتتعمل بس لو طلبتها بنفسك"))
        assertFalse("nothing may claim the encrypted copy stays on the phone only", vault.contains("على جهازك فقط"))
    }

    @Test fun theAssistantLineNamesTheProcessorAndClaimsNoFreeTierUse() {
        val assistant = paragraphs().first { it.contains("Google Gemini") }
        assertTrue("the processor is named", assistant.contains("Google Gemini"))
        assertTrue("the route through our own server is stated", assistant.contains("سيرفر رفيق"))
        assertFalse("no claim about the free tier using content", assistant.contains("الفئة المجانية"))
    }
}
