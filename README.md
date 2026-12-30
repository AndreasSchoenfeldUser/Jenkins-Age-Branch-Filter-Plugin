# Age Branch Filter

Jenkins-Plugin, das Branches, Pull Requests und Tags nach dem Alter ihres letzten Commits filtert. Es ergänzt die Branch Source **Bitbucket server** aus dem Atlassian-Plugin *Bitbucket Server Integration* (`atlassian-bitbucket-server-integration`).

## Voraussetzungen

- Jenkins 2.492.3 oder neuer
- Bitbucket Server Integration 6.0.2 oder neuer
- Zum Bauen: JDK 17 oder 21, Maven 3.9, Zugriff auf `repo.jenkins-ci.org`

## Bauen und installieren

```bash
mvn clean verify
```

Die Datei `target/bitbucket-server-scm-filter-aged-refs.hpi` unter **Manage Jenkins > Plugins > Advanced settings > Deploy Plugin** hochladen und Jenkins neu starten. Unter **Installed plugins** steht das Plugin danach als **Age Branch Filter** mit einem Link auf dieses Repository.

Für einen lokalen Test startet `mvn hpi:run` eine Jenkins-Instanz mit dem Plugin.

## Konfiguration

> **Achtung: Jobs und Build-Historie können gelöscht werden.** Überschreitet eine Referenz die Frist, gilt ihr Job beim nächsten Scan als verwaist. In der Standardeinstellung entfernt Jenkins ihn dann sofort mitsamt der Build-Historie. Wird der Filter auf einem bestehenden Multibranch-Job eingeschaltet, betrifft das alle Jobs zu alten Referenzen auf einmal. Ausgenommen sind Jobs mit laufenden oder dauerhaft aufbewahrten Builds. Schritt 3 vor Schritt 4 ausführen.

Die Screenshots stammen aus Jenkins 2.492.3 mit englischer Oberfläche. Server, Projekt und Branches sind Beispieldaten.

### 1. Bitbucket-Server in Jenkins eintragen

Dieser Schritt entfällt, wenn die Instanz schon eingerichtet ist.

Unter **Manage Jenkins > System** im Abschnitt **Bitbucket Server integration** mit **Add a Bitbucket Server instance > Instance details** eine Instanz anlegen. Name, URL und ein Access Token angeben, die Verbindung mit **Test connection** prüfen und speichern.

![Abschnitt „Bitbucket Server integration“ mit Name, URL und Access Token der Instanz](docs/images/1-bitbucket-instanz.png)

### 2. Branch Source auswählen

Im Multibranch-Job unter **Configure > Branch Sources** die Source **Bitbucket server** hinzufügen, dann Credentials, Instanz, Projekt und Repository wählen. Die Source **Bitbucket** ohne den Zusatz „server“ gehört zu einem anderen Plugin und bietet diesen Filter nicht an.

![Branch Source „Bitbucket server“ mit Credentials, Instanz, Projekt und Repository](docs/images/2-branch-source.png)

### 3. Aufbewahrung verwaister Jobs prüfen

Auf derselben Seite unter **Orphaned Item Strategy** die Option **Discard old items** abwählen. Verwaiste Jobs werden dann nur deaktiviert, ihre Build-Historie bleibt erhalten.

![Orphaned Item Strategy mit abgewählter Option „Discard old items“](docs/images/3-orphaned-item-strategy.png)

### 4. Filter hinzufügen

In der Branch Source unter **Behaviours** auf **Add** klicken und **Filter by ref age (Bitbucket Server)** wählen. Das Suchfeld im Menü verkürzt die Liste.

![Menü „Add“ unter „Behaviours“ mit dem Eintrag „Filter by ref age (Bitbucket Server)“](docs/images/4-behaviour-hinzufuegen.png)

Der Filter prüft nur Referenzen, die Jenkins auch sucht. Für Pull Requests und Tags müssen deshalb zusätzlich **Discover pull requests** und **Discover tags** eingetragen sein.

### 5. Frist und Ausnahmen festlegen

![Behaviour mit Frist, Auswahl der Referenztypen und Ausnahmen](docs/images/5-behaviour-konfigurieren.png)

| Feld | Bedeutung | Vorbelegung |
|---|---|---|
| Maximum age in days | Ältere Referenzen werden ausgeschlossen. Werte unter 1 schalten den Filter ab | 30 |
| Filter branches | Filter auf Branches anwenden | Ja |
| Filter pull requests | Filter auf Pull Requests anwenden | Nein |
| Filter tags | Filter auf Tags anwenden | Nein |
| Always keep | Namen, die nie ausgeschlossen werden. Trennung durch Leerzeichen, `*` als Wildcard. Pull Requests heißen `PR-<Nummer>` | `main master develop release/*` |

Mit **Save** speichern. Jenkins startet danach von selbst einen Scan.

### 6. Scan-Log kontrollieren

**Scan Multibranch Pipeline Log** nennt jede ausgeschlossene Referenz mit dem Datum ihres letzten Commits:

![Scan-Log mit den Zeilen „Age filter: excluding …“](docs/images/6-scan-log.png)

Referenzen, die bleiben sollen, unter **Always keep** eintragen und erneut scannen. In der Übersicht stehen danach nur noch die aktuellen und die geschützten Referenzen. Jobs, die es vorher schon gab, bleiben deaktiviert sichtbar, solange **Discard old items** abgewählt ist.

![Job-Übersicht mit vier Branches und einem Pull Request](docs/images/7-ergebnis.png)

Im Beispiel bleiben `main` und `release/2.4` trotz alter Commits erhalten, weil sie unter **Always keep** stehen.

### 7. Aufräumen einschalten

Stimmt das Ergebnis, kann **Discard old items** wieder eingeschaltet werden, bei Bedarf mit einer Aufbewahrungsdauer oder Höchstzahl. Das Speichern startet sofort einen Scan. Ohne Aufbewahrungsdauer oder Höchstzahl löscht dieser alle verwaisten Jobs samt Build-Historie.

## Verhalten

- Maßgeblich ist das Committer-Datum des letzten Commits.
- Lässt sich das Datum nicht ermitteln, bleibt die Referenz erhalten. Das Scan-Log nennt den Grund.
- Pro Commit erfolgt eine REST-Abfrage. Ergebnisse bleiben bis zum Neustart von Jenkins im Speicher, höchstens 20.000 Einträge.
- Ausgeschlossene Referenzen behandelt Jenkins nach der Orphaned Item Strategy. In Bitbucket wird nichts verändert.

## Hinweis zur Kompatibilität

Das Plugin verwendet Klassen aus `com.atlassian.bitbucket.jenkins.internal`. Sie sind keine zugesicherte Schnittstelle. Vor einem Update des Atlassian-Plugins sollte die Version in der `pom.xml` angehoben und `mvn clean verify` ausgeführt werden.

## Weiterentwicklung

`CLAUDE.md` enthält die Projektregeln für Claude Code, `docs/architektur.md` den Aufbau und `docs/aufgaben.md` die offenen Aufgaben.
