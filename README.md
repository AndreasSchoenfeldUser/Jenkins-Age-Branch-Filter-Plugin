# Bitbucket Server Aged References SCM Filter

Jenkins-Plugin, das Branches, Pull Requests und Tags nach dem Alter ihres letzten Commits filtert. Es ergänzt die Branch Source **Bitbucket server** aus dem Atlassian-Plugin *Bitbucket Server Integration* (`atlassian-bitbucket-server-integration`).

## Voraussetzungen

- Jenkins 2.492.3 oder neuer
- Bitbucket Server Integration 6.0.2 oder neuer
- Zum Bauen: JDK 17 oder 21, Maven 3.9, Zugriff auf `repo.jenkins-ci.org`

## Bauen und installieren

```bash
mvn clean verify
```

Die Datei `target/bitbucket-server-scm-filter-aged-refs.hpi` unter **Manage Jenkins > Plugins > Advanced settings > Deploy Plugin** hochladen und Jenkins neu starten.

Für einen lokalen Test startet `mvn hpi:run` eine Jenkins-Instanz mit dem Plugin.

## Konfiguration

**Multibranch-Job > Configure > Branch Sources > Bitbucket server > Behaviours > Add > Filter by ref age (Bitbucket Server)**

| Feld | Bedeutung | Vorbelegung |
|---|---|---|
| Maximum age in days | Ältere Referenzen werden ausgeschlossen | 30 |
| Filter branches | Filter auf Branches anwenden | Ja |
| Filter pull requests | Filter auf Pull Requests anwenden | Nein |
| Filter tags | Filter auf Tags anwenden | Nein |
| Always keep | Namen, die nie ausgeschlossen werden. Trennung durch Leerzeichen, `*` als Wildcard | `main master develop release/*` |

## Verhalten

- Maßgeblich ist das Committer-Datum des letzten Commits.
- Lässt sich das Datum nicht ermitteln, bleibt die Referenz erhalten. Das Scan-Log nennt den Grund.
- Pro Commit erfolgt eine REST-Abfrage. Ergebnisse bleiben bis zum Neustart von Jenkins im Speicher, höchstens 20.000 Einträge.
- Ausgeschlossene Referenzen behandelt Jenkins nach der Orphaned Item Strategy. In Bitbucket wird nichts verändert.

## Hinweis zur Kompatibilität

Das Plugin verwendet Klassen aus `com.atlassian.bitbucket.jenkins.internal`. Sie sind keine zugesicherte Schnittstelle. Vor einem Update des Atlassian-Plugins sollte die Version in der `pom.xml` angehoben und `mvn clean verify` ausgeführt werden.

## Weiterentwicklung

`CLAUDE.md` enthält die Projektregeln für Claude Code, `docs/architektur.md` den Aufbau und `docs/aufgaben.md` die offenen Aufgaben.
