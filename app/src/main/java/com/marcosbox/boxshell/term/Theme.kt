package com.marcosbox.boxshell.term

class Theme(val id: String, val name: String, val fg: Int, val bg: Int, val cursor: Int, val selection: Int, ansi: String) {
    /** 256 colori: i 16 del tema, il cubo 6x6x6 e i 24 grigi. */
    val palette = IntArray(256)

    init {
        ansi.trim().split(' ').forEachIndexed { i, h -> palette[i] = h.toInt(16) }
        for (i in 16..231) {
            val n = i - 16
            fun l(v: Int) = if (v == 0) 0 else 55 + 40 * v
            palette[i] = (l(n / 36) shl 16) or (l(n / 6 % 6) shl 8) or l(n % 6)
        }
        for (i in 232..255) { val g = 8 + 10 * (i - 232); palette[i] = (g shl 16) or (g shl 8) or g }
    }

    /** Colore opaco ARGB. */
    fun color(c: Int, default: Int): Int =
        (0xFF shl 24) or (if (c and Style.RGB != 0) c and 0xFFFFFF else if (c < 256) palette[c] else default)

    companion object {
        val ALL = listOf(
            Theme("box", "Marco's Box", 0xE8EAED, 0x131519, 0xFF8A1F, 0x5A3A1C,
                "242830 F2554F 3FC15E F5A524 5B9BF5 B48CF2 4FC3C7 C9CDD3 6B7280 FF7F79 6FDB88 FFC05C 8CB9FA CDB0FA 86DEE1 FFFFFF"),
            Theme("classic", "Classico", 0xE6E6E6, 0x000000, 0xE6E6E6, 0x3A5A8A,
                "000000 CD3131 0DBC79 E5E510 4A8AE8 BC3FBC 11A8CD E5E5E5 666666 F14C4C 23D18B F5F543 6AA6F8 D670D6 29B8DB FFFFFF"),
            Theme("solar-dark", "Solarized scuro", 0x93A1A1, 0x002B36, 0x93A1A1, 0x0F4A58,
                "073642 DC322F 859900 B58900 268BD2 D33682 2AA198 EEE8D5 586E75 CB4B16 859900 B58900 839496 6C71C4 93A1A1 FDF6E3"),
            Theme("solar-light", "Solarized chiaro", 0x586E75, 0xFDF6E3, 0x586E75, 0xD9D2B8,
                "073642 DC322F 859900 B58900 268BD2 D33682 2AA198 93A1A1 657B83 CB4B16 586E75 657B83 839496 6C71C4 93A1A1 002B36"),
            Theme("ubuntu", "Melanzana", 0xEEEEEC, 0x300A24, 0xEEEEEC, 0x6B3A5B,
                "2E3436 E0524A 4E9A06 C4A000 5E8FCB 9A72A0 06989A D3D7CF 7A7D79 EF5350 8AE234 FCE94F 8FB4DE CB9AC6 34E2E2 EEEEEC"),
            Theme("paper", "Carta", 0x16181C, 0xF6F7F9, 0xC2410C, 0xFFD9BD,
                "24292E B3372B 1F7A43 8F6400 1D5FA8 7D3C98 0A6C74 6E7781 57606A CF4A3C 2A8F53 9E7200 2F74C0 9450AF 12848D 8C959F"),
        )
        fun byId(id: String?): Theme = ALL.firstOrNull { it.id == id } ?: ALL[0]
    }
}
