# V29 Native Pair test (not embedded View)
V28 remains unchanged. This standalone APK requests Android's public split-screen launch API from a resizable LANE test activity. No root, Shizuku, developer mode, screen capture, Accessibility service or API key. It does not claim to embed another Activity into a View.
- Start EVLauncher V29 Native Pair-test.
- Choose Google Maps, Waze, Vietmap Live, or another installed app. Tap Mở cạnh; test whether LANE remains visible and status says MULTI-WINDOW: YES.
- Google Maps only: optionally type a destination and tap Mở cạnh to request actual native navigation.
- If first launch opens fullscreen, return to test and try Task mới (adds MULTIPLE_TASK). Some apps/OEMs ignore the flag.
- Drag system divider and touch both apps; verify map navigation persists and screenshot status. Use Sao chép log to report.
- No full-screen or success assumption: actual split and route must be visually verified on S2P. This is a separate approach from V28 SurfaceControlViewHost.
