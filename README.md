# The Capsule Island

A Samsung-style live-activity capsule around your camera hole, on **any** Android ROM. No root.
It's the Capsule Island from bitDroid, as a standalone app.

- One black capsule around the camera: the app's colored tile on the left, its name, song or
  time on the right fading out at the edge.
- An outline in the app's own color (its icon's strongest color, or the album art).
- More than one thing going on? A `)` bracket peeks out of the side. Swipe the capsule or tap the
  bracket to flip; it also flips by itself every 6 seconds.
- Tap music to drop down a player card (previous / play-pause / next). Long-press to play/pause.
  Tap anything else to open its app.
- Shows: music & videos, calls, timers, stopwatch, alarms, navigation, downloads, screen
  recording, charging, and Android 16 live updates.
- Independent island shapes: classic pill, rounded rectangle, soft corners, boxy, and an iPhone 14-style top-attached notch. Optional idle notch; icon avoidance and independent player styles remain available.
- Width, height, horizontal and vertical offset (−/+/reset), outline on/off, auto-flip, hide in
  landscape, and an on/off per kind.

## Install

1. Grab the newest APK from **Releases** and install it.
2. Open The Capsule Island:
   - Step 1: give it **Notification access**.
   - Step 2: turn it on in **Accessibility**.
   - If either says *Restricted setting*: App info › ⋮ › **Allow restricted settings**, then try again.
3. Tap **Show a demo**.

## How it works

- `CapsuleListener` (notification listener + media sessions) turns ongoing notifications into
  capsule items.
- `CapsuleService` (accessibility service) draws them in a `TYPE_ACCESSIBILITY_OVERLAY` window
  centered on the display cutout, so it sits above apps and the status bar. Only the capsule
  takes touches. It hides while the shade or lock screen is up.
- It doesn't read your screen's content.

Made by Alex Desrosier.
