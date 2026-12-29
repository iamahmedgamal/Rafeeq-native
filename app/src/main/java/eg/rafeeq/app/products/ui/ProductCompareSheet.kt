package eg.rafeeq.app.products.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import eg.rafeeq.app.products.Product
import eg.rafeeq.app.products.ProductAlternative
import eg.rafeeq.app.products.ProductCompare
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProductCompareSheet(
    product: Product,
    alternatives: List<ProductAlternative>,
    onClose: () -> Unit,
) {
    if (alternatives.isEmpty()) return
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    var selectedIdx by remember(product.name, alternatives.size) { mutableIntStateOf(0) }
    val picked = alternatives[selectedIdx.coerceIn(0, alternatives.lastIndex)]
    val comparison = remember(product, picked) {
        ProductCompare.compareWithAlternative(product, picked)
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.cardSurface,
        contentColor = p.onCardText,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
        ) {
            SectionTitle(ProductsSearchAssistantChrome.tr("مقارنة المنتج مع البديل"))
            MutedText(ProductsSearchAssistantChrome.tr("مقارنة بالبيانات الموثقة فقط بدون تقدير."))

            if (alternatives.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                ) {
                    alternatives.forEachIndexed { idx, alt ->
                        RfChip(
                            text = alt.name,
                            selected = idx == selectedIdx,
                            onClick = { selectedIdx = idx },
                        )
                    }
                }
            }

            // Header row
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(RafeeqRadius.row))
                    .background(if (dark) p.night else p.surfaceMuted)
                    .padding(RafeeqSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            ) {
                Text(
                    comparison.leftTitle,
                    Modifier.weight(1f),
                    fontSize = RafeeqType.label,
                    fontWeight = FontWeight.Bold,
                    color = p.onCardText,
                )
                Text(
                    comparison.rightTitle,
                    Modifier.weight(1f),
                    fontSize = RafeeqType.label,
                    fontWeight = FontWeight.Bold,
                    color = p.brandText,
                )
            }

            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
            ) {
                items(comparison.rows, key = { it.labelKey }) { row ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(RafeeqRadius.row))
                            .border(1.dp, if (dark) p.nightLine else p.line, RoundedCornerShape(RafeeqRadius.row))
                            .padding(RafeeqSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MutedText(ProductsSearchAssistantChrome.tr(row.labelKey))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                        ) {
                            Text(row.left, Modifier.weight(1f), fontSize = RafeeqType.caption, color = p.onCardText)
                            Text(row.right, Modifier.weight(1f), fontSize = RafeeqType.caption, color = p.onCardText)
                        }
                    }
                }
            }

            RfButtonSecondary(
                text = ProductsSearchAssistantChrome.tr("إغلاق"),
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(RafeeqSpacing.xs))
        }
    }
}
