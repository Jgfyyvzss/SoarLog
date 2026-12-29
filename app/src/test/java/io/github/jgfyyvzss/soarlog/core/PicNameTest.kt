package io.github.jgfyyvzss.soarlog.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PicNameTest {
    private val profile = "Pat Pilot"
    private val ownerCommands = listOf(Role.PIC, Role.INSTRUCTOR, Role.COACH, Role.MUTUAL_PIC)
    private val otherCommands = listOf(Role.STUDENT, Role.MUTUAL)

    @Test fun everyRoleHasOnePilotInCommandAndOnlySomeAP2() {
        assertEquals(Role.entries.toSet(), (ownerCommands + otherCommands).toSet())
        assertEquals(otherCommands, Role.entries.filter { it.picIsSomeoneElse })
        assertEquals(listOf(Role.INSTRUCTOR, Role.COACH, Role.MUTUAL_PIC), Role.entries.filter { it.hasP2 })
        assertEquals(Role.entries - Role.PIC, Role.dualRoles)
    }

    @Test fun initialValueFollowsRole() {
        ownerCommands.forEach { assertEquals(it.name, profile, PicName.initial(it, profile)) }
        otherCommands.forEach { assertEquals(it.name, "", PicName.initial(it, profile)) }
    }

    @Test fun noProfileNameStartsBlank() {
        Role.entries.forEach { assertEquals("", PicName.initial(it, "")) }
    }

    @Test fun theOwnerIsMatchedIgnoringCaseAndSpaces() {
        assertTrue(PicName.isOwner(" pat  PILOT ", profile))
        assertFalse(PicName.isOwner("Pat", profile))
        assertFalse("no profile name, so nobody is the owner", PicName.isOwner("Pat Pilot", " "))
        assertFalse(PicName.isOwner("", ""))
    }

    @Test fun changingWhoCommandsStartsAgain() {
        for (mine in ownerCommands) for (theirs in otherCommands) {
            assertEquals("$mine to $theirs", "", PicName.afterRoleChange(profile, mine, theirs, profile))
            assertEquals("$mine to $theirs", "", PicName.afterRoleChange("Sam", mine, theirs, profile))
            assertEquals("$theirs to $mine", profile, PicName.afterRoleChange("Sam", theirs, mine, profile))
            assertEquals("no profile name", "", PicName.afterRoleChange("Sam", theirs, mine, ""))
        }
    }

    @Test fun rolesOfTheSameKindKeepTheName() {
        assertEquals("Sam", PicName.afterRoleChange("Sam", Role.STUDENT, Role.MUTUAL, profile))
        assertEquals("an older flight's other name", "Sam", PicName.afterRoleChange("Sam", Role.PIC, Role.COACH, profile))
        assertEquals("a blank one is filled", profile, PicName.afterRoleChange("  ", Role.PIC, Role.COACH, profile))
        assertEquals("", PicName.afterRoleChange("", Role.STUDENT, Role.MUTUAL, profile))
    }

    @Test fun theP2StaysOnlyWhileTheRoleHasOne() {
        val d = FlightDraft(role = Role.INSTRUCTOR, picName = profile, p2Name = "Sam")
        assertEquals("Sam", d.withRole(Role.MUTUAL_PIC, profile).p2Name)
        assertEquals("", d.withRole(Role.PIC, profile).p2Name)
        assertEquals(d.copy(role = Role.MUTUAL, picName = "", p2Name = ""), d.withRole(Role.MUTUAL, profile))
    }
}
