package com.ember.battery.data

/** Every AOD customization, all free. Fonts are open-licensed Google Fonts loaded on demand. */
object AodCatalog {

    data class ClockFont(val id: String, val label: String, val googleName: String)

    enum class Shape { ARC, RING }
    enum class Stroke { SOLID, DASHED, DOTTED }

    data class GaugeStyle(val id: String, val label: String, val shape: Shape, val stroke: Stroke, val large: Boolean)

    data class GaugeColor(val id: String, val label: String, val argb: Long)

    val fonts = listOf(
        ClockFont("archivo_black", "Archivo Black", "Archivo Black"),
        ClockFont("kdam", "Kdam Thmor Pro", "Kdam Thmor Pro"),
        ClockFont("monoton", "Monoton", "Monoton"),
        ClockFont("allerta_stencil", "Allerta Stencil", "Allerta Stencil"),
        ClockFont("bungee_inline", "Bungee Inline", "Bungee Inline"),
        ClockFont("fascinate_inline", "Fascinate Inline", "Fascinate Inline"),
        ClockFont("jersey20", "Jersey 20", "Jersey 20"),
        ClockFont("bungee_spice", "Bungee Spice", "Bungee Spice"),
        ClockFont("luckiest_guy", "Luckiest Guy", "Luckiest Guy"),
        ClockFont("orbitron", "Orbitron", "Orbitron"),
        ClockFont("poiret_one", "Poiret One", "Poiret One"),
        ClockFont("source_serif", "Source Serif", "Source Serif 4"),
    )

    val styles: List<GaugeStyle> = buildList {
        for (stroke in Stroke.entries) for (shape in Shape.entries) for (large in listOf(false, true)) {
            val name = stroke.name.lowercase().replaceFirstChar { it.uppercase() } + " " +
                shape.name.lowercase().replaceFirstChar { it.uppercase() } + if (large) " · Large" else ""
            add(GaugeStyle("${stroke.name}_${shape.name}_${if (large) "L" else "R"}", name, shape, stroke, large))
        }
    }

    val colors = listOf(
        GaugeColor("clay", "Clay", 0xFFD97757),
        GaugeColor("blue", "Blue", 0xFF448AFF),
        GaugeColor("cyan", "Cyan", 0xFF4DD0E1),
        GaugeColor("gray", "Gray", 0xFFA6A6A6),
        GaugeColor("purple", "Purple", 0xFF8C52FF),
        GaugeColor("pink", "Pink", 0xFFFF6FA8),
        GaugeColor("green", "Green", 0xFF00BF63),
        GaugeColor("yellow", "Yellow", 0xFFFFDE59),
        GaugeColor("orange", "Orange", 0xFFFF914D),
        GaugeColor("lime", "Lime", 0xFFC1FF72),
        GaugeColor("peach", "Peach", 0xFFFFBD59),
        GaugeColor("turquoise", "Turquoise", 0xFF0097B2),
        GaugeColor("sapphire", "Sapphire", 0xFF5170FF),
        GaugeColor("red", "Red", 0xFFFF5757),
    )

    fun font(id: String) = fonts.firstOrNull { it.id == id } ?: fonts.first()
    fun style(id: String) = styles.firstOrNull { it.id == id } ?: styles.first()
    fun color(id: String) = colors.firstOrNull { it.id == id } ?: colors.first()
}
