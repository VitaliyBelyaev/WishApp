package ru.vitaliy.belyaev.wishapp.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import java.io.ByteArrayOutputStream
import java.util.UUID
import ru.vitaliy.belyaev.wishapp.shared.data.repository.DatabaseRepository
import ru.vitaliy.belyaev.wishapp.shared.domain.LinksAdapter
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.ImageEntity
import ru.vitaliy.belyaev.wishapp.shared.domain.entity.createEmptyWish

/** Картинка на экране желания кликабельна, но без текста и описания. */
internal val wishImageMatcher: SemanticsMatcher = hasClickAction() and SemanticsMatcher("is image") { node ->
    val keys = node.config
    SemanticsProperties.Text !in keys &&
        SemanticsProperties.EditableText !in keys &&
        SemanticsProperties.ContentDescription !in keys
}

/** Демо-данные для скриншотов на языках приложения: ru, en, de, es, fr, pt, uk; для прочих английский. */
internal class DemoData(language: String) {

    private val languageIndex = LANGUAGES.indexOf(language).takeIf { it >= 0 } ?: LANGUAGES.indexOf("en")

    private val electronicsTag =
        text("Техника", "Electronics", "Elektronik", "Electrónica", "High-tech", "Eletrônicos", "Техніка")
    private val booksTag = text("Книги", "Books", "Bücher", "Libros", "Livres", "Livros", "Книжки")
    private val homeTag = text("Дом", "Home", "Zuhause", "Casa", "Maison", "Casa", "Дім")
    private val travelTag = text("Путешествия", "Travel", "Reisen", "Viajes", "Voyages", "Viagens", "Подорожі")

    val firstTagTitle: String = electronicsTag
    val newTagTitle: String = text("Подарки", "Gifts", "Geschenke", "Regalos", "Cadeaux", "Presentes", "Подарунки")
    val newWishTitle: String =
        text(
            "Робот-пылесос",
            "Robot vacuum",
            "Saugroboter",
            "Robot aspirador",
            "Robot aspirateur",
            "Robô aspirador",
            "Робот-пилосос",
        )
    val firstWishTitle: String =
        text(
            "Беспроводные наушники",
            "Wireless headphones",
            "Kabellose Kopfhörer",
            "Auriculares inalámbricos",
            "Casque sans fil",
            "Fones sem fio",
            "Бездротові навушники",
        )
    val firstWishComment: String = text(
        "С шумоподавлением, лучше чёрные. Хотелось бы к отпуску.",
        "With noise cancelling, preferably black. Would love to have them by the vacation.",
        "Mit Geräuschunterdrückung, am liebsten schwarz. Gern bis zum Urlaub.",
        "Con cancelación de ruido, mejor negros. Me encantaría tenerlos para las vacaciones.",
        "Avec réduction de bruit, plutôt noir. J’aimerais l’avoir pour les vacances.",
        "Com cancelamento de ruído, de preferência pretos. Queria ter para as férias.",
        "Із шумозаглушенням, краще чорні. Хотілося б до відпустки.",
    )

    /** Порядок — как на экране: сверху то, что добавлено последним. */
    private val activeWishes = listOf(
        DemoWish(
            title = firstWishTitle,
            comment = firstWishComment,
            links = listOf("https://example.com/headphones", "https://example.org/headphones-review"),
            tags = listOf(electronicsTag),
            imageColors = listOf(
                Color.parseColor("#3F51B5") to Color.parseColor("#00BCD4"),
                Color.parseColor("#E91E63") to Color.parseColor("#FF9800"),
                Color.parseColor("#009688") to Color.parseColor("#CDDC39"),
            ),
        ),
        DemoWish(
            title = text(
                "Кофемашина",
                "Coffee machine",
                "Kaffeemaschine",
                "Cafetera",
                "Machine à café",
                "Cafeteira",
                "Кавоварка",
            ),
            comment = text(
                "Рожковая, с капучинатором",
                "Espresso machine with a milk frother",
                "Siebträger mit Milchaufschäumer",
                "Expreso, con espumador de leche",
                "Expresso, avec mousseur à lait",
                "Expresso, com vaporizador de leite",
                "Ріжкова, з капучинатором",
            ),
            links = listOf("https://example.com/coffee-machine"),
            tags = listOf(homeTag, electronicsTag),
        ),
        DemoWish(
            title = text(
                "«Мастер и Маргарита»",
                "The Master and Margarita",
                "Der Meister und Margarita",
                "El maestro y Margarita",
                "Le Maître et Marguerite",
                "O Mestre e Margarida",
                "«Майстер і Маргарита»",
            ),
            comment = text(
                "Подарочное издание с иллюстрациями",
                "Illustrated gift edition",
                "Illustrierte Geschenkausgabe",
                "Edición de regalo ilustrada",
                "Édition cadeau illustrée",
                "Edição de presente ilustrada",
                "Подарункове видання з ілюстраціями",
            ),
            tags = listOf(booksTag),
        ),
        DemoWish(
            title = text(
                "Поездка в Грузию",
                "Trip to Georgia",
                "Reise nach Georgien",
                "Viaje a Georgia",
                "Voyage en Géorgie",
                "Viagem à Geórgia",
                "Поїздка до Грузії",
            ),
            comment = text(
                "Тбилиси и Казбеги, лучше в сентябре",
                "Tbilisi and Kazbegi, ideally in September",
                "Tiflis und Kasbegi, am besten im September",
                "Tiflis y Kazbegi, mejor en septiembre",
                "Tbilissi et Kazbegi, idéalement en septembre",
                "Tbilisi e Kazbegi, de preferência em setembro",
                "Тбілісі й Казбегі, краще у вересні",
            ),
            tags = listOf(travelTag),
        ),
        DemoWish(
            title = text(
                "Настольная лампа",
                "Desk lamp",
                "Schreibtischlampe",
                "Lámpara de escritorio",
                "Lampe de bureau",
                "Luminária de mesa",
                "Настільна лампа",
            ),
            tags = listOf(homeTag),
        ),
        DemoWish(
            title = text(
                "Рюкзак для ноутбука",
                "Laptop backpack",
                "Laptop-Rucksack",
                "Mochila para portátil",
                "Sac à dos pour ordinateur",
                "Mochila para notebook",
                "Рюкзак для ноутбука",
            ),
            links = listOf("https://example.com/backpack"),
            tags = listOf(travelTag),
        ),
        DemoWish(
            title = text(
                "Электронная книга",
                "E-reader",
                "E-Reader",
                "Lector de libros electrónicos",
                "Liseuse",
                "Leitor de e-books",
                "Електронна книжка",
            ),
            comment = text(
                "Экран от 7 дюймов",
                "7-inch screen or larger",
                "Bildschirm ab 7 Zoll",
                "Pantalla de 7 pulgadas o más",
                "Écran de 7 pouces ou plus",
                "Tela de 7 polegadas ou mais",
                "Екран від 7 дюймів",
            ),
            tags = listOf(electronicsTag, booksTag),
        ),
    )

    val lastWishTitle: String = activeWishes.last().title

    private val completedWishes = listOf(
        DemoWish(
            title = text(
                "Умная колонка",
                "Smart speaker",
                "Smarter Lautsprecher",
                "Altavoz inteligente",
                "Enceinte connectée",
                "Caixa de som inteligente",
                "Розумна колонка",
            ),
            tags = listOf(electronicsTag),
        ),
        DemoWish(
            title = text("Плед", "Blanket", "Kuscheldecke", "Manta", "Plaid", "Manta", "Плед"),
            comment = text(
                "Шерстяной, серый",
                "Grey wool",
                "Aus grauer Wolle",
                "De lana gris",
                "En laine grise",
                "De lã cinza",
                "Вовняний, сірий",
            ),
            tags = listOf(homeTag),
        ),
    )

    suspend fun seed(repository: DatabaseRepository) {
        repository.clearAllWishes()
        repository.clearAllTags()

        val tagIds = listOf(electronicsTag, booksTag, homeTag, travelTag)
            .associateWith { repository.insertTag(it) }

        activeWishes.reversed().forEach { insertWish(repository, it, tagIds, isCompleted = false) }
        completedWishes.reversed().forEach { insertWish(repository, it, tagIds, isCompleted = true) }
    }

    private suspend fun insertWish(
        repository: DatabaseRepository,
        demoWish: DemoWish,
        tagIds: Map<String, String>,
        isCompleted: Boolean,
    ) {
        val linkString = demoWish.links.fold("") { accumulated, link ->
            LinksAdapter.addLinkAndGetAccumulatedString(link, LinksAdapter.getLinksListFromString(accumulated))
        }
        val wish = createEmptyWish().copy(
            title = demoWish.title,
            comment = demoWish.comment,
            link = linkString,
        )
        repository.insertWish(wish)
        demoWish.tags.forEach { repository.insertWishTagRelation(wish.id, tagIds.getValue(it)) }
        demoWish.imageColors.forEach { (startColor, endColor) ->
            repository.insertImage(
                ImageEntity(
                    id = UUID.randomUUID().toString(),
                    wishId = wish.id,
                    rawData = createImage(startColor, endColor),
                ),
            )
        }
        if (isCompleted) {
            repository.updateWishIsCompleted(true, wish.id)
        }
    }

    private fun createImage(startColor: Int, endColor: Int): ByteArray {
        val width = 1280
        val height = 960
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            startColor,
            endColor,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        paint.color = Color.WHITE
        paint.alpha = 70
        canvas.drawCircle(width * 0.3f, height * 0.4f, height * 0.28f, paint)
        canvas.drawCircle(width * 0.7f, height * 0.65f, height * 0.18f, paint)

        return ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it)
            it.toByteArray()
        }
    }

    /** Тексты в порядке [LANGUAGES]. */
    private fun text(vararg translations: String): String {
        check(translations.size == LANGUAGES.size) { "Нужен текст на каждом языке: ${translations.first()}" }
        return translations[languageIndex]
    }

    private class DemoWish(
        val title: String,
        val comment: String = "",
        val links: List<String> = emptyList(),
        val tags: List<String> = emptyList(),
        val imageColors: List<Pair<Int, Int>> = emptyList(),
    )

    private companion object {
        val LANGUAGES = listOf("ru", "en", "de", "es", "fr", "pt", "uk")
    }
}
