# Backup file format, version 1

AstroPlanner's Back up and restore screen (Tools › Your data, ADR 0040) saves the user's own data
as one UTF-8 JSON file, by default `AstroPlanner backup YYYY-MM-DD.json`. Downloaded data
(catalog, pictures, photometry index, campaigns, comparison stars) is not included; the app fetches
it again.

The file is written by `DefaultUserDataRepository.export` and read by `read`; the Kotlin types are
in `shared/.../backup/data/BackupFile.kt`.

## Rules

- `format` is always `"astroplanner-backup"`. A file with another value is refused.
- `version` is 1. A file with a higher version is refused as made by a newer app. A change that an
  older app could misread needs a new version. Adding an optional field does not: readers ignore
  fields they don't know.
- Times are Unix epoch milliseconds (UTC).
- Ids are the database's (ADR 0039): sites and setups have random UUIDs, or fixed ids for the
  preloaded site (and the preset setups older installs have). Plans and saved objects are keyed by the object id
  (`m51`, `custom-arp274`), photometry targets by the star or field id.
- Every record and choice carries `updatedAtEpochMillis`, the time it last changed.
- Within each list an id appears once; a file breaking that is refused.

## Fields

| Field | Type | Meaning |
|---|---|---|
| `format` | string | `"astroplanner-backup"` |
| `version` | int | `1` |
| `exportedAtEpochMillis` | long | When the backup was made |
| `sites[]` | object | `id`, `name`, `latitudeDegrees`, `longitudeDegrees`, `elevationMeters`, `timeZoneId` (IANA), `updatedAtEpochMillis` |
| `selectedSite` | object, optional | `id` (a site's id, or null for the device location), `updatedAtEpochMillis` |
| `equipmentSetups[]` | object | `id`, `name`, `telescope`, `focalLengthMillimeters`, `reducerFactor`, `camera`, `pixelSizeMicrometers`, `widthPixels`, `heightPixels`, `updatedAtEpochMillis`; listed in the order they were added |
| `selectedSetup` | object, optional | `id` (a setup's id, or null for the first setup), `updatedAtEpochMillis` |
| `preferences` | object, optional | `minimumAltitudeDegrees`, `updatedAtEpochMillis` |
| `plans[]` | object | `objectId`, `bookmarkedAtEpochMillis` (on the Plan since; optional), `equipmentSetupId` (optional), `framing` (optional: `centerRaDegrees`, `centerDecDegrees` J2000, `cameraAngleDegrees` from north through east), `updatedAtEpochMillis` |
| `savedObjects[]` | object | Objects the user looked up and saved: `objectId`, `displayName`, `designation`, `raHours`, `decDegrees`, `type`, `subType`, `constellation` (optional), `source`, `addedAtEpochMillis`, `frameArcmin` (optional), `updatedAtEpochMillis` |
| `photometryTargets[]` | object | `targetId`, `addedAtEpochMillis`, `updatedAtEpochMillis` |

The device's last position is not part of the file: it belongs to the device.

## Restoring

- **Replace:** the device's user data becomes exactly the file's. A photometry target in both keeps
  its downloaded chart.
- **Merge:** a record or choice is written when the device lacks it or the file's
  `updatedAtEpochMillis` is later. Nothing is deleted.
- **Either way:** a plan's setup or a selection that names a record missing after the restore
  falls back to none (the first setup, or the device location). The whole restore is one
  transaction.

## Example

```json
{
    "format": "astroplanner-backup",
    "version": 1,
    "exportedAtEpochMillis": 1798512819633,
    "sites": [
        {
            "id": "preloaded-mauna-kea-visitor-center",
            "name": "Mauna Kea Visitor Center",
            "latitudeDegrees": 19.761,
            "longitudeDegrees": -155.4558,
            "elevationMeters": 2804.0,
            "timeZoneId": "Pacific/Honolulu",
            "updatedAtEpochMillis": 0
        }
    ],
    "selectedSite": { "id": "preloaded-mauna-kea-visitor-center", "updatedAtEpochMillis": 1798511467747 },
    "plans": [
        {
            "objectId": "m51",
            "bookmarkedAtEpochMillis": 1798400000000,
            "equipmentSetupId": "3f1c9a52-7d4e-4b8a-9e61-2c5d8f0a7b13",
            "framing": { "centerRaDegrees": 202.47, "centerDecDegrees": 47.2, "cameraAngleDegrees": 30.0 },
            "updatedAtEpochMillis": 1798400000000
        }
    ]
}
```
