package io.github.jgfyyvzss.soarlog.core

/**
 * The optional launch height: the height above the airfield the launch reached, in whole feet, behind the Record
 * launch height setting. Typed as digits only, at most five, so the range is 0 to 99999.
 */
object LaunchHeight {
    const val MAX_DIGITS = 5
    const val MAX_FEET = 99_999

    private val digits = Regex("""^\d{1,$MAX_DIGITS}$""")

    /**
     * Whether the form field may hold [text] as typed: digits only and at most five of them, so a sixth digit or any
     * other character is simply not accepted. An empty field is allowed.
     */
    fun acceptsEntry(text: String): Boolean = text.length <= MAX_DIGITS && text.all { it in '0'..'9' }

    /** The height in feet from a form entry or a CSV cell, or null unless it is one to five digits. Blank is the caller's case. */
    fun parse(text: String): Int? = text.trim().takeIf { digits.matches(it) }?.toInt()

    /** Whether a stored or imported value is in range. */
    fun isValid(feet: Int): Boolean = feet in 0..MAX_FEET
}
