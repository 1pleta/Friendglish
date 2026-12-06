<p align="center">
  <img src="assets/banner.png" alt="Friendglish" width="100%">
</p>

**English** · [Русский](README_RU.md)

# Friendglish

[![Download Windows](https://img.shields.io/badge/Download-Windows-0078D4?style=for-the-badge&logo=windows)](https://github.com/1pleta/Friendglish/releases/latest/download/Friendglish-win-x64.zip)
[![Download Android](https://img.shields.io/badge/Download-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/1pleta/Friendglish/releases/latest/download/Friendglish-android.apk)


**Your little English friend.** An offline Windows and Android app by **Pleta**, originally made for a small group of friends.

<!-- Banner slot: ![Friendglish](docs/media/banner.png) -->

Read a story a few sentences at a time. Write what you think the passage means in Russian, sketch the scene if you like, then reveal the reference translation below your work. Your illustrated notebook grows in story order.

## A lesson at your own pace

- **Read and translate.** The first story unfolds across 102 sentences. Turn on the magnifier and click a word for its local dictionary entry. Each passage allows two distinct word hints. Reopening either hint is free.
- **Draw and remember.** Use seven pen colours, three brush sizes and an eraser. Friendglish saves your draft and keeps completed translations, sketches and saved words in Notebook.
- **See your progress.** Home shows reading activity, notebook counts and short messages based on your progress.
- **Choose your setting.** Cozy brings a cloud and soft colours, Garage has a car and pit stops, and Terminal uses a green console palette. Your place in the story carries across themes.
- **Practise in the background.** Reminders count active PC time. Start a lesson, postpone it or skip it. Full-screen quiet mode is available.

Everything runs locally, without AI, accounts or subscriptions. The interface and reference translations are primarily in Russian.

<!-- Screenshot slots: add the images, then uncomment these lines.
![Learn](docs/media/learn.png)
![Notebook](docs/media/notebook.png)
-->

## Run on Windows x64

1. Download **Friendglish-win-x64.zip** from [Releases](https://github.com/1pleta/Friendglish/releases).
2. Extract the **entire archive** into a folder you intend to keep. The Windows Desktop runtime is included.
3. Open **Friendglish.exe** and choose **Learn**. **Показать перевод** saves the passage and reveals the reference translation.

Closing the window leaves Friendglish in the system tray. To quit, right-click its icon and select **Полностью выйти**. For an update, quit the previous version, unpack the new release into its own folder and launch it. Your profile stays in `%LOCALAPPDATA%\Friendglish\`.

## Build from source

On Windows x64, install **PowerShell 7** and the **.NET 10 SDK** with the Windows Desktop and win-x64 runtime packs. From the repository root run:

```powershell
pwsh -NoProfile -File .\build.ps1
```

The executable and its runtime are in `dist/Friendglish-v0.2.2-win-x64/`. The script also creates the portable ZIP alongside that folder.

[Release notes](RELEASE_NOTES.md) · [Changelog](CHANGELOG.md) · [MIT license for the application code](LICENSE) · [Content and runtime credits](THIRD_PARTY_NOTICES.md)

## Compose Edition development
Windows x64 sources are in compose/. Build with JDK 17 and build-compose.ps1. The first build downloads Gradle dependencies. See ROADMAP.md for pending verification.
