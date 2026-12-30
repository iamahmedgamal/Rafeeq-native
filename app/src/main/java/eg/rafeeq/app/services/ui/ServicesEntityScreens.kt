package eg.rafeeq.app.services.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.services.ServiceEntity
import eg.rafeeq.app.services.ServicesEntities
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText

/**
 * The services directory, v3 (22 Dec 2026): the map's 51 entities over 12 sections, in the country's usage order.
 *
 * A card is one entity. 41 of them open their service straight away — the entity is the service, and Muse's card
 * carries the choices in its description and its badge. The 10 that hold several procedures open a page of their
 * own, because that is the only case where there is something to choose between.
 *
 * Nothing here is written by hand: the names, the choices and the order all come from the map, and every row is
 * bound to a `service_id` that the catalogue already has.
 */

/** The chevron points to the end edge: left in Arabic, right in English, never a fixed direction. */
@Composable
private fun EndChevron(tint: androidx.compose.ui.graphics.Color) {
    Icon(
        painterResource(
            if (LocalLayoutDirection.current == LayoutDirection.Rtl) R.drawable.rf_chevron_left
            else R.drawable.rf_chevron_right
        ),
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = tint,
    )
}

/**
 * One entity card: title (16/24/600, two lines), the choices as the description line (13/20, always), the count
 * as a 26dp pill, and the chevron. The card is 80dp on one line of description and grows to 104 when it wraps.
 */
@Composable
internal fun EntityCard(entity: ServiceEntity, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    RfCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    entity.name,
                    fontSize = 16.sp,
                    lineHeight = RafeeqType.lineHeight(16.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // A card whose summary is empty used to stand shorter than the card beside it (muse, 23 Dec); the
                // description's own line is reserved so a row of cards reads as one grid.
                if (entity.summary.isBlank()) {
                    val twoLines = with(androidx.compose.ui.platform.LocalDensity.current) {
                        RafeeqType.lineHeight(13.sp).toDp() * 2
                    }
                    Spacer(Modifier.height(twoLines))
                }
                if (entity.summary.isNotBlank()) {
                    // Whole choices only (main, 22 Dec, list item 5): the line used to be ellipsized mid-word, so
                    // «بطاقة التموين» read «فصل نفسي · ن.». The description drops a whole trailing choice instead,
                    // which keeps the card's shape (still at most two lines) and never shows half a word.
                    BoxWithConstraints {
                        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                        val lineStyle = androidx.compose.material3.LocalTextStyle.current.copy(
                            fontSize = 13.sp,
                            lineHeight = RafeeqType.lineHeight(13.sp),
                            color = p.mutedText,
                        )
                        val room = constraints.maxWidth.toFloat()
                        val parts = entity.summaryParts
                        // The measurer has to be told the room it is measuring into. Without `constraints` it measures
                        // an unbounded line, never reports overflow, and the drop-a-whole-choice loop below never
                        // drops anything - so the Text then ellipsised mid-word on the card at 320dp («… · بدل
                        // فاق…», review of build 533, 27 Dec). With the real width the loop does its job.
                        val lineWidth = androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxWidth)
                        val line = remember(parts, room, lineStyle) {
                            var shown = parts
                            while (shown.size > 1) {
                                val laid = measurer.measure(
                                    androidx.compose.ui.text.AnnotatedString(shown.joinToString(" · ")),
                                    style = lineStyle,
                                    maxLines = 2,
                                    constraints = lineWidth,
                                )
                                if (!laid.hasVisualOverflow) break
                                shown = shown.dropLast(1)
                            }
                            shown.joinToString(" · ")
                        }
                        Text(
                            line,
                            fontSize = 13.sp,
                            lineHeight = RafeeqType.lineHeight(13.sp),
                            color = p.mutedText,
                            maxLines = 2,
                            // Only a single choice that is longer than two lines can reach this, and then a mark
                            // beats silently losing its end.
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.width(RafeeqSpacing.sm))
            // The bare «1» «5» «3» badge is gone (Muse, 24 Dec): a number with no noun says nothing, and the
            // card already names its choices under the title. The chevron alone says the card opens.
            Spacer(Modifier.width(RafeeqSpacing.xs))
            EndChevron(p.brandText)
        }
    }
}

/** A procedure row inside an entity page: the same card, one line, no badge. */
@Composable
private fun ProcedureCard(name: String, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    RfCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                fontSize = 16.sp,
                lineHeight = RafeeqType.lineHeight(16.sp),
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(RafeeqSpacing.sm))
            EndChevron(p.brandText)
        }
    }
}

/**
 * The directory's entity sections, emitted into the directory's own LazyColumn so the search field and the
 * checklist door stay exactly where they are.
 */
fun LazyListScope.entitySections(entities: List<ServiceEntity>, nav: Nav) {
    if (entities.isEmpty()) return
    for ((section, list) in ServicesEntities.sections(entities)) {
        item(key = "section:$section") {
            // 16dp beside the section title (main, 22 Dec, list item 5): the list's cards carry their own inset, so
            // a title with none sat against the screen edge and read as cut off rather than as a heading.
            SectionTitle(section, Modifier.padding(horizontal = 16.dp))
        }
        items(list.size, key = { i -> "entity:${list[i].id}" }) { i ->
            val entity = list[i]
            EntityCard(entity) {
                // The 10 that hold several procedures get a page; the 41 open their service on the tap.
                val target = if (entity.opens) "entity:${entity.id}" else entity.firstServiceId?.let { "service:$it" }
                if (target != null) nav.push(target)
            }
        }
    }
}

/**
 * Search results: the entity matches as one flat run, above the service rows. An entity is a better answer than a
 * row - it is what a person typed - and the row it opens follows underneath.
 */
fun LazyListScope.entityResults(entities: List<ServiceEntity>, nav: Nav) {
    for (entity in entities) {
        item(key = "hit:${entity.id}") {
            EntityCard(entity) {
                val target = if (entity.opens) "entity:${entity.id}" else entity.firstServiceId?.let { "service:$it" }
                if (target != null) nav.push(target)
            }
        }
    }
}

/**
 * The page of a multi entity: its procedures, then any secondary button the map names (the notary booking, the
 * work-stub check). A full page, not a sheet and not an accordion (Muse, 22 Dec).
 */
@Composable
internal fun ServiceEntityPage(entity: ServiceEntity, nav: Nav) {
    val p = LocalRafeeq.current
    ScreenScaffold(entity.name, nav) {
        Text(
            entity.name,
            fontSize = eg.rafeeq.app.ui.theme.RafeeqType.heading,
            lineHeight = RafeeqType.lineHeight(20.sp),
            fontWeight = FontWeight.ExtraBold,
        )
        // جوه الكيان مفيش سطر ملخص (main، ٢٤ ديسمبر): كل اختيار بقى كارت لوحده تحت، فملخص لقايمة
        // هتتعرض كاملة redundant — و«قسم · ٧ اختيارات» كان بيقول الرقم ده مرتين. القسم بيفضل بس
        // لما يضيف معلومة مش مكررة في العنوان اللي فوقه.
        if (entity.section.isNotBlank() && entity.section != entity.name) {
            Text(
                entity.section,
                fontSize = 13.sp,
                lineHeight = RafeeqType.lineHeight(13.sp),
                color = p.mutedText,
            )
        }
        Spacer(Modifier.heightIn(min = 4.dp))
        for (procedure in entity.procedures) {
            val target = procedure.firstServiceId ?: continue
            ProcedureCard(procedure.name) { nav.push("service:$target") }
        }
        for (button in entity.secondaryButtons) {
            ProcedureCard(button.label) { nav.push("service:${button.serviceId}") }
        }
    }
}
