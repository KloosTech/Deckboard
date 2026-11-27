# Maestro UI flows (Android)

Flows are written for the German UI (device language German, app language German). Set the app language with
`adb shell cmd locale set-app-locales de.kloostech.deckboard --locales de-DE`.

Run against a connected device or emulator and a real Nextcloud server with Deck:

```sh
export PATH=$PATH:~/.maestro/bin
./gradlew :androidApp:installDebug            # or install the release APK
maestro --device <serial> test \
  -e NC_URL=https://cloud.example.com -e NC_USER=alice -e NC_PASS=<app password> \
  .maestro/01_login.yaml
maestro --device <serial> test .maestro/02_board_card_lifecycle.yaml
```

| Flow | Covers |
|------|--------|
| `01_login` | Manual login with app password, connection test, save (clears app state first) |
| `02_board_card_lifecycle` | Create board, column, card; edit title/description/label; comment; delete card and board |
| `03_menus_settings` | Board activity and share dialogs, settings, About, open-source licenses |
| `04_wrong_password` | Wrong app password shows a clear error; Cancel keeps saved credentials |
| `05_offline` | Run with Wi-Fi and mobile data off (`adb shell svc wifi disable; svc data disable`): friendly error, no crash |
| `06_drag_card` | Sets up two columns and a card; the drag is done with `adb shell input draganddrop` (see comments) |

Flows only touch boards they create themselves and delete them at the end. Other boards on the account are never modified.
Use `--device` when the phone is connected over both USB and Wi-Fi (two adb entries for one device).
