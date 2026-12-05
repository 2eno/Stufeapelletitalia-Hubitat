# CLAUDE.md

Hubitat-Treiber (Groovy) für Pelletöfen mit Micronova/Navel-WLAN-Modul über die
Agua-IoT-Cloud (App „Stufe a pellet Italia“). Doku: README.md (EN), README.de.md (DE).

## Build / Test
- Kein Build-System, keine Tests, keine CI. Der Treiber wird per Copy-and-paste in
  Hubitat „Drivers Code“ eingefügt.
- Auf der Entwicklungs-VM ist kein Groovy installiert; es gibt keinen lauffähigen Testbefehl.
  Änderungen daher sorgfältig per Code-Review prüfen (Klammern, Typen, Sandbox-Regeln).

## Struktur
- `drivers/stufe-a-pellet-italia.groovy` – der gesamte Treiber (metadata, Befehle,
  Cloud-API-Aufrufe, Register-Auswertung, eigener Formel-Parser).
- `README.md`, `README.de.md` – Nutzerdoku; beide Sprachen synchron halten.
- `.claude/rules/` – Themenregeln (pfadgebunden).

## Harte Regeln
- Hubitat-Sandbox: keine beliebigen Imports (nur `groovy.json.*`, `groovy.transform.Field`
  sind in Gebrauch), kein `eval`, kein `Eval`, keine Reflection, kein `System`/Dateizugriff.
- Zugangsdaten (E-Mail/Passwort), Tokens und Seriennummern nie loggen oder einchecken.
- Standardwerte (API-URL, Customer-Code 015142, Brand-ID) nur bewusst ändern.
- Bei Verhaltensänderung `DRIVER_VERSION` erhöhen und README-Funktionstabelle nachziehen.
- Code, Kommentare, Logs und Treiber-UI sind englisch; Deutsch nur in README.de.md.
- Nie auf main pushen; Änderungen nur per PR.
