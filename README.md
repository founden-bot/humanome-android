# Humanome for Android

The 3D anatomy app from [humanome.co](https://humanome.co), in Kotlin with its own OpenGL ES 3 renderer.

- `tools/export-body.mjs` packs the body (Z-Anatomy, CC BY-SA 4.0, built on BodyParts3D) into `app/src/main/assets`.
- `tools/icons.mjs` makes the icons from the site's own set.
- `tools/push.sh` sends the sources to the build repository; `tools/steps.sh` says what each lane builds and tests.
