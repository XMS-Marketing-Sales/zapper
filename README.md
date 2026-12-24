# Zapper

A TV guide and channel launcher for Flemish television on Android TV and Google TV.

Zapper shows what is on now and next, and opens the official app (VRT MAX, VTM GO or Play) on the
live channel you pick. Regional channels and Trends Z have no TV app that opens live, so Zapper shows their own
public live page, with their own player and adverts. It does not extract, copy or relay any stream.

## Remote

| Key | Action |
| --- | --- |
| Up / down | Zap through the channels |
| OK | Open the channel in its official app |
| Right | Programme guide for today and tomorrow |
| Up from the first channel | Films and new series on all channels, today and tomorrow |
| Left | The other TV apps on the device |
| Arrows and OK on a website | Move the pointer and click |
| Hold OK | Choose which kind of link opens the app |
| Hold Back in another app | Return to Zapper (needs the separate app Zapper terug) |

## Install

Download `zapper.apk` from the [latest release](../../releases/latest) and sideload it. After that, Zapper installs new
versions itself.

Optional: `zapper-terug.apk` returns to Zapper when you hold Back in any app. It is an accessibility service, which
Google Play Protect blocks when it is downloaded on the TV, so it has to come from a computer. On a Mac, this
installs both apps and switches quick return on (in Dutch, asks for the TV's wireless debugging code):

```
bash -c "$(curl -fsSL https://raw.githubusercontent.com/XMS-Marketing-Sales/zapper/main/installeer.sh)"
```

## Structure

- `core`: channels, live links and guide parsing in plain Kotlin, with unit tests (`./gradlew :core:test`).
- `app`: the Android TV app in Jetpack Compose for TV.
- `back`: the optional app Zapper terug.

Guide data comes from [epgshare01](https://epgshare01.online/), with
[kijkluister-epg](https://github.com/firefly2008/kijkluister-epg) as a backup. It belongs to its
owners and is only downloaded by the app, not stored in this repository. Channel names belong to
their broadcasters; this project is not affiliated with them.

## Release

Every push to `main` builds and signs the APK and tries it on a TV emulator. To publish one of those
builds, run the Release workflow with its run id and a new version tag such as `v1.0`.
