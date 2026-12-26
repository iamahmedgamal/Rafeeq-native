package eg.rafeeq.app.services.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.net.Uri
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
import eg.rafeeq.app.ui.theme.RafeeqRadius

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
    if (eg.rafeeq.app.services.ServiceEligibility.isRetiredCase(service.id, caseId)) {
        // A saved link to the old impossible option must not fall back to the ordinary ID papers.
        ScreenScaffold(TransitServicesChrome.tr("إزاي أطلع الورقة؟"), nav) {
            RfCard { Text(TransitServicesChrome.tr(eg.rafeeq.app.services.ServiceEligibility.ID_NOTICE)) }
        }
        return
    }
    val content = eg.rafeeq.app.datapacks.AppContentStore.current()
    val variant = caseId?.let { ServiceCaseFlows.variantFor(service.id, it, content) }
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
        // What the row is comes first: a photocopy, a form, a field and a sentence about the service are not
        // documents, and only a document has an issuing authority (19 Dec 2026).
        val kind = PaperGuide.classify(paper, service.id)
        val looked = kind.looked ?: PaperGuide.looked(paper)
        val issuerId = if (kind.kind == "issued") kind.serviceId else null
        val issuer = issuerId?.let { id -> catalog.firstOrNull { it.id == id } }
        val record = issuer?.let {
            PaperGuide.of(
                id = it.id, name = it.name, office = it.office, online = it.online, steps = it.steps,
                fees = it.fees.map { fee -> PaperFee(fee.label, fee.price, fee.state) },
            )
        }
        // The issuing body answers the papers the catalogue has no page for; a photocopy of a document the person
        // already holds points at the original, so its authority is the original's.
        val authority = if (record == null) (kind.authority ?: if (kind.kind == "copy") PaperGuide.authority(paper) else null) else null
        // The published tariff wins over the catalogue's own rows: it keeps every figure in the channel its page
        // prints it for, and a service the authority prices nowhere is in the table with no rows (19 Dec 2026).
        val published = record?.let { PaperGuide.feeRows(it.id) }
        val facts = PaperGuide.facts(record, authority, published)
        val caseName = variant?.name
        val notADocument = kind.kind == "self" || kind.kind == "data" || kind.kind == "note"
        val kindLine = when (kind.kind) {
            "self" -> PaperGuide.SELF_LINE
            "data" -> PaperGuide.DATA_LINE
            "note" -> PaperGuide.NOTE_LINE
            else -> null
        }
        val context = LocalContext.current
        val openPage: (String) -> Unit = { url ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                // A device with no browser is not a reason to crash the page; the citation stays on screen.
            }
        }

        RfCard {
            Text(paper, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(RafeeqSpacing.xs))
            Text(
                TransitServicesChrome.tr("مطلوبة في: ") + service.name + if (caseName != null) " — $caseName" else "",
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText,
            )
        }

        // The paper's own record, straight from the reviewed catalogue (main, 23 Dec): every paper now carries what
        // it is, where it comes from, how it is submitted, what it costs and where that was read. This card is why a
        // tap on a paper never lands on an empty page - it does not depend on the rule table below finding an issuing
        // service, which only ever covered the papers the fold happened to list.
        val own = service.papers.firstOrNull { it.name == paper }
        if (own != null && listOf(own.what, own.from, own.how, own.fee).any { !it.isNullOrBlank() }) {
            RfCard {
                SectionTitle(TransitServicesChrome.tr("تفاصيل الورقة"))
                val line: @Composable (String, String?) -> Unit = { label, value ->
                    if (!value.isNullOrBlank()) {
                        Text(
                            label + ": " + value,
                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
                line(TransitServicesChrome.tr("إيه هي"), own.what)
                line(TransitServicesChrome.tr("بتتجاب منين"), own.from)
                line(TransitServicesChrome.tr("بتتقدم إزاي"), own.how)
                line(TransitServicesChrome.tr("رسومها"), own.fee)
                line(TransitServicesChrome.tr("بتنطبق إمتى"), own.whenText)
                if (own.source.isNotBlank()) {
                    Text(
                        TransitServicesChrome.tr("المصدر"),
                        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        fontWeight = FontWeight.Bold, color = p.brandText,
                        modifier = Modifier.clickable { openPage(own.source) },
                    )
                }
            }
        }

        if (notADocument && kindLine != null) {
            RfCard {
                Text(
                    TransitServicesChrome.tr(kindLine),
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                )
            }
        }

        if (!notADocument) {
            SectionTitle(TransitServicesChrome.tr("تطلعها منين"))
            RfCard {
                val whereText = when {
                    kind.kind == "copy" -> TransitServicesChrome.tr(PaperGuide.COPY_LINE) +
                        if (facts.where.isNotBlank()) " " + TransitServicesChrome.tr(PaperGuide.ORIGINAL_LINE) + facts.where else ""
                    facts.gapWhere && looked != null -> TransitServicesChrome.tr(
                        PaperGuide.LOOKED_LINE,
                        mapOf("date" to eg.rafeeq.app.transit.DateFormat.ar(looked.checkedAt), "reason" to looked.reason),
                    )
                    facts.gapWhere -> TransitServicesChrome.tr(PaperGuide.WHERE_UNKNOWN)
                    else -> facts.where
                }
                Text(whereText, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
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
                                Modifier.size(24.dp).background(p.brand.copy(alpha = .12f), RoundedCornerShape(RafeeqRadius.small)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${stepIndex + 1}", color = p.brandText, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(step, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (facts.gapHow && kind.kind != "copy") {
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
        }

        when {
            record != null -> RfButton(
                TransitServicesChrome.tr("افتح خدمة {name} كاملة", mapOf("name" to record.name)),
                onClick = { nav.push("service:${record.id}") },
                modifier = Modifier.fillMaxWidth(),
            )
            authority != null && authority.url.isNotBlank() -> RfButton(
                TransitServicesChrome.tr("افتح صفحة الجهة"),
                onClick = { openPage(authority.url) },
                modifier = Modifier.fillMaxWidth(),
            )
            else -> RfButton(
                TransitServicesChrome.tr("افتح صفحة الخدمة اللي بتطلبها"),
                onClick = { nav.push("service:${service.id}") },
                modifier = Modifier.fillMaxWidth(),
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
            // Same rule as the service page: «unconfirmed» means the authority does publish the figure and we have
            // not confirmed it, so the tag says «مش متحقق» — never «مش منشورة», which is a claim we cannot prove.
            "unconfirmed" -> Text(TransitServicesChrome.tr("مش متحقق"), fontSize = RafeeqType.caption, color = p.mutedText)
            "not_published" -> Text(TransitServicesChrome.tr("مش منشورة"), fontSize = RafeeqType.caption, color = p.mutedText)
            "missing" -> Text(TransitServicesChrome.tr("مفيش قيمة منشورة"), fontSize = RafeeqType.caption, color = p.mutedText)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .45f))
    }
}
