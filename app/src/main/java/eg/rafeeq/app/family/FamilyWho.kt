package eg.rafeeq.app.family

/**
 * The WHO growth reference rows the screen shows next to a measurement, generated from
 * src/data/family.js (2.10.53) by node native/parity/family/gen-vaccines.js.
 */
object FamilyWho {
    val ROWS: List<WhoRow> = listOf(
        WhoRow(0, 2.5, 4.4, 46.1, 53.7),
        WhoRow(2, 4.3, 7.1, 54.4, 62.4),
        WhoRow(4, 5.6, 8.7, 59.7, 68.0),
        WhoRow(6, 6.4, 9.8, 63.3, 71.9),
        WhoRow(9, 7.1, 11.0, 67.5, 76.5),
        WhoRow(12, 7.7, 12.0, 71.0, 80.5),
        WhoRow(18, 8.8, 13.7, 76.9, 87.7),
        WhoRow(24, 9.7, 15.3, 81.7, 93.9),
        WhoRow(36, 11.3, 18.3, 88.7, 103.5)
    )
}
