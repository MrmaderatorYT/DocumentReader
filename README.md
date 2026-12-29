# Document Reader — Android / Java

Локальний застосунок для читання документів. Інтерфейс англійський; попередні українські тексти збережено в `docs/translations/strings.uk.xml`. Android 6.0+ (`minSdk 23`, `targetSdk 36`), Material 3, Dynamic Colors, світла/темна/системна тема. Код застосунку — лише Java, компілятор Kotlin вимкнено (`enableKotlin = false`). **Поточна реалізація не покриває весь початковий перелік форматів і ще не є готовим до публікації універсальним reader.**

Застосунок не містить шаблонів або вбудованих демонстраційних книг. Після першого запуску бібліотека порожня; користувач сам вибирає файли чи папку через системний провідник. Документи на знімках екрана використовувалися лише для перевірки інтерфейсу. Тестовий FileProvider включений тільки до debug-збірки.

## Реалізовано

- Системний вибір кількох файлів і рекурсивне сканування обраної папки через Storage Access Framework. Немає `MANAGE_EXTERNAL_STORAGE`, широких дозволів на сховище або доступу до мережі.
- Бібліотека: адаптивна сітка/список, фільтри форматів, порожні стани, меню дій на картках, обкладинки PDF/EPUB/FB2/CBZ, пошук назви/тегів, сортування за назвою/датою/розміром/форматом/останнім відкриттям, обране, теги, вилучення запису без видалення файла.
- Світла й темна теми з власними палітрами; кольори шпалер (Android 12+) можна вимкнути в налаштуваннях.
- Room, Java ViewModel + LiveData, фонові операції. Доменна модель відокремлена від Room entity.
- Bottom Navigation на телефонах, Navigation Rail на екранах від 600 dp.
- Прогрес сторінки/розділу та місце в розділі, закладки, нотатки до документа, повернення кнопкою «Назад» після переходу за посиланням.
- Екран читання: документ займає все вікно, панелі лежать поверх нього й ховаються під час читання або дотиком; повзунок показує й змінює місце в документі.
- Папір для читання — авто, світлий, сепія, темний або чорний (OLED) — не залежить від теми застосунку, панелі та меню мають його кольори.
- Текстовий reader: шрифт, розмір, інтервал, вирівнювання, безперервне прокручування в розділі; пошук у поточному розділі через WebView, стандартне виділення/копіювання тексту.
- PDF і комікси: сторінки йдуть за пальцем, сусідні малюються наперед; pinch zoom до 8×, подвійний дотик, масштаб за шириною, мініатюри всіх сторінок, темні сторінки. Системний immersive mode.
- Зрозумілі повідомлення для непідтримуваних форматів, пошкоджених файлів, DRM/ACSM та відкликаного доступу.

## Фактична підтримка форматів

| Формат | Реалізація і обмеження |
| --- | --- |
| PDF без пароля/DRM | Android `PdfRenderer`: вихідна верстка й ілюстрації; сторінка малюється під розмір екрана (до 12 Мп), збільшена частина — окремо, в повній різкості. Немає пошуку/виділення PDF-тексту. |
| EPUB без DRM | OPF spine, XHTML, локальні CSS/зображення/шрифти через ізольований WebView; розділи розпаковуються по одному. На сепії, темному й чорному папері кольори книги замінюються на читабельні. Обфускація шрифтів, скрипти, multimedia/fixed-layout fidelity не реалізовані. |
| FB2, FB2.ZIP | Текст, заголовки, strong/emphasis, таблиці, вбудовані зображення, посилання на примітки. Семантичний reflow, без точної вихідної типографіки. |
| CBZ | ZIP з PNG/JPEG/WebP/GIF, природне сортування сторінок, масштабування. GIF відображається як статичне зображення. |
| DOC, DOCX, DOX/DOCS, RTF | DOC — локальні сторінки через LibreOfficeKit; DOCX/RTF — інтерактивний WebView із форматуванням, таблицями й зображеннями. DOCX із WMF/EMF автоматично використовує сторінкове відтворення. DOX/DOCS визначаються за вмістом, включно з CFB. |
| XLS/XLSX | XLS локально конвертується в XLSX через LibreOfficeKit; WebView показує адаптивну сітку, оформлення, об’єднання, зображення й аркуші. Для складної верстки доступне відтворення як сторінок. |
| PPT/PPTX | Старий PPT відтворюється через LibreOfficeKit. PPTX — інтерактивні слайди з мініатюрами, гортанням, пошуком, переходом і масштабом. Для WMF/EMF та діаграм автоматично застосовується LibreOffice; є ручний сторінковий режим. Анімації та відтворення відео не реалізовано. |
| TXT | UTF-8 та UTF-16 з BOM, решта файлів читається як Windows-1251; прокручування, пошук, копіювання. |
| HTML/HTM | HTML із локальним inline CSS, без JS/мережі/доступу до інших файлів. Зовнішні ресурси не підвантажуються. |
| JSON | Дерево об’єктів/масивів, форматований текст, підсвічування рядків/чисел/значень. |
| YAML/YML | SnakeYAML SafeConstructor, дерево map/list і вихідний текст. Без довільних Java-тегів, з лімітами вкладеності й aliases. |
| CSV | Таблиця, quoted fields, escaped quotes, багаторядкові поля; comma або простий semicolon dialect. |
| EPUB/PDF DRM, ACSM | Попередження. Adobe SDK, Adobe ID authorization і content fulfillment не інтегровані. |
| MOBI/AZW/AZW3/PRC, CBR, CHM, DJVU | Імпорт/каталогізація та повідомлення про відсутній двигун. Рендеринг не реалізовано. |

Зовнішні `ACTION_VIEW` URI від провайдерів, що не підтримують persistable grants, можуть стати недоступними після завершення дозволу. Для постійного доступу додавайте файл через кнопку «Файли».

EPUB, CBZ і FB2.ZIP читаються з архіву частинами, без повного розпакування. Обмеження: 4000 елементів в архіві та 64 МБ на один розділ, зображення або FB2; 8 МБ для TXT/HTML/JSON/YAML/CSV; 256 МБ для копіювання файла з провайдера, який віддає лише потік. Архів без змісту або у форматі ZIP64 розпаковується в пам’ять, тоді ліміт — 64 МБ сумарно.

## Структура

- `domain/Document.java` — модель документа та визначення розширення.
- `data/LibraryDatabase`, `DocumentDao`, `DocumentEntity`, `LibraryRepository`, `CoverCache`, `Bookmarks`, `OfficeBookmarks`, `ReadingProgress` — зберігання, імпорт, обкладинки, закладки.
- `ui/LibraryViewModel`, `LibraryFragment`, `DocumentAdapter`, `CoverView`, `CoverLoader`, `SettingsFragment`, `AppearanceSheet`, `BookmarksSheet`, `ThumbnailsSheet`, `AppTheme`, `Views` — presentation.
- `reader/DocumentRenderer`, `PageSource`, `RendererFactory` — API і маршрутизація двигунів.
- `reader/PdfRendererImpl`, `EpubRendererImpl`, `Fb2RendererImpl`, `ComicRendererImpl`, `OfficeDocumentRendererImpl`, `CodeViewerRendererImpl`, `HtmlRenderer` — реалізації; `PagesView`, `ZoomImageView`, `ChapterView` — сторінки й текст на екрані; `ZipArchive` — читання архівів частинами; `ReaderStyle` — папір і текст.
- `ReaderActivity` — екран читання; `ReaderViewModel` тримає документ відкритим під час повороту й виконує фонові операції. Архітектура не є завершеною Clean Architecture.

## Збірка

Проєкт використовує Android Gradle Plugin 9.4.1, Gradle 9.6, `compileSdk 37`, `targetSdk 36`, Java source/target 11. Gradle Daemon JVM Criteria у цьому проєкті обирає JDK 25. Встановіть Android SDK 37 та дозвольте Gradle завантажити залежності.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
./gradlew :app:bundleRelease
```

- Debug build використовує окремий ID `com.ccs.documentreader.debug` і не замінює встановлений production-застосунок.
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
- Release AAB: `app/build/outputs/bundle/release/app-release.aab`. Без конфігурації ключа він **непідписаний** і не призначений для завантаження до Play Console.
- Тести renderer створюють власні fixtures у cache застосунку, не читають особисті файли пристрою.
- Збережені Room schema: `app/schemas`. Зміни схеми потребують явної міграції та збільшення версії.

Для підпису заповніть `keystore.properties` у корені проєкту (Git його ігнорує) або передайте через середовище `READER_KEYSTORE`, `READER_STORE_PASSWORD`, `READER_KEY_ALIAS`, `READER_KEY_PASSWORD`. Не додавайте ключ/паролі до Git. При наявності `READER_KEYSTORE` усі інші поля обов’язкові. Release ніколи не підписується debug-ключем автоматично.

## Результати перевірки

29.12.2026, Android 15 (SM-T720): 25 unit tests пройшли; з 27 instrumented tests 23 пройшли, 2 пропущено, 2 потребують `liblo-native-code.so`, якої немає в репозиторії. Lint: 0 errors, 11 warnings. У релізній збірці з R8 відкрито DOCX, PPTX, XLSX, RTF, PDF, CBZ, EPUB, FB2, TXT, HTML, YAML, JSON і CSV. Раніше Office-частину перевірено на Android 11. Деталі, вимірювання швидкості та межі перевірки — `docs/VERIFICATION.md`.

## Перед публікацією

Дивіться `docs/RELEASE_CHECKLIST.md`, `docs/PRIVACY_POLICY.uk.md`, `docs/THIRD_PARTY_NOTICES.md`. Публікація вимагає ваших ключа завантаження, облікового запису Play Console, контактів розробника, сторінки політики конфіденційності та графічних матеріалів. Функціональні обмеження вище треба усунути або чесно відобразити в описі.

Деталі інтерфейсу — `docs/UI_REDESIGN.md`.

## Інтерфейс на планшеті

![Бібліотека у темній темі](docs/screenshots/library-tablet.png)

![Бібліотека у світлій темі](docs/screenshots/library-light.png)

![Екран читання](docs/screenshots/reader-light.png)

## Ліцензія та локальний Office

Власний код проєкту — **GPL-3.0-only**: [LICENSE](LICENSE), [COPYING.md](COPYING.md). Сторонні бібліотеки зберігають первинні ліцензії. Закритий JS binary-PPT runtime не включено; PPT підтримує відкритий LibreOfficeKit 26.2.6.3.

Office-модулі, JS та Workers запаковані в APK; CDN, сервер конвертації й INTERNET не потрібні. Вихідний Office-файл обмежено 256 МБ, розпакований OOXML — 256 МБ і 4000 частин. DOX/DOCS із реальним OOXML визначаються за вмістом. CFB визначається за назвами потоків каталогу, а не за розширенням. Захищений CFB не відкривається.

Версії, контрольні суми та джерела — `app/src/main/assets/office/vendor-manifest.json`. Відтворення вибраних assets із npm-архівів: `python3 tools/vendor_office.py --archive-dir /path/to/archives`. Android-збірка не завантажує JS із мережі.

Перевірки на пристрої запускайте **в окремому пакеті**, щоб не видалити бібліотеку користувача:

```sh
./gradlew connectedDebugAndroidTest -PreaderVerification=true
```

Ця опція змінює лише debug applicationId на `com.ccs.documentreader.officeverification`. Звичайна debug-збірка має `com.ccs.documentreader.debug`.

Документи для тестів зображень і верстки — тільки в `androidTest/assets/office`, у release вони не потрапляють. Деталі: `docs/OFFICE_ENGINE.md`.

## Оновлення 1.1

Блок «Продовжити читання», позиція/відсоток на картках, сортування за відкриттям, множинний вибір довгим натисканням, групове вилучення тільки з бібліотеки. Службові `._…`, `~$…` та приховані файли не імпортуються. Office-обкладинки беруться з вбудованого thumbnail; після першого відкриття, якщо thumbnail немає або він порожній, зберігається відтворений вигляд.

Нативні сторінки підтримують pinch-to-zoom, масштаб за шириною/цілою сторінкою, гортання на базовому масштабі, мініатюри й приховування панелей дотиком. Пошук у нативному сторінковому режимі ще недоступний. WebView підтримує два режими презентацій, панель мініатюр, номер сторінки, список аркушів і приховування керування.

**Увага:** бібліотеки `liblo-native-code.so` у репозиторії немає. Збірка без неї не відкриває DOC/XLS/PPT і не має режиму «Відтворити як сторінки» (застосунок це пояснює), решта форматів працює. Перед релізом відновіть її командою нижче.

LibreOfficeKit постачається для armeabi-v7a, arm64-v8a, x86 та x86_64 зі збірок F-Droid. `tools/vendor_libreoffice.py` відтворює імпорт після перевірки SHA-256; manifest, JNI source, сторонні ліцензії та build recipe включено. Окремий відповідний source archive — `dist/LibreOffice-26.2.6.3-source.tar.gz`. Тестувати планшетний ABI: `-PreaderVerification=true -PreaderAbi=arm64-v8a`.

LibreOffice працює в окремому приватному процесі :office з лімітом 45/180 секунд. Власний JNI loading-options adapter збирається `python3 tools/build_lok_options.py --ndk PATH_TO_NDK` (NDK 28.2.13676358). Параметр `readerAbi` обмежує ABI всіх збірок цього запуску; release для чотирьох ABI збирайте без цього параметра.
