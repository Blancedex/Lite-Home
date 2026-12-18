package com.lite.launcher

// Small types used by MainActivity and its extension files.

internal data class AppEntry(val label: String, val pkg: String)

internal enum class DrawerMode {
    APP_LIST,
    FAVORITES,
    MENU
}

internal enum class IconRenderMode(val id: Int, val label: String) {
    AUTO(0, "Auto"),
    LAYER(4, "Layer"),
    GRAYSCALE(5, "Grayscale"),
    STOCK_GLYPH(6, "Stock glyph"),
    ORIGINAL(1, "Original"),
    LETTER(2, "Letter"),
    OWN_IMAGE(3, "Own image");

    companion object {
        fun fromId(id: Int): IconRenderMode = entries.find { it.id == id } ?: AUTO
    }
}

internal enum class DateFormatOption(val pattern: String, val preview: String) {
    SHORT_DAY("d MMM  EEE", "21 Nov  Sat"),
    FULL_DAY("EEEE, d MMMM", "Saturday, 21 November"),
    NUMERIC("dd/MM/yyyy", "21/11/2026"),
    OFF("", "Off");

    companion object {
        fun fromIndex(index: Int): DateFormatOption = entries.getOrElse(index) { SHORT_DAY }
    }
}

internal enum class ClockFont(val title: String, val assetName: String?) {
    CONDENSED("Condensed", null),
    BEBAS("Bebas", "bebas"),
    ANTON("Anton", "anton"),
    HEAVY("Heavy", "heavy"),
    SERIF("Serif", "serif"),
    MONO("Mono", "mono"),
    BUNGEE("Bungee", "bungee"),
    ELEGANT("Elegant", "elegant"),
    WIDE("Wide", "wide"),
    BLOCK("Block", "block");

    companion object {
        fun fromIndex(index: Int): ClockFont = entries.getOrElse(index) { CONDENSED }
    }
}
