# Logic Remote

Control Logic Pro on your Mac from an Android phone. Two native apps:

- **mac/**: a menu bar app (Swift). Creates paired virtual MIDI ports called "Logic Remote" for two-way communication with Logic Pro and listens for your phone.
- **android/**: the controller app (Kotlin, Jetpack Compose). Finds the Mac automatically on your Wi-Fi.

The phone shows large Stop, Play, and Record buttons, plus Master, Stereo Out, and Selected Track faders with Mute and Solo controls.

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

**Selected Track fader, Mute, and Solo** use Mackie Control feedback so the phone follows the selected channel strip. Configure Logic Pro once:

1. Start Logic Remote on the Mac.
2. In Logic Pro, open **Control Surfaces > Setup**, choose **New > Install**, and add **Mackie Control**.
3. Assign the Mackie Control MIDI input and output to the **Logic Remote** virtual ports.

The Selected Track strip follows Logic's selected channel strip within the active Mackie Control bank. The Master fader uses the MCU master fader. **Stereo Out fader, Master Mute/Solo, and Stereo Out Mute/Solo** use MIDI CC on channel 1; bind them using Learn Assignment (Cmd+L):

1. Click the Logic control you want to bind.
2. Move or tap its corresponding phone control.
3. Press Cmd+L again.

| Control | MIDI CC |
| --- | --- |
| Stereo Out fader | 21 |
| Master Mute / Stereo Out Mute | 40 / 41 |
| Master Solo / Stereo Out Solo | 50 / 51 |

Double-tap a fader to reset it to 0. The phone receives fader and button LED feedback from Logic; if no track is selected in the MCU bank, the Selected Track fader is disabled until a track is selected.

## How it works

The phone opens a bidirectional TCP connection to the Mac (port 48800, advertised over Bonjour as `_logicremote._tcp`).
Each message is one length byte followed by raw MIDI bytes. The Mac forwards the phone's permitted control and transport messages to Logic and relays Logic's Mackie Control feedback back to the phone.

There is no password, so anyone on your Wi-Fi who knows the protocol could send those messages. Use a network you trust.

## Building locally (optional)

- Mac app: install Xcode command line tools, then `cd mac && bash build_app.sh`
- Android: open the `android` folder in Android Studio and press Run
