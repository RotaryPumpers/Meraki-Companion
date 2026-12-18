# Reporting issues and releasing Companion

Owners can report problems and ask questions on the [Meraki Companion forum](https://rotarypumpers.com/forums/meraki-companion/). A GitHub account is optional.

When Jeff and Claude confirm a forum report is a bug, the builder checks for an existing GitHub issue. Open a matching issue if needed, label it `bug` or `known issue`, and link the forum post. Summarize the symptoms and reproduction steps. Omit names, serial numbers, IP addresses and MAC addresses from copied text and attachments.

For either issue form, copy the Companion version from **gear › Help & updates** and attach the ZIP from **gear › Help & updates › Send to support**. The ZIP contains filtered troubleshooting data. **Gear › Backup & restore › Back up everything** creates a personal backup that can contain photos.

## Release workflow

1. Keep each release’s fixes on one branch, such as `release/beta-6.0`. Open one pull request into `main`, titled `Beta 6.0 (build NNN)` with the actual version and build number.
2. Use the release PR template. Describe owner-visible changes, compare the machine payload with the previous release, list fixed issues using `Closes #12` with the actual issue number, and report test, Lint, checksum and phone-check results.
3. Wait for Jeff’s release approval in chat before merging. After the merge, tag the approved commit, publish the release and attach the kit ZIP, signed APK and checksums.
4. Verify linked issues closed and add “Fixed in Beta 5.x” with the actual version and a link to the public release.
