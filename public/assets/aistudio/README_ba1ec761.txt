# Utmusic authentication cookie validation patch

This patch changes `YouTubeCookieUtils.hasRequiredSessionCookies()` so a supported
SAPISID-family cookie is sufficient for the local cookie-presence check. A
separate SID-family cookie is no longer required.

It also updates and adds unit tests for SAPISID-family-only sessions and
SID-only rejection.

## Apply

From the root of the Utmusic repository:

```bash
git apply --check PATCH.diff
git apply PATCH.diff
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

If `git apply --check` reports that the patch does not match your checkout,
stop and inspect the current files rather than forcing the patch.

## Important

This is a targeted proposed fix, not proof that playback will work. Cookie
presence alone does not prove that YouTube accepts the session. Keep the
existing account verification, SAPISIDHASH generation, secure storage, and
InnerTubeX session handling. Never log cookie values.
