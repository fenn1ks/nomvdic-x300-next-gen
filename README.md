<p align="center"><img src="docs/nomvdic-x300.webp" width="460" alt="NOMVDIC X300 projector, 3D drawing"></p>

<h1 align="center">NOMVDIC X300 Next Gen</h1>

**[Website](https://fenn1ks.github.io/nomvdic-x300-next-gen/) · [Download](https://github.com/fenn1ks/nomvdic-x300-next-gen/releases/latest) · [Українська](README.uk.md)**

A new interface for the **NOMVDIC X300** projector (Android 6): faster, tidier and made for the remote. It works on top of the factory firmware, so there is nothing to flash. Don’t like it? You can bring the factory one back at any time. By [fenn1ks](https://github.com/fenn1ks).

<p align="center"><a href="https://fenn1ks.github.io/nomvdic-x300-next-gen/#support"><img src="docs/support.svg" alt="Support the project" width="420"></a></p>

![Home screen](docs/home.jpg)

> Unofficial project. It is not made, approved or supported by NOMVDIC or ViewSonic. Use it at your own risk: it changes how your projector works and may affect the warranty.

## What you get

- **iPhone and Android screens on the wall.** The factory receiver no longer works properly; ours does.
- **A fast home screen** with your favourite apps, inputs, files and settings.
- **Settings without leaving the film.** Press Settings and a panel slides in at the side.
- **Better sound.** Six presets of our own for music and films, and a twelve-band equalizer.
- **A remote you don’t have to aim**, once it is paired over Bluetooth.
- **An on-screen keyboard made for the remote**: just arrows and OK.
- **Films straight from your computer**, from a shared Windows folder.
- **App updates in one place**, since there is no Google Play on this projector.
- **English, Ukrainian and Russian.** The language follows the system.

| Panel | Sound | Updates |
|---|---|---|
| ![Panel](docs/panel.jpg) | ![Sound](docs/sound.jpg) | ![Updates](docs/updates.jpg) |

## Screen mirroring works again: a factory bug, fixed

The factory way to show a phone on the wall is out of date. On our projector an iPhone with iOS 27 connected, but the picture stayed black and the sound kept breaking up. YouTube on Android said “Untrusted device” and refused to play. So we built our own receiver.

![NOMVDIC X300 screen mirroring before and after: the factory receiver shows a black screen, X300 Next Gen shows the phone](docs/mirroring.jpg)

- **iPhone, iPad and Mac.** Open Screen Mirroring on the device and choose the projector. The picture turns together with the phone, and the sound comes along. It uses AirPlay.
- **Android and Windows.** Use Cast or Smart View on Android, or Win + K on a laptop. The projector and the phone connect directly, so they don’t have to share a Wi-Fi network. It uses Miracast.
- **Little delay.** We turned on a hidden fast mode of the projector’s video decoder. It now spends about 4 to 10 milliseconds on a frame. The phone and Wi-Fi add their own share. An iPhone menu or chat held sideways runs at up to 30 frames a second: at full speed the projector itself makes such a picture tremble, so we draw it another way.
- **About 50 MB of memory back.** The two factory receivers sat in memory all the time. Ours runs only while its screen is open and then closes completely.
- **Always at hand.** Open it from the home screen or from the side panel. In Settings → System you can give the projector its own name, so you never pick the neighbour’s.
- **Sound in sync, strangers out.** The sound matches the picture by default. If a phone or a speaker disagrees, move it by ear without leaving the picture: the slider is in the side panel. To keep strangers out, turn on the PIN code: Apple devices ask for it, and you let Android and Windows in with the remote.
- **What we have tested.** An iPhone with iOS 27.3 and a Redmi Pad SE 8.7 tablet. A Windows 11 computer finds the projector, but we haven’t tried a full session yet. Some phones, such as Google Pixel, have no Miracast. Protected video, such as Netflix, can’t be mirrored.

## Before and after

**Video:** [**old and new side by side**](docs/compare.mp4) · [the new interface](docs/new.mp4) · [the factory one](docs/factory.mp4)

![Before and after](docs/before-after.jpg)

![Before and after: sound, keyboard, applications, speed](docs/before-after-2.jpg)

![What is new](docs/features.jpg)

## How much faster is it?

We tested the factory interface and ours on the same projector, five times each. The table shows the typical result (the median):

| | Factory | X300 Next Gen |
|---|---|---|
| Choppy frames when you move around the menu | 93% | 5% |
| Processor load when idle (one core) | about 40% | about 0.2% |
| Memory used by the home screen | 28 MB | 15 MB |
| Extra memory from compression* | none | about 50 MB |
| Free memory while no phone is connected** | about 480 MB | about 530 MB |
| Time to go back to the home screen | 86 ms | 77 ms |

\* A separate, single test with several heavy apps open: 89 MB of data was squeezed into 39 MB. That matters, because the projector has only 895 MB of memory. Compression (zram) is part of the optional step "Fresh certificates, WebView and memory".

\*\* Memory left on the home screen: three readings with the factory receivers off and ours closed, two with the factory ones running. The average is shown. Later we also switched off factory DLNA and removed the old EShare on our own projector: together they held about 17 MB, and a single check after that showed about 540 MB free. The installer does the same since version 3.49.

## Good to know from day one

- **Pair the remote over Bluetooth.** It is easy to miss: out of the box the remote uses infrared, so you have to aim it. Pair it once in Settings → Power, remote → Connect remote over Bluetooth.
- **Try the sound presets.** “Rich, bass +” is already on and suits most music. For films choose Films or “Films, rich”. Each of our presets has twelve bands you can move. The factory presets are still there to compare.
- **The keyboard opens by itself** in most apps. Hold a key for a capital letter, hold delete to clear everything. Apps with their own keyboard, such as YouTube, keep using it.

## All features

**Home screen and remote**

- Your favourite apps right on the home screen: 4 in one row or 9 in two, in any order
- The remote works over Bluetooth, so you don’t have to aim it
- A keyboard made for the remote: English, Ukrainian, Russian
- On-screen hints show what the buttons do
- The whole interface in English, Ukrainian or Russian

**While you watch**

- A side panel over the film: sound, picture, sleep timer, inputs, Wi-Fi, Bluetooth, running apps
- Brightness, contrast, colour, sharpness and white tone, with a test strip to judge by
- Picture format, HDR and 3D
- Eco mode stays on. The factory panel kept switching the lamp back to full brightness
- Dark volume bar, install windows and “no signal” message: nothing white flashes in a dark room

**Sound**

- Nine presets: “Rich, bass +”, Rich and Music + for music, Films, “Films, rich” and Movie + for films, your own, and two factory ones
- A twelve-band equalizer, 80 Hz to 12.5 kHz, in every preset except the factory ones. It works right in the amplifier
- Tuned with microphone measurements and by ear
- Use the projector as a Bluetooth speaker for your phone, with the screen off
- Choose the volume the projector starts with, and turn the start-up sound on or off

**Files and apps**

- Copy, move and delete files, view photos, play films and music
- Watch films from a shared folder on your Windows computer
- Install apps (APK files) straight from your computer
- One screen to update SmartTube, Lampa, DDD Player, Moonlight, Jellyfin, Kodi, TV Bro and X300 Next Gen itself
- Every update is checked before installing, so a damaged or swapped file is rejected

**Power and lamp**

- Full power off, restart, or just turn off the screen and keep listening
- Sleep timer from 30 minutes to 12 hours. It warns you a minute before, in case you’re still awake
- Lamp at full, eco or battery saver; high altitude mode; auto start when plugged in
- Focus and keystone in the same place as everything else
- Ten backgrounds, or use your own picture

**Speed and extras**

- Press the broom to close everything running in the background
- See processor load, memory and temperature, even on top of other apps
- Websites that stopped opening on old Android work again (new certificates and WebView 96)
- The clock corrects itself if the projector starts with the wrong date
- Simple Wi-Fi and Bluetooth screens with a quick reconnect button
- For tinkerers: an ADB switch and the projector’s network address
- Installs from a USB stick without a computer and can be removed just as easily

## Why the factory sound is so muffled

We looked at how the amplifier in the projector is set up and measured the sound with a microphone. The factory settings boost the bass a lot and turn down voices and highs:

| | Factory change |
|---|---|
| Bass around 80 Hz | +13 dB |
| Voice clarity, 1.6–2.5 kHz | −8…−9 dB |
| Highs above 8 kHz | about −9 dB |

- **What we changed:** our presets take away the extra boom and bring voices and details back. When we measured the first versions with a microphone, the sound at 8 kHz rose by about 6 dB and at 10 kHz by about 13 dB, with no more distortion than before.
- **How we chose:** we measured with a microphone, then listened to music of different styles, film dialogue, battles and a trailer, and kept only what sounded better.
- **What we leave alone:** the factory protection for the speakers. And no miracles: small speakers are always quieter at the very top.

How to change the background, update applications and use the developer section: **[user guide](docs/GUIDE.md)**.

## What you need

- Projector: NOMVDIC X300. Tested on one device, firmware `04.20.010.00.00`. If yours is different, `install.bat` warns you.
- Internet on the projector.
- A USB drive, or a Windows computer in the same network. One of them is enough.

## Install from a USB drive, without a computer

1. Copy `apk/X300Setup.apk` to a USB drive and plug it into the projector.
2. Open the drive in the file manager of the projector and install the file. If Android asks, allow installing from unknown sources. Start **X300 Setup** and choose the language at the top: English, Ukrainian or Russian. The projector switches to it after the restart.
3. If debugging (ADB) is off, the top line is red. Press **Open the switch**, then OK three times: Debugging (the second line), USB debugging (the first line), On. The installer comes back by itself and the line turns green.
4. Choose what you want and press **INSTALL**. What each item does is described below.
5. Keep the projector on mains power until the end, up to 15 minutes. Then press **Restart the projector**.

X300 Setup does everything on the projector itself. It connects to the debugging service of the same projector, because only that gives the rights to replace the home screen. When it has finished, it removes its access key. Only one connection is possible at a time, so disconnect a computer first.

You can remove X300 Setup afterwards, or keep it: it can also return everything as it was.

## Install from a Windows computer

Turn on debugging once: install `X300Setup.apk` as described above, it opens the right screens and shows the **address for a computer**. Then:

1. Download this repository (**Code → Download ZIP**) and unpack it.
2. Start `install.bat` and type the IP address of the projector.
3. If `adb` is missing, the installer offers to download it from Google.
4. Keep the projector on mains power until the end, then agree to the restart. Until then the Home button opens the stock screen.

## What the installer does

It adds three applications, gives them the permissions they need and switches off seven parts of the stock launcher and the setup wizard. It also switches off the factory receivers (AirPlay and Chromecast, "NOMVDIC 8504" on the phone, and DLNA) and changes one Wi-Fi Direct setting, so that Android and Windows can connect to ours. Nothing is deleted.

Three more steps are optional:

- **Fresh certificates, WebView and memory** (recommended). Adds 81 root certificates, replaces the old WebView 48 with [Bromite](https://github.com/bromite/bromite) 96, turns on compressed memory (zram, 320 MB), makes animations shorter and moves away the old EShare receiver, which Android would start even when it is switched off. Sites and applications such as Lampa need this. It changes files in `/system`: the stock ones are kept on the projector, and only known versions are replaced.
- **Applications**: SmartTube, Lampa, DDD Player, TV Bro, Moonlight, Jellyfin, Kodi, and Just+ Player as a spare player. All or only the ones you choose. The first four are marked as recommended, they are part of the system: SmartTube plays YouTube from your phone, DDD Player opens films from Lampa and Files, Lampa is a film catalogue, TV Bro is the browser. They are downloaded from the official pages of their authors and checked by SHA-256.
- **Look of the system windows**: the volume bar, the install window and the "no signal" plate in the same style. Adds three files to `/system/vendor/overlay`, only if your firmware has exactly the versions they were made for.

### YouTube from your phone

The factory way no longer works, so we made our own. The installer sets everything up, there is nothing to look for in the settings: after the restart tap the cast button in YouTube on the phone and choose **NOMVDIC X300**. The phone must be in the same Wi-Fi network. SmartTube opens by itself and plays the video. The very first video after the installation takes about 40 seconds to start, later ones start in about 10. SmartTube does not wait in memory: two minutes after you leave it, it closes. If you install SmartTube later or clear its data, run X300 Setup once more.

SmartTube and Jellyfin like to start together with the projector and take up memory. They even turn this back on by themselves, so the installer adds a few lines to the start script of the projector: it switches their start off every time. Uninstalling returns the stock script.

### Chrome and other applications

Chrome belongs to Google and may not be shared here, so TV Bro is the browser in the list. If you want Chrome, the last version for Android 6 is **106.0.5249.126**. Download it yourself on a computer, put the file into the `my_apps` folder next to `install.bat` and start it. It installs every `.apk` and `.apkm` file from that folder. Use only sources that you trust.

### Lampa

Lampa is installed clean, as its authors publish it. It shows a catalogue of films, there are no extra modules or sources in it. We change two things. “Lite version” is on from the start, so Lampa is easier for the projector. And films open in DDD Player at once. If Lampa is already on your projector, the first installation sets both and leaves your history and other settings alone. You can change both in Lampa: Settings → Interface and Settings → Player. When you update X300 Next Gen later, the player you chose stays.

**Why DDD Player.** Of the players we tried it suits this projector best. It plays AC3, E-AC3 and DTS sound, which many films have, and it gets the whole list of episodes from Lampa, so you can go to the next one without leaving the player. If you do not like it, mark Just+ Player in the installer: it can do the same, but on our test it loaded the projector more and lost smoothness after the Home button.

## Update from an older version

1. Open Settings → System → **App updates** and update **X300 Next Gen**, the first line.
2. Coming from 3.36 or older? Open App updates again: there is a new line, **X300 Setup**. Install it, open it and press **INSTALL**. Debugging (ADB) has to be on for that, and a computer has to be disconnected. It adds screen mirroring and keeps your settings.
3. Coming from 3.49 or older and want YouTube from your phone? Download the new `X300Setup.apk` from [Releases](https://github.com/fenn1ks/nomvdic-x300-next-gen/releases/latest), open it and press **INSTALL** in the same way.
4. Coming from 3.52 or older and use Lampa? The same `X300Setup.apk` turns on its lighter mode. App updates alone cannot do that.
5. Restart the projector.

## Uninstall

Start `uninstall.bat` on the computer, or choose **Remove everything** in X300 Setup. It turns the stock home screen on again, removes our applications with their settings, switches the factory receivers on again and returns the stock system files that the installer has changed. SmartTube, Lampa and the others stay: remove them on the projector if you want.

## Good to know

- **Security.** With ADB on, anyone in your network and any application on the projector can control it. The tested firmware accepts every connection by itself, without asking you. When you are done, turn it off in Settings → Debugging.
- **Shared folders.** The password of the computer is stored on the projector as plain text. Use a separate Windows user that can only read.
- **Network.** The home screen asks GitHub about updates only while the Updates page is open. There are no statistics and no advertising.
- **Not fully tested:** running on battery, HDR and 3D sources, a USB drive in Files.

## Build

You need JDK 17, Android build-tools 34 and platform 23:

```powershell
.\build.ps1
```

The APKs appear in `build\`, signed with your own key from `keys\`. To replace the ready ones, uninstall them first: Android does not mix signatures.

| Folder | What is inside |
|---|---|
| `apk` | Ready applications |
| `src/home` | Home screen, panel, files, keyboard |
| `src/setup` | X300 Setup, the installer for a USB drive |
| `src/sound` | X300 Sound, keeps the equalizer |
| `src/screen` | X300 Screen, shows a phone on the wall (GPL-3.0) |
| `src/overlays` | Optional look of the system windows |
| `scripts` | Installer and uninstaller |
| `cacerts` | Root certificates from the Mozilla list (MPL 2.0) |

## What is not here

No firmware, no stock applications and no third-party applications. The NOMVDIC logo is not in this repository either: the home screen reads it from the projector itself.

NOMVDIC, ViewSonic, Android, YouTube and other names belong to their owners and are used only to say what the project works with.

## Common questions about the NOMVDIC X300

**Is there new firmware for the NOMVDIC X300?** The latest factory firmware we’ve found is version 1.01 from May 2023, still on Android 6. X300 Next Gen is not a full firmware: it’s an update on top of the factory one. You get a new interface and better sound without flashing the projector.

**Which player is best for films on the NOMVDIC X300?** Of those we tried, DDD Player. It plays AC3, E-AC3 and DTS sound and gets the whole list of episodes from Lampa, so the next one starts without leaving the player. The first installation sets it in Lampa for you; later updates keep the player you chose. Just+ Player is there as a spare one.

**Does the NOMVDIC X300 have Google Play?** No. Apps are installed from APK files. X300 Next Gen can install SmartTube, Lampa, DDD Player, TV Bro, Moonlight, Jellyfin and Kodi for you, and later update them from one screen.

**Can I watch Netflix on it?** Not directly: the projector has no Widevine, the copy protection Netflix relies on, and the version we tried didn’t work. X300 Next Gen can’t change that. The simple way is a TV stick or box in the HDMI port: [see how](https://fenn1ks.github.io/nomvdic-x300-next-gen/#watch).

**Why is the screen black when I mirror my iPhone to the NOMVDIC X300?** Most likely the factory AirPlay receiver is too old for your iOS. That is what we saw with iOS 27. X300 Next Gen brings its own receiver, and the same iPhone works with it: [see how](https://fenn1ks.github.io/nomvdic-x300-next-gen/#mirroring).

**Can I go back to the factory interface?** Yes. The same installer removes X300 Next Gen and brings the factory screen back.

**Will it work on other projectors?** It is made only for the NOMVDIC X300 and has been tested on one. Please don’t install it on other models.

**Is it free? How can I help?** Yes, it’s free and open source. If you like it, [support the author](https://fenn1ks.github.io/nomvdic-x300-next-gen/#support) or tell another X300 owner about it.

## Support

The project is free and has no advertising. If it made your evenings better, you can thank the author. A star on GitHub is free and helps other owners find it.

<p align="center"><a href="https://fenn1ks.github.io/nomvdic-x300-next-gen/#support"><img src="docs/support.svg" alt="Support the project" width="420"></a></p>

## License

[MIT](LICENSE), except **X300 Screen** (`src/screen`): it uses the AirPlay library of [LiteCast](https://github.com/Jaqennn/LiteCast), built on [android-airplay-server](https://github.com/jqssun/android-airplay-server) and [UxPlay](https://github.com/FDH2/UxPlay), so it is under [GPL-3.0](src/screen/COPYING). Thanks to their authors. [Details](src/screen/NOTICE.md).

Music in the videos: "City In The Rearview", "Opinions" and "Families" by HoliznaCC0, [CC0](https://opengameart.org/content/chill-beats-collection).
