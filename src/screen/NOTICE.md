# X300 Screen: licence and authors

This application shows the screen of a phone, tablet or computer on the NOMVDIC X300. It is the only part of this repository that is **not** under MIT: X300 Screen is free software under the [GNU General Public License, version 3](COPYING).

The AirPlay protocol comes ready in `lib/arm64-v8a`, unchanged, from the application **LiteCast 0.3.7**:

- [LiteCast](https://github.com/Jaqennn/LiteCast), GPL-3.0. Complete source of these libraries, with the scripts to build them: [version 0.3.7, commit 09946b7](https://github.com/Jaqennn/LiteCast/tree/09946b7728a77b39d8191139c295b0598183db6d). Authors and licences of its parts (OpenSSL, FFmpeg, libplist, Oboe and others): [THIRD_PARTY_NOTICES](https://github.com/Jaqennn/LiteCast/blob/09946b7728a77b39d8191139c295b0598183db6d/THIRD_PARTY_NOTICES.md).
- LiteCast is based on [android-airplay-server](https://github.com/jqssun/android-airplay-server) by jqssun, and that is based on [UxPlay](https://github.com/FDH2/UxPlay).

The class `io.github.jqssun.airplay.bridge.NativeBridge` keeps its name, because the library looks for it.

Everything else, that is the screen, video and sound output and the Miracast receiver, is written for this project by fenn1ks, 2026.

AirPlay, iPhone, Miracast and other names belong to their owners. This application is not made or approved by them.
