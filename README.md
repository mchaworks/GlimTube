# GlimTube

A YouTube and YouTube Music client for Android, forked from [Flow](https://github.com/Flow-Tube/Flow) by A-EDev, with the Glim look from Glimfiles: soft iOS greys, inset cards, Google Sans Rounded.

## What changed from Flow

- New name, icon, splash and `applicationId` (`dev.glimtube`).
- New default theme **Glim** (follows the device's light/dark setting). All of Flow's other themes are still there.
- Font is Google Sans Rounded (SIL OFL, see `licenses/`).
- The in-app updater is off, because it still points at Flow's releases.

Everything else (playback, SponsorBlock, DeArrow, downloads, FlowNeuro on-device recommendations) is Flow's work.

## Build

Push to GitHub and run the Actions workflow, or `./gradlew assembleGithubRelease` with JDK 17+.

## License and credits

GlimTube is free software under the **GNU GPL v3** (see `License`), same as Flow.
Copyright © 2025-2026 A-EDev for the Flow code. Glim theme and branding by the GlimTube author.
Flow stands on NewPipeExtractor, PipePipe, Metrolist, LibreTube, ExoPlayer and Jetpack Compose; see the Flow README for the full list.

GlimTube is not affiliated with YouTube or Google. Using extractor-based clients may go against YouTube's Terms of Service; use at your own risk.
