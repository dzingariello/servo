# Servo: a pixel-art hobby tracker for your Warhammer collection (iPhone and Android)

*Unofficial fan project. Not affiliated with or endorsed by Games Workshop. Warhammer is a trademark of Games Workshop Ltd.*

Your collection, painting progress and spending tracker as a native app. It works offline and
keeps everything in one JSON file that you choose, for example in iCloud Drive or Google Drive.
Every device that opens the same file sees the same collection.

## What's inside

| Folder | What it is |
|---|---|
| `www/` | The app itself (one HTML file, fonts and the Capacitor runtime are bundled, no internet needed) |
| `ios/` | Xcode project. The file storage code is in `ios/App/App/CapacitorView.swift` |
| `android/` | Android Studio project. The file storage code is in `android/app/src/main/java/io/github/dzingariello/servo/CollectionFilePlugin.java` |
| `.github/workflows/` | Builds an Android APK and an iOS app on GitHub's servers |
| `assets/` | Source images for the icon and splash screen |

## Build it without installing anything (GitHub)

1. Create a new **private** repository on GitHub and upload this folder (or push it with git).
2. Open the repository's **Actions** tab. Both workflows ("Android app", "iOS app") run on every push,
   or start one by hand with **Run workflow**.
3. When a run finishes, download the file under **Artifacts**:
   - `servo-android` contains `app-debug.apk`
   - `servo-ios-unsigned` contains `Servo-unsigned.ipa`

## Install on Android

Copy `app-debug.apk` to the phone and open it. Android asks you to allow installs from that source
(Files or Chrome) once. That's it.

## Install on iPhone

Apple only runs signed apps, so pick one of these:

- **Mac with Xcode (free Apple ID):** `npm ci && npx cap sync ios && npx cap open ios`, choose your
  iPhone, set your Apple ID under *Signing & Capabilities → Team*, press Run. With a free Apple ID the app
  has to be re-installed every 7 days; a paid Apple Developer account (USD 99/year) removes that limit
  and allows TestFlight.
- **No Mac:** sign the unsigned `.ipa` with a sideloading tool such as AltStore or Sideloadly using your
  Apple ID (same 7-day rule with a free ID).

## First start

1. Choose **Create a collection file** and pick a folder: iCloud Drive on iPhone, Google Drive on
   Android (or any other cloud folder that appears in the system file picker).
2. Bring over your collection: in the web version open **Data → Copy backup**, then paste it on the
   app's start screen and tap **Import**.
3. On your other devices choose **Open an existing file** and pick the same file.

Changes save automatically a moment after you make them. When you switch back to the app, it reloads
the file if another device changed it. If both devices changed it, you choose which version to keep.

## Look

Pixel-art graphics with a clean type face: Chakra Petch for titles and labels (bundled, SIL Open Font License), the system font for text, hand-drawn 12×12 pixel icons, and paint containers drawn from each paint's colour (`potSVG` in `www/index.html`). Amounts and points use the system font so numbers stay easy to read.

## Web version

Every push to `main` also publishes the app to GitHub Pages: **https://dzingariello.github.io/servo/**

- In the browser the collection, photos included, is stored on that device (IndexedDB). Use **More → Collection file → Download backup file** to keep a copy or to move it to the phone app, and **Open a backup file** to load one.
- On iPhone: open it in Safari, then **Share → Add to Home Screen**. It then opens full screen, works offline and Safari keeps its data.
- **Points update themselves.** Every Monday (and on every deploy) a GitHub job reads Wahapedia's official data export and publishes `points.json` next to the web app (`scripts/points-feed.mjs`). Every copy of Servo, phone or browser, checks it once a day and applies new points to your units (units with *Keep my own points* are skipped).
- **One collection everywhere.** In Chrome or Edge on a computer, Servo can open and save the same collection file the phone app uses, e.g. in iCloud Drive or Google Drive (More → Collection file). Safari can't open files directly; there, backups move the collection between devices.

## Cabinet, pile of shame, painting log

- **Display cabinet** (tab): every unit that's no longer on the sprue stands on a shelf as a pixel figure. Size follows the base (25 mm to 170 mm ovals, hulls for tanks). Colour follows the stage: grey plastic, primed, then the colours of its painting recipes, with a coloured base once it's Based. Base size and figure are guessed from the name; change them under *Edit unit*.
- **Photos**: one per unit, shrunk to 900 px JPEG and stored inside the collection file (`photos`), so they travel with it to every device.
- **Painting log**: stage changes are logged automatically (`log`), plus sessions you log by hand. Shown as a year calendar with streaks.
- **Pile of shame** and the **servo-skull** on the Overview read from the same data.

## Home-screen widget

The app draws the widget itself (pixel art, light and dark) and hands the pictures to the native widget each time something changes.

- **iOS**: target `CollectionWidgetExtension` (WidgetKit). App and widget share the App Group `group.io.github.dzingariello.servo`. When you sign the app in Xcode, pick your team for **both** targets and keep the App Group capability on; the widget stays empty without it.
- **Android**: `CollectionWidgetProvider` with the pictures in the app's own files folder.

## Paints

The **Paints** tab has three parts:

- **Rack:** your paints on little shelves. Citadel paints are pots, contrast paints are tall pots, sprays are cans, and other brands are dropper bottles. Paints running low get an orange dot, and wanted paints show as dashed outlines. Tap a paint to change its status, count, price or notes.
- **Recipes:** step-by-step schemes with paint, technique, area and notes for each step. Make a recipe the default for an army, or pick recipes per unit in its edit screen. When you mark a unit Painted or Based, the app asks which recipes you used.
- **Shopping:** paints your unpainted units need that you don't own or are running low on. One tap moves them to the wishlist, and "Bought it" puts them back on the shelf.

Adding paints searches 2,965 paints from Citadel, Vallejo, Army Painter, AK Interactive, Scale75, Green Stuff World and Pro Acryl (`www/paints.js`). The colours come from [miniature-paints](https://github.com/Arcturus5404/miniature-paints) by Rick Fleuren, MIT License. Custom paints can be added with any colour.

## Points updates

On the **Points** tab, **Check for new points** reads every linked datasheet page on Wahapedia (11th
edition) and shows what would change before anything is saved. Units without a datasheet can be linked
with **Find points**, or by pasting the Wahapedia link.

## Develop

Needs Node 24+. `npm ci`, edit `www/index.html`, then `npx cap sync` and open the project with
`npx cap open ios` or `npx cap open android`. Run `npm run assets` after changing the images in `assets/`.

## Not tested yet

This project was written and checked in a browser, but it hasn't been compiled for, or run on, a real
iPhone or Android phone. The GitHub builds are the first compile. If a build fails, the error message
in the Actions log points to the exact line.
