<!--
Thanks for contributing to BetterClock!

Please skim CONTRIBUTING.md if you haven't:
https://github.com/COLDESTBOW30654/BetterClock/blob/main/CONTRIBUTING.md

Two things it's easy to get wrong:
  • Architectural rule: Room entities, DAOs and `@Query` strings never leak
    above the data layer. Everything else talks to a repository.
  • Don't bump `versionName` / `versionCode` in ordinary PRs. That bump
    reaching `main` (or `release/**`) is what triggers a release build.
-->

### What this changes


### Why

<!-- Link the issue this implements or fixes, e.g. Closes #123. -->


### How it was tested

<!--
Which of these ran green, and anything you exercised by hand. On-device notes
are especially useful for UI changes, and essential for anything touching the
alarm engine.

  ./gradlew lintDebug :app:testDebugUnitTest :app:assembleDebug
  python3 scripts/check_translations.py
-->


### Checklist

- [ ] `./gradlew lintDebug :app:testDebugUnitTest :app:assembleDebug` passes locally
- [ ] New domain logic comes with JVM unit tests under `app/src/test/`
- [ ] Room types stay inside the data layer
- [ ] `python3 scripts/check_translations.py` passes (if strings changed)
- [ ] `CHANGELOG.md` updated under `## [Unreleased]`, if the change is user-visible
- [ ] No unintended `versionName` / `versionCode` bump
- [ ] No temporary planning or scratch files committed
