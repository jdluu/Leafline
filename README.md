# Leafline

[![CI](https://img.shields.io/github/actions/workflow/status/jdluu/Leafline/ci.yml?style=for-the-badge&label=CI&logo=githubactions)](https://github.com/jdluu/Leafline/actions/workflows/ci.yml)
![Android](https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)

An EPUB reader for Android that works offline, with no account and no analytics
or telemetry. Your books, notes, and reading history are stored on your phone, and
Leafline only connects to catalogs and sync services you set up yourself.

<img src="screenshots/library.png" alt="Leafline library: a Continue reading row with progress bars above a grid of four book covers, two marked Reading" width="300" /> <img src="screenshots/reader.png" alt="Leafline reader showing the Chapter 2 heading above justified serif prose, with progress in the footer" width="300" />

## Features

### Reading

- EPUB 2 and 3, as pages or as a continuous scroll, with right-to-left and vertical Japanese text.
- Type size, line height, margins, columns, and hyphenation. OpenDyslexic, Accessible DfA, and iA Writer Duospace are available, or you can import a font file.
- Light, Sepia, Dark, and E-Ink pages, or Auto to follow the app's theme.
- Read full screen, without the status and navigation bars, if you turn it on.
- Turn pages with edge taps, volume keys, a keyboard, or a gamepad. You choose what each tap zone does.
- Footnotes open in a preview. After you follow a link, a Return button takes you back.
- Read aloud through your phone's text-to-speech engine, with sentence skipping, lock-screen controls, and a sleep timer.

### Notes and search

- Bookmarks, plus highlights in five colors with notes. Filter highlights by color.
- Search the whole book or the current chapter, with case-sensitive, whole-word, and regular expression options.
- Look up a word in a dictionary app you have installed. If there isn't one, Leafline can open a web search.
- Export notes as Markdown, an Obsidian vault, Readwise CSV, Anki TSV, JSON, or plain text.

### Library

- Import EPUBs one at a time, several at once, or by granting a folder. Subfolders are included, and you can rescan a folder later.
- Organize with collections, tags, ratings, reading status, and series. Batch actions work on several books at once.
- Importing the same book again updates the existing entry.
- Reading time for the last seven days, daily and books-finished goals, and an estimate of the time left in a book.
- Back up notes, positions, ratings, collections, and settings to a JSON file. The file doesn't contain the books, so import those before you restore. Passwords and tokens are never in it, and a catalog with a key in its address is left out.

### Catalogs and sync

All of this is off until you set it up.

- Browse and download from OPDS 1.x and 2.0 catalogs that you add, such as Calibre-Web or Kavita. None are built in.
- Send reading progress to Hardcover, using sign-in or an API token. Books are matched by ISBN. Once connected, it sends every matched book unless you choose "Ask each book".
- Sync your position with KOReader and other Leafline installs through a KOReader sync server. KOReader opens at the start of the chapter, and Leafline goes by percentage.

## Known problems

- 0.6.0 and newer don't sync positions with Leafline 0.5.3 or older. Update every device.
- In a book with a page outside the main reading order, such as some covers, KOReader can open a chapter or more too early.
- When two chapters start on the same page, Leafline counts that page as the later one, so Next chapter can skip a very short chapter and Previous chapter can stay on the same page.

Backup files made with 0.5.2 or earlier can contain a catalog's key or login if it was part of the catalog's address. If you shared one, change that key or login.

## Install

Requires **Android 8.0 (API 26) or newer**.

[![Get it on Obtainium](https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2Fjdluu%2FLeafline)

Install with [Obtainium](https://github.com/ImranR98/Obtainium) to get updates, or download an APK from [Releases](https://github.com/jdluu/Leafline/releases).

Leafline is still before 1.0. Updates migrate your existing library, but a future one could require a reinstall, so keep a backup and your original EPUB files.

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
