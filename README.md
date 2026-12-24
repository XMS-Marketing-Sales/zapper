# Zapper

A TV guide and channel launcher for Flemish television on Android TV and Google TV.

Zapper shows what is on now and next, and opens the official app (VRT MAX, VTM GO, Play or Focus WTV +) on the
live channel you pick. It does not play, copy or relay any stream itself.

## Remote

| Key | Action |
| --- | --- |
| Up / down | Zap through the channels |
| OK | Open the channel in its official app |
| Right | Programme guide for today and tomorrow |
| Hold OK | Choose which kind of link opens the app, set up quick return |
| Hold Back in another app | Return to Zapper (optional, needs the accessibility switch) |

## Install

Download `zapper.apk` from the [latest release](../../releases/latest) and sideload it.

## Structure

- `core`: channels, live links and guide parsing in plain Kotlin, with unit tests (`./gradlew :core:test`).
- `app`: the Android TV app in Jetpack Compose for TV.

Guide data comes from [epgshare01](https://epgshare01.online/), with
[kijkluister-epg](https://github.com/firefly2008/kijkluister-epg) as a backup. It belongs to its
owners and is only downloaded by the app, not stored in this repository. Channel names belong to
their broadcasters; this project is not affiliated with them.

## Release

Every push to `main` builds and signs the APK and tries it on a TV emulator. To publish one of those
builds, run the Release workflow with its run id and a new version tag such as `v1.0`.
