# Перевірка реалізації — 30.09.2026

- `assembleDebug`: успішно; ізольований applicationId `com.ccs.documentreader.debug`.
- `bundleRelease`: успішно, R8 увімкнений; AAB не має підпису upload key.
- `testDebugUnitTest`: 7 тестів, 0 помилок. Перевірено compound extensions, обмеження вводу, XML entity declarations включно з UTF-16, HTML escaping і шляхи ресурсів.
- `connectedDebugAndroidTest`: 13 тестів, 0 помилок на Samsung SM-T720, Android 11/API 30. Перевірено українську навігацію, EPUB spine, DRM-попередження, FB2-таблиці, XLSX sparse cells, YAML-tree/unsafe tags, PDF bitmap, ZIP traversal та Room progress/tags, безпечні дії після DRM-помилки та відновлення повідомлення після повороту, фактичне завантаження тексту FB2 та EPUB/XHTML у ReaderActivity.
- `lintDebug`: 0 errors, 36 warnings. Попередження включають новіші версії залежностей, version catalog, hardcoded UI strings, nested layout weights і невикористані стартові ресурси. Не створено lint baseline для приховування помилок.
- Повний набір тестів повторно виконано після оновлення бібліотеки, налаштувань, палітри, навігації й панелі читання.

Не перевірено на реальних пристроях Android 6/12/актуальному Android. Dynamic Colors, process death, TalkBack, складні й великі реальні документи та платні DRM fixtures потребують окремої перевірки. Наявні тести використовують компактні створені fixtures; вони не підтверджують повну fidelity або підтримку непідключених форматів.

Фінальний debug APK встановлено окремо на планшеті. Виправлення відображення HTML додатково підтверджено вручну з FB2 при вимкненому JavaScript. Візуальні перевірки охоплюють порожню/заповнену бібліотеку, сітку/список, темну/світлу теми, картки налаштувань і панель читання. Знімки збережені в `screenshots/`; документи для них створені спеціально для перевірки.

Нові regression-тести перевіряють текст у DOM завантаженої сторінки та видимість WebView. Лише для інспекції статичних fixtures тест тимчасово вмикає JS після перевірки його початкового вимкненого стану; production reader зберігає JS вимкненим.

Після запиту на вилучення шаблонів видалено лише чотири створені для UI-перевірки демозаписи з установленої debug-бібліотеки. Автозаповнення бібліотеки відсутнє. FileProvider для fixtures перенесено до debug source set; merged release manifest не містить цього провайдера. APK/AAB і Lint перевірено повторно.

## Office WebView та GPL — 30.09.2026

- Власний код переведено на GPL-3.0-only, офіційний текст у LICENSE і assets; сторонні notices збережено.
- File Viewer 3.1.2 із локальними Word/PPTX/Spreadsheet Workers і RTF.js; закритий binary-PPT runtime виключено.
- Chromium: DOCX/PPTX/XLSX мають завантажені вбудовані зображення; RTF відтворюється; пошук знаходить текст у чотирьох форматах; відновлюється scroll DOCX/PPTX та вибраний аркуш XLSX. Скриншоти docs/screenshots/office-*.png — тільки власні тестові fixtures.
- Android 11, SM-T720, Android System WebView 153.0.8010.36: 18 instrumented tests пройшли. Повний звіт збережено в office-android-tests.xml. Пакет тестування com.ccs.documentreader.officeverification; користувацький com.ccs.documentreader.debug не видалявся.
- Перший XLSX-тест перевіряв зображення до завершення асинхронного завантаження; очікування виправлено. Стару перевірку альфи EPUB прив’язано до завершення анімації; шаблонний тест із жорстким .debug вилучено.
- Після візуальної перевірки виправлено дефект рушія: одна задана висота рядка не повинна поширюватися на всі рядки; патч застосовано до JS і Worker, повторна браузерна перевірка пройшла.
- 7 unit tests пройшли; lint 0 errors / 37 warnings.
- Android 6 / старі WebView, великі реальні DOC/XLS, SmartArt, медіа й повна матриця верстки ще не перевірені. Це не підтвердження повної початкової специфікації або готовності до Play.

Повторний Android-тест XLSX після патча висот рядків має 1 тест / 0 failures / 0 errors (office-xlsx-lasttest.xml). Наприкінці цього запуску Gradle повідомив ENOSPC; це зафіксовано окремо від успішного результату інструментального тесту.

Фінальний звичайний debug APK (`com.ccs.documentreader.debug`) з Office-рушієм зібрано в окремому Gradle-кеші після пошкодження глобального кешу. Встановлено на SM-T720 через `adb install -r`: Success, без uninstall або clear. Перевірено наявність локальних Office assets і тотожність GPL-тексту; тестових документів та proprietary PPT WASM у APK немає.

Фінальна збірка `assembleDebug bundleRelease lintDebug` завершилася BUILD SUCCESSFUL (86 tasks). Release AAB перевірено: локальні Office assets та GPL включено, fixtures/PPT WASM відсутні; upload-підпис відсутній. Фінальний lint: 0 errors / 24 warnings.


## Office та бібліотека 1.1 — 01.10.2026

На SD-картці в books знайдено 29 PPTX і 9 PPT (також 112 PDF); DOC/XLS у цій папці немає. Для перевірки скопійовано лише 38 презентацій у тимчасовий ізольований пакет. Оригінали не змінено; приватні файли не входять до дистрибутива.

До останньої зміни ізоляції рушія повний Android-запуск мав 22 тести: 21 успішний, 1 невдалий (пакетна перевірка реальних презентацій зупинилася на дев’ятому документі через зависання native documentLoad). Окремо підтверджено справжні DOC/DOCS і XLS, створені з власних fixtures, та реальний старий PPT. Виправлено відсутню clrScheme після перетворення XLS. Проблемний дев’ятий PPTX відкрито у браузерному JS-читачі із сімома зображеннями; автоматичний перехід на native лише через SmartArt прибрано.

Після цього LibreOffice перенесено в окремий :office процес із лімітом 45/180 секунд та додано batch loading JNI adapter. Планшет відключився від USB: остання версія Service/JNI і повний прогін усіх 38 презентацій на пристрої не підтверджені. Новий LibraryUxTest скомпільовано раніше, але його виконання на пристрої ще не підтверджене. Попередні успішні тести не слід вважати підтвердженням останньої нативної зміни.

Перевірки стосуються відкриття, зображень і керування, а не піксельного порівняння з Microsoft Office. Файл 80 МБ присутній у матриці, але завершене відкриття цієї останньої версії на планшеті не підтверджене.

Фінальний assembleDebug/testDebugUnitTest/lintDebug після Service/JNI завершився успішно: 7 unit tests, 0 failures/errors; Lint 0 errors / 28 warnings. Chromium повторно підтвердив DOCX/PPTX/XLSX/RTF, керування та позицію. Перевірено 30 64-bit native libraries: кожен LOAD segment має alignment >=16 КБ (це не тест на реальному 16-КБ Android). Debug APK arm64 містить GPL та JNI adapter, без тестових fixtures.

Фінальний release AAB успішно запаковано після ENOSPC, використовуючи вже зібраний pre-bundle (повторний запуск пропускав завершені native merge/strip/pre-bundle tasks для економії диска). ZIP integrity пройшла; присутні всі чотири ABI та новий JNI adapter. AAB близько 296 МБ, upload-підпису немає.
