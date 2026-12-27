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
| Study apps | Any app you mark as a study app counts every minute in front. Installed education apps (Physics Wallah, Unacademy, BYJU'S, Vedantu, Testbook, Adda247, Khan Academy, Duolingo, Anki, Coursera, Udemy and many more, plus anything whose name looks educational) are suggested with one tap. |
| PDFs and book readers | Time in a PDF reader counts. With advanced mode the open file name and visible text are classified too, so a study PDF counts and a menu PDF does not. |
| Web study | With advanced mode, browser page titles are classified. |

## How a title is classified

Every item gets a **study meter** from 0 (not study) to 100 (study):

1. **Your corrections and answers** always win.
2. **Weighted keywords**: built-in lists (oneshot, lecture, NCERT, JEE, NEET, Physics Wallah, Unacademy...), packs for the subjects you pick in onboarding, and your own words.
3. **On-device Naive Bayes** that learns from your corrections.
4. **Web check** (free Wikipedia look-up of the channel) when the meter is undecided.
5. **Optional AI**, any provider (Anthropic format or any OpenAI-compatible API such as OpenAI, OpenRouter, Groq, DeepSeek, Gemini, Z.ai, Kilo). Replies must follow a strict JSON schema and are verified; bad replies are discarded. Settings let you use AI never, rarely, balanced, often or always.

If the verdict is still unsure (the AI is also unsure, or AI is off), **the app asks you**: a notification with Study / Not study buttons and a card on Home. Your answer is remembered and fixes the minutes already booked.

PDFs are read with on-device OCR (English and Hindi, scanned or digital) from a folder you pick, and matched by title when you open them.

## Insights

The Insights tab shows, for today, 7 days or 30 days: total study time, breaks, longest and average focus stretch, your best hour and part of the day, how you study (YouTube / PDFs / apps / web), the subject you most likely study, and your top channels. A break is a pause of 1 minute before studying in the same way again, or 2 minutes when switching between ways of studying. All graphs print their exact numbers.

## Modes

- **Basic** (default): usage access + notification access. No Accessibility Service. PDF readers cannot be verified, so a setting decides whether their time counts.
- **Advanced**: also enable the Accessibility Service to verify PDFs and web pages. Visible text is normally held in memory for seconds. When you rewind a study video, ask for help or stay long on a page, the screen is read and that text is saved on the phone; it is sent to your AI provider only if you set one up. Note that Google Play restricts apps using the Accessibility API, so keep this for sideloaded builds.

## Permissions

Usage access, Notification access (to read media sessions), and optionally Accessibility and "Battery: unrestricted" so Android does not stop the tracker. A foreground service keeps tracking in the background.

## Streaks and goal
The streak goes by calendar days, and study time resets at midnight:

- Reach your daily goal **any time before midnight**: the streak grows by a day.
- **Miss one day**: reaching the goal the next day **saves** the streak but adds nothing.
- **Miss two days in a row**: the streak starts again.

**Pause everything** (Settings) stops tracking, screen reading, overlays and limits for up to 2 hours, then resumes by itself. Pausing quits a running focus session.

## Dashboard, themes and reminders

- **Dashboard:** today's minutes and the focus button are largest, then streak and revision, the week, and small totals.
- **Appearance:** light, dark or follow the phone, in five colours. Settings are grouped.
- **Frosted glass** look throughout.
- **3D study island:** every chapter raises a patch of land; unrevised ones slowly sink. Models by Kay Lousberg (KayKit, CC0).
- **Hard-part map:** parts of lectures you rewind are read from the screen and summarised.
- **Stuck button:** appears briefly when you pause a lecture or linger on a page, and works out the doubt.
- **Ghost race** against your best same weekday, and **XP bets** on your own promises.
- **Activity filters:** all, study or not study, plus keyword search.
- **Chapter matching:** Match with AI reports progress and errors; anything left over can be filed by hand in Insights.
- **Evening reminder** when the goal is not met, and **revision reminders** 1, 7 and 30 days after you study a chapter.
- **Home screen widget** with today's minutes and streak.
- **Weekly backup** to a folder you choose.
- **Quiz after focus sessions** (experimental, needs an AI key).

## Ultra focus

A focus session with the front camera open from start to end. Sit on a chair with the phone in front of you, face well lit.

- **On screen:** study with YouTube or PDFs as usual (needs Advanced mode and Accessibility).
- **Paper books:** the phone stays on StudyStreak and your book stays on the desk. The app learns where your head points while you read and counts that time. It cannot see the book itself.
- Looking away for 10 seconds brings a voice and on-screen reminder with **Okay** or **Note my thought** (notes are listed in Insights). After 4 unanswered reminders the session ends and costs XP.
- No face for 10 seconds asks **Are you there?** Yes waits until the camera can see you; No ends the session and costs XP.
- Finishing pays 3x the focus bonus (1.5 XP per planned study minute, on top of study XP).
- Ending this way costs at least 20 XP. Frames are checked on the phone and never saved.

Chapter matching uses the NCERT books current in 2026-27 (new books for classes 6 to 9).

## XP and focus sessions
1 XP per study minute, 2 after the day's goal. Past the free entertainment limit, a minute costs 2 XP.
Focus sessions plan study and break blocks, and while studying only study apps, YouTube and PDF readers open
(calls, alarms, keyboards and Settings always work). Quitting early waits 60 seconds and costs XP.

## Distraction guard (advanced mode)

Give non-study YouTube and websites/Google a daily budget. When it is used up only study content works; Shorts can be blocked completely. A countdown pill shows on screen.

## Known limits

- Minute-level tracking samples every 15 seconds.
- Basic mode cannot see which PDF is open.
- Aggressive battery managers (some Xiaomi, Oppo, Vivo phones) may still need "Autostart" and "No restrictions" enabled in system settings.
- Built without a local compiler. If the first CI run reports a compile error, open the Actions log and fix the line it names.

## Stack

Kotlin, Jetpack Compose (Material 3), plain SQLite, no third-party libraries.
