# Rawi · راوي

An Android audiobook player for books already on your phone. Each book colours its own player from its cover.

- Plays M4B, M4A, MP3, OGG, Opus, FLAC and more. One folder is one book; a single file is a book too.
- Reads chapters inside M4B and MP3 files; otherwise each file is a chapter.
- Speed, silence skipping and voice boost, remembered for each book. Time left is worked out at the speed you listen at.
- Sleep timer that fades out, or stops at the end of the chapter. Shake to restart it.
- Bookmarks with notes, and one saved wherever the sleep timer was started.
- Lock screen, headset and car controls skip seconds, not files.
- The library as large, medium or small covers, or as a list.
- Change any cover: results for the book from Apple Books and Open Library, a web picture search where holding a picture picks it, or a photo from the phone.
- English and Arabic. No account, no ads. Rawi goes online only when Change cover is opened, to look for that book's cover.

## Install

Open `download/Rawi.apk` on the phone. Then choose the folder that holds your audiobooks.
Android doesn't let apps open the whole Download folder; pick a folder inside it.

## Build

```
gradle :app:assembleDebug            # installs beside the real app
gradle :app:testDebugUnitTest        # tests; screens are drawn to app/build/shots with recordRoborazziDebug
RAWI_KEYSTORE=… RAWI_KS_PASS=… gradle :app:assembleRelease
```

The signing key is not in this repository. Updates must be signed with the same key as the installed app.

## Where things are

- `data/` finds books, reads chapters and colours, and keeps progress. A rescan never deletes progress.
- `playback/Engine.kt` plays a book as one long timeline; everything that starts or stops sound goes through it.
- `ui/` is the screens. The sheets are in `Sheets.kt`, and changing a cover is in `CoverPicker.kt`.
