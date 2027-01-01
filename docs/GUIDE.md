# How to use X300 Next Gen

[Українська версія](GUIDE.uk.md) · [Back to the main page](../README.md)

Everything works with the arrows, OK and Back. The line at the bottom of each screen says what the buttons do there.

## Home screen

- **Open** an application: OK.
- **Move** a tile: hold OK, use the arrows, press OK.
- **Add or remove** a tile: open **All**, select the application, hold OK.
- **Two rows, 9 applications**: Settings → System → Apps on the home screen.
- **Broom** at the top right: closes applications in the background and shows how much memory was freed.
- **Icon next to the broom**: the factory menu, if you ever need it.
- Processor and memory load are shown at the top.

## Background

Settings → System → **Background**.

- Ten drawn backgrounds and "No background". Select one and press OK.
- Up from the first row: brightness of the background, three levels.
- **Own picture**: press OK and choose a picture from the projector storage or a USB drive. It is copied, so the drive can be removed. To take another picture, press OK on it again.

## Panel over a film

Press the **Settings** button on the remote while watching. Up and down go through the icons, OK or left enters.

| Section | What is there |
|---|---|
| Sound | Nine presets and four simple sliders |
| Picture | Mode, brightness, contrast, aspect ratio, HDR, 3D. Sliders and white tone affect video only, as on many TVs. When you change the mode, the light goes out for a second: this is how the projector changes its white |
| Memory | Running applications: OK switches, left closes, or close all in background |
| More | Sleep timer, focus, monitor |

Below them: sources, files, Wi-Fi, Bluetooth and settings. Press the Settings button again to close the panel.

## Sound

The **Sound** icon on the home screen.

- For music: **Rich, bass +** (on from the start), **Rich** with lighter bass, and the bright **Music +**.
- For films: **Films** with clear speech, **Films, rich** with more bass for battles, and the bright **Movie +**.
- **User**: your own sound.
- **Movie, factory** and **Music, factory**: the sound as it was.
- Up and down choose a preset, OK turns it on. Right opens twelve bands from 80 Hz to 12.5 kHz: left and right choose a band, up and down move it. Hold OK to restore the defaults, Back returns to the presets.
- The bands can be lowered further than raised: that protects the small speakers. Minus values are normal, they are counted from the level of the amplifier.
- The side panel has four sliders instead of twelve, each moves three neighbouring bands.

## Updating applications

Settings → System → **App updates**.

1. The list shows the installed and the new version.
2. Press OK on an application: it is downloaded and checked.
3. The Android window asks to confirm the installation.

The screen itself is the first line in the list. If screen mirroring is not there yet, the second line is **X300 Setup**: install it, open it and press INSTALL. If an application is not installed, OK installs it. TV Bro stays at 1.8.6, the last version for Android 6.

## Files

- Open: films, music, pictures and APK files. Hold OK: copy, move, paste, delete.
- **Network computers**: folders shared by Windows. Enter the user name and the Windows password (not the PIN). Films play directly from the computer, without copying. An APK from the computer can be installed at once.
- Hold OK on a computer to change the password or to forget it.

## Debugging: the developer section

Settings → **Debugging**.

| Line | What it does |
|---|---|
| Debugging (ADB) | Turns the connection from a computer on and off |
| Address for a computer | Ready address for `adb connect` |
| Install from unknown sources | Allows installing APK files |
| Monitor on top of everything | Processor load, its temperature and memory over any application, in any corner |
| Window animation | Off, fast or normal |
| Apps: close, uninstall | Your apps with their size: open, close or uninstall |

Turn ADB off when you do not need it.

## Power and remote

Settings → **Power, remote**: lamp light (full, eco, battery saver), auto power off, sleep timer from 30 minutes to 12 hours, high altitude mode, turning on when power is supplied, pairing the remote over Bluetooth.

**Open after power on.** Choose HDMI or USB-C if you always watch through a TV stick. The input opens by itself 5 seconds after start; press any key during that time to stay on the home screen.

**Volume at power on.** By default the projector starts as loud as it was. Choose a number from 5 to 60 and it will always start with that volume.

**Start-up sound.** Turns the sound of the start-up video on or off.

**Remote over Bluetooth.** Choose the line, then hold Settings and Back on the remote together for about 3 seconds and keep it near the projector. After that you do not need to aim it. Infrared keeps working too.

The power button opens a menu: power off, turn the screen off (sound keeps playing), restart, Bluetooth speaker.

One minute before the sleep timer ends, a window appears: any button keeps the projector on.

## Screen mirroring

Open **Mirroring** on the home screen or in the side panel. Keep this screen open while you connect.

- **iPhone, iPad, Mac**: Control Center → Screen Mirroring → NOMVDIC X300. Both must be in the same Wi-Fi network.
- **Android**: Cast, Smart View or Wireless display in the quick settings. **Windows**: Win + K. The connection takes up to 20 seconds. If it fails, try once more.
- Back ends the session. The receiver closes completely and frees the memory. If nobody connects, it closes by itself after 15 minutes.
- **Sound does not match the picture?** Press the Settings button on the remote, choose Mirroring and move the slider. Left and right work without the panel too. Plus: sound after the picture, minus: before. 0 is the standard, and the shift works only for mirroring.
- **PIN code**: the Settings button on the mirroring screen. Off by default. iPhone, iPad and Mac ask for the code from the wall; for Android and Windows the projector asks you, press OK to let them in.
- **Your own name for the projector**: Settings → System → Projector name. An empty name brings NOMVDIC X300 back.

## Bluetooth speaker

Power button → **Bluetooth speaker**, then choose the projector on the phone. The screen turns off by itself, the arrows adjust the sound, Back exits.

## Keyboard

It opens by itself in any text field. It is made for the arrows and OK, a mouse is not needed. Hold OK for a capital letter; hold OK on Delete to erase everything. The Search, Go or Done key finishes the input. Languages: Settings → System → **Keyboard languages**.

## Language

Settings → System → **Язык / Мова / Language**, the first line. It changes the language of the whole system: English, Ukrainian, Russian.
