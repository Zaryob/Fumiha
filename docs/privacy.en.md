# Fumiha Privacy Policy

Last updated: 25 December 2026

Fumiha is a book reader, a handwriting notebook and a library. This policy explains where
Fumiha keeps data on Android and iOS, and why it asks for each permission. The Turkish
text is in [privacy.md](privacy.md).

## In short

- **There is no Fumiha account.** No sign-up, email address or password.
- **There is no Fumiha server.** The app works directly between your device and the
  services you choose.
- **The developer uses no analytics, advertising, tracking or crash reporting** and
  collects no data about how you use the app. On Android, Google ML Kit (used for text
  recognition and translation) sends its own diagnostic metrics (device and app
  information, an installation ID, performance and error data) to Google; book text and
  translated text are not sent.
- Your books, reading positions, highlights, notes and notebooks stay **on your device**.
  They are written to **your own** cloud account only if you turn on Google Drive or
  iCloud sync.
- The app is fully usable without connecting anything.

## Data kept on the device

The following stays in the app's storage on the device and is not sent to the developer:

- The books and files you open; library records, covers and reading positions.
- Highlights, notes, bookmarks, handwriting ink and study notebooks.
- Settings, reading preferences, dictionaries, fonts and the voice models downloaded for
  reading aloud.
- The address of your Calibre server. The server password is held in memory only while
  connected and is cleared when the Calibre window closes; the user name is also held in
  memory only and is never written to disk.

On Android, app backup is disabled (`android:allowBackup="false"`); data is not included
in Google backup or device-to-device transfer. Uninstalling the app or clearing its data
in Android settings deletes this data. On iOS, deleting the app deletes the app's own
data. Book files in your own folders, and backups, PDFs or text files you exported, are
not removed; they stay where you put them.

Book pages cannot load anything from the network: remote images and scripts inside an
EPUB are blocked.

## Optional Google Drive sync

Drive sync exists on Android and on iPhone and iPad; it is off by default and nothing is sent
until you choose "Connect" and allow it at Google. Once
connected it syncs when the app opens, when you leave it, and when you choose "Sync
now". To connect, Fumiha opens Google's consent screen in the browser (the system sign-in
sheet on iPhone and iPad) and asks only for
`https://www.googleapis.com/auth/drive.appdata` (`drive.appdata`). That scope reaches the
**hidden app folder** in your Drive (`appDataFolder`); Fumiha cannot see any file outside
that folder, and the folder is visible only to the app.

The single synced file, `fumiha-sync.json`, contains:

- Library information: book metadata, shelves, reading positions and progress.
- Reading settings.
- Highlights, notes, bookmarks, handwriting and study notebook pages.
- Reading times: which book was read on which device, from when to when. Devices are told
  apart by an ID that Fumiha gives them.

Book files, voice models and dictionaries are not synced; they stay on each device. The
file counts against your Drive quota and is subject to Google's own terms. The developer
has no access to it.

The long-lived Google sign-in token (refresh token) is stored on the device encrypted
(AES-GCM) under a key held in the Android Keystore on Android, and as a Keychain item
readable only on that device on iPhone and iPad; the short-lived access token is kept
with the same protection. Settings → Sync → "Disconnect and delete" deletes the Drive
copy and takes back Fumiha's permission. This needs an internet connection; without one
the device forgets the account but the Drive copy and the permission may remain. In that
case remove the copy in Google Drive settings (Manage apps → Fumiha → Delete hidden app
data) and the permission in your Google Account.

## Optional iCloud sync

iCloud sync appears only on Apple devices, when the device is signed in to iCloud; it is
off until you turn it on. On iPhone and iPad iCloud and Google Drive can both be on; what
comes from one is then written to the other as well. When you turn it on, one file holding
the same content as the Google Drive copy is kept in Fumiha's own iCloud container
(`iCloud.io.github.zaryob.fumiha`), in a folder that does not appear in the Files app.
The data lives in Apple's iCloud service under Apple's terms; the developer cannot access
it. "Turn off and delete" deletes the iCloud copy; data on the device stays.

## Sending a book to a nearby device

This feature is optional and works only between nearby devices: on the same local
network, on the internet-free hotspot an Android sender opens (the receiving Android
phone or iPhone joins that temporary network from the code, with your approval), or
directly between two Apple devices (Multipeer). It never goes through a server. The sending device announces
itself over mDNS and shows a QR code. The `fumiha://receive` link inside the code carries
the address, port, service name, a **32-byte key made for that one sending** and, when a
hotspot was opened, that temporary network's name and passphrase.

The book is sent in frames encrypted with **AES-256-GCM** under a session key derived from
that key and 16 random bytes exchanged when the connection opens. A device that has not
seen the code cannot decrypt the book, and a changed byte is detected. Over the direct
connection between Apple devices the book also travels encrypted under the same key. If
there is no Wi-Fi around, an Android phone may open a local-only, internet-free hotspot;
traffic still stays between the two devices. The receiving device accepts a book only
from a local network address and asks before taking it.

## Network access and third-party services

The `INTERNET` permission is used for:

- **Google Drive sync (Android):** only when you have connected, directly to Google.
- **Calibre catalog:** the Calibre server you enter. Its address is saved on the device;
  the user name, the password and your catalog searches are sent only to that server. If
  your server uses HTTP, the traffic is not encrypted; HTTPS is recommended. Over HTTP
  the password is sent only as a digest; plain (Basic) authentication is used only over
  HTTPS. On iOS, HTTP works only for local network addresses.
- **Natural voice model download (Android):** model files are fetched from Fumiha's
  GitHub release page and from the model publisher's page (Hugging Face); those sites may
  serve the files from their own content delivery servers. You start the download; one
  that was cut off continues when the app opens, and the faster version of a voice
  downloaded earlier may be fetched by itself on an unmetered connection. Your book text
  is not sent with these requests.
- **Translation model download:** for on-device translation, ML Kit on Android downloads
  a language model from Google once you agree; on iOS, Apple's Translation framework
  downloads language models from Apple. The text being translated is processed on the
  device and is not sent to Google or Apple.
- **ML Kit diagnostic metrics (Android):** Google ML Kit sends diagnostic data about its
  own operation (device and app information, an installation ID, performance and error
  data) to Google. This data does not contain book text or translated text and is
  governed by Google's privacy policy.
- **Local network:** local sockets for sending a book to a nearby device.

On all of these connections the server at the other end sees, as with any Internet
connection, the IP address and the request itself; that information is governed by each
service's own privacy policy.

`ACCESS_NETWORK_STATE` is used only to learn the state of the network.

## Content processed on the device

- Text on scanned PDF pages is recognized on the device with ML Kit (Android) or Vision
  (iOS).
- Translation runs on the device with ML Kit (Android) or Apple Translation (iOS).
- Speech is produced by the device's own speech engine or (on Android) by an ONNX
  Runtime natural voice model running on the device; system voices that need a network
  are not used. On iOS, the system voices and, where available, Apple's on-device
  language model are used to prepare sentences. The natural voice is Android-only.

This content is not sent to the developer or to a third-party server.

## Sharing you start yourself

These happen only when you ask and take data where you choose: sharing a book or selected
text through the system share menu, opening a book in another app, copying text to the
clipboard, saving a backup file, and exporting notes as PDF, Markdown or text. On iOS,
the reading state (book title, page and reading statistics) is passed to your own Apple
Watch and to Home Screen widgets; it stays between your devices.

## Permissions

Android:

| Permission | Why |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Drive sync, Calibre, model downloads, local transfer |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` | On the sending phone, open and close the local, internet-free hotspot; on the receiving phone, join that network from the code (with your approval) |
| `CHANGE_NETWORK_STATE` | On the receiving phone, join the temporary network from the code |
| `NEARBY_WIFI_DEVICES` (`neverForLocation`) | Sending a book nearby on Android 13 and later |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` (Android 12 and earlier only) | Required by those Android versions for Wi-Fi scanning and a local hotspot; never used to infer location |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Reading aloud while the screen is off |
| `FOREGROUND_SERVICE_MEDIA_PROCESSING`, `FOREGROUND_SERVICE_DATA_SYNC` | Preparing a chapter's speech on the device ahead of listening while the screen is off (the first on Android 15 and later, the second on Android 14 and earlier); nothing is sent over the network |
| `POST_NOTIFICATIONS` | Reading-aloud and preparation notifications. On Android 13 and later it is asked when you first start reading aloud or preparing a chapter; both work if you refuse, only the notification does not show |
| `WAKE_LOCK` | Keep the device awake while a book is read or speech is prepared |
| `WRITE_SETTINGS` | Asked for on BOOX devices only. Sets the device's sleep time by the reading sleep timer while a book is open; the old time is put back when you leave the book |

The app does not request camera access. The QR code is displayed by the app; you may scan
it with any camera app and open the link in Fumiha.

On iOS, the local-network permission is used to reach your Calibre server and nearby
devices; iOS also asks for your approval before joining an Android sender's temporary
network; reading aloud uses the `audio` background mode.

## Deleting your data

- **Drive copy:** Settings → Sync → "Disconnect and delete". This deletes
  `fumiha-sync.json` from Drive and takes back Fumiha's permission.
- **iCloud copy:** Settings → Sync → "Turn off and delete".
- **Everything on the device:** on Android, Settings → Apps → Fumiha → Storage → Clear
  data; on iOS, delete the app. Uninstalling deletes the library, notes and settings on
  the device; book files in your own folders and files you exported remain.
- If you lost the device or already removed the app, you can also delete the copy from
  your Google Drive or iCloud account directly.

## Children

Fumiha is a general-purpose reader and collects no personal data from anyone, children
included.

## Changes

If this policy changes, the current text is published in this file and the date above is
updated.

## Contact

For questions and deletion requests:
<https://github.com/Zaryob/Fumiha/issues>
