# How to test on your phone

The emulator on the PC has no real proximity sensor, no pocket motion and no person in front of its
camera, so these parts need a real Android phone (Android 8.0 or newer):
Touch-to-Score (proximity), pocket mode (motion), hold sensor (tilt), vibration feel, and camera mode.

## 1. Turn on USB debugging (once)
1. Settings → About phone → tap **Build number** 7 times (enter your PIN). "You are now a developer".
2. Settings → System → **Developer options** → turn on **USB debugging**.
3. Plug the phone into the PC with a USB data cable. On the phone, allow "USB debugging" for this computer.

## 2. Install the app
Either:
- **Android Studio**: open `ESF-Calisthenics`, pick your phone in the device list at the top, press **Run** ▶.
- **Command line** (PowerShell, from the project folder):
  ```powershell
  & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices
  ```
  ```powershell
  & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
  ```
  (If both the emulator and the phone are connected, add `-d` after `adb.exe` to pick the phone.)

Or copy `app-debug.apk` to the phone and open it (allow "install unknown apps" for your file manager).

## 3. What to try
| Mode | Set-up | What should happen |
|---|---|---|
| Touch-to-Score (push-ups) | Phone flat on the floor under your face, screen up. Remove thick screen protectors if hover doesn't register. | Beeps 2-1-1; bringing your face near the top of the phone on the high beep scores Perfect/Good; bouncing or rushing scores Miss; 2 misses in a row end the set. |
| Pocket (pull-ups, dips, squats, burpees) | Tap Start, then put the phone in a tight front pocket (one leg at a time: the pocket of the leg that works) within 5 s. Hold still until it buzzes twice. Media volume up. | The screen goes dark in the pocket. One short beep and buzz for each full rep, a lower double buzz for a half rep, a kick or a swing. Two of those in a row after a good rep, or 10 s without a rep, end the set with a long buzz. If it felt nothing it says "Nothing measured", never a 0. |
| Hold sensor (L-sit, hollow) | Phone flat on thigh or torso, 2 s still calibration. | Clock runs only inside ±12° of the calibrated position; 2 drifts end the hold. |
| Camera (any test) | Phone on the floor 2–3 m away, side-on, whole body in view, good light. | Skeleton turns green when framed, 3-s countdown, reps counted from joint angles. |

The orange **Debug simulator** card on the pre-test screen appears in debug builds only; leave it on
"Real sensor" / "Real camera" when testing on the phone. Simulated sets are never saved.

## Emulator camera with the PC webcam
The emulator's back camera is set to the PC webcam (`hw.camera.back=webcam0` in
`%USERPROFILE%\.android\avd\Pixel_6_Pro.avd\config.ini`; original saved as `config.ini.backup-2026-12-22`).
It takes effect after a **cold boot**: Device Manager → ⋮ next to Pixel 6 Pro → Cold Boot Now.
To undo, copy the backup over `config.ini`.
