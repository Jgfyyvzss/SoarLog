package io.github.jgfyyvzss.soarlog.core.pdf

/**
 * How a flight's text fits its PDF cell (added 2026-12-08). The row height is fixed by the template, so the text is
 * first printed smaller, down to [MIN_SCALE] of the template's size; if it is still too wide and the row is tall
 * enough, it is wrapped onto two lines; only then is it cut with an ellipsis.
 */
object CellFit {
    /** The smallest size used, as a share of the template's font size. */
    const val MIN_SCALE = 0.75f
    private const val STEP = 0.05f

    /** Two lines need this many times the font size: one line advance plus the first line's ascent and the last's descent. */
    const val TWO_LINE_HEIGHT = 2.3f

    private const val ELLIPSIS = "…"

    /** The lines to print and the font size to print them at. */
    data class Fitted(val lines: List<String>, val size: Float)

    /**
     * Fits [text] into a cell [width] wide and [rowHeight] high, starting from the template's [size]. [measure] gives
     * the printed width of a string at a font size.
     */
    fun fit(text: String, width: Float, rowHeight: Float, size: Float, measure: (String, Float) -> Float): Fitted {
        if (text.isEmpty() || width <= 0f) return Fitted(emptyList(), size)
        val sizes = sizes(size)
        val smallest = sizes.last()

        // One line, as large as fits.
        sizes.firstOrNull { measure(text, it) <= width }?.let { return Fitted(listOf(text), it) }

        // Two lines, as large as the row height and the width allow.
        val twoLineSizes = sizes.filter { it * TWO_LINE_HEIGHT <= rowHeight }
        for (s in twoLineSizes) {
            val lines = wrap(text, width, s, measure)
            if (lines.size <= 2) return Fitted(lines, s)
        }

        // Still too long: cut it with an ellipsis, on two lines when the row allows, otherwise on one.
        if (twoLineSizes.isNotEmpty()) {
            val lines = wrap(text, width, smallest, measure)
            val rest = lines.drop(1).joinToString(" ")
            return Fitted(listOf(lines[0], ellipsize(rest, width, smallest, measure)), smallest)
        }
        return Fitted(listOf(ellipsize(text, width, smallest, measure)), smallest)
    }

    /** The template's size, then smaller in steps of 5 % down to [MIN_SCALE]. */
    private fun sizes(size: Float): List<Float> {
        val steps = Math.round((1f - MIN_SCALE) / STEP)
        return (0..steps).map { size * (1f - it * STEP) }
    }

    /**
     * Breaks [text] into lines no wider than [width], at spaces where it can. A word wider than a whole line is
     * broken between characters.
     */
    fun wrap(text: String, width: Float, size: Float, measure: (String, Float) -> Float): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        for (word in text.split(' ').filter { it.isNotEmpty() }) {
            val joined = if (line.isEmpty()) word else "$line $word"
            when {
                measure(joined, size) <= width -> line = joined
                measure(word, size) <= width -> { lines += line; line = word }
                else -> {
                    // A word too long for any line: fill the current line, then carry on on the next.
                    var rest = if (line.isEmpty()) word else "$line $word"
                    while (measure(rest, size) > width) {
                        var end = rest.length - 1
                        while (end > 1 && measure(rest.substring(0, end), size) > width) end--
                        lines += rest.substring(0, end).trimEnd()
                        rest = rest.substring(end).trimStart()
                    }
                    line = rest
                }
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines.filter { it.isNotEmpty() }
    }

    /** [text] cut with an ellipsis so it fits [width]; unchanged when it already fits. */
    fun ellipsize(text: String, width: Float, size: Float, measure: (String, Float) -> Float): String {
        if (measure(text, size) <= width) return text
        var end = text.length
        while (end > 0 && measure(text.substring(0, end), size) + measure(ELLIPSIS, size) > width) end--
        return if (end == 0) "" else text.substring(0, end).trimEnd() + ELLIPSIS
    }
}
