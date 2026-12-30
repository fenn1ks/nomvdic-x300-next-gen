<p align="center"><img src="docs/nomvdic-x300.webp" width="460" alt="NOMVDIC X300 projector, 3D drawing"></p>

<h1 align="center">NOMVDIC X300 Next Gen</h1>

**[Website](https://fenn1ks.github.io/nomvdic-x300-next-gen/) · [Download](https://github.com/fenn1ks/nomvdic-x300-next-gen/releases/latest) · [Українська](README.uk.md)**

A new interface for the **NOMVDIC X300** projector (Android 6): faster, tidier and made for the remote. It works on top of the factory firmware, so there is nothing to flash. Don’t like it? You can bring the factory one back at any time. By [fenn1ks](https://github.com/fenn1ks).

<p align="center"><a href="https://fenn1ks.github.io/nomvdic-x300-next-gen/#support"><img src="docs/support.svg" alt="Support the project" width="420"></a></p>

![Home screen](docs/home.jpg)

> Unofficial project. It is not made, approved or supported by NOMVDIC or ViewSonic. Use it at your own risk: it changes how your projector works and may affect the warranty.

## What you get

- **A fast home screen** with your favourite apps, inputs, files and settings.
- **Settings without leaving the film.** Press Settings and a panel slides in at the side.
- **Better sound.** Eight presets, five of them ours, with a simple equalizer.
- **A remote you don’t have to aim**, once it is paired over Bluetooth.
- **An on-screen keyboard made for the remote**: just arrows and OK.
- **Films straight from your computer**, from a shared Windows folder.
- **App updates in one place**, since there is no Google Play on this projector.
- **English, Ukrainian and Russian.** The language follows the system.

| Panel | Sound | Updates |
|---|---|---|
| ![Panel](docs/panel.jpg) | ![Sound](docs/sound.jpg) | ![Updates](docs/updates.jpg) |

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
| Memory used by the home screen | 28 MB | 12 MB |
| Extra memory from compression* | none | about 50 MB |
| Time to go back to the home screen | 86 ms | 77 ms |

\* A separate, single test with several heavy apps open: 89 MB of data was squeezed into 39 MB. That matters, because the projector has only 895 MB of memory. Compression (zram) is part of the optional step "Fresh certificates, WebView and memory".

## Good to know from day one

- **Pair the remote over Bluetooth.** It is easy to miss: out of the box the remote uses infrared, so you have to aim it. Pair it once in Settings → Power, remote → Connect remote over Bluetooth.
- **Try the sound presets.** Movie +, Music +, Clear, Punch and Rich are ours. Each has five sliders (100, 500, 1500, 5000 and 10000 Hz); the factory menu has them only in User mode. The factory presets are still there to compare.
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

- Eight presets: Movie +, Music +, Clear, Punch, Rich, two factory ones and your own
- A five-band equalizer with sliders in each of our presets
- Tuned with microphone measurements and by ear
- Use the projector as a Bluetooth speaker for your phone, with the screen off

**Files and apps**

- Copy, move and delete files, view photos, play films and music
- Watch films from a shared folder on your Windows computer
- Install apps (APK files) straight from your computer
- One screen to update SmartTube, Lampa, DDD Player, Moonlight, Jellyfin, TV Bro and X300 Next Gen itself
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

- **What works now:** five presets that make the sound clearer and more balanced. Pick one and adjust it if you like.
- **What’s next:** a twelve-band equalizer that works right in the amplifier, plus new presets. The first tests went well, but it’s not in the download yet.
- **What we leave alone:** the factory protection for the speakers. And no miracles: small speakers are always quieter at the very top.

How to change the background, update applications and use the developer section: **[user guide](docs/GUIDE.md)**.

## What you need

- Projector: NOMVDIC X300. Tested on one device, firmware `04.20.010.00.00`. If yours is different, `install.bat` warns you.
- Internet on the projector.
- A USB drive, or a Windows computer in the same network. One of them is enough.

## Install from a USB drive, without a computer

1. Copy `apk/X300Setup.apk` to a USB drive and plug it into the projector.
2. Open the drive in the file manager of the projector and install the file. If Android asks, allow installing from unknown sources. Start **X300 Setup**.
3. If debugging (ADB) is off, the application says so. Button 1 opens "About": press OK on the build number 7 times and go back. Button 2 opens the developer options: turn on debugging and go back.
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

It adds two applications, gives them the permissions they need and switches off seven parts of the stock launcher and the setup wizard. Nothing is deleted.

Three more steps are optional:

- **Fresh certificates, WebView and memory** (recommended). Adds 81 root certificates, replaces the old WebView 48 with [Bromite](https://github.com/bromite/bromite) 96, turns on compressed memory (zram, 320 MB) and makes animations shorter. Sites and applications such as Lampa need this. It changes files in `/system`: the stock ones are kept on the projector, and only known versions are replaced.
- **Applications**: SmartTube, Lampa, DDD Player, TV Bro, Moonlight, Jellyfin, Kodi. All or only the ones you choose. They are downloaded from the official pages of their authors and checked by SHA-256.
- **Look of the system windows**: the volume bar, the install window and the "no signal" plate in the same style. Adds three files to `/system/vendor/overlay`, only if your firmware has exactly the versions they were made for.

### Chrome and other applications

Chrome belongs to Google and may not be shared here, so TV Bro is the browser in the list. If you want Chrome, the last version for Android 6 is **106.0.5249.126**. Download it yourself on a computer, put the file into the `my_apps` folder next to `install.bat` and start it. It installs every `.apk` and `.apkm` file from that folder. Use only sources that you trust.

### Lampa

Lampa is installed clean, as its authors publish it. It shows a catalogue of films, there are no extra modules or sources in it.

## Uninstall

Start `uninstall.bat` on the computer, or choose **Remove everything** in X300 Setup. It turns the stock home screen on again, removes both applications with their settings and returns the stock system files that the installer has changed. SmartTube, Lampa and the others stay: remove them on the projector if you want.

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
| `src/overlays` | Optional look of the system windows |
| `scripts` | Installer and uninstaller |
| `cacerts` | Root certificates from the Mozilla list (MPL 2.0) |

## What is not here

No firmware, no stock applications and no third-party applications. The NOMVDIC logo is not in this repository either: the home screen reads it from the projector itself.

NOMVDIC, ViewSonic, Android, YouTube and other names belong to their owners and are used only to say what the project works with.

## Common questions about the NOMVDIC X300

**Is there new firmware for the NOMVDIC X300?** The latest factory firmware we’ve found is version 1.01 from May 2023, still on Android 6. X300 Next Gen is not a full firmware: it’s an update on top of the factory one. You get a new interface and better sound without flashing the projector.

**Does the NOMVDIC X300 have Google Play?** No. Apps are installed from APK files. X300 Next Gen can install SmartTube, Lampa, DDD Player, TV Bro, Moonlight, Jellyfin and Kodi for you, and later update all of them except Kodi from one screen.

**Can I watch Netflix on it?** Not directly: the projector has no Widevine, the copy protection Netflix relies on, and the version we tried didn’t work. X300 Next Gen can’t change that. The simple way is a TV stick or box in the HDMI port: [see how](https://fenn1ks.github.io/nomvdic-x300-next-gen/#watch).

**Can I go back to the factory interface?** Yes. The same installer removes X300 Next Gen and brings the factory screen back.

**Will it work on other projectors?** It is made only for the NOMVDIC X300 and has been tested on one. Please don’t install it on other models.

**Is it free? How can I help?** Yes, it’s free and open source. If you like it, [support the author](https://fenn1ks.github.io/nomvdic-x300-next-gen/#support) or tell another X300 owner about it.

## Support

The project is free and has no advertising. If it made your evenings better, you can thank the author. A star on GitHub is free and helps other owners find it.

<p align="center"><a href="https://fenn1ks.github.io/nomvdic-x300-next-gen/#support"><img src="docs/support.svg" alt="Support the project" width="420"></a></p>

## License

[MIT](LICENSE)

Music in the videos: "City In The Rearview", "Opinions" and "Families" by HoliznaCC0, [CC0](https://opengameart.org/content/chill-beats-collection).
