# Publishing SnipDroid on GitHub

The **Publish signed Android APK** action builds, tests, signs, verifies, and publishes an installable APK. It only publishes from `main`, and will not overwrite an existing tag.

## One-time signing setup

1. Generate a dedicated SnipDroid signing key in a private folder **outside** the checkout. The JDK’s `keytool` prompts for the password without putting it into your shell history:

   ```powershell
   keytool -genkeypair -keystore "$HOME\SnipDroid-release.p12" -storetype PKCS12 -alias snipdroid -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Back up the keystore and password securely. Future release APKs must use this same key to install as updates. Don’t reuse the old public v1.0.0 test key. Don’t commit the new key or share it in chat.
3. Sign into the GitHub CLI (`gh auth login`), then run this from Windows PowerShell. The first command sends the encoded keystore directly to GitHub, and the next two password commands prompt for input. For the PKCS12 key created above, enter its password for both password secrets.

   ```powershell
   $repo = 'AgentGru334/SnipDroid'
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\SnipDroid-release.p12")) | gh secret set SNIPDROID_KEYSTORE_B64 --repo $repo
   gh secret set SNIPDROID_KEY_ALIAS --body snipdroid --repo $repo
   gh secret set SNIPDROID_STORE_PASSWORD --repo $repo
   gh secret set SNIPDROID_KEY_PASSWORD --repo $repo
   ```

## Publish a version

1. Increase `versionCode` and `versionName` in `app/build.gradle.kts` for each subsequent release. Merge the changes into `main`.
2. In the repository, go to **Actions → Publish signed Android APK → Run workflow**, select **main**, and run it.
3. Check that [Releases](https://github.com/AgentGru334/SnipDroid/releases) shows both the versioned APK and `SHA256SUMS.txt`. Download the APK from **Assets** for a test install. Check that the app opens and that **How shortcuts work → Service check** and sample BeefText import work.

The old 1.0.0 test key remains in Git history and must be considered public. Anyone moving from the old build should export their snippets before uninstalling it, then install the newly signed APK and import the backup.
