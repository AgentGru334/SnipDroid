# SnipDroid

SnipDroid is a text expander for Android. Type a shortcut like `;brb` and SnipDroid replaces it with your saved text. Keep using your usual keyboard, or bring over the shortcuts you already have in [BeefText](https://github.com/xmichelo/Beeftext).

## Quick start

1. Open [SnipDroid Releases](https://github.com/AgentGru334/SnipDroid/releases) on your phone. Under **Assets** on the latest release, download `SnipDroid-<version>.apk` (not **Source code**). Open it. If Android asks, allow installs from the browser or file manager that opened it. You can turn that permission back off after installing.
2. Open **SnipDroid → ⋮ → How shortcuts work**. Under **Try it here**, type `;brb`. With the example shortcuts still installed, it should turn into “Be right back — I'll reply in a few minutes.” This box works even when the accessibility service is off.
3. On that same screen, tap **Enable** to open Android Accessibility settings. Choose **SnipDroid** and turn it on. On a Samsung phone, look under **Settings → Accessibility → Installed apps**.
4. Go back to **How shortcuts work**. Type `;brb` in the **Service check** box, then try it in an ordinary note or message draft. The second box uses the same accessibility service that other apps use.

**Switch grayed out or marked “Restricted setting”?** On Android 13 or later, if your phone shows this restriction, open **How shortcuts work → App info → ⋮ → Allow restricted settings**. Then return to Accessibility and enable SnipDroid. Only grant Accessibility if you trust the APK and its source.

## Make and use a shortcut

<img src="docs/screenshots/01-library.png" width="255" alt="SnipDroid library with search, groups, and Add snippet"> <img src="docs/screenshots/02-new-snippet.png" width="255" alt="New snippet editor with Name, Keyword, and Snippet fields">

1. Tap **Add snippet**. Use a trigger such as `;hello`, and enter the text you want it to insert.
2. Tap **Save**. Make sure the shortcut and its group (if it has one) are enabled.
3. Type the trigger in a regular editable text field. A shortcut with a symbol can expand as soon as you finish typing it. A letters-only shortcut waits for Space, Enter, or Tab with the default settings. If one shortcut is the start of another (for example, `;gb` and `;gba`), type a space after `;gb` to select the shorter one.
4. Tap a saved card to copy its text instead, or tap the pencil to edit it. Use **⋮ → Expansion** to change what triggers expansion and whether the triggering space is kept.

## Import from BeefText

1. Export your shortcuts from BeefText as JSON. If you need your groups, copy BeefText’s full combo list instead, usually found at `%APPDATA%\beeftext\comboList.json` on Windows.
2. Copy the file to your phone. In SnipDroid, tap **⋮ → Import BeefText JSON → Choose JSON file** and pick it. You can also share a JSON file to SnipDroid from another app.
3. On **Review import**, check the shortcut count, groups, and any warnings. Choose **Add new, keep mine** the first time. **Add new, update matches** overwrites matching shortcuts. **Replace everything** removes your existing phone library, so export a backup first.
4. Check that an imported shortcut appears in your library and try it in a note. To test without your own export, download the [sample BeefText file](samples/beeftext-export.json), import it, and try `;addr`.

HTML imports as plain text. Desktop-only BeefText actions such as PowerShell and Windows shortcut commands don’t run in SnipDroid. You can export your SnipDroid library as BeefText-compatible JSON.

## Troubleshooting

| What happens | What to check |
| --- | --- |
| **Try it here** works but **Service check** doesn’t | Verify SnipDroid is enabled in Accessibility, then return to the app and try again. |
| **Service check** works but another app doesn’t | Try a regular note or message field. SnipDroid skips passwords; some apps’ fields don’t support text replacement. You can still copy the snippet from its card. |
| A shortcut does nothing anywhere | Check that it and its group are enabled. Try Space after a shorter shortcut with a shared prefix. In **Expansion**, check that the relevant trigger option is on. |
| The import preview shows no shortcuts or warns about formatting | Verify you picked a BeefText JSON or its full `comboList.json`. Try the sample first, and don’t choose **Replace everything** while troubleshooting. |

## Supported BeefText variables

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

Gradle produces an unsigned release APK at `app/build/outputs/apk/release/app-release-unsigned.apk`. Use `:app:assembleDebug` for local testing. For public releases, see [Maintainer release setup](docs/releasing.md).

**Moving from the old 1.0.0 test APK?** Android won’t update an installation signed with the old public test key. In the old app, use **⋮ → Export JSON** and save it outside the app. Uninstall the old build, install the signed APK from Releases, and import your backup. Uninstalling removes the on-device library, so verify the export first.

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
