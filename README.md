# ColorIsland

*[Tiếng Việt](README.vi.md)*

**The edition without root, for Android 11 and later.** An island around the front camera that looks and moves like the one
of ColorOS, for the notifications of every app. It connects once to the wireless debugging of its own phone, the way Shizuku
does it but without Shizuku, and grants itself what it needs. For ColorOS 14 and 15 with root there is the
[`main` branch](https://github.com/victhorcaius/ColorIsland/tree/main), which can do more.

> **This is a fork of [Smart Island](https://github.com/agupta07505/SmartIsland) by Animesh Gupta, reworked by vibe
> coding.** The changes were written with an AI assistant, directed and tried out on one phone by me. It is a hobby project
> without any warranty and has nothing to do with OPPO or with the author of Smart Island. Please do not report problems of
> this fork to him.

![The island: capsule, open card, several cards](docs/island.webp)

<sub>Drawn by the app itself on a sample wallpaper.</sub>

## What it does

- Capsule at the camera for messages, music from any app, calls, timers, recordings, navigation, downloads, charging and
  more. Tap it and it opens into a glass card with the buttons of the app
- Music has the middle, whatever matters less stands beside it as a round bubble on either side that comes loose like a drop.
  Which things come first, and whether there are two bubbles, one or none, is up to you
- Tap a bubble and it changes places with the middle; whoever you bring there yourself stays
- Swipe left or right for the next one and back again for the one before, through all of them: the bubbles show who comes
  next on either side. Past the last one the island goes completely behind the camera, so nothing burns in
- An open island lists the others below the first card, as many as the screen holds; a line below says how many more there
  are and leads to them
- A shelf on the island: drag pictures, stickers, videos, text, links or files from any app that lets go of them onto the island
  and they wait there, five at a time. Tap one to copy it, hold it to drag it out into another app. Where nothing can be dragged,
  the share button has *Island shelf*
- New messages open by themselves (can be switched off). When one app sends several in a row, the card is smaller from the
  second one on; while Do Not Disturb is on they stay small, or the island goes altogether
- Hides the notification icons of the status bar, the clock or the battery when it reaches them, and keeps the phone's own
  pop-ups away
- With the phone on its side it comes and goes with the status bar. Put away it is a small round picture in the middle of the bar
- A ray of light runs once around the lens when an app opens the front camera
- Not on the always-on display, and away while a video or a game fills the screen
- The words of a song in a drop of glass below the island for as long as it plays, lit up word by word like karaoke, in the
  colours of the cover; one line, or with the next one. Three dots fill up while nobody sings. Works with any player,
  YouTube too, for songs whose lyrics are found. Lyrics made for another cut of the song are moved to where they belong; when
  they are still off, the button next to them on the open card lets you show where a line begins
- Hides by itself after a time you choose, or never. With never it can also be there without any notification, as a plain black bar
  around the camera that is swiped away like everything else
- Glass, glow and blur can be switched off: the island is then plain black and easier on slower phones
- At the camera it has the same size whatever is in it; you set width and height each for itself
- A small phone in the app, made after your own, with the real island on it: tap it, swipe it, turn it, drag the island about
  and send it all kinds of things. It shows each setting as you change it, and nothing reaches the real island before you
  press *Apply*
- A player that gives its cover only as an address, as SoundCloud does, has the picture fetched from SoundCloud's own image
  servers over HTTPS, and from nowhere else. Covers are kept for a short while so the same song does not download twice
- English and Vietnamese

## What you need

- Android 11 or later. No root, no computer, no other app
- Wi-Fi for the moment of pairing, any network will do

| Compared with the edition for root | |
|---|---|
| Icons behind the island | go as whole groups, not one by one |
| Pop-ups of the phone | go for all apps, or for none |
| Animation for face and fingerprint unlock | not possible without root |
| The island of ColorOS | can be switched off in the app, made for ColorOS 15, tried nowhere else |
| Islands of other makers | stay; switch them off in the settings of the phone if that is possible |

Made for a phone with a camera hole near the middle. Without one, or with the lens in a corner, the island is in the middle of
the status bar; place and size can be changed in the app. The part that talks to the phone was tested on Android 11 in an
emulator, so other phones and versions still have to show how it goes there.

## Installation

1. Install the APK from [Releases](https://github.com/victhorcaius/ColorIsland/releases) (the one with *noroot* in its name),
   open it and choose your language.
2. Press *Start pairing*. In the settings that open, turn on **Wireless debugging** and tick *Always allow on this network*, then
   tap its name and choose **Pair device with pairing code**.
3. Leave that window open, pull down the notifications and type the six digits into the one from ColorIsland. The app
   connects, grants itself all permissions and comes back to the front.
4. *Keep the connection* turns on USB debugging and lifts the 7-day limit of debugging permissions, so that losing the Wi-Fi
   does not end it. Some banking apps refuse to run while USB debugging is on; leave it out then.

After a restart of the phone the app connects again by itself as soon as there is Wi-Fi. Android 11 and 12 forget the pairing with
each restart, there it has to be done once more. Until then the island works, only the icons and pop-ups of the phone are there as
well. All permissions can also be given by hand, without any pairing.

On Xiaomi phones turn on *USB debugging (Security settings)* too, on OPPO, OnePlus and realme *Disable permission monitoring*, both
in Developer options.

**"App blocked to protect your device"?** In some countries Google Play Protect stops every app from a browser, a messenger or a
file manager that uses accessibility and notification access, and an island cannot do without the two. Installing from a computer
is not affected: `adb install ColorIsland-noroot-2.0.2.apk`. "App not installed" instead means that the Android on the phone is too old, see
[What you need](#what-you-need).

**To uninstall**, use *System → Uninstall ColorIsland* inside the app. Icons, pop-ups, the debugging settings and the island of ColorOS go
back to what they were.

**The island of ColorOS is still gone after that?** Open *Settings → Apps → Disabled apps*, choose **SystemUIPlugin**, press *Enable* and
restart the phone. Or from a computer: `adb shell pm enable com.oplus.systemui.plugins`.

**Updates and changelog** are in the System tab. Nothing is checked in the background, only when you press the button. An
update is installed only if it is signed with the same key as the app you have.

![The small phone, dragging the island, and the order for the middle](docs/app.webp)

## Building it yourself

You need JDK 21 and the Android SDK 36.

    export SIGNING_STORE_FILE=... SIGNING_STORE_PASSWORD=... SIGNING_KEY_ALIAS=... SIGNING_KEY_PASSWORD=...
    bash gradlew :app:assembleRelease

The tests run with `bash gradlew :app:testDebugUnitTest`. With `ADB_BIN` set to the `adb` of the SDK, that one is asked to pair, too.

Where things are, below `app/src/main/java/com/victhorcaius/colorisland`:

| Folder | What is in it |
|---|---|
| `island/` | the island: what it shows and when (`IslandBrain`), shape, movement and touch (`IslandView`), capsule, cards, unlock |
| `service/` | the overlay window, reading notifications and music |
| `ui/app/` | setup and settings |
| `adb/` | pairing with wireless debugging, the connection, keeping it |
| `helper/` | the small program that runs with the rights of the debugging shell |
| `util/` | permissions, status bar, updates, reading what notifications contain |

## Licence and thanks

GNU General Public License v3, like the original; see [LICENSE](LICENSE). Smart Island is © 2026 Animesh Gupta, and the
notices at the top of the files are his. [NOTICE.md](NOTICE.md) says what was changed.

Lyrics come from [LRCLIB](https://lrclib.net) and [lrcmux](https://github.com/f1nniboy/lrcmux); only title, singer and length of
the song are sent there, and only while lyrics are switched on. How they should look was learned from
[Color Lyric](https://github.com/Luckyumimi/Color-lyric) and [Color Lyric 16](https://github.com/HungNoPro/Color-Lyric-16);
none of their code is in here.

That an app can pair with its own phone is an idea of [Shizuku](https://github.com/RikkaApps/Shizuku) (Apache License 2.0); how it is done
was learned from its source and from that of Android and BoringSSL, and written anew.

ColorOS, OPPO and Android are trademarks of their owners. No code or pictures of ColorOS are part of this project.
