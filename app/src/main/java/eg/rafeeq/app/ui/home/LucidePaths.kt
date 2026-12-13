package eg.rafeeq.app.ui.home

/**
 * The lucide path data the tab bar draws, copied verbatim from res/drawable/lucide_*.xml. The bar needs the paths
 * rather than the drawables because legacy thickens the active tab's icon (strokeWidth 2.3 against 1.8, App.jsx:1539)
 * and a static vector drawable cannot change its stroke at runtime.
 */
object LucidePaths {
    val home: List<String> = listOf(
        "m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
        "M9 22 L 9 12 L 15 12 L 15 22",
    )
    val landmark: List<String> = listOf(
        "M3 22L21 22",
        "M6 18L6 11",
        "M10 18L10 11",
        "M14 18L14 11",
        "M18 18L18 11",
        "M12 2 L 20 7 L 4 7Z",
    )
    val train: List<String> = listOf(
        "M6 3h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2Z",
        "M4 11h16",
        "M12 3v8",
        "m8 19-2 3",
        "m18 22-2-3",
        "M8 15h.01",
        "M16 15h.01",
    )
    val book_open: List<String> = listOf(
        "M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z",
        "M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z",
    )
    val baby: List<String> = listOf(
        "M9 12h.01",
        "M15 12h.01",
        "M10 16c.5.3 1.2.5 2 .5s1.5-.2 2-.5",
        "M19 6.3a9 9 0 0 1 1.8 3.9 2 2 0 0 1 0 3.6 9 9 0 0 1-17.6 0 2 2 0 0 1 0-3.6A9 9 0 0 1 12 3c2 0 3.5 1.1 3.5 2.5s-.9 2.5-2 2.5c-.8 0-1.5-.4-1.5-1",
    )
    val user: List<String> = listOf(
        "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
        "M8 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0Z",
    )
}
