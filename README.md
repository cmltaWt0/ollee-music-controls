# Ollee music controls

Music controls on an Ollee Watch for the phone's players and, through KDE
Connect, the laptop's.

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
