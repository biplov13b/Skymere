# Releasing Skymere

How to make the permanent signing key, set up GitHub Actions, build a signed APK and publish a release of **Skymere** (`com.biplov.skymere`).

---

## 1. Keep the signing key forever

> **Important:** Android accepts an update only if it is signed with the same key as the installed app.
>
> - **Never lose or change the release keystore.** With another key, everyone has to uninstall the app, and loses their saved cities, before they can install the new version.
> - **Never commit `.jks` or `.keystore` files, Base64 copies of them, or passwords.** Keep the keystore outside the repository folder, with more than one encrypted backup.

---

## 2. Make the release keystore (once)

Use `keytool` from JDK 17, **outside** the repository folder.

### Windows (PowerShell)

```powershell
mkdir "$HOME\Keys\Skymere" -Force

keytool -genkeypair `
  -v `
  -keystore "$HOME\Keys\Skymere\skymere-release.jks" `
  -storetype PKCS12 `
  -alias upload `
  -keyalg RSA `
  -keysize 4096 `
  -validity 10000 `
  -dname "CN=Skymere, O=biplov13b"
```

### Linux and macOS

```bash
mkdir -p "$HOME/.android-keystores"
chmod 700 "$HOME/.android-keystores"

keytool -genkeypair \
  -v \
  -keystore "$HOME/.android-keystores/skymere-release.jks" \
  -storetype PKCS12 \
  -alias upload \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -dname "CN=Skymere, O=biplov13b"
```

Choose a strong password when asked. A PKCS12 keystore uses the same password for the keystore and the key. The name in `-dname` can be read by anyone who has the APK.

Then note the certificate's SHA-256 fingerprint:

```bash
keytool -list -v -keystore skymere-release.jks -alias upload
```

---

## 3. Back it up

Put all of this in a password manager and in an encrypted offline backup before the first release:

- the keystore file `skymere-release.jks`
- the keystore password and the key password
- the key alias (`upload`)
- the SHA-256 fingerprint of the certificate

---

## 4. Add the four secrets to GitHub (once)

In the repository, open **Settings → Secrets and variables → Actions → New repository secret**:

| Secret name | Value |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | The keystore file as one line of Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | The keystore password |
| `ANDROID_KEY_ALIAS` | The key alias, for example `upload` |
| `ANDROID_KEY_PASSWORD` | The key password |

To copy the Base64 text without leaving a file behind:

```powershell
# Windows PowerShell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\Keys\Skymere\skymere-release.jks")) | Set-Clipboard
```

```bash
# Linux
base64 -w 0 "$HOME/.android-keystores/skymere-release.jks"
# macOS
base64 -i "$HOME/.android-keystores/skymere-release.jks" | tr -d '\n'
```

Clear the clipboard afterwards.

---

## 5. Raise the version

In `defaultConfig` of `app/build.gradle.kts`:

1. Raise `versionCode` by at least 1. Android refuses an update with a lower number.
2. Set `versionName`, for example `"1.1"`.
3. Add the version to `CHANGELOG.md`.
4. Commit and push to `main`, and wait until **Build Skymere APK** has passed.

The first release uses the numbers that are already there.

---

## 6. Run the release workflow

1. Open **Actions → Release Signed Skymere APK → Run workflow** on `main`.
2. Enter the tag: `v` and then the `versionName`, for example `v1.0`.
3. Leave **pre-release** unchecked for a normal release.
4. Run it.

The workflow:

- checks that all four secrets are set,
- checks that the tag matches `versionName`, and that neither the tag nor the release exists yet,
- builds and signs the APK, and deletes the temporary keystore,
- checks the signature, and stops if the APK is not signed with the release key,
- makes `Skymere-<version>.apk` and `Skymere-<version>.apk.sha256`, for example `Skymere-1.0.apk`,
- creates a **draft** release with both files.

Keep these file names. The update check in the app looks for them.

---

## 7. Check the draft

Download both files from the draft release.

```powershell
# Windows PowerShell: the two values must be the same
Get-FileHash .\Skymere-1.0.apk -Algorithm SHA256
Get-Content .\Skymere-1.0.apk.sha256
```

```bash
# Linux
sha256sum --check Skymere-1.0.apk.sha256
apksigner verify --verbose --print-certs Skymere-1.0.apk
```

The certificate's SHA-256 digest must be the fingerprint from step 2.

Then install the APK on a real phone:

- With an older release installed, it must install as an update and keep the saved cities.
- A test APK from **Build Skymere APK** or a build from your own computer has another key. Uninstall it first.
- Look at the scene, drag through the day, open the 7 days, search for a city, try "City I'm in", and open Settings.
- Turn on airplane mode and open the app again: the last forecast must still be there.

---

## 8. Publish

1. Open [Releases](https://github.com/biplov13b/Skymere/releases) and edit the draft.
2. The list of changes comes from `CHANGELOG.md`. The app shows its first lines to people who are offered the update, so keep the important things on top. Leave the two files as they are.
3. Choose **Publish release**. GitHub then creates the tag.
4. On a phone with the previous version, check that Settings finds the new one.

The app cannot see drafts and should not be offered pre-releases, so nobody gets an update before this step.
