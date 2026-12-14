package eg.rafeeq.app.transit

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class SuperJetNoteTest {
    @Suppress("UNCHECKED_CAST")
    @Test fun notesMatchLegacyTemplates() {
        val extra = MiniJson.parse(File("src/main/res/raw/transit_extra.json").readText()) as JMap
        val exp = MiniJson.parse(object {}.javaClass.getResource("/fx_superjet.json")!!.readText()) as JMap
        val notes = extra["SUPERJET_APP_NOTES"] as JMap; val meta = (extra["SUPERJET_SAMPLE_24"] as JMap)["meta"] as JMap
        assertEquals(exp.size, notes.size)
        // Legacy templates carry the read date; source dates live in «حسابي» only.
        for ((id, n) in notes) {
            val expected = (exp[id] as? String)
                ?.replace(Regex(" \\(اتقرا [0-9/]+\\)"), "")
                ?.replace(Regex(" وقت القراءة \\(\\d{2}/\\d{2}/\\d{4}\\)"), "")
            assertEquals(id, expected, superJetNoteText(n as JMap, meta))
        }
    }
}
