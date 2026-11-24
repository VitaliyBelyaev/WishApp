package ru.vitaliy.belyaev.wishapp.data.device

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import ru.vitaliy.belyaev.wishapp.domain.model.DeviceType

/** Определяет [DeviceType] по экрану и датчику шарнира. Датчик шарнира объявляется с Android 11. */
class DeviceTypeReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    fun read(): DeviceType {
        val hasHinge = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)
        return DeviceType.of(context.resources.configuration.smallestScreenWidthDp, hasHinge)
    }
}
