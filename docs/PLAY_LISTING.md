# Страница в Google Play

Тексты страницы приложения: краткое описание (до 80 символов) и полное (до 4000).
Названия не меняются, они здесь для справки. Слова те же, что в приложении:
ярлык — de Etikett, fr étiquette, es и pt etiqueta; в uk «хотелка». В de
обращение на «Sie», в es на «tú», в fr на «vous», в pt на «você».

Обновлено под новый вид (первая версия после 1.9.1). Прежние тексты описывали
классический вид: шеринг только текстом и PDF, без поиска, цветов и картинки.

## Скриншоты

Кадры телефона для стора: снимок нового вида в рамке Pixel 7 из Android Studio и
заголовок шрифтом Unbounded, слово в `*звёздочках*` выделено цветом. Фон кадра —
цвет карточки из ярлыков. Размер 1440×2560 (9:16), по 7 кадров на язык.
Подзаголовков нет: в карусели Play на телефоне мелкий текст не читается.

В репозитории только заголовки, `docs/store/<язык>.json`, и скрипт
`scripts/store_frames.swift`. Готовые PNG в git не храним: собираем в папку вне
репозитория и загружаем в Play Console оттуда. После правки заголовков или новых
снимков (`LOOK=new scripts/take_screenshots.sh <языки> light`):

```bash
swift scripts/store_frames.swift docs/store/ru.json docs/screenshots/emulator_pixel_7_api36/new-ru-light ~/dev/wishapp/store/ru
```

В `docs/screenshots` храним снимки только на ru и en, остальные языки снимаем
в папку вне репозитория и передаём её скрипту вторым аргументом.

Планшет: Play просит отдельные скриншоты для 7" (сторона 320–3840 px) и 10"
(1080–7680 px), 9:16 подходит обоим, поэтому в оба раздела идёт один вертикальный
набор. Снимаем на AVD `WishApp_Tablet` (Pixel Tablet, API 36), повёрнутом
вертикально (`adb shell settings put system accelerometer_rotation 0`,
`user_rotation 1`), и с выключенным вводом стилусом
(`settings put secure stylus_handwriting_enabled 0`), иначе Gboard показывает
подсказку поверх клавиатуры. В горизонтальной ориентации новый вид растянут
(две огромные колонки), такие кадры не берём. Планшетов среди пользователей
мало, поэтому делаем только ru и en, остальные языки страницы обойдутся без
планшетных кадров. Первый прогон после смены языка или настроек на планшете
иногда падает с «Process crashed» без стека, повторный проходит. Сборка с рамкой Pixel Tablet:

```bash
DEVICE=tablet swift scripts/store_frames.swift docs/store/ru.json ~/dev/wishapp/screenshots/tablet/new-ru-light-portrait ~/dev/wishapp/store/ru-tablet
```

Заголовок должен уложиться в две строки, иначе скрипт предупредит. Чтобы предлог
или выделенная фраза не разрывались, ставьте неразрывный пробел (`\u00a0`).

## Русский (ru-RU)

Название: Хотелки — список желаний

Краткое описание:

```
Список желаний с фото и ссылками. Делитесь им с близкими в любом мессенджере
```

Полное описание:

```
Хотелки — простой список желаний. Записывайте, что хочется, и делитесь списком с близкими, когда спросят про подарок.

• Название, комментарий, ссылки и фото. Хватит чего-то одного
• Ссылку из магазина или браузера можно отправить в Хотелки через «Поделиться»
• Ярлыки собирают хотелки в группы: подарки, дом, поездки. У каждого ярлыка свой цвет
• Поиск по названию и комментарию, сортировка по дате или по алфавиту, свой порядок перетаскиванием
• Сбывшиеся хотелки переезжают на отдельную вкладку
• Делитесь всем списком, одним ярлыком или выбранными хотелками: текстом, картинкой или PDF с фото
• Резервная копия в Google Drive, чтобы ничего не потерять при переустановке или на новом телефоне
• Светлая и тёмная тема, цвет как у обоев
• Бесплатно и без рекламы
• Без регистрации и аккаунта

Прежний вид приложения можно вернуть в настройках.
```

## English (en-US)

Title: Wishapp — wish list

Short description:

```
A wish list with photos and links. Share it with loved ones in any messenger
```

Full description:

```
Wishapp is a simple wish list. Write down what you want and share the list with your loved ones when they ask about a gift.

• Title, comment, links and photos. Any one of them is enough
• Send a link from a store or browser to Wishapp with “Share”
• Labels group your wishes: gifts, home, trips. Each label has its own color
• Search by title and comment, sort by date or alphabetically, or drag to set your own order
• Wishes that came true move to a separate tab
• Share the whole list, one label or selected wishes: as text, as a picture or as a PDF with photos
• Backup in Google Drive, so nothing is lost when you reinstall or get a new phone
• Light and dark theme, colors that match your wallpaper
• Free, no ads
• No sign-up or account

You can bring back the previous look in settings.
```

## Deutsch (de-DE)

Titel: Wishapp – Wunschliste

Kurzbeschreibung:

```
Wunschliste mit Fotos und Links. Per Messenger mit Ihren Liebsten teilen
```

Vollständige Beschreibung:

```
Wishapp ist eine einfache Wunschliste. Notieren Sie, was Sie sich wünschen, und teilen Sie die Liste mit Ihren Liebsten, wenn sie nach einem Geschenk fragen.

• Titel, Kommentar, Links und Fotos. Eines davon genügt
• Links aus einem Shop oder Browser über „Teilen“ an Wishapp senden
• Etiketten ordnen Ihre Wünsche: Geschenke, Zuhause, Reisen. Jedes Etikett hat seine eigene Farbe
• Suche nach Titel und Kommentar, Sortierung nach Datum oder Alphabet, eigene Reihenfolge per Ziehen
• Erfüllte Wünsche wandern in einen eigenen Tab
• Teilen Sie die ganze Liste, ein Etikett oder ausgewählte Wünsche: als Text, als Bild oder als PDF mit Fotos
• Sicherung in Google Drive, damit bei einer Neuinstallation oder auf einem neuen Handy nichts verloren geht
• Helles und dunkles Design, Farben passend zum Hintergrundbild
• Kostenlos und ohne Werbung
• Ohne Registrierung und Konto

Die vorherige Ansicht können Sie in den Einstellungen zurückholen.
```

## Español (es-ES)

Título: Wishapp — lista de deseos

Descripción breve:

```
Lista de deseos con fotos y enlaces. Compártela con los tuyos en cualquier chat
```

Descripción completa:

```
Wishapp es una lista de deseos sencilla. Apunta lo que quieres y comparte la lista con los tuyos cuando te pregunten por un regalo.

• Título, comentario, enlaces y fotos. Basta con uno
• Envía un enlace de una tienda o del navegador a Wishapp con «Compartir»
• Las etiquetas agrupan tus deseos: regalos, casa, viajes. Cada etiqueta tiene su color
• Busca por título y comentario, ordena por fecha o alfabéticamente, o arrastra para poner tu propio orden
• Los deseos cumplidos pasan a una pestaña aparte
• Comparte toda la lista, una etiqueta o los deseos que elijas: como texto, como imagen o como PDF con fotos
• Copia de seguridad en Google Drive para no perder nada al reinstalar o con un teléfono nuevo
• Tema claro y oscuro, colores a juego con el fondo de pantalla
• Gratis y sin anuncios
• Sin registro ni cuenta

Puedes recuperar el aspecto anterior en los ajustes.
```

## Français (fr-FR)

Titre : Wishapp — liste de souhaits

Description courte :

```
Liste de souhaits avec photos et liens, à partager avec vos proches
```

Description complète :

```
Wishapp est une liste de souhaits toute simple. Notez ce qui vous fait envie et partagez la liste avec vos proches quand ils vous demandent une idée de cadeau.

• Titre, commentaire, liens et photos. Un seul suffit
• Envoyez un lien depuis une boutique ou le navigateur vers Wishapp avec « Partager »
• Les étiquettes regroupent vos envies : cadeaux, maison, voyages. Chaque étiquette a sa couleur
• Recherche par titre et commentaire, tri par date ou par ordre alphabétique, ou votre propre ordre en faisant glisser
• Les souhaits réalisés passent dans un onglet à part
• Partagez toute la liste, une étiquette ou les souhaits choisis : en texte, en image ou en PDF avec photos
• Sauvegarde dans Google Drive pour ne rien perdre lors d’une réinstallation ou sur un nouveau téléphone
• Thème clair et sombre, couleurs assorties au fond d’écran
• Gratuit et sans publicité
• Sans inscription ni compte

Vous pouvez revenir à l’ancien aspect dans les réglages.
```

## Português (pt-BR)

Título: Wishapp — lista de desejos

Descrição curta:

```
Lista de desejos com fotos e links. Compartilhe com quem ama em qualquer app
```

Descrição completa:

```
O Wishapp é uma lista de desejos simples. Anote o que você quer e compartilhe a lista com quem você ama quando perguntarem sobre um presente.

• Título, comentário, links e fotos. Basta um deles
• Envie um link de uma loja ou do navegador para o Wishapp com “Compartilhar”
• As etiquetas agrupam seus desejos: presentes, casa, viagens. Cada etiqueta tem sua cor
• Busca por título e comentário, ordenação por data ou em ordem alfabética, ou arraste para criar sua própria ordem
• Os desejos realizados vão para uma aba separada
• Compartilhe a lista toda, uma etiqueta ou os desejos escolhidos: como texto, como imagem ou como PDF com fotos
• Backup no Google Drive para não perder nada ao reinstalar ou trocar de celular
• Tema claro e escuro, cores que combinam com o papel de parede
• Grátis e sem anúncios
• Sem cadastro nem conta

Você pode voltar ao visual anterior nas configurações.
```

## Українська (uk)

Назва: Хотелки — список бажань

Короткий опис:

```
Список бажань із фото й посиланнями. Діліться ним із близькими в месенджерах
```

Повний опис:

```
Хотелки — простий список бажань. Записуйте, чого хочеться, і діліться списком із близькими, коли питають про подарунок.

• Назва, коментар, посилання та фото. Вистачить чогось одного
• Посилання з магазину чи браузера можна надіслати в Хотелки через «Поділитися»
• Ярлики збирають хотелки в групи: подарунки, дім, подорожі. Кожен ярлик має свій колір
• Пошук за назвою та коментарем, сортування за датою або за алфавітом, свій порядок перетягуванням
• Хотелки, що збулися, переїжджають на окрему вкладку
• Діліться всім списком, одним ярликом або вибраними хотелками: текстом, картинкою або PDF із фото
• Резервна копія в Google Drive, щоб нічого не втратити під час перевстановлення або на новому телефоні
• Світла й темна тема, колір як у шпалер
• Безкоштовно й без реклами
• Без реєстрації та акаунта

Попередній вигляд застосунку можна повернути в налаштуваннях.
```
