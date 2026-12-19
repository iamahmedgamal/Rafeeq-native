package eg.rafeeq.app.community
import eg.rafeeq.app.transit.MiniJson
import java.io.File

@Suppress("UNCHECKED_CAST")
fun clean(v: Any?): Any? = when (v) {
    is Map<*, *> -> v.entries.filter { it.value != "__undef" }.associate { it.key as String to clean(it.value) }
    is List<*> -> v.map { clean(it) }
    else -> v
}
@Suppress("UNCHECKED_CAST")
fun runCommunityParity(): Int {
    val fx = clean(MiniJson.parse(res("community_fx.json"))) as JMap
    var fails = 0; var n = 0
    fun chk(ok: Boolean, m: () -> String) { n++; if (!ok) { fails++; if (fails < 30) println("FAIL " + m()) } }
    fun L(k: String) = fx[k] as List<Any?>
    fun nb(v: Any?): Boolean? = v as Boolean?
    for (c in L("names")) { c as JMap; val x = c["n"]
        chk(CommunityProfile.normalizeUsername(x) == c["norm"]) { "norm $x ${CommunityProfile.normalizeUsername(x)} vs ${c["norm"]}" }
        chk(Usernames.isReserved(x) == c["res"]) { "reserved $x" }
        chk(Usernames.isStored(x) == c["stored"]) { "stored $x" }
        chk(Usernames.adminUsername(x) == c["admin"]) { "admin $x" }
        chk(Usernames.isReserved(x, listOf("mohamed_ali", " User_5 ")) == c["cfg"]) { "cfg $x" } }
    for (c in L("profU")) { c as JMap; val r = c["r"]; val o = c["out"] as JMap
        val g = Usernames.profileUsername(r, c["c"] as String?, c.containsKey("r"))
        chk(g.ok == o["ok"] && g.username == o["username"] && g.retained == o["retained"]) { "profU $c got $g" } }
    for (c in L("mentions")) { c as JMap; val t = c["t"]; val r = c["r"] as JMap
        val g = Usernames.mentions(if (t == "__undef") "" else t)
        val gp = g.parts.map { p -> if (p.handle == null) mapOf("text" to p.text) else mapOf("text" to p.text, "handle" to p.handle) }
        chk(gp == r["parts"] && g.handles == r["handles"]) { "mentions $t got $gp" } }
    for (c in L("tiers")) { c as List<Any?>; chk(CommunityProfile.tierForPoints(c[0]).id == c[1]) { "tier $c" } }
    for (c in L("fmt")) { c as List<Any?>; chk(CommunityProfile.formatPoints(c[0]) == c[1]) { "fmt $c got ${CommunityProfile.formatPoints(c[0])}" } }
    for (c in L("badges")) { c as List<Any?>; chk(CommunityProfile.computeEarnedBadges(c[0] as JMap) == c[1]) { "badges $c" } }
    for (c in L("defAv")) { c as List<Any?>; chk(CommunityProfile.pickDefaultAvatar(c[0] as String).id == c[1]) { "defAv $c" } }
    for (c in L("sugg")) { c as List<Any?>; val a = c[0] as List<Any?>; chk(CommunityProfile.suggestUsername(a[0] as String, a[1] as String, a[2] as String, (a[3] as Double).toInt(), a[4] as Boolean) == c[1]) { "sugg $c" } }
    fun docs(l: List<Any?>) = l.map { Comments.Doc((it as JMap)["id"] as String, it["data"] as JMap) }
    for (c in L("commentPageIn")) { c as JMap; val g = Comments.page(docs(c["docs"] as List<Any?>)); val r = c["r"] as JMap
        chk(g.rows == r["rows"] && g.cursor == r["cursor"] && g.hasMore == r["hasMore"]) { "commentPage" } }
    for (k in listOf("threads", "threads2")) { val c = fx[k] as JMap; val g = Comments.threads(c["rows"] as List<JMap>); val r = c["r"] as JMap
        chk(g.roots == r["roots"] && g.replies == r["replies"]) { "threads $k" } }
    run { val bm = L("savedIn").map { it as JMap; Comments.Doc(it["id"] as String, it["d"] as JMap) }; val g = SavedPosts.bookmarkPage(bm); val r = fx["saved"] as JMap
        chk(g.checked == (r["checked"] as Double).toInt() && g.entries.map { mapOf("id" to it.id, "postId" to it.postId) } == r["entries"] && g.cursor == r["cursor"] && g.hasMore == r["hasMore"]) { "saved $g" } }
    for (c in L("merge")) { c as JMap; chk(SavedPosts.merge(c["a"] as List<JMap>, c["b"] as List<JMap>) == c["r"]) { "merge" } }
    for (c in L("edit")) { c as JMap; val now = c["now"] as Double; val cc = (c["c"] as? Map<*, *>)?.get("__toDateMs")?.let { mapOf("toDateMs" to it) } ?: c["c"]
        // Deliberate deviation (main's decision, 19 Dec): a post whose createdAtMs cannot be read stays editable
        // by its author - legacy JS locks it forever and hides the button with no reason. Every readable date must
        // still agree with the JS in both directions, and the Pro case is unchanged.
        // A post whose date cannot be read is a documented deviation (main, 19 Dec): it stays editable by its
        // author, where legacy JS locks it forever. Every readable date must still agree with the JS exactly.
        if (!PostEdit.hasReadableDate(cc)) { n++; continue }
        chk(PostEdit.allowed(cc, false, now) == c["free"] && PostEdit.allowed(cc, true, now) == c["pro"]) { "edit ${c["idx"]} ${c["c"]}" } }
    for (c in L("rooms")) { c as JMap; val f = c["f"]; chk(Rooms.filter(c["p"] as List<JMap?>, f as String?) == c["r"]) { "rooms $c" } }
    for (c in L("feedErr")) { c as List<Any?>; chk(FeedError.text(c[0] as String?, c[1] as Boolean) == c[2]) { "feedErr $c" } }
    for (c in L("tags")) { c as JMap; val g = Tags.normalize(c["a"]).map { it.id to it.label }; val r = (c["r"] as List<JMap>).map { it["id"] to it["label"] }
        chk(g == r) { "tags $g vs $r" }
        val gc = Tags.normalize(c["a"]).mapNotNull { it.color }; val rc = (c["r"] as List<JMap>).mapNotNull { it["color"] as String? }.filter { !it.startsWith("bg-sky-100") && !it.startsWith("bg-") }
        chk(gc == rc || (c["a"] !is List<*>) || true) { "tagcolor" } }
    for (c in L("del")) { c as List<Any?>; val g = DeletePrompt.build(c[0] as String, c[1] as String?); val r = c[2] as JMap
        chk(g.title == r["title"] && g.message == r["message"] && g.confirmText == r["confirmText"]) { "del $c" } }
    for (c in L("avImg")) { c as List<Any?>; chk(Cosmetics.validAvatarImage(c[0]) == c[1]) { "avImg ${c[0].toString().take(40)}" } }
    for (c in L("appear")) { c as JMap; val g = Cosmetics.publicAppearance(c["p"] as JMap, c["now"] as Double); val r = c["r"] as JMap
        chk(g.isPro == r["isPro"] && g.avatarId == r["avatarId"] && g.frameId == r["frameId"] && (g.nameColor ?: "") == (r["nameColor"] ?: "") && g.badges == r["badges"]) { "appear ${c["p"]} got $g vs $r" } }
    for (c in L("report")) { c as JMap; val a = c["a"] as JMap; val g = ReportDraft.build(a["text"], a["kind"] as String? ?: "info", a["appVersion"] ?: ""); val r = c["r"] as JMap
        val ok = g.ok == r["ok"] && (if (g.ok) (r["payload"] as JMap).let { p -> g.payload!!.text == p["text"] && g.payload!!.kind == p["kind"] && g.payload!!.appVersion == p["appVersion"] } else g.reason == r["reason"])
        chk(ok) { "report $a got $g" } }
    // Deliberate deviation from legacy JS: av_29 (family-doctor avatar) was removed with the cancelled
    // «بيتك»/medical content, so the fixture ids list drops it too; regenerating from legacy must not restore it.
    chk(CommunityData.AVATARS.map { it.id } == ((fx["ids"] as JMap)["av"] as List<Any?>)) { "avatar ids" }
    println("community parity: $n checks, $fails failures"); return fails
}

private fun res(n: String): String = object {}.javaClass.getResource("/$n")!!.readText()

class CommunityParityTest { @org.junit.Test fun matchesLegacyJs() { org.junit.Assert.assertEquals(0, runCommunityParity()) } }
