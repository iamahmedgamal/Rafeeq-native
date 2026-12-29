package eg.rafeeq.app.assistant

import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.storage.Stored
import eg.rafeeq.app.storage.StoredRead
import java.time.LocalDate

/**
 * Local reminder parser for Ask Rafeeq (Item 28):
 * turns Egyptian/Arabic/English prompts like «فكرني أجدد الباسبور الشهر الجاي» or
 * «remind me to renew passport next week» into a confirmable goal-reminder draft
 * without calling Gemini.
 */
object ReminderDraft {
    data class Draft(
        val title: String,
        val dueDate: LocalDate,
        val category: String,
    )

    private val PREFIX = Regex(
        "^(?:فكرني|فكّرني|ذكرني|ذكّرني|نبهني|نبّهني|اعمل\\s+تذكير|تذكير|remind\\s+me(?:\\s+to)?|set\\s+a\\s+reminder(?:\\s+to)?)\\s+",
        RegexOption.IGNORE_CASE,
    )
    private val AFTER_DAYS = Regex("(?:بعد|in)\\s+(\\d{1,3})\\s+(?:يوم|أيام|ايام|days?)", RegexOption.IGNORE_CASE)

    fun parse(raw: String, today: LocalDate): Draft? {
        val trimmed = raw.trim()
        val match = PREFIX.find(trimmed) ?: return null
        var body = trimmed.substring(match.range.last + 1).trim()
        if (body.isEmpty()) return null

        var due = today.plusDays(1)
        val after = AFTER_DAYS.find(body)
        when {
            after != null -> {
                val n = after.groupValues[1].toLongOrNull()?.coerceIn(1L, 365L) ?: 1L
                due = today.plusDays(n)
                body = body.removeRange(after.range).trim()
            }
            containsAny(body, "بعد بكرة", "بعد بكره", "day after tomorrow") -> {
                due = today.plusDays(2)
                body = stripAny(body, "بعد بكرة", "بعد بكره", "day after tomorrow")
            }
            containsAny(body, "بكرة", "بكره", "غدا", "غداً", "tomorrow") -> {
                due = today.plusDays(1)
                body = stripAny(body, "بكرة", "بكره", "غدا", "غداً", "tomorrow")
            }
            containsAny(body, "النهارده", "النهاردة", "اليوم", "today") -> {
                due = today
                body = stripAny(body, "النهارده", "النهاردة", "اليوم", "today")
            }
            containsAny(body, "الأسبوع الجاي", "الاسبوع الجاي", "next week") -> {
                due = today.plusWeeks(1)
                body = stripAny(body, "الأسبوع الجاي", "الاسبوع الجاي", "next week")
            }
            containsAny(body, "الشهر الجاي", "next month") -> {
                due = today.plusMonths(1)
                body = stripAny(body, "الشهر الجاي", "next month")
            }
        }

        val cleanTitle = body.replace(Regex("\\s+"), " ").trim(' ', '،', ',', '.', '!', '؟', '?')
        if (cleanTitle.length < 2) return null

        val category = when {
            containsAny(cleanTitle, "باسبور", "جواز", "بطاقة", "بطاقه", "رخصة", "رخصه", "فيش", "مستند", "ورق", "passport", "license") -> "المستندات"
            containsAny(cleanTitle, "دكتور", "دواء", "تحليل", "علاج", "صحة", "doctor", "medicine") -> "الصحة"
            containsAny(cleanTitle, "شغل", "اجتماع", "مقابلة", "work", "meeting") -> "الشغل"
            else -> "شخصي"
        }
        return Draft(cleanTitle, due, category)
    }

    fun saveToGoals(services: AppServices, draft: Draft): Boolean = runCatching {
        val raw = services.store.get(GoalsStore.KEY)
        val deleted = services.store.get(GoalsStore.DELETED_KEY)
        val state = GoalsStore.readState(raw, deleted)
        if (state is Stored.Broken) return@runCatching false
        val rows = StoredRead.valueOrEmpty(state)
        val next = GoalsStore.add(
            rows = rows,
            title = draft.title,
            category = draft.category,
            due = draft.dueDate.toString(),
            nowMs = System.currentTimeMillis(),
            period = "month",
            reminderEnabled = true,
            reminderTime = "09:00",
        )
        services.store.set(GoalsStore.KEY, GoalsStore.write(next, deleted))
        true
    }.getOrDefault(false)

    private fun containsAny(text: String, vararg tokens: String): Boolean {
        val lower = text.lowercase()
        return tokens.any { lower.contains(it.lowercase()) }
    }

    private fun stripAny(text: String, vararg tokens: String): String {
        var out = text
        for (t in tokens) out = out.replace(Regex(Regex.escape(t), RegexOption.IGNORE_CASE), "")
        return out.trim()
    }
}
