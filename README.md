# SnipDroid

SnipDroid is an Android text expander in the spirit of [BeefText](https://github.com/xmichelo/Beeftext). Type a short keyword, such as `;brb`, and the phrase you saved is written in its place. Your keyboard stays the one you already use.

Shortcuts live on the phone. Nothing is uploaded.

## Install

1. Download `distribution/SnipDroid-1.0.0.apk` (or the APK attached to a GitHub Actions run).
2. Open it on the phone and allow installation from your file manager or browser.
3. Open SnipDroid. The first launch includes a few example shortcuts you can delete from the menu.
4. Turn on expansion:
   - On Android 13 and newer, open **App info** (also linked from **How shortcuts work**), tap the menu, and choose **Allow restricted settings** if Android has locked the switch.
   - Then open **Settings → Accessibility → SnipDroid** and turn it on.

The app asks only for the vibrate permission, so a successful shortcut can give a short tap. It does not use the internet.

## Use a shortcut

A keyword that contains a symbol, such as `;brb` or `;email`, expands as soon as you finish typing it. That is the reliable trigger on a phone, because a semicolon almost never appears in the middle of a normal word.

A keyword made only of letters, such as `brb`, waits for Space, Enter, or Tab. That keeps it from firing while you are still typing a longer word. If a longer keyword starts with the one you just typed (`;gb` and `;gba`), press Space to choose the shorter one.

The space you typed stays after the snippet. You can change that, and the other switches, under **Expansion** in the menu.

Inside SnipDroid, **How shortcuts work** has a practice box that expands even before Accessibility is on, and a second box that is filled by the same service other apps use.

Tap a card to copy the snippet. Use the pencil to edit it, and hold a card for more actions. **+ Add snippet** creates one. Groups, search, and the full list are on the home screen.

## Bring shortcuts over from BeefText

SnipDroid reads the JSON combo list BeefText writes, including version 10 and older exports.

1. In BeefText, export the shortcuts as JSON. A file name that ends in `.csv` is the spreadsheet export; SnipDroid can read a simple keyword/snippet CSV too, but JSON keeps groups and dates.
2. For groups, copy the full combo list. On Windows it is usually `%APPDATA%\beeftext\comboList.json`. The Export menu often leaves groups out.
3. Send the file to the phone and choose **Import BeefText JSON**. You can add new shortcuts, overwrite ones with the same keyword, or replace the whole library.
4. You can also share a `.json` file into SnipDroid from another app.

`samples/beeftext-export.json` is a small file you can import to try the flow. Export from SnipDroid writes the same format, so the file can go back to BeefText.

HTML snippets are stored as plain text. `#{powershell}` and `#{shortcut}` stay as written, because those actions cannot run on Android.

These BeefText variables are filled in when the shortcut expands:

| Variable | What it becomes |
| --- | --- |
| `#{date}`, `#{time}`, `#{dateTime}` | Today, the clock, or both |
| `#{dateTime:yyyy-MM-dd HH:mm}` | A Qt-style date pattern |
| `#{dateTime:+1d-1y+2h:yyyy-MM-dd HH:mm:ss}` | A shifted date. Units are `y M w d h m s z`, and each shift needs a sign |
| `#{cursor}` | Where the caret lands |
| `#{clipboard}` | Current clipboard text. Android often blocks this from an accessibility service, and then it is left empty |
| `#{combo:keyword}`, `#{lower:keyword}`, `#{upper:keyword}` | Another shortcut, optionally in lower or upper case |
| `#{input:prompt}` | A small prompt before the text is inserted |
| `#{envVar:NAME}` | An environment variable, when the process can see it |
| `#{key:tab}`, `#{key:enter}`, `#{key:space}`, arrows, home, end, delete | That character, optionally with a count (`#{key:left:2}`). Function keys and modifiers are skipped |

## Privacy

The accessibility service listens for text changes in the field you are editing so it can see a finished keyword. It skips password fields. It does not read other apps' screens for any other purpose, and the library never leaves the phone except when you export or share it yourself.

## Build

You need JDK 17 and Android SDK 35.

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :core:test :app:assembleRelease
```

The release APK is `app/build/outputs/apk/release/app-release.apk`.

Release builds are signed with `distribution/quicksnippet-release.jks` (alias `quicksnippet`, store and key password `quicksnippet`). That key is published so a later sideload can install over this one. Do not upload an app signed with it to the Play Store, and do not treat the signature as a private identity. Generate your own keystore if you ship a build people should trust as yours.

## Colors

| Token | Hex | Use |
| --- | --- | --- |
| TB Signature Teal | `#00B8B8` | Brand, buttons, keywords |
| Abyssal Teal | `#063D43` | Panels |
| Deep Reef | `#0B5359` | Inactive controls |
| Lagoon Teal | `#14777A` | Secondary surfaces |
| Sunken Gold | `#FFCC33` | Active controls and warnings |
| Antique Gold | `#D9A928` | Small highlights |

The interface uses the [Outfit](https://github.com/Outfitio/Outfit-Fonts) typeface, licensed under the SIL Open Font License. See `third_party/outfit/OFL.txt`.

## Topics

Suggested GitHub topics: `android`, `kotlin`, `jetpack-compose`, `text-expander`, `text-expansion`, `snippets`, `beeftext`, `productivity`, `accessibility`, `android-app`.
