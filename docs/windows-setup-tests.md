# Windows setup acceptance tests

Reference kit: public Beta 5.4, build 115. The top-level machine/ directory contains 13 files. All 13 matched the SHA-256 values in the Mac kit. Windows execution and combined-kit checks below are pending.

| Check | Passing result |
| --- | --- |
| Native builds | Build the setup, backup receiver and pairing display helpers for windows/amd64 and windows/arm64. Run the Go tests on macOS and on Windows, recording OS, architecture and test results separately from compilation. |
| Launcher | From Explorer launch the extracted kit on x64 and ARM64, including a path with spaces and non-ASCII characters. Confirm native executable selection, readable UTF-8 menu text, correct working directory and the final pause. Also test a 32-bit command shell on a 64-bit OS. |
| Extraction | Opening the launcher directly from Explorer’s ZIP view prints the extraction instruction and exits before setup. A fully extracted kit in a temporary folder still works. |
| Portable helpers | Check host process invocations in the Windows build, including fallback and failure paths. Verify operation on a clean Windows installation with no optional Telnet client or Unix tools. |
| Menu and storage | Compare each menu item with the Mac kit. Confirm the remembered address, logs and backup files land under the current user's local application-data directory. Test a standard user account. |
| Compatibility | Exercise menu 6 against a controlled fixture for supported, unsupported, disconnected and busy displays. Check that compatibility checks leave machine state untouched. |
| Pairing | Use a disposable test credential. Confirm local HTML opens in the default browser, the QR decodes to the expected value, console fallback works, no listener starts, and another standard user cannot read the file. Check cleanup after success, cancellation, failure and normal menu exit. |
| Backup | Confirm the firewall explanation appears before the receiver starts. On a PC with two network adapters, check the bound local address. Verify the backup checksum and verify the listener closes after success, timeout, cancellation or a failed transfer. Test the firewall-denied path. |
| Install and remove | On a resettable test target, verify the recovery backup, setup, restart, pairing and removal, including a normal restart after removal. Record each result. |
| Combined archive | Compare the complete relative path set and raw bytes under machine/ in both ZIPs. Reject additions, omissions or line-ending changes. Extract the combined kit on Windows and independently verify its manifest and both launchers. |
| Owner screenshots | Capture the menu, a disposable QR page, the actual firewall prompt and the actual SmartScreen prompt in the Windows guest. Exclude real pairing material, machine addresses and account names. Record any prompt that did not appear. |

Record Windows 10 and 11 results and x64 and ARM64 coverage explicitly. Merge the Windows work only after the Windows test passes.
