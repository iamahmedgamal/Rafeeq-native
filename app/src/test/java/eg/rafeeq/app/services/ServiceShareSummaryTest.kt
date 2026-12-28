package eg.rafeeq.app.services

import org.junit.Assert.*
import org.junit.Test

class ServiceShareSummaryTest {
    @Test fun includesOnlyVerifiedNonBlankFields() {
        val svc = GovernmentService(
            id = "passport",
            name = "استخراج جواز سفر",
            source = "",
            sourceTitle = "وزارة الداخلية",
            sourceUrl = "https://moi.gov.eg",
            checkedAt = "2026-12-20",
            online = "",
            office = "",
            documents = listOf("بطاقة الرقم القومي", "3 صور شخصية"),
            steps = listOf("تقديم الطلب في الجوازات", "دفع الرسوم"),
            fees = listOf(ServiceFee("جواز عادي", "1110 ج.م", "verified")),
            note = "",
        )
        val out = ServiceShareSummary.format(svc, svc.documents, svc.steps, svc.fees, "عادي")
        assertTrue(out.contains("استخراج جواز سفر — عادي"))
        assertTrue(out.contains("• بطاقة الرقم القومي"))
        assertTrue(out.contains("1. تقديم الطلب في الجوازات"))
        assertTrue(out.contains("• جواز عادي: 1110 ج.م"))
        assertTrue(out.contains("المصدر: وزارة الداخلية"))
        assertTrue(out.contains("آخر مراجعة: 2026-12-20"))
        assertTrue(out.contains("https://moi.gov.eg"))
    }
}
