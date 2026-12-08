package ru.vitaliy.belyaev.wishapp.domain.model.analytics.action_events

import ru.vitaliy.belyaev.wishapp.domain.model.analytics.AnalyticsEvent

data class WishDetailedDeleteWishConfirmedEvent(
    val wasDone: Boolean,
    val ageDays: Int,
    val hasImages: Boolean,
    val hasLinks: Boolean,
) : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Delete Wish Confirmed"

    override val params: Map<String, Any?> = mapOf(
        "was_done" to wasDone,
        "age_days" to ageDays,
        "has_images" to hasImages,
        "has_links" to hasLinks,
    )
}

object WishDetailedChangeWishCompletenessClickedEvent : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Change Wish Completeness Clicked"

    override val params: Map<String, Any?> = emptyMap()
}

object WishDetailedLinkClickedEvent : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Link Clicked"

    override val params: Map<String, Any?> = emptyMap()
}

object WishDetailedAddLinkButtonClickedEvent : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Add Link Button Clicked"

    override val params: Map<String, Any?> = emptyMap()
}

object WishDetailedDeleteLinkClickedEvent : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Delete Link Clicked"

    override val params: Map<String, Any?> = emptyMap()
}

object WishDetailedDeleteLinkConfirmedEvent : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Delete Link Confirmed"

    override val params: Map<String, Any?> = emptyMap()
}

object WishDetailedAddImagesClickedEvent : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Add Images Button Clicked"

    override val params: Map<String, Any?> = emptyMap()
}

data class WishDetailedImagesSelectedEvent(
    private val imagesCount: Int,
) : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Images Selected"

    override val params: Map<String, Any?> = mapOf(
        "images_count" to imagesCount,
    )
}

object WishDetailedSaveAndExitClickedEvent : AnalyticsEvent {

    override val name: String = "Wish Detailed Screen - Save And Exit Clicked"

    override val params: Map<String, Any?> = emptyMap()
}

/**
 * Новая хотелка сохранена (не пустая). Одно имя на все способы создания: старый экран хотелки шлёт
 * source `wish_screen`, шторка нового вида — откуда её открыли (plus, share_in, search, empty_state,
 * return_to_draft) и ещё [keepOpen] и [tagPreselected]. Так создание считается одним графиком в обоих видах.
 */
data class WishCreatedEvent(
    val source: String,
    val hasTitle: Boolean,
    val linksCount: Int,
    val imagesCount: Int,
    val hasComment: Boolean,
    val tagsCount: Int,
    val keepOpen: Boolean? = null,
    val tagPreselected: Boolean? = null,
) : AnalyticsEvent {

    override val name: String = "Wish Created"

    override val params: Map<String, Any?> = buildMap {
        put("source", source)
        put("has_title", hasTitle)
        put("links_count", linksCount)
        put("images_count", imagesCount)
        put("has_comment", hasComment)
        put("tags_count", tagsCount)
        keepOpen?.let { put("keep_open", it) }
        tagPreselected?.let { put("tag_preselected", it) }
    }

    companion object {
        const val SOURCE_WISH_SCREEN = "wish_screen"
    }
}
