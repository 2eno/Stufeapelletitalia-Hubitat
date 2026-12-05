---
paths:
  - "drivers/**/*.groovy"
---
# Hubitat-Treiber
- Netzwerk nur über Hubitat-APIs (`httpPost`/`asynchttpPost` etc.); API-Antworten laufen
  über `asyncResponse` bzw. die Handler-Methoden mit `data`-Map.
- Zeitsteuerung mit `runIn`/`schedule`; `unschedule()` in `uninstalled()` beibehalten.
- Zustand in `state` (Tokens, Register-Map); beim Zurücksetzen über `clearSession` entfernen.
- Formeln der Register-Map nur mit dem eigenen Parser (`evalFormula`) auswerten, nie mit `eval`.
- Neue Attribute in `metadata` deklarieren; Logs mit `device.displayName` präfixen und
  Debug-Logs hinter `settings.logEnable` halten.
- Rohwert `0x8000` (`READING_ERROR_VALUE`) ist ein Lesefehler; `regValue` liefert dann bei aktivem `readingErrorFix` null.
