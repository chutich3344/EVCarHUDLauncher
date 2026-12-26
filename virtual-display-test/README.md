# EVLauncher 0.6.22-test — VirtualDisplay Native
Independent APK/package com.evcar.launcher.frametest.v22. No permissions, developer mode, ADB, Shizuku, root, or ROM modifications; no screen mirroring. Test while parked.
1. Choose Public or Private. Create a display targeting the visible TextureView, own-content-only.
2. Internal Presentation proves whether content can render into the frame. Tap its button: same-process View dispatch only, not system input injection.
3. Test launching the internal Activity with Android's display ID; check the visible result.
4. Pick an external app, request permission preflight with isActivityStartAllowedOnDisplay; launch only if permitted. A successful request is not proof of app placement. Record observed output.
5. Release the display and copy report. Test both public and private if practical. Some ROMs may move the task to the primary display on release.
No claim of external input injection: the diagnostic reports its permission and touches captured by the host; Android restrictions remain. No complete multi-app embedding, persistence or integration into the main launcher yet.
