# Logic Remote

Control Logic Pro on your Mac from an Android phone. Two native apps:

- **mac/**: a menu bar app (Swift). Creates a MIDI input called "Logic Remote" and listens for your phone.
- **android/**: the controller app (Kotlin, Jetpack Compose). Finds the Mac automatically on your Wi-Fi.

The phone shows transport buttons (Rewind, Stop, Play, Record, Fast-forward), 8 faders with Mute and Solo, and Cycle, Metronome, Undo, Redo, and marker buttons.

## Get the apps built (no Xcode or Android Studio needed)

1. Create a GitHub repository and push this folder to it.
2. Open the **Actions** tab. The "Build apps" workflow runs on every push (or press "Run workflow").
3. When it finishes, open the run and download the two artifacts:
   - `LogicRemote-android-apk`: contains `app-debug.apk`
   - `LogicRemote-mac-app`: contains `LogicRemote.zip`

If a job fails, open it and copy the red error lines. That is the fastest way to fix the code.

## Install

**Android:** copy `app-debug.apk` to the phone, open it, and allow "install unknown apps" when asked.

**Mac:** unzip `LogicRemote.zip`, move `LogicRemote.app` to Applications. The app is not notarized, so the first time:
right-click it, choose Open, then Open again. If macOS still refuses, run in Terminal:

```bash
xattr -cr /Applications/LogicRemote.app
```

A slider icon appears in the menu bar. Allow incoming connections if macOS asks.

## Use it

1. Mac and phone on the same Wi-Fi (not a guest network that isolates devices).
2. Start Logic Remote on the Mac, then open the app on the phone. The dot turns green when connected.
3. If it says "Looking for your Mac" for more than a few seconds, tap the status bar and type the Mac's IP address
   (System Settings > Wi-Fi > Details).

## Logic Pro setup

**Transport buttons** use MIDI Machine Control. In Logic: File > Project Settings > Synchronization > MIDI,
turn on **Listen to MMC Input**.

**Everything else** sends MIDI CC on channel 1. Bind each control with Learn Assignment:

1. Logic Pro > Control Surfaces > Learn Assignment (Cmd+L)
2. Click the Logic control (a channel fader, a mute button, a key command)
3. Move or tap the matching control on the phone
4. Press Cmd+L again

| Control | MIDI CC |
| --- | --- |
| Faders 1-8 | 20-27 |
| Mute 1-8 | 40-47 |
| Solo 1-8 | 50-57 |
| Cycle | 80 |
| Metronome | 81 |
| Undo | 82 |
| Redo | 83 |
| Previous marker | 84 |
| Next marker | 85 |

Double-tap a fader to reset it to 0.

## How it works

The phone opens a TCP connection to the Mac (port 48800, advertised over Bonjour as `_logicremote._tcp`).
Each message is one length byte followed by raw MIDI bytes. The Mac app only forwards note on/off, control change,
and the five MMC transport commands, and drops everything else.

There is no password, so anyone on your Wi-Fi who knows the protocol could send those messages. Use a network you trust.

## Building locally (optional)

- Mac app: install Xcode command line tools, then `cd mac && bash build_app.sh`
- Android: open the `android` folder in Android Studio and press Run
