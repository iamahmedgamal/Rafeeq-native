package eg.rafeeq.app.core

import eg.rafeeq.app.i18n.LanesChrome
import android.content.Intent
import androidx.compose.foundation.background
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
import java.io.File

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
            .clip(RoundedCornerShape(16.dp)).background(pal.nile)
            .border(1.dp, pal.brass, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        androidx.compose.material3.Text(
            LanesChrome.tr("رفيق قفل آخر مرة. تشارك تفاصيل العطل عشان نصلحه؟"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.Text(
            LanesChrome.tr("شارك"),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = pal.brass,
            modifier = Modifier.clickable {
                val report = CrashReports.text(ctx, pending)
                CrashReports.markOffered(ctx, pending)
                file = null
                runCatching {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, LanesChrome.tr("رفيق — تقرير إغلاق"))
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    ctx.startActivity(Intent.createChooser(send, LanesChrome.tr("مشاركة تقرير الإغلاق")))
                }
            }.padding(start = 12.dp),
        )
        androidx.compose.material3.Icon(
            androidx.compose.ui.res.painterResource(eg.rafeeq.app.R.drawable.lucide_x),
            contentDescription = LanesChrome.tr("إغلاق"),
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.clickable {
                // «مش عايز» is an answer too: no share sheet, and no second ask on the next launch.
                CrashReports.markOffered(ctx, pending)
                file = null
            }.padding(start = 8.dp).size(16.dp),
        )
    }
}
