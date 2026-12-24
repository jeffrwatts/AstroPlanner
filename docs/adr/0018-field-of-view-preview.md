# 0018. Field-of-view preview

- **Status:** Proposed
- **Date:** 2026-12-19

## Context

Before a night out, an observer wants to see how an object sits in their camera: whether it
fits, how much room is around it, and which way to turn the camera. That needs a real image of
the sky around the object with the active setup's frame (ADR 0017) drawn on it.

NASA SkyView renders survey cut-outs on request. It is free and needs no key, but it is slow
(a 5° image took 8–20 seconds in testing), fails now and then, and serves images up to about 5°
well; larger fields mean stitching several requests.

The work is split in two phases (#34):

1. **Phase 1 (this decision):** the preview on the device, calling SkyView directly.
2. **Phase 2:** something that holds up for many users: precomputed images served by our
   backend (#4), retries and fallbacks, mosaics for fields larger than 5°, and a polite request
   pattern agreed with the image service.

## Decision

- **One image per object, transformed on the device.** The app asks for a single 5° square
  centred on the object, then zooms, pans, rotates and flips it on the phone. Gestures and
  switching setups never fetch, so an object costs one request, and the image is shared by
  every setup. Re-rendering a rotated image on the server was the alternative; it costs a
  request per angle and gives nothing the phone cannot draw.
- **5° at 3000 pixels, DSS, JPEG** (`SkyViewImageSource`). Compared on M51, zoomed to a C8-sized
  1° view, this is about as sharp as a dedicated 2° request (6″ against 4.8″ per pixel, close to
  the survey's own detail), where 1500 pixels went visibly soft. JPEG is a quarter of the PNG
  (1.3 MB against 5.3 MB) with no visible difference. If the C8 view looks soft on real phones,
  a second 2° size is the next step.
- **Gnomonic (TAN) projection, north up.** The image and `:astro`'s `FieldOfViewMath` use the
  same projection, so tangent-plane offsets map linearly to pixels and the frame needs no
  correction for distortion.
- **The camera frame stays fixed on screen; the sky moves under it** (`Framing`). This matches
  what the camera sees. An N/E marker, two arms at right angles, turns and mirrors with the image.
  The screen reads out the frame's centre (RA/Dec) and the camera angle as a position angle
  (from north through east), the figure capture software asks for.
- **Contrast is applied on the device.** The served image is flat grey; a black-point stretch
  darkens the sky, so a single image serves every preference. The sky's grey level differs per
  field (SkyView's log scaling follows each image's own range), so it is measured once per image
  from a downsampled copy, off the main thread (`ImageStretch` in `:astro`); the slider maps
  contrast to a black point just under that level and recomputes nothing.
- **Coil fetches and caches the image**, as it does the photos (ADR 0016): memory and disk
  cache, keyed by URL. Positions are rounded so the same object always gives the same URL. The
  app's image loader allows a minute to read, past OkHttp's 10-second default, and every image
  request carries a User-Agent naming the app and its repository.
- **The shared layer builds the request, the UI fetches it.** `SkyImageSource` turns a position
  into a `SkyImage` (URL, centre, size); the ViewModel holds it with the framing. There is no
  repository yet: nothing is stored beyond the image cache, and phase 2's backend replaces the
  source behind the same interface.
- **A failed fetch shows a message and a retry button.** Retries, fallbacks and failure
  reporting belong to phase 2.
- **Deep-sky objects only.** The Moon and planets move against the survey images.

## Consequences

- An object's preview is one 1.3 MB download, then free; switching setups and moving around cost
  nothing.
- Frames near 5° (the RedCat's 4.48° × 3.00°) can show the image's edge when rotated, as the
  frame's diagonal (5.39°) is larger than the image. *Since lifted without mosaics:* the bucket
  also holds 10° images (AstroPlannerBackend ADR 0002), and a frame whose diagonal is over 3.5°
  gets the 10° image (`fieldDegreesFor`). It still opens zoomed to the frame. A change of setup
  can then mean a second download.
- Every user's phone calls SkyView. That is acceptable while the app is in testing; phase 2's
  backend precomputes the images once per object instead.
- Gestures update the ViewModel's state synchronously, without coroutines, so drags stay smooth.

## Phase 2 begun: precomputed images (2026-12-21)

- `CdnSkyImageSource` replaces `SkyViewImageSource` in DI. It builds the URL of a precomputed
  image in the public bucket `astroplanner-sky-images`, which AstroPlannerBackend's image job fills
  (that repository's ADR 0002 and `specs/sky-images.md`). The path is the position written in
  degrees to four decimals; `CdnSkyImageSourceTest` repeats the spec's test vectors so app and job
  always agree.
- The images are DSS2 red from CDS hips2fits with an asinh stretch: same size, field and
  orientation as SkyView's, with a darker sky. The contrast control measures each image's own
  sky level, so it needs no change.
- `SkyImage` gains `fallbackUrl`, SkyView's URL for the same field. The preview tries it when the
  bucket has no image at that position (404) or the request fails, so objects the job has not
  covered yet still load.
- Credits for DSS (CC BY-NC-SA 4.0), hips2fits and SkyView are in Settings → About; the preview's
  credit line points there.
