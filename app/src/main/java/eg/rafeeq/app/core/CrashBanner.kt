package eg.rafeeq.app.core

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.LanesChrome
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.mutedText
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.brandText
import java.io.File
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * One line, once, after the app closed itself last time: «التطبيق قفل المرة اللي فاتت. تشارك التفاصيل؟»
 *
 * The words are deliberately plain and «شارك» only opens the system share sheet - the report is the person's to send
 * or to drop, and nothing is uploaded anywhere. Both buttons end the line: sharing it and declining it are the same
 * answer to the same question, so «×» marks it shown exactly like «شارك» does. Ignoring the line without touching
 * either leaves it for the next launch, which is the one case where it comes back.
 */
@Composable
fun CrashBanner(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val pal = LocalRafeeq.current
    var file by remember { mutableStateOf<File?>(null) }
    var shown by remember { mutableStateOf(false) }
    var shareFailed by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!shown) {
            shown = true
            file = CrashReports.pending(ctx)
        }
    }
    val pending = file ?: return
    // An in-content card, not a strip glued over the header: the margin
    // keeps it clear of the header below it. Solid Nile ground with white
    // text and a brass «شارك»/edge, readable in both modes — the old brass
    // wash at 18% over the page read as an olive strip with dark,
    // unreadable words on it, dark green on dark in night mode (Ahmed's
    // video, 2026-12-14).
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(RafeeqRadius.row)).background(pal.nile)
            .border(1.dp, pal.brass, RoundedCornerShape(RafeeqRadius.row))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        androidx.compose.material3.Text(
            LanesChrome.tr("رفيق قفل آخر مرة. تشارك تفاصيل العطل عشان نصلحه؟"),
            fontSize = RafeeqType.caption,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.Text(
            LanesChrome.tr("شارك"),
            fontSize = RafeeqType.caption,
            fontWeight = FontWeight.Bold,
            color = pal.brass,
            modifier = Modifier.clickable {
                val report = CrashReports.text(ctx, pending)
                // The card is only cleared when a chooser actually opened (Ahmed, 19 Dec: he tapped «شارك»,
                // the card vanished and no share sheet appeared - the intent was swallowed by runCatching and
                // the report was marked offered, so there was no way left to get it out).
                val launched = runCatching {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, LanesChrome.tr("رفيق — تقرير إغلاق"))
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    // The context here can be the application, not an Activity, and an implicit activity start
                    // from one needs this flag or it throws ActivityNotFoundException.
                    val chooser = Intent.createChooser(send, LanesChrome.tr("مشاركة تقرير الإغلاق"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(chooser)
                    true
                }.getOrDefault(false)
                if (launched) {
                    CrashReports.markOffered(ctx, pending)
                    file = null
                } else {
                    shareFailed = true
                }
            }.padding(start = 12.dp),
        )
        androidx.compose.material3.Text(
            LanesChrome.tr("اعرض التقرير"),
            fontSize = RafeeqType.caption,
            fontWeight = FontWeight.Bold,
            color = pal.brass,
            modifier = Modifier.clickable { showReport = true }.padding(start = 12.dp),
        )
        androidx.compose.material3.Icon(
            androidx.compose.ui.res.painterResource(eg.rafeeq.app.R.drawable.rf_x),
            contentDescription = LanesChrome.tr("إغلاق"),
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.clickable {
                // «مش عايز» is an answer too: no share sheet, and no second ask on the next launch.
                CrashReports.markOffered(ctx, pending)
                file = null
            }.padding(start = 8.dp).size(16.dp),
        )
    }

    // A report nobody can get out is not a report. When the share sheet refuses to open, the card says so and
    // offers the text itself: full, selectable, copyable, so it can be photographed or copied by hand.
    if (shareFailed) {
        androidx.compose.material3.Text(
            LanesChrome.tr("مفيش تطبيق بيقبل مشاركة التقرير. دوس «اعرض التقرير» وانسخه."),
            fontSize = RafeeqType.caption,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    if (showReport) {
        val report = remember(pending) { CrashReports.text(ctx, pending) }
        androidx.compose.ui.window.Dialog(onDismissRequest = { showReport = false }) {
            androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(RafeeqRadius.row), color = pal.cardSurface) {
                androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
                    androidx.compose.material3.Text(
                        LanesChrome.tr("تقرير الإغلاق"),
                        fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = pal.onCardText,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                    androidx.compose.foundation.rememberScrollState().let { scroll ->
                        androidx.compose.foundation.layout.Box(Modifier.heightIn(max = 360.dp).verticalScroll(scroll)) {
                            androidx.compose.foundation.text.selection.SelectionContainer {
                                androidx.compose.material3.Text(report, fontSize = RafeeqType.caption, color = pal.onCardText)
                            }
                        }
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                    androidx.compose.foundation.layout.Row {
                        androidx.compose.material3.Text(
                            LanesChrome.tr("انسخ"),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.brass,
                            modifier = Modifier.clickable {
                                runCatching {
                                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("rafeeq-crash", report))
                                }
                            }.padding(8.dp),
                        )
                        androidx.compose.material3.Text(
                            LanesChrome.tr("إغلاق"),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.mutedText,
                            modifier = Modifier.clickable { showReport = false }.padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}
