# Contributing to Aaru AI

Thanks for helping improve Aaru AI.

## Before opening a pull request

- Search existing issues and pull requests to avoid duplicate work.
- Keep changes focused and explain the user-visible behavior.
- Never commit API keys, signing material, tokens, personal data, or generated local configuration.
- Avoid unrelated formatting or large dependency changes.
- Add or update unit/Robolectric tests for behavior changes.
- Update user-facing strings and documentation when behavior changes.

## Local verification

Use JDK 21 and Android SDK Platform 36, then run:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lint
./gradlew :app:assembleDebug
```

Include the results in your pull request. If a command cannot be run, say so explicitly.

## Pull request checklist

- [ ] The change solves one clearly described problem.
- [ ] Tests cover the changed behavior.
- [ ] No secrets or personal data are included.
- [ ] Android permissions and user consent are handled correctly.
- [ ] Accessibility and Hindi/English strings are considered.
- [ ] README or privacy documentation is updated when needed.
- [ ] CI passes.

## Voice and background execution

Microphone/background listening changes must follow current Android foreground-service and runtime-permission rules. Do not add hidden recording, bypass user consent, or start microphone capture unexpectedly. Explain the notification, stop control, lifecycle, and supported Android versions in the PR.
