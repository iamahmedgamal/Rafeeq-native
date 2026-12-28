package eg.rafeeq.app

import eg.rafeeq.app.profile.ProfileSaveErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProfileSaveErrorsTest {
    @Test fun knownCodeMapsToSpecificMessage() {
        assertEquals("اسم المستخدم مستخدم بالفعل أو ملكيته محتاجة مراجعة.", ProfileSaveErrors.message("username_taken"))
        assertEquals(
            "الاسم الجديد لازم يكون من 5 لـ 20 حرف أو رقم. الاسم الحالي اللي محدداه الإدارة ممكن يفضل زي ما هو.",
            ProfileSaveErrors.message("username_length", 5),
        )
    }

    @Test fun unknownAndLegacyFallBackGeneric() {
        assertEquals("تعذر الحفظ", ProfileSaveErrors.message("brand_new_code"))
        assertEquals("تعذر الحفظ", ProfileSaveErrors.message(null))
        assertEquals("تعذر الحفظ", ProfileSaveErrors.message(""))
        // Legacy Arabic text is not a code and must never be echoed back.
        assertFalse(ProfileSaveErrors.message("اسم المستخدم مستخدم بالفعل").contains("مستخدم بالفعل"))
    }
}
