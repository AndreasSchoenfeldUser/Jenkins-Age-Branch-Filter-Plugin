# Aufgaben

## Phase 1: Lauffähiger Build

- [x] **1.1 Maven-Build herstellen.** `mvn clean verify` ausführen und Fehler beheben, voraussichtlich allenfalls Versionskonflikte (Enforcer) oder SpotBugs-Meldungen.
  Abnahme: Build fehlerfrei, `.hpi` in `target/`, alle Tests gelaufen, keine pauschal abgeschalteten Prüfungen.
- [x] **1.2 Stand in `CLAUDE.md` aktualisieren.**

## Phase 2: Tests in Jenkins

- [x] **2.1 Formular.** Test mit `JenkinsRule`: Multibranch-Job mit dem Behaviour speichern, erneut laden und alle fünf Felder vergleichen.
  Abnahme: Auch ein geleertes Feld „Always keep“ bleibt nach dem Speichern leer.
- [x] **2.2 Eingabeprüfung.** Test für `doCheckRetentionDays` mit `30`, `0`, `-1`, leerem Wert und Text.
- [x] **2.3 Vollständiger Scan.** Test mit `JenkinsRule` und simuliertem Bitbucket Server über HTTP. Fälle: neuer Branch, alter Branch, geschützter alter Branch, HTTP 404 und 500 bei der Commit-Abfrage, alter Pull Request, alter Tag.
  Abnahme: Nur die erwarteten Jobs existieren; ein zweiter Scan fragt bekannte Commits nicht erneut ab.
- [x] **2.4 Alternder Branch.** Ein vorhandener Job wird nach Überschreiten der Frist beim nächsten Scan deaktiviert oder gemäß Orphaned Item Strategy entfernt.

## Phase 3: Test mit echtem Bitbucket (manuell)

- [x] **3.1 Testinstanz.** Plugin installieren, Job mit Source „Bitbucket server“ anlegen, Scan-Log prüfen.
  Ergebnis: am 30.12.2026 mit einem lokalen Bitbucket Server 8.19.24 und Jenkins 2.492.3 geprüft.
- [x] **3.2 Webhook.** Neuer Commit auf einem ausgeschlossenen Branch: Der Job erscheint wieder.
  Ergebnis: am 30.12.2026 mit derselben Testumgebung wie 3.1 geprüft, sowohl für einen entfernten als auch für einen deaktivierten Job.
- [ ] **3.3 Laufzeit.** Dauer des ersten und zweiten Scans im größten Repository festhalten.

## Phase 4: Betrieb

- [x] **4.1 CI.** `Jenkinsfile` als Declarative Pipeline auf einem Linux-Agent: Build, Testergebnisse, `.hpi` archivieren.
- [x] **4.2 Version 1.0.0** nach Abschluss der Phasen 1 bis 3.
  Ergebnis: am 30.12.2026 veröffentlicht, auf Entscheidung des Maintainers vor Aufgabe 3.3.

## Ideen, erst nach Rückfrage umsetzen

- Default Branch des Repositorys automatisch behalten
- Probelauf: Ausschlüsse nur protokollieren
- Eigene Fristen je Referenztyp oder Namensmuster
- Konfiguration über Job DSL dokumentieren und testen
