# WYPR

Native Android gallery cleaner built with Kotlin, Jetpack Compose, MediaStore,
Room, WorkManager and Media3. Author: **aswab007-ops**.

The existing project is being published in eight daily source batches, ordered
from build setup and core rules through storage, gallery processing and UI to
app integration, tests and documentation. This is a staged source import;
intermediate commits are not complete buildable releases. Commit dates record
publication dates. The complete project arrives with the final batch.

## Publication order

1. Android Studio and Gradle project configuration
2. Media rules, similarity algorithms and unit tests
3. Local database, schema history and preferences
4. MediaStore access and library repository
5. Analysis workers and background gallery refresh
6. Compose design system, dashboard, settings and branding
7. Cleaning, review, playback, compression, widgets and app wiring
8. Android integration tests and project documentation

Media processing stays on the device. The app requests no Internet permission.
Generated files, machine configuration and APKs are excluded.
