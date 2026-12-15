# PhoneWheel

Use your Android phone as a controller for **Forza Horizon 4**, **EA FC / FIFA**, or any game that supports an Xbox controller on your Windows laptop.

- **Phone app:** pick a racing layout (tilt the phone, turn an on-screen wheel, or press steering arrows) with press-and-hold gas and brake buttons, or a full Xbox controller with both sticks and every button. Every layout's buttons can be moved, resized, hidden and remapped in the built-in editor. It can switch by itself when you open a racing game or another game on the laptop.
- **Laptop helper:** a small Windows program that receives the phone's input over your Wi-Fi and turns it into a virtual **Xbox 360 controller**, so the game thinks a real controller is plugged in.

## Download

**➡️ [Latest release](https://github.com/ananduep93/PhoneWheel/releases/latest)**: anyone can download from there, no GitHub account needed.

- **Android phone:** [PhoneWheel.apk](https://github.com/ananduep93/PhoneWheel/releases/latest/download/PhoneWheel.apk). Open it on the phone and allow installing from your browser or Files app when Android asks.
- **Windows laptop:**
  1. Install the free **ViGEmBus** driver first (one time only): [ViGEmBus_1.22.0_x64_x86_arm64.exe](https://github.com/ananduep93/PhoneWheel/releases/latest/download/ViGEmBus_1.22.0_x64_x86_arm64.exe). Run it, click through the installer, and restart if asked. It's the official installer, unchanged, copied onto every release so everything is in one place.
  2. Download [PhoneWheelHelper.exe](https://github.com/ananduep93/PhoneWheel/releases/latest/download/PhoneWheelHelper.exe) and open it. If Windows says *"Windows protected your PC"*, click **More info → Run anyway**. Allow it on **Private networks** when the firewall asks.

All three files are under **Assets** on the release page. Then open PhoneWheel on the phone, tap your laptop, and type the 6-digit code the helper shows. More detail is in [Setup](#setup-one-time) below.

> **Status:** built and compiled automatically by GitHub Actions. It has **not been tested with the real game yet**. If a button does the wrong thing in Forza, change it in Forza's *Settings → Controls* or tell me and I'll change the app.

---

## What you need

- Your Android phone (Android 8 or newer) and your Windows 10/11 laptop **on the same Wi-Fi** (or the phone's hotspot).
- The **ViGEmBus** driver on the laptop. It's what lets a program create a virtual Xbox controller. It's free and widely used (DS4Windows, Steam tools and others use it). Its author stopped updating it in 2023, but the last version still works on Windows 10 and 11.

## Setup (one time)

### 1. Download the files

From the [latest release](https://github.com/ananduep93/PhoneWheel/releases/latest), download `PhoneWheel.apk` (phone), and `ViGEmBus_1.22.0_x64_x86_arm64.exe` and `PhoneWheelHelper.exe` (laptop).
(Newer test builds are also under the **Actions** tab → latest green run → **Artifacts**, which needs a GitHub sign-in.)

### 2. Laptop

1. Install the ViGEmBus driver: run `ViGEmBus_1.22.0_x64_x86_arm64.exe` from the release, and restart the laptop if it asks. You only do this once.
2. Put `PhoneWheelHelper.exe` somewhere easy, for example your Desktop, and open it.
   - Windows SmartScreen may say "Windows protected your PC" because the file isn't signed. Click **More info → Run anyway**.
   - When **Windows Firewall** asks, tick **Private networks** and click **Allow access**. Without this, the phone can't reach the laptop.
3. The helper window shows a **6-digit pairing code** and says *Virtual Xbox 360 controller: ready*. If it says the driver isn't installed, do step 1 again.

### 3. Phone

1. Download `PhoneWheel.apk` on the phone (or copy it over by USB, Google Drive or Quick Share) and open it.
2. Android asks to allow installing apps from that source. Allow it, then tap **Install**.
3. Open **PhoneWheel**. On Android 17 and newer it asks to allow **Nearby devices**: tap **Allow**. Android uses that permission for any app that talks to devices on your Wi-Fi, and PhoneWheel can't reach the laptop without it.
4. It searches for your laptop. Tap it, type the 6-digit code from the helper window, and tap **Connect and drive**.

The helper window now shows your phone as connected, the round-trip time in milliseconds, and live bars for steering, gas and brake. Check those move before you start the game.

## Playing

1. Start the game on the laptop.
2. On the phone, tap the **layout button** in the top bar (it shows the layout's name) to choose how you want to play.
3. Leave **Switch by itself** on: when a racing game is in front on the laptop the phone shows your racing layout, and for any other game it shows the full controller. A layout you pick yourself stays until you open a different game.

### Layouts

| Layout | Steering | Best for |
|---|---|---|
| **Controller** | Both sticks, D-pad, A B X Y, LB RB, LT RT, View, Menu, Xbox, stick clicks | FIFA / EA FC and every non-racing game |
| **Tilt** | Tilt the phone like a wheel (tap **Recenter** while holding it straight) | Racing |
| **Wheel** | Turn the on-screen wheel with one thumb; it springs back when you let go | Racing |
| **Arrows** | Hold ◀ or ▶; slide between them without lifting | Racing, like mobile racing games |
| **Slide** | Slide your thumb along a bar | Racing on phones without a tilt sensor |

In the racing layouts **GAS** and **BRAKE** are big buttons: hold to press fully, let go to release. If you prefer the old slide pedals, turn on *Slide pedals* in Settings.

**Tilt sensitivity:** in the layout picker or Settings, 1 is calm and 10 is twitchy. The default (5) needs about 60° of tilt for full lock. Settings also has the gentle-middle curve, dead zone, smoothing and reverse steering.

### Customise buttons

While playing, tap **✎ Edit buttons** in the top bar. The editor opens for the layout on screen (each layout keeps its own arrangement):

- **Move:** drag any button, pedal, stick or steering control.
- **Resize:** tap it, then drag the orange dot in its corner, or use *Smaller* / *Bigger*.
- **Remap:** tap a button or pedal, then *Remap*, and pick any Xbox input (A B X Y, bumpers, triggers, View, Menu, Xbox, stick clicks, D-pad). Sticks can be the left or the right stick.
- **Rename:** *Rename* changes the text on a button.
- **Hide / Show:** hidden controls stay faded in the editor so you can bring them back.
- **+ Add button:** adds an extra button (for example a second handbrake); added buttons can be deleted.
- **Reset** puts that layout back to how it came, **Save** keeps your changes, **Cancel** leaves them.

Nothing is sent to the laptop while the editor is open. *Gas on the left* in Settings still swaps the two pedals.

### Racing buttons (Forza Horizon 4 defaults)

| On the phone | Xbox button | Forza Horizon 4 |
|---|---|---|
| Steering | Left stick (left/right) | Steer |
| GAS | Right trigger | Accelerate |
| BRAKE | Left trigger | Brake / reverse |
| HANDBRAKE | A | Handbrake |
| Gear + / Gear − | B / X | Shift up / down (manual gears) |
| Rewind | Y | Rewind |
| Camera | RB | Change camera |
| Clutch | LB | Clutch |
| Horn | Left stick click | Horn |
| Look back | Right stick click | Look back |
| ▲ ▼ ◀ ▶ | D-pad | Menus, ANNA, etc. |
| Map / Pause | View / Menu | Map / Pause menu |

### FIFA / EA FC

Choose **Controller** (or let it switch by itself). Every Xbox control is there, in the usual places: left stick to move, right stick for skill moves, A pass, X shoot, B long ball, Y through ball, RT sprint, LB/RB/LT for the game's modifiers, D-pad for tactics. The sticks start where your thumb lands, so you don't have to hit them exactly (turn this off in Settings if you prefer fixed sticks).

**Stick sensitivity:** Settings → Controller has a sensitivity (1 calm to 10 twitchy) and a gentle-middle curve for each stick. Sensitivity sets how far your thumb moves for a full push; the ring around your thumb shows that distance. The right stick starts calmer (4, about 1.6 cm) than the left (7, about 1 cm), because camera and skill moves need fine control.

### How the laptop knows the game

The helper looks at which app is in front once a second. It has a list of racing games (Forza, Need for Speed, The Crew, F1, Dirt, Assetto Corsa, BeamNG and more) and football games (EA FC, FIFA, eFootball). Any other app that fills the whole screen counts as a game, so the phone shows the full controller.

If your game is sorted wrong: open the game, come back to the helper window and press **Count last game as racing** or **Count it as not racing**. **Edit game list** opens the list in Notepad (`%AppData%\PhoneWheel\games.txt`): one game per line by its name in Task Manager → Details, without `.exe`, like `racing: ForzaHorizon4`. A `*` at the end matches any name that starts with it.

**Safety:** if the phone stops sending (app closed, screen off, Wi-Fi drop), the helper lets go of every stick, trigger and button within 0.3 seconds so the car doesn't keep driving. Changing layouts also lets go of everything first.

## Updates

The phone app checks GitHub for a newer release when it opens, and you can check any time with **Check for updates** on the first screen. When there is one, tap **Update**: it downloads the new `PhoneWheel.apk` and opens Android's install screen. The first time, Android asks to allow installs from PhoneWheel: allow it, come back, and tap **Update** again. Your settings are kept.

The laptop helper updates itself too, from v1.2.0 on: when it opens it checks for a newer release, and **Update now** downloads the new `PhoneWheelHelper.exe`, puts it in place of the old one and restarts (your phone then connects again with the new code). You can also press **Check for updates** any time. Keep the helper in a folder you can change, like Desktop, Documents or Downloads, so it doesn't need admin rights to update.

To get v1.2.0 itself, download the new helper by hand once, like the phone's first updater version. A v1.2 phone tells you if the helper is too old; an old phone still works with a new helper, just without layouts.

The updater came in v1.1.0, so install that version by hand once. Builds from the Actions tab are "dev" builds: they don't check on their own when opened, but **Check for updates** still works.

## Troubleshooting

- **"Couldn't connect: sendto failed: EPERM (Operation not permitted)":** this was Android 17 blocking the app from your Wi-Fi in v1.0.0. Install v1.1.0 or newer and allow **Nearby devices** when it asks. If you said no: Settings → Apps → PhoneWheel → Permissions → Nearby devices → Allow. If it still says Android blocked the connection, turn off any VPN, firewall or ad-blocker app, and check Wi-Fi data isn't turned off for PhoneWheel in its app settings.
- **College, office or public Wi-Fi:** many of these stop devices from talking to each other, so the laptop never answers. Turn on your phone's hotspot, connect the laptop to it, and use the address the helper shows then.
- **The phone doesn't find the laptop:** check both are on the same Wi-Fi, the helper is open, and the firewall allowed it. You can also type the laptop's address (shown in the helper window, like `192.168.1.10`) on the phone.
  If you clicked *Cancel* on the firewall prompt: Windows Settings → Privacy & security → Windows Security → Firewall & network protection → *Allow an app through firewall* → tick **PhoneWheelHelper** for Private.
  If your Wi-Fi is set as a *Public* network in Windows, either set it to *Private* (Settings → Network & internet → Wi-Fi → your network) or also tick Public for the helper.
- **"Wrong code":** each code works once and changes after 5 wrong tries. Type the code the helper shows now.
- **"Another copy of PhoneWheel Helper is already open" (or "Wrong code" with the right code):** two helpers are running and the phone is talking to the other one. Press **Close the other copy** in the helper window, or end every *PhoneWheelHelper* in Task Manager and open the helper once.
- **"The helper on your laptop is older than this app":** download the new PhoneWheelHelper.exe from the latest release, close the old helper, open the new one, and connect again.
- **The phone doesn't switch layouts:** check *Switch by itself* is on in the layout picker, and that the helper shows the game in front. If it shows the wrong kind, use the helper's buttons or game list (see above).
- **Steering is too sensitive:** lower *Tilt sensitivity*, or raise *Smoothing* or the *Gentle middle* curve.
- **A stick is too sensitive (camera spins, can't aim):** in Settings → Controller, lower that stick's sensitivity or raise its gentle-middle curve.
- **Steering goes the wrong way:** Settings → *Reverse steering direction*.
- **Laggy:** stay close to the router, use 5 GHz Wi-Fi, and keep the laptop in Performance mode. The helper shows the round trip: under about 20 ms is good.
- **Forza doesn't react:** check the helper says the virtual controller is ready. You can also press Win+R, type `joy.cpl` and see the "Controller (XBOX 360 For Windows)" respond to the phone.

## How it works

```
Phone (Kotlin, Jetpack Compose)             Laptop (C#, .NET 10, WinForms)
 tilt sensor + touch pedals/buttons          PhoneWheelHelper.exe
        │   UDP, 60 messages/second, port 47811        │
        └──────────────────────────────────────────────▶ checks pairing token
                                                        │ → ViGEmBus virtual Xbox 360 pad
        ◀──── tiny "ack" back for each message ──────── │   (game reads it like a real pad)
```

- **Discovery:** the phone broadcasts a "who's there?" on UDP port 47810; the helper answers with the laptop's name.
- **Pairing:** the phone sends the 6-digit code. If it matches, the helper gives the phone a random 8-byte token, and only messages from that phone's IP with that token are accepted. This keeps other people on the same Wi-Fi from driving your car. It is not encryption, so use it on your home network.
- **Playing:** every 16 ms the phone sends 36 bytes: both sticks, both triggers, the buttons, the layout and a sequence number. Old or out-of-order messages are dropped. The laptop answers each one with its time (for the round trip), the kind of game in front with its name, and the game's rumble.
- **Versions:** a v1.2 phone adds "|2" when pairing and the helper answers with its version, so a new phone and an old helper notice the mismatch. Old phones (28-byte messages) still work with the new helper.

Code: `android/` (phone app) and `windows/PhoneWheelHelper/` (laptop helper). The message format is described at the top of `Protocol.kt` and `Protocol.cs`, which must stay in step.

### Publishing a new version

On GitHub: **Releases → Draft a new release → Choose a tag** → type a new version like `v1.1.0` → **Create new tag** → **Publish release**. A few minutes later GitHub Actions attaches `PhoneWheel.apk`, `PhoneWheelHelper.exe`, the ViGEmBus driver installer and its license to it automatically.

The tag sets the app's version (`v1.2.3` becomes version 1.2.3, code 10203), and phones offer the update only when the number is higher than theirs. So use a higher number every time, in the form `v1.2.3`. Whatever you write in the release description shows in the app's update message.

To re-attach the files to a release that already exists: **Actions → Build → Run workflow**, and type its tag (like `v1.0.0`) in **Release tag**.

### Building yourself

- Phone: open `android/` in Android Studio, or run `./gradlew assembleRelease` in `android/`.
- Laptop: install the .NET 10 SDK, then `dotnet run --project windows/PhoneWheelHelper`.

`android/app/ci-debug.keystore` is a throwaway signing key kept in the repo so every build installs over the last one. Don't use it for anything you publish.

## Third-party software

The ViGEmBus driver installer attached to each release is the official, unmodified `ViGEmBus_1.22.0_x64_x86_arm64.exe` from [nefarius/ViGEmBus](https://github.com/nefarius/ViGEmBus/releases/tag/v1.22.0), Copyright (c) 2016-2020, Nefarius Software Solutions e.U. It is redistributed under the BSD 3-Clause License, whose full text is attached to each release as `ViGEmBus-LICENSE.txt`. PhoneWheel is not made by or endorsed by Nefarius Software Solutions.
