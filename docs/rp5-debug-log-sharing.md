# RP5 debug-log sharing action

The existing **Share debug logs** action already uses Eden's document provider to share the current or previous `eden_log.txt`.

This change moves the existing action to the top of the Home Settings grid and labels it **Share debug log**. Its description identifies `eden_log.txt` and explains that it shares the current or previous debug log for troubleshooting.

The separate **Share GPU logs** action remains unchanged. This change does not add a log-deletion or log-clearing action.

## Validation

- Build the arm64 RP5 test APK.
- Open Home Settings and confirm **Share debug log** is the first tile.
- Tap it and confirm Android's share sheet receives the current or previous `eden_log.txt`.
- Confirm the separate GPU-log sharing action remains available.
