package io.github.jgfyyvzss.soarlog.core

/**
 * The optional release height, behind the Record release height setting: a whole number of up to five digits, so 0 to
 * 99999. It has no unit and no reference: the pilot picks one unit (feet or metres) and one reference (AGL or AMSL)
 * and keeps to them, so the app never converts or labels the number.
 */
object ReleaseHeight {
    const val MAX_DIGITS = 5
    const val MAX = 99_999

    private val digits = Regex("""^\d{1,$MAX_DIGITS}$""")

    /**
     * Whether a form field may hold [text] as typed: digits only and at most five of them, so a sixth digit or any
     * other character is simply not accepted. An empty field is allowed.
     */
    fun acceptsEntry(text: String): Boolean = text.length <= MAX_DIGITS && text.all { it in '0'..'9' }

    /** The height from a form entry, a filter bound or a CSV cell, or null unless it is one to five digits. Blank is the caller's case. */
    fun parse(text: String): Int? = text.trim().takeIf { digits.matches(it) }?.toInt()

    /** Whether a stored or imported value is in range. */
    fun isValid(height: Int): Boolean = height in 0..MAX
}
