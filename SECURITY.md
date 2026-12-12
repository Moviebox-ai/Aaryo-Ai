# Security Policy

## Reporting a vulnerability

Please do not publish exploitable security details in a public issue or pull request. Contact the repository maintainer privately through the GitHub profile/contact method configured for this repository. Include:

- A concise description and impact.
- Affected commit, version, Android version and device (if known).
- Reproduction steps or a minimal proof of concept.
- Any suggested mitigation.

Do not include real API keys, passwords, tokens, personal data, or private user content in a report.

## Supported versions

Security fixes are currently considered for the latest code on the default branch. This project is under active development and does not yet publish a formal release support window.

## Security expectations

- Keep Gemini and other credentials out of source control and APK assets.
- Use HTTPS for network requests.
- Validate untrusted input and handle provider/network errors safely.
- Request microphone and other sensitive permissions only when the related feature is used.
- Make microphone activity visible and user-controllable.
- Do not introduce hidden recording, credential collection, spyware, or unauthorized device access.
