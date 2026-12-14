[![stable release](https://img.shields.io/github/release/KrIstIaN430/Mikihon.svg?maxAge=3600&label=download)](https://github.com/KrIstIaN430/Mikihon/releases/latest)

# <img src="./.github/readme-images/app-icon.png" width="64" alt=""> Mikihon

Mikihon is a free and open source manga reader for Android 8.0 and above.

It is [Kristian](https://github.com/KrIstIaN430)'s fork of [TachiyomiSY](https://github.com/jobobby04/tachiyomiSY). This tree is TachiyomiSY commit [`a20b9e833b63896f7e471268f8f6717fa7707e08`](https://github.com/jobobby04/tachiyomiSY/commit/a20b9e833b63896f7e471268f8f6717fa7707e08), plus Mikihon's own changes. TachiyomiSY is a fork of [Mihon](https://github.com/mihonapp/mihon). Mihon commits are brought in by cherry-picking onto `master`, not by merging.

Most of the app still works as Mihon does. Upstream documentation is on [mihon.app](https://mihon.app/).

## In this fork

* **Hidden library.** Keep chosen series out of your library, behind a 6-digit PIN, your fingerprint or your face. It locks again when you leave the app.
* **Downloads in the scan you prefer.** When a chapter has several scans, drag them into your order of preference. Next 1 through Unread then download one scan per chapter, use the next scan down when yours is missing, and skip chapters you already have.
* **Merged series that fill their gaps.** A merged series updates from the source you put first. A chapter missing there comes from the next source, and each chapter shows which source it came from.
* **Reading that stays on your scan.** With Skip duplicate chapters on, the reader can keep to the scan you were reading or move to one you've downloaded.
* **A status that sticks.** Set an entry's status yourself, and source updates won't change it.
* **More frequent library updates.** Check for new chapters every 3 or 6 hours.
* **FlareSolverr.** Get past Cloudflare challenges through a FlareSolverr server you run.

## Known limitations

* **MangaDex login is turned off.** MangaDex only lets an app log users in once MangaDex has registered it, and it does not take new registrations yet. You can still browse and read MangaDex without an account. Follows sync and other account features come back once Mikihon is registered.

## Download

Get the app from the [releases page](https://github.com/KrIstIaN430/Mikihon/releases). The installed package id is `eu.kanade.mikihon`.

## Setup

* Android Studio, JDK 17, and a device or emulator on Android 8.0 (API 26) or newer
* A debug build does not need `app/google-services.json` or `app/src/main/assets/client_secrets.json`:

  ```bash
  ./gradlew assembleDebug
  ```

* `assembleRelease` applies Google Services and Crashlytics and fails without `app/google-services.json`. That file is gitignored. `client_secrets.json` is also gitignored; Google Drive sync needs it. See [CONTRIBUTING.md](./CONTRIBUTING.md) for the Drive setup. Signed releases are built in CI from the `release` branch.
* Before committing, run `./gradlew spotlessCheck`. CI runs `./gradlew spotlessCheck assembleDebug`.
* Strings are still translated with the TachiyomiSY project on [Weblate](https://hosted.weblate.org/projects/mihon/tachiyomisy/). Do not edit translated locale files by hand.

## Issues and contributing

Before opening an issue, check the [Mihon FAQ](https://mihon.app/docs/faq/general), the [changelog](https://github.com/KrIstIaN430/Mikihon/releases), and the [open issues](https://github.com/KrIstIaN430/Mikihon/issues).

Use the [issue forms](https://github.com/KrIstIaN430/Mikihon/issues/new/choose). Include the version from More → About, steps to reproduce, and a screenshot when it helps. Requests for new sources are not accepted.

See [CONTRIBUTING.md](./CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](./CODE_OF_CONDUCT.md).
