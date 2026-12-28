# Touch Grass

A personal Android app that ruins your screen in funny ways when you spend too long on social media.

- Logic (timer, escalation, safety rules): `app/src/main/java/dev/touchgrass/logic`, unit-tested
- Effects, all drawn in code: `.../fx`
- Overlay window and watcher service: `Overlay.kt`, `WatchService.kt`

GitHub Actions builds, signs and tests every push. The signing key lives in the repository secrets.
