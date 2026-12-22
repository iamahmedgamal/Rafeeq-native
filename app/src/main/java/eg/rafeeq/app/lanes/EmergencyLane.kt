package eg.rafeeq.app.lanes

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.TransitServicesChrome
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * «الطوارئ» — the full native emergency screen (Muse, 17 Dec).
 *
 * Until now native had the numbers only inside the assistant's answers: no
 * home tile, no navigation target, no screen — while the dashboard already
 * treated "emergency" as always-visible. This lane is that screen. The list
 * is the web's documented EMERGENCY list (services.js, each row carrying its
 * authority's page, checked 2026-12-08) — same rows, same order, nothing
 * invented. 122/123/180 lead as large call buttons; every row dials directly
 * (ACTION_DIAL, tel:) and every target is at least 44dp.
 */
object EmergencyLane : LaneEntry {
    override val tabId = "emergency"

    data class Row(val name: String, val number: String, val desc: String)

    /** Web services.js EMERGENCY, verbatim rows and order (checked 2026-12-08). */
    val ROWS: List<Row> = listOf(
        Row("النجدة", "122", "بلاغات الشرطة والطوارئ الأمنية العاجلة"),
        Row("الإسعاف", "123", "حالات الطوارئ الطبية والحوادث الحرجة"),
        Row("المطافئ", "180", "الحماية المدنية والحرائق والإنقاذ"),
        Row("طوارئ الصحة والسموم", "137", "غرفة الطوارئ المركزية وتوجيه مراكز السموم والرعايات"),
        Row("طوارئ الغاز", "129", "تسريب الغاز الطبيعي والطوارئ"),
        Row("طوارئ الكهرباء", "121", "أعطال وانقطاعات الكهرباء"),
        Row("طوارئ المياه", "125", "أعطال وكسور مواسير المياه والصرف"),
        Row("نجدة الطفل", "16000", "خط نجدة الطفل التابع للمجلس القومي للأمومة والطفولة"),
        Row("المجلس القومي للمرأة", "15115", "الاستشارات والدعم القانوني والاجتماعي للأسرة، يوميًا من 9 ص إلى 9 م"),
        Row("مكافحة الإدمان", "16023", "الخط الساخن لعلاج الإدمان مجاناً وبسرية"),
        Row("إغاثة الطرق", "01221110000", "الإدارة العامة للمرور — حوادث الطرق السريعة"),
        Row("شرطة السياحة", "126", "بلاغات ومساعدة السائحين"),
        Row("حماية المستهلك", "19588", "شكاوى الأسعار والغش التجاري"),
        Row("التأمينات الاجتماعية", "16217", "الخط الساخن للهيئة القومية للتأمين الاجتماعي"),
        Row("الشكاوى الحكومية الموحدة", "16528", "منظومة الشكاوى الحكومية الموحدة برئاسة مجلس الوزراء — شكاوى الخدمات الحكومية"),
        Row("شكاوى العمل", "19468", "الخط الساخن لوزارة العمل — الشكاوى العمالية والاستفسارات"),
    )

    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val content = eg.rafeeq.app.datapacks.AppContentStore.current()
        val rows = ROWS.map { base -> eg.rafeeq.app.datapacks.AppContentReaders.emergency(eg.rafeeq.app.datapacks.AppContentReaders.EmergencyText(base.name, base.number, base.desc), content) }
        val context = LocalContext.current
        val p = LocalRafeeq.current
        val dark = LocalIsDark.current

        fun dial(number: String) {
            val clean = number.filter { it.isDigit() || it == '+' }
            runCatching {
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")))
            }
        }

        ScreenScaffold(TransitServicesChrome.tr("الطوارئ"), nav) {
            Text(
                TransitServicesChrome.tr("اضغط على الرقم للاتصال على طول."),
                fontSize = RafeeqType.caption,
                fontWeight = FontWeight.Medium,
                color = p.mutedText,
            )
            // The three life-safety numbers first, large enough to hit under stress.
            rows.take(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .clip(RoundedCornerShape(RafeeqRadius.card))
                        .background(p.emergency)
                        .clickable { dial(row.number) }
                        .semantics {
                            role = Role.Button
                            contentDescription = HomeProfileChrome.tr("اتصال بـ {name}، {number}", mapOf("name" to TransitServicesChrome.tr(row.name), "number" to row.number))
                        }
                        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
                ) {
                    Icon(
                        painterResource(R.drawable.rf_services_phone), null,
                        tint = Color.White, modifier = Modifier.size(24.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            TransitServicesChrome.tr(row.name), color = Color.White,
                            fontSize = RafeeqType.title, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            TransitServicesChrome.tr(row.description), color = Color.White.copy(alpha = .85f),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        "‎${row.number}", color = Color.White,
                        fontSize = RafeeqType.title, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false,
                    )
                }
                row.source?.let { eg.rafeeq.app.datapacks.ContentAttribution(it) }
            }
            // The rest of the documented list, same order as the web.
            rows.drop(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(RafeeqRadius.row))
                        .background(p.cardSurface)
                        .clickable { dial(row.number) }
                        .semantics {
                            role = Role.Button
                            contentDescription = HomeProfileChrome.tr("اتصال بـ {name}، {number}", mapOf("name" to TransitServicesChrome.tr(row.name), "number" to row.number))
                        }
                        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
                ) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(RafeeqRadius.control))
                            .background(if (dark) p.brand.copy(alpha = .25f) else p.mintWash),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.rf_services_phone), null,
                            tint = p.brandText, modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            TransitServicesChrome.tr(row.name),
                            color = if (dark) Color.White else p.nile,
                            fontSize = RafeeqType.body, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            TransitServicesChrome.tr(row.description), color = p.mutedText,
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        "‎${row.number}",
                        color = if (dark) p.mint else p.brand,
                        fontSize = RafeeqType.body, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false,
                    )
                }
                row.source?.let { eg.rafeeq.app.datapacks.ContentAttribution(it) }
            }
            Text(
                TransitServicesChrome.tr("الأرقام من صفحات الجهات الرسمية، اتراجعت 8 ديسمبر 2026."),
                fontSize = RafeeqType.caption,
                color = p.mutedText,
                modifier = Modifier.padding(top = RafeeqSpacing.xs),
            )
        }
    }
}
