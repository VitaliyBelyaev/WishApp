package ru.vitaliy.belyaev.wishapp.domain.model

/**
 * Тип устройства для аналитики: сколько людей на планшетах и складных, чтобы решить про этап
 * «Большие экраны». Amplitude сам шлёт только марку и модель, размера экрана в них нет.
 */
enum class DeviceType(val analyticsValue: String) {
    PHONE("phone"),
    TABLET("tablet"),
    FOLDABLE("foldable"),
    ;

    companion object {
        /** Ширина, с которой Android считает экран планшетным (`sw600dp`). */
        const val TABLET_MIN_SMALLEST_WIDTH_DP = 600

        /**
         * Складной узнаём по датчику шарнира: в разложенном виде у него планшетная ширина, но это
         * всё равно складной. Без шарнира решает наименьшая сторона экрана, она не зависит от поворота.
         */
        fun of(smallestScreenWidthDp: Int, hasHinge: Boolean): DeviceType = when {
            hasHinge -> FOLDABLE
            smallestScreenWidthDp >= TABLET_MIN_SMALLEST_WIDTH_DP -> TABLET
            else -> PHONE
        }
    }
}
