package ru.vitaliy.belyaev.wishapp.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Какой тип устройства уходит свойством `device_type`. */
class DeviceTypeTest {

    @Test
    fun narrowScreenIsPhone() {
        assertEquals(DeviceType.PHONE, DeviceType.of(smallestScreenWidthDp = 411, hasHinge = false))
    }

    @Test
    fun tabletStartsAtSw600() {
        assertEquals(DeviceType.PHONE, DeviceType.of(smallestScreenWidthDp = 599, hasHinge = false))
        assertEquals(DeviceType.TABLET, DeviceType.of(smallestScreenWidthDp = 600, hasHinge = false))
    }

    @Test
    fun hingeMeansFoldableFoldedOrNot() {
        assertEquals(DeviceType.FOLDABLE, DeviceType.of(smallestScreenWidthDp = 344, hasHinge = true))
        assertEquals(DeviceType.FOLDABLE, DeviceType.of(smallestScreenWidthDp = 673, hasHinge = true))
    }

    @Test
    fun analyticsValues() {
        assertEquals(listOf("phone", "tablet", "foldable"), DeviceType.entries.map { it.analyticsValue })
    }
}
