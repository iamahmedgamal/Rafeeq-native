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
        for ((id, n) in notes) assertEquals(id, exp[id], superJetNoteText(n as JMap, meta))
    }
}
