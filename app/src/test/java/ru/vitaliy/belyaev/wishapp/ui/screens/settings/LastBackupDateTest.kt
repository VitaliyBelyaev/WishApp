package ru.vitaliy.belyaev.wishapp.ui.screens.settings

import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.vitaliy.belyaev.wishapp.domain.model.BackupInfo

/** Какая дата копии видна под «Резервной копией» в настройках. */
class LastBackupDateTest {

    private val zone = ZoneOffset.ofHours(3)
    private val checked = LocalDateTime.of(2026, 11, 20, 18, 30)
    private val stored = LocalDateTime.of(2026, 10, 15, 9, 5)
    private val storedMillis = stored.atZone(zone).toInstant().toEpochMilli()

    private fun backup(at: LocalDateTime) = BackupInfo.Value(
        fileId = "file",
        modifiedDateTime = at,
        sizeInBytes = 1L,
        accountEmail = null,
        device = null,
    )

    @Test
    fun checkedInThisLaunchWinsOverStored() {
        assertEquals(checked, lastBackupDate(true, backup(checked), storedMillis, zone))
    }

    @Test
    fun notCheckedYetShowsStoredDate() {
        assertEquals(stored, lastBackupDate(true, known = null, storedMillis = storedMillis, zone = zone))
    }

    @Test
    fun noBackupOrNoAccountShowsNothing() {
        assertNull(lastBackupDate(true, BackupInfo.None(), storedMillis, zone))
        assertNull(lastBackupDate(false, backup(checked), storedMillis, zone))
        assertNull(lastBackupDate(true, known = null, storedMillis = null, zone = zone))
    }

    @Test
    fun storedMillisRoundTrip() {
        val millis = backup(checked).modifiedAtMillis(zone)
        assertEquals(checked, lastBackupDate(true, known = null, storedMillis = millis, zone = zone))
        assertNull(BackupInfo.None().modifiedAtMillis(zone))
    }
}
