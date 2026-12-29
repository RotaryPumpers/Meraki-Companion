# Reporting issues and releasing Companion

Owners can report problems and ask questions on the [Meraki Companion forum](https://rotarypumpers.com/forums/meraki-companion/). A GitHub account is optional.

When a forum report is confirmed as a bug, check for an existing GitHub issue. Open a matching issue if needed, label it `bug` or `known issue`, and link the forum post. Summarize the symptoms and reproduction steps. Omit names, serial numbers, IP addresses and MAC addresses from copied text and attachments.

In either issue form, choose Android, iPhone, or iPad and include the app version. On Android, find it in **gear → Help & updates**. On iPhone or iPad, find it at the bottom of **Care**. Review diagnostics before sharing. Keep pairing credentials and personal backups private.

## Release workflow

1. Keep each release’s fixes on one branch, such as `release/beta-6.0`. Open one pull request into `main`, titled `Beta 6.0 (build NNN)` with the actual version and build number.
2. Use the release PR template. Describe owner-visible changes, compare the machine payload with the previous release, list fixed issues using `Closes #12` with the actual issue number, and report test, Lint, checksum and phone-check results.
3. Wait for the maintainer’s approval before merging and publishing. Tag the approved commit. Attach the Android kit and signed APK for Android releases, or the audited unsigned IPA for iOS releases, with checksums. Mark the iOS beta as a pre-release.
4. Verify linked issues closed and add “Fixed in Beta 5.x” with the actual version and a link to the public release.
