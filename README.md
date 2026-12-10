# StreamTV

An Android TV / Google TV app that opens any website full screen on your TV, blocks ads and pop-ups, and lets you drive the page with the remote.

## What it does

- **Any website on the TV.** Type an address or a search on the home screen, or pick a favorite.
- **Remote pointer.** Arrow keys move a mouse pointer (it speeds up while you hold a key), OK clicks, and pushing the pointer against a screen edge scrolls the page.
- **Ad blocking.** Requests to ~100 known ad, pop-up and tracker networks are blocked, ad slots are hidden, and invisible "click-anywhere" overlays that open ads are removed.
- **Pop-up blocking.** New windows and pop-unders are dropped; links you click that stay on the same site still open.
- **Theater mode.** One button makes the page's main video fill the screen, even on sites with no full-screen button.
- **Media keys.** Play/Pause, Rewind and Fast-forward on the remote control the video.
- **My websites** on the home screen. Save sites under any name you like, either with the **+ Add website** tile (type a name and address) or with ★ Save in the toolbar while you're on a page. Select a tile to open it; hold OK on it to open, rename, change its address, move it to the front or remove it. Your list is kept on the TV between uses.
- Keeps the screen awake while it's open.

## Remote controls

| Button | Action |
|---|---|
| Arrows | Move the pointer (edges scroll the page) |
| OK | Click (hold for a long-press) |
| Up at the top of a page, or Menu | Open the toolbar (Back, Reload, Home, address, Theater mode, Pointer on/off, ★ Save, ads blocked) |
| Back | Close full screen → close toolbar → exit theater → previous page → home → exit app |
| Play/Pause, ⏪, ⏩ | Play/pause, jump back/forward 10 s |

Turn **Pointer: off** in the toolbar if you prefer moving between links with the arrows instead.

## Build it

**Easiest (no software needed):** upload everything in this folder, including the `.github` folder, to the top of a new GitHub repository. GitHub builds the APK automatically; download it from the **Actions** tab → latest "Build APK" run → **Artifacts** → StreamTV-apk.

**Or with Android Studio:**


1. Install [Android Studio](https://developer.android.com/studio).
2. **File → Open** and choose the `StreamTV` folder. Let Gradle sync (it downloads what it needs the first time).
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**. The APK lands in `app/build/outputs/apk/debug/app-debug.apk`.

## Install it on the TV

**Over Wi-Fi with adb (from your computer):**
1. On the TV: Settings → Device Preferences → About → click **Build** 7 times to unlock Developer options.
2. Settings → Device Preferences → Developer options → turn on **USB debugging** (and **Network debugging** if listed).
3. Find the TV's IP address (Settings → Network).
4. On the computer: `adb connect <TV-IP>:5555`, accept the prompt on the TV, then `adb install app-debug.apk`.

**Without a computer:** upload the APK to cloud storage, then on the TV install the free **Downloader** app, enter the link, and allow it to install unknown apps.

Or in Android Studio, once the TV shows up as a device after `adb connect`, just press **Run**.

## Block more ads

`app/src/main/assets/adblock_hosts.txt` is the block list. It also reads standard hosts files, so you can paste in a large public list (for example the StevenBlack unified hosts list) and rebuild.

## Limitations

- **Netflix, Disney+, Prime Video and other DRM services** won't play inside an embedded browser. Use their official TV apps.
- **YouTube's in-video ads** often come from the same servers as the videos themselves, so domain blocking can't remove all of them. Banner and pop-up ads on other sites are handled well.
- Theater mode and media keys reach videos inside cross-site frames only partly: theater mode can enlarge the frame, but play/pause can't reach into it. Use OK on the player's own controls there.
