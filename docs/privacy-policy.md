# AstroPlanner privacy policy

*Last updated: 28 December 2026*

AstroPlanner is a free astronomy planning app for Android and iOS. It has no accounts, no ads and
no analytics, and it doesn't sell or share personal data. This page explains what leaves your
phone, and why.

## Your location

AstroPlanner uses your location to work out where objects are in your sky: their altitude,
direction, and rise and set times. **These calculations happen on your phone.** Your location is
not sent to AstroPlanner's servers.

Location access is optional: you can instead choose or add an observing site by hand.

When you **add a site from the map**, the point you pick is sent to:
- **Open-Meteo** (open-meteo.com), to look up its elevation and time zone;
- your phone's map and place-search service, which shows the map and suggests a place name:
  **Google Maps** on Android, **Apple Maps** on iOS.

These requests are made only while you add a site, and each service handles them under its own
privacy policy.

## What you look up

- **Object lookups.** When you search for an object that isn't in the built-in catalog, the name you
  typed is sent to AstroPlanner's lookup service, which finds the object in public astronomy
  catalogs (OpenNGC, SIMBAD).
- **Variable stars.** When you add a variable star that no one has added before, its catalog
  number is sent to the same service, which prepares the star's chart.

These requests contain the object's name or number, not your identity or location. The service
keeps standard request logs (including the network address the request came from) for up to 30
days, to keep it running and to stop abuse.

## Pictures and catalogs

The app downloads sky survey images, catalogs, the variable star list and AAVSO campaign
information from AstroPlanner's public storage, GitHub Pages and Cloudinary (an image host). These are plain file
downloads, with nothing about you added to them.

**AstroBin** links open in your browser, under AstroBin's own policy.

## Crash reports

When the app crashes or hits an error, it sends a report to **Sentry** (sentry.io) so the problem
can be found and fixed. A report contains:
- the error and where in the app it happened;
- the app version;
- the phone model and operating system version;
- a random installation identifier.

AstroPlanner turns off Sentry's collection of personal data: reports don't include your name, your
location, or your network address. Development builds send no reports.

## App integrity checks

To make sure requests to its lookup service come from the real app, AstroPlanner uses **Firebase
App Check**:
- on Android, with Google Play Integrity;
- on iOS, with Apple App Attest.

These send a check of the app and device to Google or Apple. They don't identify you.

## What stays on your phone

All of this is kept only in the app's storage on your phone:
- your observing sites;
- your equipment;
- your bookmarks and framings;
- your photometry targets;
- your preferences.

It isn't backed up to AstroPlanner's servers, and it's deleted when you uninstall the app.

## Children

AstroPlanner is not directed at children under 13 and doesn't knowingly collect their personal
data.

## Changes

If this policy changes, the new version will be published here with a new date.

## Contact

Questions about this policy: open an issue at
<https://github.com/jeffrwatts/AstroPlanner/issues>.
