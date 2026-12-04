# Fire TV device change log

Every change made to the Fire TV (192.168.0.101, `AFTKRT`, Fire OS 8.1.8.6), with how to undo it.
A snapshot is taken before and after each change: `docs/firetv/device-snapshots/`.

| Date | Change | Why | Undo |
| --- | --- | --- | --- |
| 2026-11-27 | Uninstalled user app `com.nuvio.app` 0.4.2 | User request: the old official Nuvio never worked on the stick. It is replaced by the `dev.drewett.vista.nuvio` fork. | Reinstall the official APK if ever wanted |
| 2026-11-27 | `pm disable-user --user 0 com.amazon.tv.forcedotaupdater.v2` | User request: no Amazon updates. This package forces/prompts OTA installs. | `adb shell pm enable com.amazon.tv.forcedotaupdater.v2` |
| 2026-11-27 | **Attempted, refused:** `pm disable-user com.amazon.device.software.ota` | Fire OS: `SecurityException: Cannot disable a protected package` | Nothing to undo |
| 2026-11-27 | Installed Vista `dev.drewett.vista` (release) | The launcher | `adb uninstall dev.drewett.vista` |
| 2026-11-27 | `pm grant dev.drewett.vista WRITE_SECURE_SETTINGS` + enabled `VistaAccessibilityService` | Home redirect with self-heal (user-approved). Measured: Vista in front 230–330 ms after Amazon home starts (3/3). | `RECOVERY.md` §1 |
| 2026-11-27 | `pm grant dev.drewett.vista READ_TV_LISTINGS` | Same grant as the onn: read SmartTube/Nuvio channels | `pm revoke …` |
| 2026-11-27 | Copied connections from the onn (`scripts/Transfer-Connections.ps1`): Music, Immich, calendar, LG TV, weather, appearance, and the Trakt setup/library (no Trakt sign-in) | One set of connections on both TVs | Clear Vista's data in Settings → Applications, or uninstall |

## Amazon updates: current state and remaining gap

- **Done:** the forced-update prompt and installer helper (`forcedotaupdater.v2`) is disabled.
- **Not blockable on the device without root:** `com.amazon.device.software.ota` (the OTA download and install service) is a protected package. It can still download and install updates, typically while the stick is idle.
- **To fully block updates, use the router.** Block the Amazon update hosts in your router's DNS or firewall, or in Pi-hole or AdGuard if you run one. Hostnames reported in community block lists (not verified by us):
  - `softwareupdates.amazon.com`
  - `updates.amazon.com`
  - `amzdigitaldownloads.edgesuite.net`
  - `amzdigital-a.akamaihd.net`

  Block these **only for the Fire TV's IP** if your router allows per-device rules; other Amazon devices and app downloads may share hosts. This change is reversible by removing the rule.
- **Check:** Settings → My Fire TV → About → Check for Updates should fail or find nothing. Re-check `getprop ro.build.version.name` after a few days (it should stay `Fire OS 8.1.8.6`).
- **Trade-off:** no security fixes. Some Amazon apps (Prime Video, Appstore) may eventually ask for a newer Fire OS.

## Hisense 75U6SF Fire TV (192.168.0.247, `AFTCIBFBD1`, Fire OS 8.1.7.1)

Set up 2026-12-03 from the Linux PC. No snapshots were taken (`snapshot.ps1` is Windows-only).

| Date | Change | Why | Undo |
| --- | --- | --- | --- |
| 2026-12-03 | Enabled Developer Options › ADB debugging; authorized the Linux PC's key | Device control from the PC (also used by the PC's wake-on-resume service) | Turn ADB debugging off; Revoke USB debugging authorizations |
| 2026-12-03 | Installed and then uninstalled Home on Fire 1.5.2 | Tried before finding `firetv-support`; conflicts with Vista's redirect | Nothing to undo |
| 2026-12-03 | Installed Vista (`firetv-support`), granted `READ_TV_LISTINGS`, `SYSTEM_ALERT_WINDOW` (appops), notification listener, `WRITE_SECURE_SETTINGS`; enabled `VistaAccessibilityService` | Launcher + Home redirect, as on the stick | `RECOVERY.md` §1; `adb uninstall dev.drewett.vista` |
| 2026-12-03 | Installed the Nuvio fork `dev.drewett.vista.nuvio` (armeabi-v7a, built on the Linux PC with debug signing; account settings re-read from the official 1.1.1 APK into the ignored `local.properties`, per `NUVIO_SHELL.md`) | Home destination | `adb uninstall dev.drewett.vista.nuvio`. Note: the Windows PC's build has a different signing key, so installing over it needs an uninstall first |
| 2026-12-03 | Input names: HDMI 3 → "Game Console", HDMI 4 → "PlayStation" | Fire OS only offers preset names, no free text | Settings › Inputs › (input) › Options › Change Device Name |
| 2026-12-03 | **Attempted, not working:** remote app buttons → HDMI 1–4 | (1) Fire OS's adbd closes connections from apps on the TV itself (127.0.0.1 and its LAN address: EOF at A_CNXN), so in-app ADB (dadb) can't send `KEYCODE_TV_INPUT_HDMI_n`. (2) `InputSwitchReceiver` (`switch_input_action=switchToInputId`, `switch_input_id`) refuses senders without Amazon's permission. (3) The APP_1–4 keys never reach accessibility key filters; only APP_1 (Netflix) is recognisable from window events, because `AppLaunchActivity` raises none and Fire hides usage events from apps. Code kept in `git stash` "firetv remote HDMI buttons attempt" | Nothing to undo (`GET_USAGE_STATS` appop reset to default) |
| 2026-12-03 | Rail actions **Steam Machine** (HDMI 3) and **PlayStation** (HDMI 4) in Vista and the Nuvio fork, Fire TV smart TVs only (`FireTvInputSwitch`). Vista opens Amazon's home with the Home redirect held, then its accessibility service (now `canRetrieveWindowContent`, used only for this) presses the Inputs tab and the input's tile ("Game Console" / "PlayStation"). Amazon's own player shows the input, so game mode and VRR behave normally | The only route open to apps: `PassthroughPlayerActivity`/`tvinput://tunenow` need `TUNE_INPUT`, and `GameBoardInputSwitchActivity` needs `SET_UPDATE_INPUT_STATE` | Rebuild without them; nothing on the device |
