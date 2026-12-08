package ru.vitaliy.belyaev.wishapp.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UiLookTest {

    @Test
    fun storedChoiceRoundTrip() {
        UiLook.entries.forEach { assertEquals(it, UiLook.fromStoredValue(it.storedValue)) }
        assertEquals(null, UiLook.fromStoredValue(null))
        assertEquals(null, UiLook.fromStoredValue("unknown"))
    }

    @Test
    fun newLookUntilClassicChosen() {
        assertEquals(UiLook.NEW, resolveUiLook(userChoice = null))
        assertEquals(UiLook.NEW, resolveUiLook(userChoice = UiLook.NEW))
        assertEquals(UiLook.OLD, resolveUiLook(userChoice = UiLook.OLD))
    }
}
