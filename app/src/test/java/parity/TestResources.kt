package parity

/**
 * Reads a test resource from the classpath, never from the working directory.
 *
 * The two classpaths disagree about the working directory: the plain gate runs from the repo root, Gradle runs
 * from the module directory. A path like "app/src/test/resources/..." therefore passes in one and fails in the
 * other. Resources are on the classpath in both, so this reads them there and never touches the filesystem.
 */
fun resourceText(path: String): String {
    val loader = Thread.currentThread().contextClassLoader ?: TestResourcesAnchor::class.java.classLoader
    val stream = loader?.getResourceAsStream(path)
        ?: TestResourcesAnchor::class.java.getResourceAsStream("/" + path)
        ?: throw AssertionError("test resource is not on the classpath: " + path)
    return stream.use { String(it.readBytes(), Charsets.UTF_8) }
}

private object TestResourcesAnchor
