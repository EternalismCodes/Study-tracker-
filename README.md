# StudyStreak

Android study tracker with a bright, playful UI. It works out whether you are actually studying, even while the app is closed or in the background, and turns your minutes into streaks, XP and levels.

## Get the APK

Every push to `main` builds an APK with GitHub Actions:

- **Releases** page: download `StudyStreak-debug.apk` and install it (allow "install unknown apps").
- Or open the **Actions** tab, pick the latest run and download the `StudyStreak-debug-apk` artifact.

You can also open the folder in Android Studio and press Run.

## What it tracks

| Source | How it is detected |
|---|---|
| YouTube (also ReVanced, NewPipe) | Title and channel come from the media session, so it works with the screen off or the app in the background. The title is classified as study or not. |
| Study apps | Any app you mark as a study app counts every minute in front. Installed apps like Duolingo, Anki, Khan Academy, Physics Wallah, Unacademy and Coursera are suggested with one tap. |
| PDFs and book readers | Time in a PDF reader counts. With advanced mode the open file name and visible text are classified too, so a study PDF counts and a menu PDF does not. |
| Web study | With advanced mode, browser page titles are classified. |

## How a title is classified

1. **Your corrections** (tap an entry in Activity to fix it; the app remembers).
2. **Weighted keywords** (oneshot, lecture, NCERT, JEE, NEET, chapter, revision... versus vlog, gameplay, prank, trailer... plus your own words, Hindi included).
3. **On-device Naive Bayes** that learns from your corrections, for example channel names.
4. **Optional cloud AI** (your own Anthropic API key) only for titles the first three could not decide.

If nothing can decide, the title is "unsure" and counts as study or not according to a setting.

## Modes

- **Basic** (default): usage access + notification access. No Accessibility Service. PDF readers cannot be verified, so a setting decides whether their time counts.
- **Advanced**: also enable the Accessibility Service to verify PDFs and web pages. Visible text is held in memory for seconds, never saved. Note that Google Play restricts apps using the Accessibility API, so keep this for sideloaded builds.

## Permissions

Usage access, Notification access (to read media sessions), and optionally Accessibility and "Battery: unrestricted" so Android does not stop the tracker. A foreground service keeps tracking in the background.

## Streaks

Reach your daily goal (default 60 minutes, configurable) to keep your streak. Today only counts once the goal is met; until then the streak runs from yesterday. One study minute is one XP; every 300 XP is a new level.

## Known limits

- Minute-level tracking samples every 15 seconds.
- Basic mode cannot see which PDF is open.
- Aggressive battery managers (some Xiaomi, Oppo, Vivo phones) may still need "Autostart" and "No restrictions" enabled in system settings.
- Built without a local compiler. If the first CI run reports a compile error, open the Actions log and fix the line it names.

## Stack

Kotlin, Jetpack Compose (Material 3), plain SQLite, no third-party libraries.
