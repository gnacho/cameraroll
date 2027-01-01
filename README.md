# CameraRoll

![Version](https://img.shields.io/badge/version-1.0.2-0F766E)

> [!WARNING]
> **CameraRoll is retired and no longer maintained.** The repository is archived
> and the app has been removed from the fdroid.cloudless.club repository.
> Installed copies keep working but get no more updates.
>
> - For OpenCloud photos and camera backup, use
>   [ocphotos-android](https://github.com/gnacho/ocphotos-android) (camera backup
>   since v0.2.28).
> - For an offline gallery on the phone, use
>   [Gallery](https://github.com/gnacho/gallery).

A native, self-hosted photo gallery for Android, written in Kotlin with
Jetpack Compose. No cloud lock-in: backups and sync go to your own Nextcloud
or OpenCloud server over WebDAV.

## Features

- Timeline of photos and videos grouped by day ("Today", "Yesterday", dates).
- Memories: strips of photos from this same day in previous years.
- Fullscreen viewer with a pager, looping video, and an info panel (date,
  size, dimensions, duration, cloud backup state).
- Multiple selection (long press), favorites, share, trash.
- Albums: create, rename, delete, add and remove photos.
- Trash with restore and automatic 30-day purge.
- Search by file name with filters (all / photos / videos).
- Import from the gallery (visual multi-select) with EXIF date, dimensions
  and locally generated WebP thumbnails.
- Home screen widgets (Glance): "Memories" and "Featured photo".
- Nextcloud/OpenCloud sync:
  - Settings for URL, user, app password and folder.
  - Accepts a root URL or a full WebDAV endpoint (`.../remote.php/dav/files/user`).
  - Push uploads new files to `/Fotos/YYYY/MM/`. Pull imports files added on
    the server.
  - Periodic sync every 6 hours with WorkManager (foreground service), plus a
    "Sync now" button and "Test connection".
- Light and dark theme following the system (Material 3).
- Localized in Spanish and English.
- Adaptive navigation: bottom bar on phones, rail on tablets and foldables.

## Download

- **F-Droid client** (F-Droid, Droid-ify, Neo Store...): add the repository of
  the cloudless.club apps, `https://fdroid.cloudless.club/repo`, with the
  fingerprint `A48781F4D34B36BD22F64093BEFD5AA184047E42388758EFD7167FD224176F4A`,
  or open [this link](fdroidrepos://fdroid.cloudless.club/repo?fingerprint=a48781f4d34b36bd22f64093befd5aa184047e42388758efd7167fd224176f4a)
  on the phone. It is maintained in
  [gnacho/cloudless-fdroid](https://github.com/gnacho/cloudless-fdroid).
- **APK**: signed APKs are attached to each [release](https://github.com/gnacho/cameraroll/releases).

Both are the same APK signed with the same key, so you can move from one to the
other without reinstalling.

## Build

Requirements: JDK 17, Android SDK 34 (platform and build-tools 34.0.0).

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

The release build is signed only when the `CAMERAROLL_KEYSTORE` environment
variables are set. Point `CAMERAROLL_KEYSTORE` at a keystore file and set
`CAMERAROLL_KEYSTORE_PASSWORD`, `CAMERAROLL_KEY_ALIAS` and
`CAMERAROLL_KEY_PASSWORD`. No keystore ships in this repository.

minSdk 26 (Android 8.0+) and targetSdk 34.

## Structure

```
app/src/main/java/app/cameraroll/
├── CameraRollApp.kt         # Application: trash purge, periodic sync
├── data/
│   ├── db/Entities.kt       # Room: photos, albums, cross-refs, DAOs
│   ├── CloudSettings.kt     # DataStore: Nextcloud/OpenCloud account
│   └── PhotoRepository.kt   # import, EXIF, thumbnails, trash
├── webdav/DavClient.kt      # minimal WebDAV over OkHttp (PROPFIND/PUT/GET/MKCOL/DELETE)
├── sync/
│   ├── SyncEngine.kt        # bidirectional push/pull
│   └── SyncWorker.kt        # periodic WorkManager + foreground
├── ui/
│   ├── MainActivity.kt      # permissions + entry
│   ├── Navigation.kt        # NavHost + bottom bar
│   ├── PhotosViewModel.kt   # state (StateFlow over Room)
│   ├── photos/              # timeline, memories, viewer, favorites, trash
│   ├── albums/              # album list and detail
│   ├── search/              # search
│   ├── settings/            # cloud, storage, about
│   └── components/          # grid with day headers
└── widget/Widgets.kt        # Glance widgets: Memories and Featured photo
```

## Privacy

Files live in the app's internal storage and, if you configure it, on your
server. The app makes no calls to third-party services.

## License

GNU AGPL-3.0. See [LICENSE](LICENSE).
