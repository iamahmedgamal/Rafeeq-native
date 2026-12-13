package eg.rafeeq.app.core

import java.net.URL

/**
 * Where a request actually goes. A path is resolved against the deployment; an absolute URL is used as it
 * stands. Every third-party call this app makes - AlAdhan, AlQuran Cloud, the geocoder - passes an absolute
 * URL, and prefixing the base onto one of those produced `https://rafeeq-eg.pages.devhttps://api.aladhan.com/...`,
 * which threw on every request and left prayer times, page text, tafsir and the city lookup unable to load.
 */
object HttpUrl {
    fun resolve(base: String, path: String): URL {
        val trimmed = base.trimEnd('/')
        return when {
            path.startsWith("http://") || path.startsWith("https://") -> URL(path)
            // Scheme-relative: the host comes from the path, the scheme from the base. Concatenating would give
            // "https://rafeeq-eg.pages.dev//api.aladhan.com/..." and send the request to our own host.
            path.startsWith("//") -> URL(trimmed.substringBefore("://") + ":" + path)
            // Exactly one slash between the two, whichever side brought it: "host:8080api/x" is not a URL.
            else -> URL(trimmed + "/" + path.trimStart('/'))
        }
    }
}
