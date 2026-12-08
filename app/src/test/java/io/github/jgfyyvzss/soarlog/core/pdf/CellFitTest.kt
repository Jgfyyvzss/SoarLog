package io.github.jgfyyvzss.soarlog.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text fitting in PDF cells, with every character as wide as half the font size. */
class CellFitTest {
    private val measure: (String, Float) -> Float = { s, size -> s.length * size / 2 }
    private val tall = 10f * CellFit.TWO_LINE_HEIGHT // room for two lines at size 10
    private val short = 10f * 1.5f // room for one line only

    @Test fun textThatFitsKeepsTheTemplateSize() {
        assertEquals(CellFit.Fitted(listOf("Aero"), 10f), CellFit.fit("Aero", 50f, tall, 10f, measure))
    }

    @Test fun slightlyTooWideTextIsPrintedSmallerOnOneLine() {
        // "Winch 2000" is 10 characters: 50 wide at size 10, 47.5 at 9.5 and 45 at 9.
        val f = CellFit.fit("Winch 2000", 46f, tall, 10f, measure)
        assertEquals(listOf("Winch 2000"), f.lines)
        assertEquals(9f, f.size, 0.001f)
    }

    @Test fun textTooWideEvenAtTheSmallestSizeWrapsOntoTwoLines() {
        // 25 characters do not fit 60 at size 7.5 (about 94 wide), but two lines of up to 12 at size 10 do.
        val f = CellFit.fit("Ridge to the Mt Beckworth", 60f, tall, 10f, measure)
        assertEquals(listOf("Ridge to the", "Mt Beckworth"), f.lines)
        assertEquals(10f, f.size, 0.001f)
    }

    @Test fun aShortRowNeverWrapsAndCutsAtTheSmallestSize() {
        val f = CellFit.fit("Ridge to the Mt Beckworth", 60f, short, 10f, measure)
        assertEquals(1, f.lines.size)
        assertEquals(10f * CellFit.MIN_SCALE, f.size, 0.001f)
        assertTrue(f.lines[0].endsWith("…"))
        assertTrue(measure(f.lines[0], f.size) <= 60f)
    }

    @Test fun textTooLongForTwoLinesIsCutOnTheSecond() {
        val text = "Thermals to 6000 then ridge run along the range and back with a final glide home"
        val f = CellFit.fit(text, 60f, tall, 10f, measure)
        assertEquals(2, f.lines.size)
        assertEquals(10f * CellFit.MIN_SCALE, f.size, 0.001f)
        assertTrue(f.lines[1].endsWith("…"))
        f.lines.forEach { assertTrue(it, measure(it, f.size) <= 60f) }
    }

    @Test fun aWordLongerThanALineIsBrokenBetweenCharacters() {
        val lines = CellFit.wrap("abcdefghij", 20f, 10f, measure) // 4 characters a line
        assertEquals(listOf("abcd", "efgh", "ij"), lines)
    }

    @Test fun ellipsizeLeavesTextThatFits() {
        assertEquals("Auto", CellFit.ellipsize("Auto", 20f, 10f, measure))
        assertEquals("Aer…", CellFit.ellipsize("Aerotow", 20f, 10f, measure))
    }

    @Test fun emptyTextPrintsNothing() {
        assertTrue(CellFit.fit("", 50f, tall, 10f, measure).lines.isEmpty())
    }
}
