<p align="center"><img src="docs/nomvdic-x300.webp" width="460" alt="NOMVDIC X300 projector, 3D drawing"></p>

<h1 align="center">NOMVDIC X300 Next Gen</h1>

**[Website](https://fenn1ks.github.io/nomvdic-x300-next-gen/) · [Download](https://github.com/fenn1ks/nomvdic-x300-next-gen/releases/latest) · [Українська](README.uk.md)**

A light home screen for the **NOMVDIC X300** projector (Android 6), made for the remote control. By [fenn1ks](https://github.com/fenn1ks).

<p align="center"><a href="https://fenn1ks.github.io/nomvdic-x300-next-gen/#support"><img src="docs/support.svg" alt="Support the project" width="420"></a></p>

![Home screen](docs/home.jpg)

> Unofficial project. It is not made, approved or supported by NOMVDIC or ViewSonic. Use it at your own risk: it changes how your projector works and may affect the warranty.

## What you get

- A fast home screen with your applications, sources, files and settings.
- A side panel on the Settings button, on top of a film: sound, picture, memory, sleep timer.
- Sound presets and a five-band equalizer.
- Picture, focus, keystone, lamp and power settings in one place.
- Files: copy, move, delete, and folders shared by a Windows computer (read only).
- Wi-Fi and Bluetooth screens, pairing of the remote, Bluetooth speaker mode.
- A keyboard for the remote: English, Russian, Ukrainian.
- Updates of several applications from the GitHub pages of their authors.
- English, Russian and Ukrainian. The language follows the system; any other language gives English.

| Panel | Sound | Updates |
|---|---|---|
| ![Panel](docs/panel.jpg) | ![Sound](docs/sound.jpg) | ![Updates](docs/updates.jpg) |

## What got better

The projector can now be used from the sofa with nothing but the remote. The usual actions take a few presses, the focus is always visible, and every screen says what its buttons do.

![Before and after](docs/before-after.jpg)

![Before and after: sound, keyboard, applications, speed](docs/before-after-2.jpg)

![What is new](docs/features.jpg)

**Video:** [**old and new side by side**](docs/compare.mp4) · [the new interface](docs/new.mp4) · [the factory one](docs/factory.mp4)

Measured on the same projector with the same script, five times each after a restart. The table shows the medians:

| | Factory home screen | X300 Next Gen |
|---|---|---|
| Memory taken by the home screen | 28 MB | 12 MB |
| Memory freed by compression* | none | about 50 MB |
| Processor while nothing happens | about 40% of one core | about 0.2% of one core |
| Late frames while moving the focus | 93% | 5% |
| Return to the home screen | 86 ms | 77 ms |

\* Measured separately, once, after opening several heavy applications: 89 MB of data took 39 MB. The projector has 895 MB in all. Compression (zram) is part of the optional step "Fresh certificates, WebView and memory".

- **Made for the remote.** Your applications are on the first screen, and you choose which ones and in what order.
- **Settings over the film.** Sound and picture are changed without leaving it.
- **The remote works over Bluetooth.** It is easy to miss. Out of the box it uses infrared and has to be aimed at the projector. Pair it once and it works from any position: Settings → Power, remote → Connect remote over Bluetooth.
- **Sound.** Eight presets instead of the factory modes alone, five of them our own: Movie +, Music +, Clear, Punch and Rich, tuned with a measuring microphone and by ear. A visual five-band equalizer (100, 500, 1500, 5000, 10000 Hz) works in each of them; the factory menu offers it only in the User mode. The factory modes are kept for comparison.
- **Own keyboard for the remote.** Opens by itself in text fields of ordinary applications and in our Wi-Fi screen, and everything is done with the arrows and OK. Three languages, capital letters, moving the cursor, erasing everything with one long press. Applications with their own on-screen keyboard, such as YouTube, keep using it.
- **Memory.** One press closes everything in the background; it is easy to see what is running.
- **Updates.** Applications are updated in one place, although there is no Google Play here.
- **Files from a computer.** Films play from a shared folder without copying.
- **A real power-off** and a sleep timer with a warning.
- **Clock.** The factory screens could reset the date to 2021, the new one corrects it.
- **Own screens** for Wi-Fi, Bluetooth, files, sources and the power menu instead of the factory ones.
- **The volume bar, the install window and the "no signal" plate** in the same style.
- **Ten backgrounds** or your own picture.
- **Fresh certificates and WebView**, so that modern sites open again.
- **A dark look** without bright white windows in a dark room.

## Everything it can do

**For the remote**

- Your applications on the first screen: one row of 4 or two rows with 9 in all, in any order
- The remote works over Bluetooth, no need to aim it
- Own keyboard for the arrows and OK: English, Ukrainian, Russian
- Every screen says what the buttons do
- Three interface languages: English, Ukrainian, Russian

**While you watch**

- A side panel over the film: sound, picture, memory, timer, sources, Wi-Fi, Bluetooth
- Brightness, contrast, saturation, sharpness, white tone with a test strip
- Aspect ratio, HDR and 3D modes
- The lamp stays in the mode you chose: the factory panel switched Eco back to full
- Dark install, delete and "no signal" windows and volume bar

**Sound**

- Eight presets: Movie +, Music +, Clear, Punch, Rich, two factory ones and User
- A visual five-band equalizer in every preset of our own
- Tuned with a measuring recording and by ear
- Bluetooth speaker for the phone, with its own sound and the screen off

**Files and applications**

- Copy, move, delete, view pictures, play films and music
- Shared folders of a Windows computer: films play without copying
- Install an APK straight from the computer
- App updates without Google Play: SmartTube, Lampa, DDD Player, Moonlight, Jellyfin, TV Bro and this screen
- Every update is checked: SHA-256, name and signature

**Power and comfort**

- Real power off, screen off with the sound on, restart
- Sleep timer from 30 minutes to 12 hours, with a warning a minute before
- Lamp: full, eco, battery saver; high altitude mode; start when power is supplied
- Focus and keystone in the same settings
- Ten backgrounds or your own picture, three brightness levels

**Speed and system**

- One press on the broom closes everything in the background
- Processor and memory on the home screen, a monitor with temperature over any application
- Compressed memory, fresh certificates and WebView 96: modern sites open again
- The clock sets itself right after a start with a wrong date
- Own Wi-Fi and Bluetooth screens with a quick reconnect
- Developer section: ADB switch, address for a computer
- Installs from a USB drive without a computer, and removes itself completely

## What the factory does to the sound

We read the filters of the amplifier inside the projector and measured the sound with a microphone. The factory tuning changes it a lot before it reaches the speakers:

| Frequencies | Factory change |
|---|---|
| Bass around 80 Hz | +13 dB |
| Clarity of voices, 1.6–2.5 kHz | −8…−9 dB |
| Highs above 8 kHz | about −9 dB |

- **Already here:** five presets of our own that balance this with the five-band equalizer.
- **Planned:** twelve bands instead of five, right in the amplifier, and new presets. The first tests on the projector worked; it is not in the released version yet.
- **Not touched:** the factory limiters that protect the speakers. Part of the cuts may be there for a reason, and small speakers fall off above 8 kHz anyway.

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
- **Applications**: SmartTube, Lampa, DDD Player, TV Bro, Moonlight, Jellyfin. All or only the ones you choose. They are downloaded from the GitHub pages of their authors and checked by SHA-256.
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

## Support

The project is free and has no advertising. If it made your evenings better, you can thank the author. A star on GitHub is free and helps other owners find it.

<p align="center"><a href="https://fenn1ks.github.io/nomvdic-x300-next-gen/#support"><img src="docs/support.svg" alt="Support the project" width="420"></a></p>

## License

[MIT](LICENSE)

Music in the videos: "City In The Rearview", "Opinions" and "Families" by HoliznaCC0, [CC0](https://opengameart.org/content/chill-beats-collection).
