# 0019. Polar alignment with the phone's sensors

- **Status:** Proposed
- **Date:** 2026-12-19

## Context

An equatorial mount must have its polar axis pointed at the celestial pole: due north (or
south), raised to the site's latitude. Before a mount's own polar alignment routine or a
plate-solving tool can finish the job, the axis needs to be roughly right, within a few degrees.
A phone's orientation sensors and compass are good enough for that.

A general sky finder (point the phone anywhere and see what is there) uses the same sensors but
needs much more: a catalog overlay that tracks the camera smoothly, the camera's alignment with
the sensors, and a way to live with compass errors of 5–10°. That is a later feature.

## Decision

- **A polar alignment screen**, opened from Sky Tonight's top bar. It shows where the phone
  points against the celestial pole, and tells the user which way to adjust the mount: "Turn
  left 4°, raise 2°", in the two adjustments a mount has (azimuth and altitude). Within 1° of
  the pole it says so, turns green and gives a haptic tick. Polaris is marked too (placed with
  `:astro`, about 0.6° from the pole), and in the southern hemisphere the south pole is the
  target.
- **Two ways to hold the phone**, because mounts differ: *look through the camera* (the
  direction out of the back camera) or *phone on the mount* (the direction out of the top
  edge, with the phone laid along the polar axis).
- **Android's rotation vector sensor**, which fuses accelerometer, gyroscope and magnetometer,
  read by `AndroidDeviceOrientationDataSource` as a rotation matrix. Altitude and azimuth come
  from the pointing direction itself (`PointingMath`), not from Euler angles, so either way of
  holding works at any tilt. Readings are smoothed as vectors, so azimuth does not jump at north.
- **True north from the magnetic heading**, corrected by the declination from Android's World
  Magnetic Model (`GeomagneticField`) for the active site. The screen shows the correction it
  applied and the platform's compass accuracy, and asks for a figure-8 calibration when the
  compass reports poor accuracy.
- **The camera picture is optional.** CameraX shows the back camera behind the guide. The
  overlay is scaled to the camera's real field of view (from its focal length and sensor size),
  so the markers sit on the real sky. Without the permission or a camera, the guide works alone.
- **Layers:** `DeviceOrientationDataSource` and `MagneticDeclinationDataSource` each talk to one
  platform service; `PointingRepository` turns their readings into true altitude and azimuth;
  `PolarAlignmentViewModel` combines that with the active site. The sensor runs only while the
  screen is visible (`WhileSubscribed`). On iOS both sources are placeholders until the iOS
  app exists; Core Motion and Core Location replace them.
- **The screen stays on** while it is open; alignment takes minutes with hands on the mount.

## Consequences

- Accuracy is the phone compass's: a few degrees at best, worse near steel. The screen says so
  and points to the mount's own polar alignment to finish.
- The camera adds a new permission (asked only when the camera mode is shown) and the CameraX
  dependency.
- The same sensor stack, the camera's field of view and the `:astro` positions are the basis
  for the later sky finder; that feature adds a catalog overlay, not new sensors.
