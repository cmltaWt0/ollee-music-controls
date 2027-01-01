# Ollee music controls

Music controls on an Ollee Watch for the phone's players and, through KDE
Connect, the laptop's.

> [!NOTE]
> This is a developer-only version for now. It isn't available on Google Play,
> and there is no ready-made APK: you need to build the Android app yourself and
> install it with `adb`. See [Install](#install).

| Playing on the laptop | Track title scrolling | Paused on the phone |
|---|---|---|
| <img src="docs/laptop-playing.png" width="240" alt="Watch showing PLAY with the LAP indicator lit"> | <img src="docs/title.png" width="240" alt="Watch showing the first six letters of Stereo Hearts"> | <img src="docs/phone-paused.png" width="240" alt="Watch showing PAUSE"> |

Screenshots from the [Ollee Watch Forge emulator](https://github.com/olleewatch/forge_emulator).

    watch/music.js  --Forge BLE service-->  bridge/ (Android)  -->  media sessions

- `watch/music.js`: the Forge app.

  | Button | Tap | Hold |
  |---|---|---|
  | A | play/pause | switch player |
  | L | next | previous |

  LAP is lit while the laptop is being controlled. A player picked by hand stays
  picked until the watch app is closed.
- `bridge/`: the Android app. It needs notification access, because Android only
  lets notification listeners control other apps' media. It filters out every
  notification and has no internet permission.

## Install

You need an Ollee Watch with Forge (firmware 00.01.13 or later), the official
Ollee app, and a phone with Android 13 or later. Tested on a Pixel 8 with
Android 17.

### 1. Watch app

1. Copy `watch/music.js` to the phone.
2. In the Ollee app, open **Settings > Forge Apps > Load from file** and pick it.
3. Choose a Forge slot (A, B or C) and send it to the watch.

Until the bridge is running, the watch app shows `no APP`.

### 2. Bridge app

[Build the APK](#build), then install it with
[adb](https://developer.android.com/tools/adb). Opening the APK on the phone may
not work: Android can block sideloaded apps that ask for notification access.

To install over Wi-Fi, with the phone and computer on the same network:

1. On the phone, open **Settings > About phone** and tap **Build number** 7 times.
2. In **Settings > System > Developer options**, turn on **Wireless debugging**
   and open it.
3. Tap **Pair device with pairing code**, and use the address and code it shows:

       adb pair <ip>:<pairing port> <code>

4. Connect with the address on the main Wireless debugging screen (its port is
   different), then install:

       adb connect <ip>:<port>
       adb install -r bridge/app/build/outputs/apk/debug/app-debug.apk

Turn Wireless debugging off again when you're done.

### 3. Set up the bridge

Open **Ollee Music Bridge** and follow its buttons:

1. **Allow Bluetooth**.
2. **Allow media control**: turn on Ollee Music Bridge in the list. If Android
   says the setting is restricted, open the app's App info, tap
   **⋮ > Allow restricted settings**, and try again.
3. **Choose watch**: let the Ollee app connect to the watch first, so that it
   appears in the list.

**Test play/pause** checks media control without the watch.

### 4. Laptop (optional)

Pair the phone and laptop with [KDE Connect](https://kdeconnect.kde.org/), and
keep its media control notification enabled on the phone. The laptop's player
then shows up like any other player.

### Troubleshooting

| Watch shows | Meaning |
|---|---|
| `no bt` | no phone is connected to the watch |
| `no APP` | the phone is connected, but the bridge didn't answer |
| `nonE` | there is no player to control |

The log at the bottom of the bridge app shows each message to and from the watch.

## Build

    cd bridge && ./gradlew testDebugUnitTest lintDebug assembleDebug

Needs JDK 17 and the Android SDK (path in `bridge/local.properties`). On ARM
Linux, the SDK's x86 `aapt2` needs box64 or FEX.
The APK is `bridge/app/build/outputs/apk/debug/app-debug.apk`.

## Messages

| Direction | Message | Meaning |
|---|---|---|
| watch -> phone | `?` | app opened, send the state |
| | `P` | play/pause |
| | `N` `B` | next, previous |
| | `W` | switch player |
| | `X` | app closed, stop sending updates |
| phone -> watch | `H` | bridge ready |
| | `K` | press received |
| | `S1P` `S0L` `S-` | playing or paused, on phone or laptop; no player |
| | `T...` `U...` | title, and the rest of it (20 bytes per message) |

## License

[MIT](LICENSE)
