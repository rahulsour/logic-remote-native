# Logic Remote

Control Logic Pro on your Mac from an Android phone. Two native apps:

- **mac/**: a menu bar app (Swift). Creates paired virtual MIDI ports called "Logic Remote" for two-way communication with Logic Pro and listens for your phone.
- **android/**: the controller app (Kotlin, Jetpack Compose). Finds the Mac automatically on your Wi-Fi.

The phone provides a banked eight-channel Mackie Control mixer with a Master fader, per-track fader/Mute/Solo/Record Arm/Select, transport and cycle, assignment modes for track/send/pan/plugin/EQ/instrument, selected-strip V-Pot controls, automation modes, and marker controls. The Android UI and both app icons use a monochrome, dot-grid visual style with red control accents.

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

All mixer, transport, encoder, automation, and navigation controls use the Mackie Control protocol; there are no per-button MIDI Learn assignments. Configure Logic Pro once:

1. Start Logic Remote on the Mac.
2. In Logic Pro, open **Control Surfaces > Setup**, choose **New > Install**, and add **Mackie Control**.
3. Assign the Mackie Control MIDI input and output to the **Logic Remote** virtual ports.

The eight track strips follow Logic's current Mackie Control bank. The master fader and each strip's Mute, Solo, Record Arm, Select, fader, and V-Pot use the surface's native controls. Logic feedback drives fader positions, button states, active strip, assignment mode, and automation mode; Mute/Solo indicators are not guessed optimistically by the phone. Use the bank/channel buttons to navigate, and tap a strip's name to select it in Logic.

The Track, Send, Pan, Plug-in, EQ, and Instrument buttons switch Logic's MCU assignment mode; the encoder controls then turn or press the selected strip's V-Pot. Available parameters and automation behavior depend on Logic's current selection and project. The app does not promise direct control of every individual plug-in parameter; Logic exposes the currently assigned parameter through its control-surface mode.

## How it works

The phone opens a bidirectional TCP connection to the Mac (port 48800, advertised over Bonjour as `_logicremote._tcp`).
Each message is one length byte followed by raw MIDI bytes. The Mac forwards the phone's permitted control and transport messages to Logic and relays Logic's Mackie Control feedback back to the phone.

There is no password, so anyone on your Wi-Fi who knows the protocol could send those messages. Use a network you trust.

## Building locally (optional)

- Mac app: install Xcode command line tools, then `cd mac && bash build_app.sh`
- Android: open the `android` folder in Android Studio and press Run
