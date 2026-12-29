# Leafline

[![CI](https://img.shields.io/github/actions/workflow/status/jdluu/Leafline/ci.yml?style=for-the-badge&label=CI&logo=githubactions)](https://github.com/jdluu/Leafline/actions/workflows/ci.yml)
![Android](https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)

An EPUB reader for Android built for long, comfortable reading. It works offline and
needs no account. Your books, highlights, and reading history stay on your phone, with
no analytics or telemetry, and Leafline only goes online for catalogs and sync servers
you add yourself.

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_library.png" alt="Leafline library: a Continue reading row of three classics with progress bars above a grid of painted book covers" width="160" /> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_reader.png" alt="Pride and Prejudice open at Chapter I, with the first sentence highlighted in yellow" width="160" /> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_sepia.png" alt="Frankenstein, Chapter V, in the Sepia theme" width="160" /> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_dark.png" alt="The Great Gatsby in the Dark theme with the reader toolbar, Read aloud button, and progress slider showing" width="160" /> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5_settings.png" alt="Reader settings sheet with theme, brightness, preset, font, and text size options" width="160" /> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6_catalog.png" alt="A catalog's first page: a search field, a row of recently added covers, and shelves to browse" width="160" />

## Features

### Reading

- EPUB 2 and 3 as pages or a continuous scroll, including right-to-left and vertical Japanese text. Fixed-layout books, such as comics, keep the publisher's pages.
- Type size, line height, margins, columns, and hyphenation, for every book or just one. OpenDyslexic, Accessible DfA, and iA Writer Duospace are built in, or import your own font.
- Light, Sepia, Dark, E-Ink, or Auto themes, and an optional full-screen mode.
- Turn pages with taps, volume keys, a keyboard, or a gamepad, and choose what each tap zone does.
- Footnote previews, and a Return button after you follow a link.
- Read aloud with your phone's text-to-speech, with lock-screen controls and a sleep timer.
- Designed for screen readers and large system font sizes.

### Notes and search

- Bookmarks, and highlights in five colors with notes.
- Search the book or the current chapter, with match-case and whole-word options. A search lists up to 500 matches.
- Look up words in a dictionary app or on the web.
- Export notes as Markdown, Readwise CSV, or JSON.

### Library

- Import files one at a time, several at once, or a whole folder, which you can rescan later. Opening or sharing an EPUB from another app adds it and opens it.
- Collections, ratings, reading status, series, and batch actions.
- Export your reading list, with ratings, shelves, and dates, as a CSV to import into Goodreads or StoryGraph.
- Search by title, author, or series, ignoring case and accents.
- Long-press the app icon to continue the book you read last, and reading stats with an estimate of the time left in a book.
- Back up notes, positions, ratings, collections, and settings to a JSON file. Books, passwords, and tokens aren't included, and Android's own backup doesn't copy Leafline.
- Books with DRM, such as Adobe-protected store purchases, can't be opened.

### Catalogs and sync

All of these are off until you set them up.

- Browse and download from OPDS 1.x and 2.0 catalogs you add, such as Calibre-Web, Kavita, or Grimmory. Sort a shelf by title, author, or series, narrow it to one author or series, and load the whole shelf at once.
- Pick several books, or everything on the shelf that you don't have yet, and download them together, on Wi-Fi only if you like.
- Downloads run in a queue, three at a time. They carry on with the screen off or the app closed, wait out a lost connection, and pick up a partly downloaded book where it stopped if the server allows it. Leafline asks to show notifications only when you first download several books, and downloads work without them.
- Sign in to Hardcover to send reading progress, matched by ISBN. Any book can be kept out from its details.
- Sync your position with KOReader and other Leafline installs through a KOReader sync server.

## Install

Requires **Android 8.0 (API 26) or newer**.

[![Get it on Obtainium](https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2Fjdluu%2FLeafline)

Install with [Obtainium](https://github.com/ImranR98/Obtainium) to get updates (turn on "Include prereleases" until 1.0), or download an APK from [Releases](https://github.com/jdluu/Leafline/releases).

Updates migrate your library, but before 1.0 one could require a reinstall, so keep a backup and your original EPUB files.

## Build

Requires JDK 17 and the Android SDK.

```bash
./gradlew assembleDebug        # debug APK
./gradlew testDebugUnitTest    # unit tests
./gradlew lintDebug            # lint
```

See [AGENTS.md](AGENTS.md) for repository conventions and CI checks.

## License

[MIT](LICENSE)
