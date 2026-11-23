package ru.vitaliy.belyaev.wishapp.ui.screens.backup

import android.icu.text.DateFormat as IcuDateFormat
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date

/**
 * Дата копии по правилам языка: «15 октября в 18:30», год — только если не текущий. ICU по
 * шаблону-скелету сам ставит месяц в нужный падеж, `java.time` на Android даёт «15 октябрь».
 * Одна на экран копии и строку «Резервная копия» в настройках.
 */
@Composable
@ReadOnlyComposable
internal fun formatBackupDate(dateTime: LocalDateTime): String {
    val locale = LocalLocale.current.platformLocale
    val hours = if (DateFormat.is24HourFormat(LocalContext.current)) "Hmm" else "hmm"
    val skeleton = (if (dateTime.year == LocalDateTime.now().year) "dMMMM" else "dMMMMyyyy") + hours
    val date = Date.from(dateTime.atZone(ZoneId.systemDefault()).toInstant())
    return IcuDateFormat.getInstanceForSkeleton(skeleton, locale).format(date)
}
