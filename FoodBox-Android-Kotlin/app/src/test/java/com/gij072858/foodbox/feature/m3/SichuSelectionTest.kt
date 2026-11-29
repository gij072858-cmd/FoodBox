package com.gij072858.foodbox.feature.m3

import org.junit.Assert.assertEquals
import org.junit.Test

class SichuSelectionTest {
    @Test
    fun allMealCombinationsHaveTheExpectedSummary() {
        mapOf(
            setOf("早餐") to "早餐",
            setOf("午餐") to "午餐",
            setOf("晚餐") to "晚餐",
            setOf("午餐", "早餐") to "早午",
            setOf("晚餐", "早餐") to "早晚",
            setOf("晚餐", "午餐") to "午晚",
            setOf("晚餐", "早餐", "午餐") to "三餐",
        ).forEach { (input, expected) -> assertEquals(expected, mealSummary(input)) }
        val morning = setOf("早餐")
        assertEquals(morning, toggleMealSelection(morning, "早餐"))
        val morningAndEvening = toggleMealSelection(morning, "晚餐")
        assertEquals("早晚", mealSummary(morningAndEvening))
        assertEquals(setOf("晚餐"), toggleMealSelection(morningAndEvening, "早餐"))
    }

    @Test
    fun theFinalDinerCanBeEitherARegularMemberOrAGuest() {
        val selfOnly = TableSelection()
        assertEquals(1, selfOnly.total)
        assertEquals(selfOnly, selfOnly.toggleMember(SelfDinerId))
        assertEquals(selfOnly, selfOnly.stepGuest(-1))

        val guestOnly = selfOnly.stepGuest(1).toggleMember(SelfDinerId)
        assertEquals(TableSelection(emptySet(), guests = 1), guestOnly)
        assertEquals(guestOnly, guestOnly.stepGuest(-1))
        assertEquals(selfOnly, guestOnly.toggleMember(SelfDinerId).stepGuest(-1))
    }

    @Test
    fun guestsAndMembersShareTheExistingTableLimit() {
        val fullTable = TableSelection(guests = MaxDiners - 1)
        assertEquals(MaxDiners, fullTable.total)
        assertEquals(fullTable, fullTable.stepGuest(1))
        assertEquals(fullTable, fullTable.toggleMember(42))
        assertEquals(MaxDiners, fullTable.stepGuest(-1).toggleMember(42).total)
    }

    @Test
    fun deletingTheFinalSelectedMemberRestoresSelfOnlyWhenNeeded() {
        val memberOnly = TableSelection().toggleMember(42).toggleMember(SelfDinerId)
        assertEquals(TableSelection(), memberOnly.retainMembers(emptySet()))
        assertEquals(
            TableSelection(emptySet(), guests = 1),
            memberOnly.stepGuest(1).retainMembers(emptySet()),
        )
    }
}
