package eg.rafeeq.app.ui.home

/**
 * The path data the tab bar draws, taken from the approved icon set (main, 22 Dec) already BAKED: the transform each
 * icon was drawn with - a scale and a translate that centred its ink - is applied inside the `d` itself, so what is
 * here can be drawn straight into a Canvas at a 24 viewport with nothing to compensate.
 *
 * The bar needs paths rather than the drawable because it changes the stroke at runtime for the selected tab
 * (AppCompat draws a static vector at one stroke width, and the tab needs two). The stroke is one constant per state,
 * not a factor per icon: the baked paths differ in scale, and compensating the stroke for each one would give five
 * icons five different weights in the same bar.
 *
 * Generated from paths-baked/ of rafeeq-icons-cg-final2-baked; the names on the right of each list are the set's own:
 * home · services-landmark · transport-train · prayer-book-open · expenses-baby · account-user.
 */
object LucidePaths {
    val home: List<String> = listOf(
        "M 3 10.25L 12 3.25L 21 10.25M 5.5 8.75V 19.25Q 5.5 20.75 7 20.75H 17Q 18.5 20.75 18.5 19.25V 8.75M 9.5 20.75V 14.25Q 9.5 13.25 10.5 13.25H 13.5Q 14.5 13.25 14.5 14.25V 20.75",
    )
    val landmark: List<String> = listOf(
        "M3 8 L12 3 L21 8 Z M3 21 H21 M5 18 H19 M7 10.5 V17.8 M12 10.5 V17.8 M17 10.5 V17.8",
    )
    val train: List<String> = listOf(
        "M 3.41 7.6h 2.4M 3.41 11h 1.8",
        "M 8.21 14.2V 6.4Q 8.21 4.8 9.81 4.8h 5.4l 5 5.4q 0.7 0.8 0.1 1.7l -1.4 2.3Z",
        "M 10.61 8h 2.2M 15.61 8h 1.9l 1.7 1.9h -3.6Z",
        "M 9.41 16.4a 1.4 1.4 0 1 0 2.8 0a 1.4 1.4 0 1 0 -2.8 0M 15.81 16.4a 1.4 1.4 0 1 0 2.8 0a 1.4 1.4 0 1 0 -2.8 0",
        "M 5.71 19.2h 13.6",
    )
    val book_open: List<String> = listOf(
        "M 12.005 6.025Q 7.005 2.525 3.005 5.025V 19.025Q 7.005 16.525 12.005 20.025Q 17.005 16.525 21.005 19.025V 5.025Q 17.005 2.525 12.005 6.025ZM 12.005 6.025V 20.025M 6.005 8.525Q 8.005 8.025 9.505 9.025M 6.005 12.025Q 8.005 11.525 9.505 12.525M 14.505 9.025Q 16.005 8.025 18.005 8.525M 14.505 12.525Q 16.005 11.525 18.005 12.025",
    )
    val baby: List<String> = listOf(
        "M 4.69736 11.54308H 19.3028Q 19.3028 17.93296 12.00008 17.93296Q 4.69736 17.93296 4.69736 11.54308ZM 4.69736 11.54308V 7.89172Q 4.69736 3.32752 10.1744 3.32752V 11.54308M 19.3028 11.54308H 21.12848M 6.52304 11.54308H 2.87168",
        "M 6.97946 19.75864a 0.91284 0.91284 0 1 0 1.82568 0a 0.91284 0.91284 0 1 0 -1.82568 0Z",
        "M 15.19502 19.75864a 0.91284 0.91284 0 1 0 1.82568 0a 0.91284 0.91284 0 1 0 -1.82568 0Z",
    )
    val user: List<String> = listOf(
        "M 8.3 7.555a 3.7 3.7 0 1 0 7.4 0a 3.7 3.7 0 1 0 -7.4 0Z",
        "M 4 20.155V 18.655C 4 14.455 7.9 12.655 12 12.655C 16.1 12.655 20 14.455 20 18.655V 20.155",
    )
}
