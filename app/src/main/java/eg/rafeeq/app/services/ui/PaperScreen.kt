package eg.rafeeq.app.services.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.PaperFee
import eg.rafeeq.app.services.PaperGuide
import eg.rafeeq.app.services.ServiceCaseFlows
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.goldText

/**
 * One paper on its own page: where it comes from, how it is issued, and what it costs (19 Dec 2026).
 *
 * The checklist row used to tick and stop there. The three questions a person has when the list names a paper he
 * does not hold now have one page, answered from the issuing service's own record in the same catalogue — or
 * saying which answer the authority does not publish, the same honesty the service page already applies to a
 * service with no published papers. It adds no design of its own: the cards, the numbered steps and the fee rows
 * are the shapes ServiceDetail already draws, in the same order and with the same type scale.
 */
@Composable
fun PaperGuideScreen(service: GovernmentService, caseId: String?, index: Int, catalog: List<GovernmentService>, nav: Nav) {
    val p = LocalRafeeq.current
    val variant = caseId?.let { ServiceCaseFlows.variantFor(service.id, it) }
    val docs = if (variant != null && variant.docs.isNotEmpty()) variant.docs else service.documents
    val paper = docs.getOrNull(index)
    ScreenScaffold(TransitServicesChrome.tr("إزاي أطلع الورقة؟"), nav) {
        if (paper == null) {
            // The list changed under the route (a case edit landed between the tap and the screen). Say it once
            // instead of drawing an empty page that looks like a bug.
            RfCard {
                Text(
                    TransitServicesChrome.tr("الورقة دي مش في قايمة الخدمة دلوقتي؛ افتح الخدمة تاني واختار الورقة."),
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                )
            }
            return@ScreenScaffold
        }
        val issuerId = PaperGuide.issuerId(paper, service.id)
        val issuer = issuerId?.let { id -> catalog.firstOrNull { it.id == id } }
        val record = issuer?.let {
            PaperGuide.of(
                id = it.id, name = it.name, office = it.office, online = it.online, steps = it.steps,
                fees = it.fees.map { fee -> PaperFee(fee.label, fee.price, fee.state) },
            )
        }
        val facts = PaperGuide.facts(record)
        val caseName = variant?.name

        RfCard {
            Text(paper, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(RafeeqSpacing.xs))
            Text(
                TransitServicesChrome.tr("مطلوبة في: ") + service.name + if (caseName != null) " — $caseName" else "",
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText,
            )
        }

        SectionTitle(TransitServicesChrome.tr("تطلعها منين"))
        RfCard {
            Text(
                if (facts.gapWhere) TransitServicesChrome.tr(PaperGuide.WHERE_UNKNOWN) else facts.where,
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            )
        }

        SectionTitle(TransitServicesChrome.tr("إزاي تطلعها"))
        RfCard {
            if (facts.online.isNotBlank()) {
                Text(facts.online, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
            }
            if (facts.steps.isNotEmpty()) {
                if (facts.online.isNotBlank()) Spacer(Modifier.height(RafeeqSpacing.sm))
                // The numbered step row is ServiceDetail's own shape, so the two screens cannot drift.
                facts.steps.forEachIndexed { stepIndex, step ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.size(24.dp).background(p.brand.copy(alpha = .12f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${stepIndex + 1}", color = p.brandText, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(9.dp))
                        Text(step, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), modifier = Modifier.weight(1f))
                    }
                }
            }
            if (facts.gapHow) {
                Text(
                    TransitServicesChrome.tr(PaperGuide.HOW_UNKNOWN),
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                )
            }
        }

        SectionTitle(TransitServicesChrome.tr("بكام"))
        RfCard {
            if (facts.fees.isEmpty()) {
                Text(
                    TransitServicesChrome.tr(PaperGuide.FEE_UNKNOWN),
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                )
            } else {
                facts.fees.forEach { fee -> PaperFeeLine(fee) }
            }
        }

        if (record != null) {
            RfButton(
                TransitServicesChrome.tr("افتح خدمة {name} كاملة", mapOf("name" to record.name)),
                onClick = { nav.push("service:${record.id}") },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            )
        } else {
            RfButton(
                TransitServicesChrome.tr("افتح صفحة الخدمة اللي بتطلبها"),
                onClick = { nav.push("service:${service.id}") },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            )
        }
    }
}

/** The fee row exactly as the service page draws it: label on one side, the figure in the brand tone, the state under it. */
@Composable
private fun PaperFeeLine(fee: PaperFee) {
    val p = LocalRafeeq.current
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(fee.label, modifier = Modifier.weight(1f), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
            Spacer(Modifier.width(RafeeqSpacing.sm))
            fee.price?.let { price ->
                Text(price, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brandText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        when (fee.state) {
            "undated" -> Text(TransitServicesChrome.tr("صفحة بلا تاريخ"), fontSize = RafeeqType.caption, color = p.goldText)
            "unconfirmed" -> Text(TransitServicesChrome.tr("مش منشورة"), fontSize = RafeeqType.caption, color = p.mutedText)
            "not_published" -> Text(TransitServicesChrome.tr("مش منشور"), fontSize = RafeeqType.caption, color = p.mutedText)
            "missing" -> Text(TransitServicesChrome.tr("مفيش قيمة منشورة"), fontSize = RafeeqType.caption, color = p.mutedText)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .45f))
    }
}
