package eg.rafeeq.app.profile

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.trains.SourceEntry
import eg.rafeeq.trains.TrainsSourcesProvider
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import eg.rafeeq.app.ui.theme.RafeeqRadius

/* Bodies of the sources, official and privacy sheets (App.jsx 744-765, OfficialSources.jsx). Play variant. */

@Composable private fun body() = if (LocalIsDark.current) LocalRafeeq.current.subtle else LocalRafeeq.current.muted
@Composable private fun link() = if (LocalIsDark.current) LocalRafeeq.current.mint else LocalRafeeq.current.brand

@Composable private fun BackButton(onClose: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(LocalRafeeq.current.brand).clickable(role = Role.Button, onClick = onClose).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(HomeProfileChrome.tr("رجوع لحسابي"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable private fun Notice(text: String) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Surface(shape = RoundedCornerShape(RafeeqRadius.row), color = if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash.copy(alpha = 0.6f)) {
        Text(text, Modifier.fillMaxWidth().padding(12.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.nile)
    }
}

@Composable
fun SourcesSheetBody(
    onClose: () -> Unit,
    openUrl: (String) -> Unit,
    /** Live trains entries from [eg.rafeeq.trains.TrainsGraph.sourcesProvider] (ProfileHost resolves it). Null = the static trains paragraph below; the sheet never loses the section either way. */
    trainsSources: TrainsSourcesProvider? = null,
) {
    val link = link(); val c = body()
    // Read dates in the Sources tab are Cairo wall-clock, like the rest of the app.
    // «19 ديسمبر 2026 · 14:05»: the app's one date shape (main, 19 Dec). The time stays a clock.
    val readAtFormat = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.of("Africa/Cairo"))
    }
    fun readAtText(instant: java.time.Instant): String {
        val t = readAtFormat.format(instant)
        val day = eg.rafeeq.app.transit.DateFormat.ar(t.substring(0, 10))
        return "$day · ${t.substring(11)}"
    }
    // Live trains entries, loaded once per provider. Null while loading (or when there is no
    // provider): the static paragraph below is the fallback, so the sheet never shows a hole.
    var trainsEntries by remember { mutableStateOf<List<SourceEntry>?>(null) }
    LaunchedEffect(trainsSources) {
        trainsEntries = trainsSources?.let { runCatching { it.collectSourceEntries() }.getOrNull() }
    }
    @Composable fun L(t: String, u: String) = Row(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { openUrl(u) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("\u2066" + t + "\u2069", Modifier.weight(1f, fill = false), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = link, textDecoration = TextDecoration.Underline, style = TextStyle(textDirection = TextDirection.ContentOrLtr))
        Icon(painterResource(R.drawable.rf_external_link), null, Modifier.size(16.dp), tint = link)
    }
    @Composable fun S(title: String, body: String, linkText: String? = null, url: String? = null) = Column {
        Text(title, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = c)
        Text(body, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c)
        if (linkText != null && url != null) L(linkText, url)
        HorizontalDivider(color = pfLine(), modifier = Modifier.padding(top = 12.dp))
    }
    // Item 13 (2026-12-09): this page is the ONLY place sources live in the app. No screen, card or row
    // anywhere else carries a source line — every section below is the full attribution for its area.
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(HomeProfileChrome.tr("رفيق مبادرة مستقلة، لا يمثل جهة حكومية أو بنكًا. كل مصادر التطبيق في الصفحة دي وبس — مفيش مصدر مكتوب جنب أي بيانات في أي صفحة تانية."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c)
        S(
            HomeProfileChrome.tr("مواقيت الصلاة"),
            HomeProfileChrome.tr("مواقيت الصلاة من AlAdhan، حسب طريقة الهيئة المصرية العامة للمساحة داخل مصر. قارن المواقيت بأذان مسجدك المحلي."),
            HomeProfileChrome.tr("AlAdhan — واجهة مواقيت الصلاة"), "https://aladhan.com/prayer-times-api"
        )
        S(
            HomeProfileChrome.tr("الصلاة في السفر"),
            HomeProfileChrome.tr("إرشادات دار الإفتاء المصرية للصلاة في السفر."),
            HomeProfileChrome.tr("دار الإفتاء — الصلاة في السفر"), "https://www.dar-alifta.org/ar/articles/details/4085/"
        )
        S(
            HomeProfileChrome.tr("صور صفحات المصحف"),
            HomeProfileChrome.tr("صور صفحات مصحف المدينة المنورة (طبعة 1441هـ) من مشروع quran.com-images — مجمع الملك فهد لطباعة المصحف الشريف."),
            HomeProfileChrome.tr("quran.com-images على GitHub"), "https://github.com/quran/quran.com-images"
        )
        S(
            HomeProfileChrome.tr("الأذكار والأدعية"),
            // Item 13 (2026-12-10): the hadith reference used to sit beside every dhikr row and inside the shared
            // dhikr card image; it lives here now, as the full attribution for the area — the refs in
            // WorshipData are the Quran (البقرة: 255، 201) and the collections named below.
            HomeProfileChrome.tr("الأذكار والأدعية في التطبيق من القرآن الكريم (آية الكرسي — البقرة: 255) وصحيح البخاري وصحيح مسلم وسنن أبي داود والترمذي والنسائي وابن ماجه ومسند أحمد والمستدرك للحاكم والمعجم للطبراني وصحيح ابن حبان.")
        )
        S(
            HomeProfileChrome.tr("دليل المدارس"),
            // Item 25 (2026-12-09, corrected 2026-12-10): the merged directory holds 1287 schools; the bundled rows carry no read
            // date, and the source pages' own dates vary — fees and details are indicative, confirm with the school.
            HomeProfileChrome.tr("مصدر الدليل: EgyptSchools.info — دليل المدارس المصرية. الدليل المدمج 1287 مدرسة. تواريخ صفحات المصدر متفاوتة، والمصروفات والتفاصيل بتتغير — راجع المدرسة قبل ما تعتمد عليها. إحداثيات المدارس غير موثّقة بعد."),
            "EgyptSchools.info", "https://egyptschools.info"
        )
        // Trains: live entries from the trains module when the provider is wired (TrainsGraph
        // .sourcesProvider), with real read dates + URLs; the static paragraph is the fallback
        // while loading or when no provider is available — the section is never empty.
        val trainsEntriesNow = trainsEntries
        if (trainsEntriesNow == null) {
            S(
                HomeProfileChrome.tr("القطارات والمواصلات"),
                HomeProfileChrome.tr(
                    "المقاعد والأسعار وجدول اليوم من بوابة حجز السكة الحديد الرسمية (ENR). إحداثيات {stations} من {total} محطة مؤكدة من قائمة المحطات الكبرى؛ الباقي بلا إحداثيات مؤكدة بعد. تقارير الركاب عن الزحام والمقاعد تقارير من المستخدمين بعد مراجعة، مش مصدر رسمي.",
                    // The two numbers come from the station catalogue, never typed: a station that gains or
                    // loses a verified coordinate moves this sentence with it.
                    mapOf(
                        "stations" to eg.rafeeq.trains.EnrStations.ALL.count { it.hasVerifiedCoordinates },
                        "total" to eg.rafeeq.trains.EnrStations.ALL.size,
                    ),
                ),
                HomeProfileChrome.tr("بوابة حجز السكة الحديد"), eg.rafeeq.trains.EnrEndpoints.BOOKING_PAGE
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(HomeProfileChrome.tr("القطارات والمواصلات"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = c)
                trainsEntriesNow.forEach { e ->
                    Column {
                        Text(e.titleAr, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = c)
                        Text(e.detailAr, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c)
                        e.readAt?.let { Text(HomeProfileChrome.tr("آخر قراءة: {readAtFormat_format_it}", mapOf("readAtFormat_format_it" to (readAtText(it)))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c) }
                        e.datasetCheckedAt?.let { Text(HomeProfileChrome.tr("تاريخ بيانات المصدر: {it}", mapOf("it" to (it))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c) }
                        if (e.isUserReport) Text(HomeProfileChrome.tr("تقرير من المستخدمين بعد مراجعة — مش مصدر رسمي."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c)
                        e.url?.let { L(HomeProfileChrome.tr("فتح المصدر"), it) }
                    }
                }
            }
        }
        S(
            HomeProfileChrome.tr("المترو والاشتراكات"),
            HomeProfileChrome.tr("أجرة المترو حسب عدد المحطات، والاشتراكات الشهرية والربع سنوية والسنوية من دليل اشتراكات الهيئة القومية للأنفاق."),
            HomeProfileChrome.tr("دليل الاشتراكات الرسمي (PDF)"), "https://files2.mobilitycairo.com/s3fs-public/documents/V2024.05.14%20V1_%20Subscription%20Guide%20.pdf"
        )
        // «الأسرة والصحة» and «تقارير تقييم منتجات التطعيمات» were removed on 12 December 2026: the app has no
        // vaccination feature any more, so a source line that explains where vaccination schedules come from
        // describes a screen that does not exist. A sources page that names a source for nothing is worse than a
        // short one.
        S(
            HomeProfileChrome.tr("الخدمات الحكومية"),
            HomeProfileChrome.tr("الأوراق والرسوم والخطوات لكل خدمة من البوابة الرسمية للجهة المسؤولة عنها. الرسوم المعروضة استرشادية؛ راجع الجهة قبل التقديم.")
        )
        S(
            HomeProfileChrome.tr("المنتجات"),
            HomeProfileChrome.tr("بيانات المنتجات والتصنيف من Open Food Facts ومصادر الحملات المسجلة لكل منتج، والبدائل منقولة كما هي — مش حكم من رفيق."),
            "Open Food Facts", "https://world.openfoodfacts.org"
        )
        // The ODbL licence notice lives here with the sources (Ahmed 2026-12-14), not on the product sheet.
        S(
            eg.rafeeq.app.products.ProductSheetLogic.LICENCE_TITLE,
            eg.rafeeq.app.products.ProductSheetLogic.LICENCE_NOTICE + " " +
                eg.rafeeq.app.products.ProductSheetLogic.LICENCE_COVERAGE_NOTE,
            "ODbL 1.0", eg.rafeeq.app.products.ProductSheetLogic.ODBL_URL
        )
        L(HomeProfileChrome.tr("صفحة إشعار Open Food Facts"), eg.rafeeq.app.products.ProductSheetLogic.OFF_NOTICE_URL)
        S(
            HomeProfileChrome.tr("أسعار العملات"),
            HomeProfileChrome.tr("جنيه: أسعار البنك المركزي وأسعار البنوك المعروضة. المصدر ووقت التحديث في الصفحة دي، والأسعار استرشادية."),
            HomeProfileChrome.tr("جنيه، أسعار العملات"), "https://geneh.app/en/rates"
        )
        S(
            HomeProfileChrome.tr("أسعار الدهب المحلي"),
            HomeProfileChrome.tr("دليلك، بنقل سعر بيع آي صاغة للمشتري لعيارات 18 و21 و24 والجنيه الدهب. ليس متوسط السوق ولا أفضل سعر مضمون. السعر لا يشمل المصنعية والدمغة، وقد يختلف عند التاجر. لا نستبدله بسعر عالمي محوّل."),
            HomeProfileChrome.tr("دليلك، بيانات الأسعار"), "https://getdaleelak.com/ar/api"
        )
        Text(HomeProfileChrome.tr("وقت التحديث هو وقت بيانات المصدر، مش وقت فتحك للتطبيق. السعر للمعلومة فقط، وليس توصية بالشراء أو البيع. اتأكد من البنك أو التاجر قبل أي معاملة."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c)
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(LocalRafeeq.current.brand).clickable(role = Role.Button, onClick = onClose).padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(HomeProfileChrome.tr("رجوع لحسابي"), fontSize = RafeeqType.label, color = Color.White) }
    }
}

@Composable
fun OfficialSheetBody(onClose: () -> Unit, openUrl: (String) -> Unit, siteOrigin: String) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current; val c = body(); val link = link()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Notice(HomeProfileChrome.tr(ProfileStaticCopy.INDEPENDENCE_AR))
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.row)).background(if (dark) p.brand else p.nile).clickable(role = Role.Button) { openUrl("$siteOrigin/official-sources-play.html") }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.rf_services_landmark), null, Modifier.size(16.dp), tint = Color.White)
            Text(HomeProfileChrome.tr("جميع المصادر والمراجع المدمجة"), Modifier.weight(1f), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White)
            Icon(painterResource(R.drawable.rf_external_link), null, Modifier.size(16.dp), tint = Color.White)
        }
        Text(HomeProfileChrome.tr("البوابات التالية مراجع عامة؛ وجود الرابط لا يؤكد حداثة الرسوم أو الإجراءات."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c)
        ProfileStaticCopy.OFFICIAL_SOURCES.chunked(1).forEach { (row) ->
            val (d, ar, enName) = row
            Surface(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { openUrl("https://$d/") }, shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), color = Color.Transparent, border = BorderStroke(1.dp, pfLine())) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(if (eg.rafeeq.app.i18n.Strings.lang == "en") enName else ar, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = link)
                        Text("\u2066" + d + "\u2069", fontSize = RafeeqType.caption, color = link, style = TextStyle(textDirection = TextDirection.Ltr), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                    }
                    Icon(painterResource(R.drawable.rf_external_link), null, Modifier.size(16.dp), tint = link)
                }
            }
        }
        BackButton(onClose, Modifier.padding(top = 8.dp))
    }
}

@Composable
fun PrivacySheetBody(onClose: () -> Unit, openUrl: (String) -> Unit, siteOrigin: String) {
    val c = body(); val link = link(); val ink = pfInk()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Notice(HomeProfileChrome.tr(ProfileStaticCopy.PRIVACY_IDENTITY))
        ProfileStaticCopy.privacySections(eg.rafeeq.app.BuildConfig.PLAY_BUILD).forEach { s ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(HomeProfileChrome.tr(s.title), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                s.paragraphs.forEach { Text(HomeProfileChrome.tr(it.replace(AccountDeletion.EMAIL, "{AccountDeletion_EMAIL}"), mapOf("AccountDeletion_EMAIL" to AccountDeletion.EMAIL)), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = c) }
            }
        }
        Row(Modifier.heightIn(min = eg.rafeeq.app.ui.fusion.FusionTokens.minTarget).clickable(role = Role.Button) { openUrl(if (eg.rafeeq.app.BuildConfig.PLAY_BUILD) "$siteOrigin/privacy-play.html" else "$siteOrigin/privacy.html") }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(HomeProfileChrome.tr("سياسة الخصوصية في المتصفح"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = link, textDecoration = TextDecoration.Underline)
            Icon(painterResource(R.drawable.rf_external_link), null, Modifier.size(16.dp), tint = link)
        }
        BackButton(onClose, Modifier.padding(top = 8.dp))
    }
}

/** Themes sheet body (App.jsx 731-743), Play variant. Locked themes preview nothing: tapping one shows the message. The Pro upsell dialog is not wired here yet. */
@Composable
fun ThemesSheetBody(
    appTheme: String, isPro: Boolean, grantedThemes: Set<String>, message: String, onPick: (String) -> Unit,
    onLockedTap: () -> Unit, proWall: @Composable () -> Unit = {}, startWall: Boolean = false,
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    var wall by remember { mutableStateOf(startWall) }
    Column {
        Text(if (isPro) HomeProfileChrome.tr("كل الثيمات مفتوحة لك.") else HomeProfileChrome.tr("بعض الثيمات حصرية للمشتركين."), Modifier.padding(bottom = 12.dp), fontSize = RafeeqType.caption, color = pfMuted())
        AppThemes.all.chunked(2).forEach { row ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { th ->
                    val locked = th.proOnly && !isPro && th.id !in grantedThemes
                    val sel = appTheme == th.id
                    // The chosen theme's frame used to snap from 1dp to 2dp and grey to brand (21 Dec).
                    val frameWidth by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (sel) 2.dp else 1.dp,
                        animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.FAST),
                        label = "theme-frame-width",
                    )
                    val frameInk by androidx.compose.animation.animateColorAsState(
                        targetValue = if (sel) p.brand else pfLine(),
                        animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.FAST),
                        label = "theme-frame-ink",
                    )
                    Surface(Modifier.weight(1f).semantics { selected = sel }.clickable(role = if (locked) Role.Button else Role.RadioButton) { if (locked) { wall = true; onLockedTap() } else onPick(th.id) }, shape = RoundedCornerShape(RafeeqRadius.row), color = Color.Transparent,
                        border = BorderStroke(frameWidth, frameInk)) {
                        Row(Modifier.padding(12.dp).let { if (locked) it.alpha(0.6f) else it }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(th.preview.map { Color(it) }.let { if (it.size == 1) listOf(it[0], it[0]) else it })))
                            Text(HomeProfileChrome.tr(th.label), Modifier.weight(1f), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = pfInk())
                            if (sel) Icon(painterResource(R.drawable.rf_check_circle_2), null, Modifier.size(16.dp), tint = p.brandText)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        // The locked theme is where Pro is actually withheld, so the card that offers it is the account screen's own.
        if (wall) proWall()
        if (message.isNotEmpty()) Text(message, Modifier.padding(top = 12.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = if (dark) p.brass else Color(0xFF8A6A2B))
    }
}
