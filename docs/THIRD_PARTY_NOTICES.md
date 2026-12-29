# Залежності та рішення щодо двигунів

| Компонент | Використання | Ліцензія / джерело |
| --- | --- | --- |
| AndroidX AppCompat, Activity, RecyclerView, ViewPager2, Lifecycle, Room, Core | Android UI, MVVM, persistence, URI handling | Apache-2.0, [AndroidX](https://developer.android.com/jetpack/androidx) |
| Material Components for Android | Material 3, Dynamic Colors, dialogs, cards, navigation | Apache-2.0, [репозиторій](https://github.com/material-components/material-components-android) |
| SnakeYAML 2.4 | YAML SafeConstructor, обмеження aliases/depth | Apache-2.0, [джерело](https://bitbucket.org/snakeyaml/snakeyaml) |
| Android PdfRenderer/WebView/XML/ZIP/JSON | Platform rendering та парсинг | Компоненти Android platform |
| JUnit/AndroidX Test/Espresso | Тести, не прикладна аналітика | [JUnit](https://junit.org/junit4/), [AndroidX Test](https://developer.android.com/training/testing) |

Перед релізом сформуйте остаточний перелік транзитивних залежностей і включіть потрібні тексти LICENSE/NOTICE до дистрибутива. Цей файл — інвентаризація прямих компонентів, а не завершений ліцензійний аудит.

Не підключено:

- **MuPDF**: офіційно AGPL або комерційна ліцензія; [джерело](https://mupdf.com/releases). Потрібно обрати модель ліцензування перед інтеграцією у ваш продукт.
- **Readium**: актуальний Android toolkit використовує Kotlin; реліз 3.4.0 підвищив minSdk до 24, що суперечить вимозі Android 6.0; [release notes](https://blog.readium.org/release-note-kotlin-toolkit-version-3-4-0/). Readium LCP не є інтеграцією Adobe DRM.
- **Apache POI**: читання/запис моделей Office не означає точне відтворення документа з усіма шрифтами, малюнками та версткою. Office-перегляд тепер використовує локальні відкриті JS-модулі File Viewer; подробиці в `OFFICE_ENGINE.md`.
- **Adobe Reader SDK / RMSDK**: ліцензований engine і fulfillment не замінюються open-source парсером EPUB. Поточна реалізація показує попередження.

За прямою вказівкою власника власний код проєкту ліцензовано GPL-3.0-only. Повний текст — `LICENSE`, межі — `COPYING.md`. Сторонні ліцензії не змінено. Office notices постачаються в `app/src/main/assets/office/THIRD_PARTY_NOTICES.txt`; закритий модуль PPT виключено.

LibreOfficeKit headers in app/src/main/cpp/LibreOfficeKit are unmodified from libreoffice-26.2.6.3 and retain MPL-2.0. office_options.c and NativeOfficeOptions.java are original GPL-3.0-only code. The Context adaptation to the upstream JNI initializer is supplied in the source archive.
