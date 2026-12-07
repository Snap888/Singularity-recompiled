# Docker Android APK build

The Android wrapper can be compiled on a standard GitHub-hosted `ubuntu-24.04` runner.
The complete APK also embeds prebuilt runtime files that are not stored in this public
repository. Keep those files in private storage and provide the workflow with a HTTPS
download URL; do not commit proprietary binaries or signing keys.

## Private input archive

Create a gzip tar archive whose top-level layout is:

```text
nfshpr_nx2android-main/
  launcher/build_launcher.py
  launcher/extra_libs/                 # optional PanVK libraries
  apks/NeedForSpeedHotPursuitRemastered_racing_hud.apk  # optional
deps/
  RunnerRecompiled-shell.apk
pc-recomp/
  bin-android/libmepc.so
pc-deps/
  msvcr90.dll
  msvcp90.dll
  msvcr80.dll
  rebased/PhysXLoader.dll
  rebased/PhysXCore.dll
  rebased/PhysXCooking.dll
```

From the directory containing those four top-level folders, create the archive:

```bash
tar -czf singularity-build-inputs.tar.gz \
  nfshpr_nx2android-main deps pc-recomp pc-deps
```

Upload it to private HTTPS object storage (or a private artifact service that provides a
direct archive URL). The workflow downloads it at build time and deletes it with the
ephemeral runner.

## GitHub repository configuration

Set repository variable:

- `SINGULARITY_BUILD_INPUTS_URL`: direct HTTPS URL to the archive; alternatively pass the URL in the manual workflow-dispatch input.

Optional repository secrets:

- `SINGULARITY_BUILD_INPUTS_TOKEN`: bearer token if the URL endpoint requires it.
- `SINGULARITY_SIGNING_KEY_JSON_B64`: base64-encoded JSON signing key. Keep the same
  key between builds to allow installing updates over the previous APK. If omitted,
  the script generates a new key and Android will require uninstalling an APK signed
  with a different key before installing this build.

## Output

The workflow builds `Singularity_v0.2.15.apk`, checks ZIP integrity and required
ARM64 entries, then uploads artifact `Singularity-Android-APK` for 14 days.

The Docker image pins Ubuntu 24.04, OpenJDK 17, Android platform 34, Android NDK r27c,
and D8/R8 8.3.37. The same Python build script remains usable on Windows and Linux.
