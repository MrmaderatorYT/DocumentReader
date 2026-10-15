# Читальня — Android / Java

Локальний застосунок для читання документів українською мовою. Android 6.0+ (`minSdk 23`), Material 3, Dynamic Colors, світла/темна/системна тема. **Поточна реалізація не покриває весь початковий перелік форматів і ще не є готовим до публікації універсальним reader.**

Застосунок не містить шаблонів або вбудованих демонстраційних книг. Після першого запуску бібліотека порожня; користувач сам вибирає файли чи папку через системний провідник. Документи на знімках екрана використовувалися лише для перевірки інтерфейсу. Тестовий FileProvider включений тільки до debug-збірки.

## Реалізовано

- Системний вибір кількох файлів і рекурсивне сканування обраної папки через Storage Access Framework. Немає `MANAGE_EXTERNAL_STORAGE`, широких дозволів на сховище або доступу до мережі.
- Бібліотека: адаптивна сітка/список, фільтри форматів, порожні стани, меню дій на картках, обкладинки PDF/EPUB/CBZ, пошук назви/тегів, сортування за назвою/датою/розміром/форматом, обране, теги, вилучення запису без видалення файла.
- Room, Java ViewModel + LiveData, фонові операції. Доменна модель відокремлена від Room entity.
- Bottom Navigation на телефонах, Navigation Rail на екранах від 600 dp.
- Прогрес сторінки/розділу та вертикальна позиція текстового документа, закладки, нотатки до документа.
- Текстовий reader: шрифт, розмір, інтервал, вирівнювання, світла/сепія/темна/OLED тема, безперервне прокручування в розділі; пошук у поточному розділі через WebView, стандартне виділення/копіювання тексту.
- PDF і комікси: сторінки, pinch zoom і переміщення зображення. Fade/slide під час зміни сторінки. Системний immersive mode.
- Зрозумілі повідомлення для непідтримуваних форматів, пошкоджених файлів, DRM/ACSM та відкликаного доступу.

## Фактична підтримка форматів

| Формат | Реалізація і обмеження |
| --- | --- |
| PDF без пароля/DRM | Android `PdfRenderer`: вихідна верстка й ілюстрації; растеризація сторінки до 2048 px, zoom. Немає пошуку/виділення PDF-тексту. |
| EPUB без DRM | OPF spine, XHTML, локальні CSS/зображення/шрифти через ізольований WebView. Обфускація шрифтів, скрипти, multimedia/fixed-layout fidelity не реалізовані. |
| FB2, FB2.ZIP | Текст, заголовки, strong/emphasis, таблиці, вбудовані зображення. Семантичний reflow, без точної вихідної типографіки. |
| CBZ | ZIP з PNG/JPEG/WebP/GIF, природне сортування сторінок, масштабування. GIF відображається як статичне зображення. |
| DOC, DOCX, DOX/DOCS, RTF | DOC — локальні сторінки через LibreOfficeKit; DOCX/RTF — інтерактивний WebView із форматуванням, таблицями й зображеннями. DOCX із WMF/EMF автоматично використовує сторінкове відтворення. DOX/DOCS визначаються за вмістом, включно з CFB. |
| XLS/XLSX | XLS локально конвертується в XLSX через LibreOfficeKit; WebView показує адаптивну сітку, оформлення, об’єднання, зображення й аркуші. Для складної верстки доступне відтворення як сторінок. |
| PPT/PPTX | Старий PPT відтворюється через LibreOfficeKit. PPTX — інтерактивні слайди з мініатюрами, гортанням, пошуком, переходом і масштабом. Для WMF/EMF та діаграм автоматично застосовується LibreOffice; є ручний сторінковий режим. Анімації та відтворення відео не реалізовано. |
| TXT | UTF-8/UTF-16 з BOM, прокручування, пошук, копіювання. Інші кодування не визначаються автоматично. |
| HTML/HTM | HTML із локальним inline CSS, без JS/мережі/доступу до інших файлів. Зовнішні ресурси не підвантажуються. |
| JSON | Дерево об’єктів/масивів, форматований текст, підсвічування рядків/чисел/значень. |
| YAML/YML | SnakeYAML SafeConstructor, дерево map/list і вихідний текст. Без довільних Java-тегів, з лімітами вкладеності й aliases. |
| CSV | Таблиця, quoted fields, escaped quotes, багаторядкові поля; comma або простий semicolon dialect. |
| EPUB/PDF DRM, ACSM | Попередження. Adobe SDK, Adobe ID authorization і content fulfillment не інтегровані. |
| MOBI/AZW/AZW3/PRC, CBR, CHM, DJVU | Імпорт/каталогізація та повідомлення про відсутній двигун. Рендеринг не реалізовано. |

Зовнішні `ACTION_VIEW` URI від провайдерів, що не підтримують persistable grants, можуть стати недоступними після завершення дозволу. Для постійного доступу додавайте файл через кнопку «Файли».

Обмеження обсягу: 64 МБ сумарного розпакованого вмісту та 4000 елементів для архівів; 8 МБ для тексту; 256 МБ для копіювання PDF з непозиційованого провайдера. Усі читачі завантажують поточний документ локально. Для дуже великих книжок потрібен потоковий engine.

## Структура

- `domain/Document.java` — модель документа та визначення розширення.
- `data/LibraryDatabase`, `DocumentDao`, `DocumentEntity`, `LibraryRepository`, `CoverCache` — зберігання, імпорт, обкладинки.
- `ui/LibraryViewModel`, `LibraryFragment`, `SettingsFragment`, `Views` — presentation.
- `reader/DocumentRenderer`, `RendererFactory` — API і маршрутизація двигунів.
- `reader/PdfRendererImpl`, `EpubRendererImpl`, `Fb2RendererImpl`, `ComicRendererImpl`, `OfficeDocumentRendererImpl`, `CodeViewerRendererImpl`, `HtmlRenderer` — реалізації.
- `ReaderActivity` — керування reader і фоновими операціями. Reader state ще не винесено до окремого ViewModel; архітектура не є завершеною Clean Architecture.

## Збірка

Проєкт використовує Android Gradle Plugin 9.4.1, Gradle 9.6, `compileSdk/targetSdk 37`, Java source/target 11. Gradle Daemon JVM Criteria у цьому проєкті обирає JDK 25. Встановіть Android SDK 37 та дозвольте Gradle завантажити залежності.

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

Для підпису передайте через середовище `READER_KEYSTORE`, `READER_STORE_PASSWORD`, `READER_KEY_ALIAS`, `READER_KEY_PASSWORD`. Не додавайте ключ/паролі до Git. При наявності `READER_KEYSTORE` усі інші поля обов’язкові. Release ніколи не підписується debug-ключем автоматично.

## Результати перевірки

Office-оновлення: 7 unit tests і 18 instrumented tests на Android 11, включно з фактичним WebView-рендерингом DOCX/PPTX/XLSX/RTF, DOCS/DOX та збереженням viewport. Lint: 0 errors, 37 warnings. Браузерні перевірки також перевіряють пошук і відновлення позиції/аркуша. Деталі та межі перевірки — `docs/VERIFICATION.md`.

## Перед публікацією

Дивіться `docs/RELEASE_CHECKLIST.md`, `docs/PRIVACY_POLICY.uk.md`, `docs/THIRD_PARTY_NOTICES.md`. Публікація вимагає ваших ключа завантаження, облікового запису Play Console, контактів розробника, сторінки політики конфіденційності та графічних матеріалів. Функціональні обмеження вище треба усунути або чесно відобразити в описі.

Деталі нового інтерфейсу — `docs/UI_REDESIGN.md`.

## Інтерфейс на планшеті

![Бібліотека у темній темі на Android 11](docs/screenshots/library-tablet.png)

![Бібліотека у світлій темі](docs/screenshots/library-light.png)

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

Блок «Продовжити читання», позиція/відсоток на картках, сортування за відкриттям, множинний вибір довгим натисканням, групове вилучення тільки з бібліотеки. Службові `._…`, `~$…` та приховані файли не імпортуються. Office-обкладинки беруться з вбудованого thumbnail; після першого відкриття за відсутності thumbnail зберігається відтворений вигляд.

Нативні сторінки підтримують pinch-to-zoom, масштаб за шириною/цілою сторінкою, гортання на базовому масштабі, мініатюри й приховування панелей дотиком. Пошук у нативному сторінковому режимі ще недоступний. WebView підтримує два режими презентацій, панель мініатюр, номер сторінки, список аркушів і приховування керування.

LibreOfficeKit постачається для armeabi-v7a, arm64-v8a, x86 та x86_64 зі збірок F-Droid. `tools/vendor_libreoffice.py` відтворює імпорт після перевірки SHA-256; manifest, JNI source, сторонні ліцензії та build recipe включено. Окремий відповідний source archive — `dist/LibreOffice-26.2.6.3-source.tar.gz`. Тестувати планшетний ABI: `-PreaderVerification=true -PreaderAbi=arm64-v8a`.

LibreOffice працює в окремому приватному процесі :office з лімітом 45/180 секунд. Власний JNI loading-options adapter збирається `python3 tools/build_lok_options.py --ndk PATH_TO_NDK` (NDK 28.2.13676358). Параметр `readerAbi` обмежує ABI всіх збірок цього запуску; release для чотирьох ABI збирайте без цього параметра.
