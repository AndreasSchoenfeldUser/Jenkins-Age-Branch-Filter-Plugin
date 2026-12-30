# CLAUDE.md

Jenkins-Plugin, das Branches, Pull Requests und Tags nach dem Alter ihres letzten Commits filtert. Es erweitert die Branch Source **Bitbucket server** des Atlassian-Plugins `atlassian-bitbucket-server-integration`. Für die Source **Bitbucket** (`cloudbees-bitbucket-branch-source`) gibt es bereits `bitbucket-scm-filter-aged-refs`; sie ist nicht Ziel dieses Projekts.

Vor Änderungen lesen:

- `docs/architektur.md`: Ablauf, Klassen, Entscheidungen, verwendete Fremdklassen
- `docs/aufgaben.md`: offene Aufgaben mit Abnahmekriterien

## Stand

Geprüft: `mvn clean verify` mit JDK 17, 21 und 25 (Jenkins 2.492.3, Bitbucket Server Integration 6.0.2) einschließlich Enforcer und SpotBugs, 26 Tests (8 Filterlogik, 3 Eingabeprüfung, 5 mit Jenkins-Instanz für Registrierung, Formular und Anzeige im Plugin-Manager, 4 mit vollständigen Scans gegen einen simulierten Bitbucket Server, auch für alternde Branches, 6 generierte aus `InjectedTest`). Mit JDK 27 bricht der Build im `maven-license-plugin` ab („Unsupported class file major version 71“).

Das `Jenkinsfile` lief in einer Jenkins-Testinstanz unter macOS mit Git-Checkout, je einmal erfolgreich und mit fehlschlagendem Test.

Mit einem lokalen Bitbucket Server 8.19.24 geprüft: Installation der `.hpi`, Scan mit Branches, Pull Requests und Tags, Cache beim zweiten Scan, Deaktivieren und Entfernen verwaister Jobs. Über Webhooks: Rückkehr entfernter und deaktivierter Jobs nach einem neuen Commit (Branch und Pull Request), Ausschluss alter Commits, gelöschte Branches. Bitbucket 8.19 startet nur mit Git unter 2.51.

Noch nicht geprüft: `Jenkinsfile` auf einem Linux-Agent und Laufzeit in einem großen Repository. Diesen Abschnitt aktualisieren, sobald sich daran etwas ändert.

## Befehle

```bash
mvn clean verify                                 # Build, alle Tests, SpotBugs, .hpi in target/
mvn test -Dtest=AgedRefsSCMHeadFilterTest        # nur Filterlogik
mvn test -Dtest=BitbucketServerAgedRefsTraitTest # Registrierung in Jenkins
mvn hpi:run                                      # lokales Jenkins unter http://localhost:8080/jenkins/
mvn dependency:tree                              # bei Versionskonflikten
```

Voraussetzungen: JDK 17 oder 21, Maven 3.9, Zugriff auf `repo.jenkins-ci.org`.

## Regeln, die nicht verletzt werden dürfen

1. **Im Zweifel behalten.** Lässt sich das Alter nicht ermitteln, wird die Referenz nicht ausgeschlossen. Ein falscher Ausschluss kann dazu führen, dass Jenkins Jobs samt Build-Historie löscht.
2. **Keine Exception aus `isExcluded`** wegen einer fehlgeschlagenen Abfrage. Das Atlassian-Plugin überspringt bei einer `IOException` die Referenz, was wie ein Ausschluss wirkt.
3. **Nur lesend.** Das Plugin ändert oder löscht nichts in Bitbucket.
4. **Keine Credentials im Log** und keine eigene Credentials-Verwaltung. Es gelten die der Branch Source.
5. **Konfiguration bleibt kompatibel.** Felder von `BitbucketServerAgedRefsTrait` stehen in der `config.xml` der Jobs. Nach dem ersten Release weder umbenennen noch entfernen, ohne `readResolve` und einen Test mit alter Konfiguration.
6. **Jeder Ausschluss steht im Scan-Log** mit Name und Commit-Datum.

## Konventionen

- Java 17, 4 Leerzeichen, kein Lombok, keine zusätzlichen Laufzeitabhängigkeiten ohne Rückfrage.
- Kommentare und Dokumentation auf Deutsch, englische Fachbegriffe unverändert. Bezeichner, Log-Ausgaben und UI-Standardtexte auf Englisch, deutsche UI-Texte in `config_de.properties`.
- Tests mit JUnit 4. Filterlogik ohne Jenkins über `CommitDateResolver` testen; `JenkinsRule` nur, wo eine Instanz nötig ist. Beim Hinzufügen von Verhalten zuerst den Test schreiben.
- Neue Formularfelder benötigen `@DataBoundSetter`, einen Eintrag in `config.jelly`, die deutsche Übersetzung, die README-Tabelle und einen Test.
- `doCheck…`- und `doFill…`-Methoden mit `@POST` versehen.

## Bekannte Fallstricke

- **Jelly-Standardwerte:** `f:textbox` verwendet `default` nur, wenn der gespeicherte Wert `null` ist; ein Leerstring bleibt leer (geprüft mit Jenkins 2.492.3). `getAlwaysKeep()` darf deshalb für ein geleertes Feld nicht `null` liefern.
- **Interne Klassen:** `com.atlassian.bitbucket.jenkins.internal` ist keine zugesicherte API. Signaturen im Quellcode der Version aus der `pom.xml` nachsehen, nicht annehmen: https://github.com/jenkinsci/atlassian-bitbucket-server-integration-plugin (Tag `atlassian-bitbucket-server-integration-<Version>`).
- **Zeitstempel:** `BitbucketSCMHead.getUpdatedDate()` ist bei Branches und Tags `-1`, bei Pull Requests das Änderungsdatum des PR. Für das Alter ungeeignet.
- **PR-Namen:** `head.getName()` liefert `PR-123`, der Source Branch steht in `getOriginName()`.

## Arbeitsweise

- Aufgaben einzeln in der Reihenfolge von `docs/aufgaben.md` bearbeiten und dort abhaken.
- Eine Aufgabe ist erst fertig, wenn `mvn clean verify` fehlerfrei läuft. Schlägt ein Test fehl, die Ursache beheben, nicht den Test abschwächen.
- Nicht ausgeführte Prüfungen ausdrücklich nennen.
- Commit, Push und Release nur nach Aufforderung.
