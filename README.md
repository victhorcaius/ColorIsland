# ColorIsland

*[Tiếng Việt](README.vi.md)*

An island around the front camera for **Android 14 to 17** on any phone, made to look and move like the one ColorOS has itself, but for the
notifications of every app. It needs root and an LSPosed framework, and works like a module: once set up it is always there.

**No root, or another phone?** There is an edition without root for Android 11 and later on the
[`no-root` branch](https://github.com/victhorcaius/ColorIsland/tree/no-root).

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
- Turns off the island and the Live Alerts of ColorOS while it runs, and hides status bar icons that would be behind it
- With the phone on its side it comes and goes with the status bar, which stays while you use the island. Put away it is a
  small round picture in the middle of the bar
- Animation for face and fingerprint unlock, and a ray of light that runs once around the lens when an app opens the front camera
- Not on the always-on display, and away while a video or a game fills the screen
- The words of a song in a drop of glass below the island for as long as it plays, lit up word by word like karaoke, in the
  colours of the cover; one line, or with the next one. Three dots fill up while nobody sings. Works with any player,
  YouTube too, for songs whose lyrics are found. Lyrics made for another cut of the song are moved to where they belong; when
  they are still off, the button next to them on the open card lets you show where a line begins
- Hides by itself after a time you choose, or never. With never it can also be there without any notification, as a plain black bar
  around the camera that is swiped away like everything else
- A player that gives its cover only as an address, as SoundCloud does, has the picture fetched from SoundCloud's own image
  servers over HTTPS, and from nowhere else. Covers are kept for a short while so the same song does not download twice
- Other apps do no extra work because of it, though it runs as an accessibility service: the module sees to that (can be switched off)
- Glass, glow and blur can be switched off: the island is then plain black and easier on slower phones
- At the camera it has the same size whatever is in it; you set width and height each for itself
- A small phone in the app, made after your own, with the real island on it: tap it, swipe it, turn it, drag the island about
  and send it all kinds of things. It shows each setting as you change it, and nothing reaches the real island before you
  press *Apply*
- English and Vietnamese

## What you need

| | |
|---|---|
| System | Android 14 to 17, any phone. On anything older or newer the setup stops |
| Root | KernelSU; Magisk and APatch are looked for, too |
| Module | LSPosed or a fork of it such as Vector |

Made for and tried on an OPPO Find X8 (PKB110, Chinese ROM, ColorOS 15). Other phones may work, nobody has tried yet.
The island's parts that only ColorOS has (its own island, for example) are looked for and left alone where they are not
found, so on other systems the island works without them.

## Installation

1. Install the APK from [Releases](https://github.com/victhorcaius/ColorIsland/releases) and open it.
2. Choose your language, then allow root for ColorIsland in KernelSU.
3. Switch the module on in LSPosed/Vector with both scopes, **System Framework** and **System UI**, and restart the phone.
4. Open the app again. It grants itself all permissions and is ready.

Without the module the island works as well, but the one of ColorOS and the icons behind yours stay visible.

**"App blocked to protect your device"?** In some countries Google Play Protect stops every app from a browser, a messenger or a
file manager that uses accessibility and notification access, and an island cannot do without the two. Installing from a computer
is not affected: `adb install ColorIsland-2.0.2.apk`. "App not installed" instead means that the Android on the phone is too old, see
[What you need](#what-you-need).

**To uninstall**, use *System → Uninstall ColorIsland* inside the app. That way everything is cleaned up properly.

**The island of ColorOS is still gone after that?** Restart the phone, then it is back.

**Updates and changelog** are in the System tab. Nothing is checked in the background, only when you press the button. An
update is installed only if it is signed with the same key as the app you have.

![The small phone, dragging the island, and the order for the middle](docs/app.webp)

## Building it yourself

You need JDK 21 and the Android SDK 36.

    export SIGNING_STORE_FILE=... SIGNING_STORE_PASSWORD=... SIGNING_KEY_ALIAS=... SIGNING_KEY_PASSWORD=...
    bash gradlew :app:assembleRelease

`sh app/src/main/native/build.sh` is only needed after a change to `ciroot.c` (clang and lld). The tests run with
`bash gradlew :app:testDebugUnitTest`.

Where things are, below `app/src/main/java/com/victhorcaius/colorisland`:

| Folder | What is in it |
|---|---|
| `island/` | the island: what it shows and when (`IslandBrain`), shape, movement and touch (`IslandView`), capsule, cards, unlock |
| `service/` | the overlay window, reading notifications and music |
| `ui/app/` | setup and settings |
| `util/` | root, permissions, updates, reading what notifications contain |
| `xposed/` | the part that runs inside System UI and the system server |

## Licence and thanks

GNU General Public License v3, like the original; see [LICENSE](LICENSE). Smart Island is © 2026 Animesh Gupta, and the
notices at the top of the files are his. [NOTICE.md](NOTICE.md) says what was changed.

Lyrics come from [LRCLIB](https://lrclib.net) and [lrcmux](https://github.com/f1nniboy/lrcmux); only title, singer and length of
the song are sent there, and only while lyrics are switched on. How they should look was learned from
[Color Lyric](https://github.com/Luckyumimi/Color-lyric) and [Color Lyric 16](https://github.com/HungNoPro/Color-Lyric-16);
none of their code is in here.

ColorOS, OPPO and Android are trademarks of their owners. No code or pictures of ColorOS are part of this project.
