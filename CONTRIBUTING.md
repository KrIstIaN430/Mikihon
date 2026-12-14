Looking to report an issue/bug or make a feature request? Please refer to the [README file](/README.md#issues-feature-requests-and-contributing).

---

Thanks for your interest in contributing to Mikihon!


# Code contributions

Pull requests are welcome!

If you're interested in taking on [an open issue](https://github.com/KrIstIaN430/Mikihon/issues), please comment on it so others are aware.
You do not need to ask for permission nor an assignment.

## Prerequisites

Before you start, please note that the ability to use following technologies is **required** and that existing contributors will not actively teach them to you.

- Basic [Android development](https://developer.android.com/)
- [Kotlin](https://kotlinlang.org/)

### Tools

- [Android Studio](https://developer.android.com/studio)
- Emulator or phone with developer options enabled to test changes.

## Getting help

- Join [the Discord server](https://discord.gg/mihon) for online help and to ask questions while developing.

# Translations

Translations are done externally via Weblate. See [our website](https://mihon.app/docs/contribute#translation) for more details.


# Forks

Forks are allowed so long as they abide by [the project's LICENSE](/LICENSE).

When creating a fork, remember to:

- To avoid confusion with the main app:
    - Change the app name
    - Change the app icon
    - Change or disable the [app update checker](/app/src/main/java/eu/kanade/tachiyomi/data/updater/AppUpdateChecker.kt)
- To avoid installation conflicts:
    - Change the `applicationId` in [`build.gradle.kts`](/app/build.gradle.kts)



# Mikihon Information
### Supporting Cloud Sync – Google Drive Implementation
#### 1. Create a Google Cloud Project

1. Go to [Google Cloud Console](https://console.cloud.google.com/).
2. Sign in with your Google account.
3. Open the project selector at the top.
4. Click **New Project**.
5. Enter a project name (e.g., `Android Cloud Sync`).
6. Click **Create**.
7. Select your newly created project.

#### 2. Enable Google Drive API

1. Open the [Google Drive API Library](https://console.cloud.google.com/apis/library/drive.googleapis.com).
2. Make sure your newly created project is selected.
3. Click **Enable**.

#### 3. Configure Google Auth Platform

1. Open [Google Auth Platform](https://console.cloud.google.com/auth/overview).
2. Click **Get Started** if prompted.
3. Configure the following information:
   - **App name:** Mikihon Cloud Sync
   - **User support email:** Your Google account email
   - **Audience:** External
   - **Contact information:** Your email address
4. Accept the applicable terms.
5. Save your configuration.

#### 4. Configure OAuth Scopes

1. Open **Data Access** in Google Auth Platform.
2. Click **Add or Remove Scopes**.
3. Add the following scopes:

   **Google Drive App Data**
   ```text
   https://www.googleapis.com/auth/drive.appdata
   ```

   **Google Drive File Access**
   ```text
   https://www.googleapis.com/auth/drive.file
   ```

4. Click **Update**.
5. Save your changes.

#### 5. Configure OAuth Audience

1. Open **Audience** in Google Auth Platform.
2. Select **External**.
3. Keep the application in **Testing** mode for personal use.
4. Add your Google account under **Test users**.
5. Save your changes.

**Note:** You do not need to publish the application if you only intend to use it with your own Google account. For public distribution, configure production access and check Google's verification requirements.

#### 6. Create Android OAuth Credentials

1. Open **Clients** in Google Auth Platform.
2. Click **Create Client**.
3. Select **Android** as the application type.
4. Enter a client name (e.g., `Android Cloud Sync`).
5. Enter the following package name:

   ```text
   eu.kanade.google.oauth
   ```

6. Obtain your APK's SHA-1 certificate fingerprint.

   Run the following command:

   ```bash
   keytool -printcert -jarfile app-standard-universal-release.apk
   ```

7. Copy the SHA-1 fingerprint displayed by the command.
8. Paste it into the SHA-1 certificate fingerprint field.
9. Click **Create**.

**Important:** Make sure you use the certificate that signs the APK users will install. Debug and release builds may have different SHA-1 fingerprints.

#### 7. Configure Custom URL Scheme

This step depends on the application's OAuth implementation.

1. Open the Android OAuth client you created.
2. Expand **Advanced Settings**, if available.
3. Check whether the application requires a custom URI redirect.
4. Enable **Custom URL scheme** only if required by the existing OAuth implementation.
5. Save your changes.

**Note:** Google disables custom URL schemes by default due to security concerns. Do not enable this option if the application uses a different redirect mechanism.

#### 8. Download and Install the Credentials File

1. Open **Clients** in Google Auth Platform.
2. Open the Android OAuth client you created.
3. Download the JSON file if the console provides that option.
4. Rename the file to:

   ```text
   client_secrets.json
   ```

5. Place the file in your application's source directory:

   ```text
   app/src/main/assets/client_secrets.json
   ```

6. Rebuild the application.
7. Install the rebuilt APK.
8. Test Google Drive authentication and cloud synchronization.
---


## Code markers

Mikihon is a fork of [TachiyomiSY](https://github.com/jobobby04/tachiyomiSY), which is a fork of [Mihon](https://github.com/mihonapp/mihon). Mihon commits are brought in by **cherry-picking**. Code that is not in upstream Mihon has to be wrapped so those cherry-picks do not drop it. This applies to code outside of imports.

Commits made on this fork use a **Mikihon** marker. Do not mark that new code with TachiyomiSY's `SY` marker.

Code that already uses `SY` came in with TachiyomiSY. Leave those markers as they are. Do not rename them, and do not rewrite historical TachiyomiSY commit messages.

### Block markers (entire lines are not in Mihon)

```kotlin
// Mikihon -->
val historyUpdates = mutableListOf<HistoryUpdate>()
// Mikihon <--
```

### Inline markers (part of a line is not in Mihon)

```kotlin
private val /* Mikihon --> */ newName /* Mikihon <-- */: Test
restoreRepository.restoreManga(entries, /* Mikihon --> */ isSync /* Mikihon <-- */) { ... }
```

### Rules

- **Be as narrow as possible.** Mark only the token, parameter, or statement that is not in Mihon — not the surrounding Mihon code. If only one argument in a call is Mikihon's, mark that argument, not the whole call.
- **Indentation.** Block markers must be indented to match the code they surround — not left-aligned to column zero.
- **Language-aware comments.** Use the comment syntax of the language: `//` for Kotlin, `/* */` for inline Kotlin, `--` for SQL, `#` for shell/Python, `<!-- -->` for XML/HTML.

### Files with no Mihon counterpart

A whole file added on this fork does **not** use inline markers. Place a file marker directly below the imports (after the last `import`, or after `package` if there are no imports), separated by a blank line:

```kotlin
import foo.bar

/**
 * Mikihon-specific file
 */
class Baz { ... }
```

A file that already says `SY-specific file` came from TachiyomiSY. Leave that comment.

**Existing KDoc.** If the first declaration already has a KDoc, merge the marker into it as the first content line. Two adjacent KDoc blocks trigger a ktlint `dangling toplevel KDoc` error:

```kotlin
/**
 * Mikihon-specific file
 * Existing description of the class.
 */
class Baz { ... }
```
