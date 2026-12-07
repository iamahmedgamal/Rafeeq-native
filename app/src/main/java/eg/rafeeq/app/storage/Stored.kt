package eg.rafeeq.app.storage

/**
 * A read that can tell "the store holds nothing" apart from "the store holds something I cannot read".
 *
 * KeyValueStore.get answers null for both, and five readers turned that null into an empty list: a corrupt document
 * was drawn as an empty one, and the screen then stated the empty case as fact - «مفيش مشاركات», «مفيش رسائل». Those
 * are different things to a person, so the seam has to keep them apart before any screen can say either.
 */
sealed interface Stored<out T> {
    data class Ok<T>(val value: T) : Stored<T>
    /** The key is not there, or holds nothing: genuinely nothing to show. */
    object Absent : Stored<Nothing>
    /** Something is there and it is not what it should be. Never drawn as empty. */
    data class Broken(val detail: String) : Stored<Nothing>
}

object StoredRead {
    /**
     * Reads [key] and parses it with [parse]. A parser that returns null means the document did not have the shape it
     * needs, which is [Stored.Broken], not [Stored.Absent]; a parser that throws is Broken with the exception's name.
     */
    fun <T> read(store: KeyValueStore, key: String, parse: (String) -> T?): Stored<T> {
        val raw = try { store.get(key) } catch (e: Exception) { return Stored.Broken(e.javaClass.simpleName) }
        return parse(raw, parse)
    }

    /** The same three outcomes for a document the caller already holds as text. */
    fun <T> parse(raw: String?, parse: (String) -> T?): Stored<T> {
        if (raw == null || raw.isBlank()) return Stored.Absent
        return try {
            parse(raw)?.let { Stored.Ok(it) } ?: Stored.Broken("unexpected shape")
        } catch (e: Exception) {
            Stored.Broken(e.javaClass.simpleName)
        }
    }

    /** The value, or empty for both of the other outcomes: for the callers that only need to draw a list. */
    fun <T> valueOrEmpty(stored: Stored<List<T>>): List<T> = (stored as? Stored.Ok)?.value ?: emptyList()
}
