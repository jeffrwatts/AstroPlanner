# Store listing

The text and images for the Google Play listing and TestFlight, kept here so they change in
the same pull request as the features they describe. The folders follow fastlane's layout
(`supply` for Android) so a later upload step can read them as they are; for now they are
copied into Play Console and App Store Connect by hand.

| Path | Where it goes |
|---|---|
| `android/en-US/title.txt`, `short_description.txt`, `full_description.txt` | Play Console › Store listing (limits: 30, 80 and 4,000 characters) |
| `android/en-US/changelogs/<versionCode>.txt` | Release notes for that build (500 characters) |
| `android/en-US/images/icon.png` | App icon, 512×512 |
| `android/en-US/images/featureGraphic.png` | Feature graphic, 1024×500 |
| `android/en-US/images/phoneScreenshots/` | Phone screenshots, 1200×2400, in listing order |
| `ios/testflight/` | App Store Connect › TestFlight › Test Information and Beta App Review |
| `ios/en-US/name.txt`, `subtitle.txt`, `promotional_text.txt`, `description.txt`, `keywords.txt` | App Store Connect › the iOS version's product page (limits: 30, 30, 170, 4,000 and 100 characters) |
| `ios/en-US/support_url.txt`, `privacy_url.txt` | Support URL (`docs/support.html`) on the version page; Privacy Policy URL under App Information |
| `ios/en-US/product_page_header.png` | Product page header (universal asset, 5244×2950); the galaxy sits inside Apple's 1402×962 art safe area so no device crops it |
| `ios/en-US/screenshots/` | iPhone 6.9" display screenshots, 1320×2868, in listing order; App Store Connect scales them for smaller iPhones |

The Android screenshots are from the debug build on an emulator, padded at the sides to meet
Play's 2:1 limit; the iPhone ones are from the debug build on an iPhone Pro Max simulator. Map screenshots must keep Google's logo visible.

The content rating and Data safety answers are forms in Play Console and are not kept here;
what the app sends is described in `docs/privacy-policy.html`.
