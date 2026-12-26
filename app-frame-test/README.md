# EVLauncher 0.6.21-test — Carlinkit S2P
Independent diagnostic APK, package `com.evcar.launcher.frametest`. Does not replace the existing launcher or request privileged permissions. No Developer Mode, ADB, Shizuku, root, firmware changes, or network access required to run.
- Launch 1, 2 or 3 installed apps with best-effort Android Freeform window bounds.
- Read-only feature and ROM diagnostics; record actual visible outcome manually.
- Save selection and report; copy report after cold boot; re-open test explicitly.
- Android accepting startActivity is NOT proof of successful embedding or window placement. A full-screen result or denial is an expected outcome on locked firmware.
- Actual frame embedding, automatic recovery, live resize and Shizuku fallback remain in the main project/future integration, not in this isolated test.
- Test only while parked. No test of S2P hardware has been performed.
Build with `app-frame-test/build.sh` on a machine with JDK 17+, Android SDK platform 34 and build-tools 34.0.0. APK: `app-frame-test/out/EVLauncher-0.6.21-test.apk`. Debug signing is isolated by application ID.