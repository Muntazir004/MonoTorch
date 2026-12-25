# Mono Torch

A small open-source black and white torch app for Android 8+, written for the Infinix Note 50 4G.
Plain Java, no third-party libraries, no internet permission, no ads.

## Features

- Modes: Steady, Blink (1-100 per second), SOS, Double flash
- 10-position intensity dial (needs Android 13+ and a phone whose flash exposes brightness control)
- Notification banner: on/off, mode, intensity, speed
- Home screen widget with its own settings, plus a Quick Settings tile
- Button shortcut from the lock screen with any combination you choose
- Animations can be switched off

## Get the APK (free, using GitHub)

1. Put these files in a GitHub repository, on the `main` branch. The `.github` folder must be included.
2. Open the **Actions** tab and wait for **Build APK** to turn green.
3. Open **Releases** on your phone and download `MonoTorch.apk`.
4. Allow "install unknown apps" for your browser when Android asks.

## First-time setup on Infinix (XOS)

1. Open Mono Torch and allow notifications.
2. **Shortcut** tab: enable the accessibility service. If it is greyed out as a restricted setting,
   open App info, tap the three dots, choose **Allow restricted settings**, then enable it.
3. Allow background (unrestricted battery) use.
4. Turn on Auto-start for Mono Torch and lock it in recent apps. Menu names differ between XOS versions.
5. Turn off the "press power twice to open camera" gesture if you use a Power combination.

## Test checklist

| Test | How |
|---|---|
| Lock screen, screen on | Lock, wake the screen, press your volume combination |
| Screen off | Lock, leave the screen black, press your volume combination |
| Power | Press Power three times at a steady, quick pace |
| After reboot | Restart and repeat the three tests above |
| Intensity | Move the dial from 1 to 10 while the light is on |

The **Shortcut** tab keeps a log of what the app detected.

## Limits set by Android

- Power pressed **together** with a volume button is reserved by the system. Use "Volume then Power".
- Apps cannot read the Power button directly, so it is counted from the screen turning on and off.
- Screen-off volume keys use a media session. Some phone makers block this; test it on your phone.
- The LED's real blink speed is limited by the camera hardware. The app shows the measured speed.

## Signing key

`app/personal.keystore` is locked with a password that is not stored in this repository.
Add it as an Actions secret named `SIGNING_PASSWORD` so that new builds install over old ones.
Without the secret each build gets a temporary key, and you must uninstall the old app before updating.
If you fork this project, make your own key.

## License

MIT, see `LICENSE`.
