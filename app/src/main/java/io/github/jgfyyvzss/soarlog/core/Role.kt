package io.github.jgfyyvzss.soarlog.core

import io.github.jgfyyvzss.soarlog.core.witness.WitnessChecks

/**
 * Every flight lands in exactly one role bucket. Stored and exported as the enum name; the UI shows a translated label.
 * The order is the one the screens list them in.
 */
enum class Role {
    PIC,
    STUDENT,
    INSTRUCTOR,
    COACH,

    /** Shared flying with the logbook's owner in command (added 2026-12-29); always counts toward PIC. */
    MUTUAL_PIC,

    /** Shared flying with the other pilot in command: Mutual-P2 on screen. The name is older than the split. */
    MUTUAL;

    val isDual: Boolean get() = this != PIC

    /** The pilot in command is someone else, so the profile name is not the default. */
    val picIsSomeoneElse: Boolean get() = this == STUDENT || this == MUTUAL

    /** The owner commands with someone else aboard, who is recorded as P2. */
    val hasP2: Boolean get() = this == INSTRUCTOR || this == COACH || this == MUTUAL_PIC

    companion object {
        val dualRoles = listOf(STUDENT, INSTRUCTOR, COACH, MUTUAL_PIC, MUTUAL)
    }
}

/** Rules for the pilot-in-command field on the flight form (spec: Names on a flight). */
object PicName {
    /** The initial value for a new flight with the given role. */
    fun initial(role: Role, profileName: String): String =
        if (role.picIsSomeoneElse) "" else profileName.trim()

    /** Whether [name] is the logbook's owner, ignoring case and extra spaces. Never true without a profile name. */
    fun isOwner(name: String, profileName: String): Boolean =
        name.isNotBlank() && profileName.isNotBlank() && WitnessChecks.nameKey(name) == WitnessChecks.nameKey(profileName)

    /**
     * The value after the role changes. Moving between a role the owner commands and one someone else commands starts
     * again, so a picked name never carries over; between two roles of the same kind the name stays, and a blank one
     * is filled when the owner commands.
     */
    fun afterRoleChange(current: String, oldRole: Role, newRole: Role, profileName: String): String =
        if (oldRole.picIsSomeoneElse != newRole.picIsSomeoneElse || current.isBlank()) initial(newRole, profileName) else current
}

/** This draft with [newRole], and the pilot in command and P2 that go with it. */
fun FlightDraft.withRole(newRole: Role, profileName: String): FlightDraft = copy(
    role = newRole,
    picName = PicName.afterRoleChange(picName, role, newRole, profileName),
    p2Name = if (newRole.hasP2) p2Name else "",
)
