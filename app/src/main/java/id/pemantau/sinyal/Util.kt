package id.pemantau.sinyal

/** Menebak band LTE dari nomor EARFCN downlink. */
fun bandOf(e: Int): String {
    val t = listOf(
        0..599 to "B1 (2100)",
        600..1199 to "B2 (1900)",
        1200..1949 to "B3 (1800)",
        1950..2399 to "B4 (AWS)",
        2400..2649 to "B5 (850)",
        2750..3449 to "B7 (2600)",
        3450..3799 to "B8 (900)",
        9210..9659 to "B28 (700)",
        37750..38249 to "B38 (2600)",
        38250..38649 to "B39 (1900)",
        38650..39649 to "B40 (2300)",
        39650..41589 to "B41 (2500)"
    )
    for ((r, n) in t) if (e in r) return n
    return "EARFCN $e"
}
