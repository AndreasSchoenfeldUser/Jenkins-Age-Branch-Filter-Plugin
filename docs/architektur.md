# Architektur

## Ablauf eines Scans

1. `BitbucketSCMSource.retrieve` erzeugt einen `BitbucketSCMSourceContext` und wendet alle Behaviours an.
2. `BitbucketServerAgedRefsTrait.decorateContext` holt den REST-Client, berechnet den Stichtag und registriert den `AgedRefsSCMHeadFilter`. Bei einer Frist unter einem Tag oder fehlender Server-Konfiguration registriert er keinen Filter und schreibt den Grund ins Scan-Log.
3. Die Discovery Traits des Atlassian-Plugins liefern Branches, Pull Requests und Tags.
4. Für jede Referenz ruft `SCMSourceRequest.process` die Filter auf. Namensfilter der SCM API laufen als Prefilter zuerst und sparen damit REST-Abfragen.
5. Ausgeschlossene Referenzen meldet die Source nicht an Jenkins. Nach einem vollständigen Scan greift die Orphaned Item Strategy.

Webhook-Events durchlaufen denselben Weg, jedoch nur für die betroffenen Referenzen. Ein Event legt Jobs an oder aktiviert sie wieder, deaktiviert oder entfernt aber keine; das geschieht erst beim nächsten vollständigen Scan. Ausschlüsse durch Events stehen im Log unter „Multibranch Pipeline Events“ statt im Scan-Log.

## Klassen

| Klasse | Aufgabe |
|---|---|
| `BitbucketServerAgedRefsTrait` | Konfiguration, Formular, Registrierung des Filters |
| `AgedRefsSCMHeadFilter` | Entscheidung je Referenz, ohne Abhängigkeit von einer Jenkins-Instanz |
| `CommitDateResolver` | Schnittstelle Commit-Hash zu Zeitstempel, in Tests als Lambda ersetzbar |
| `BitbucketCommitDateResolver` | REST-Abfrage mit Cache |

## Entscheidungslogik in `isExcluded`

1. Referenztyp nicht ausgewählt: behalten
2. Name passt auf `alwaysKeep`: behalten
3. Kein Commit-Hash oder nur Nullen (gelöschte Referenz im Webhook): behalten
4. Abfrage fehlgeschlagen oder Commit unbekannt: behalten, Hinweis im Log
5. Commit-Datum gleich oder nach dem Stichtag: behalten
6. Sonst: ausschließen, Eintrag im Log

## Entscheidungen

**Eigenes Plugin statt Fork.** `BitbucketSCMSource.DescriptorImpl.getTraitsDescriptorLists` nimmt passende Traits anderer Plugins auf. Ein Eingriff in das Atlassian-Plugin ist nicht nötig.

**Ein Behaviour mit Checkboxen.** Das CloudBees-Pendant hat vier getrennte Behaviours. Hier genügt eines, weil sich Frist und Ausnahmen meist auf alle Typen beziehen.

**Committer-Datum.** Maßgeblich ist `committerTimestamp`, nicht das Author-Datum. Nach einem Rebase gilt ein Branch damit als aktuell.

**Commit-Datum auch bei Pull Requests.** `updatedDate` des PR ändert sich ebenfalls durch Kommentare oder neue Reviewer und wird deshalb nicht verwendet.

**Eine Abfrage je Commit.** Der Branch-Client des Atlassian-Plugins liefert keine Commit-Metadaten. Der Cache gleicht das aus. Er ist statisch, hat 20.000 Einträge (LRU) und verwendet nur den Commit-Hash als Schlüssel, weil das Datum zu einem Hash unveränderlich ist. Fehlschläge werden nicht gespeichert.

**Client über `BitbucketBranchDiscoveryTrait.DescriptorImpl.getClientFactory`.** Die Methode ist öffentlich und berücksichtigt Server-Konfiguration und Credentials der Source.

## Verwendete Klassen des Atlassian-Plugins

Bei jedem Update prüfen, jeweils unter `com.atlassian.bitbucket.jenkins.internal`:

| Klasse | Verwendet |
|---|---|
| `scm.BitbucketSCMSource` | Typ der Source |
| `scm.BitbucketSCMSourceContext` | `getRepository`, `getTaskListener` |
| `scm.BitbucketSCMRepository` | `getProjectKey`, `getRepositorySlug` |
| `scm.BitbucketSCMHead` | `getLatestCommit` |
| `scm.BitbucketBranchSCMHead`, `BitbucketPullRequestSCMHead`, `BitbucketTagSCMHead` | Unterscheidung des Typs |
| `scm.trait.BitbucketBranchDiscoveryTrait.DescriptorImpl` | `getClientFactory` |
| `client.BitbucketClientFactory`, `BitbucketProjectClient`, `BitbucketRepositoryClient` | Weg zum Commit-Client |
| `client.BitbucketCommitClient` | `getCommit` |
| `client.exception.BitbucketClientException` | Fehlerbehandlung |
| `model.BitbucketCommit` | `getCommitterTimestamp` |

REST-Aufruf: `GET /rest/api/1.0/projects/{projectKey}/repos/{repositorySlug}/commits?until={hash}&start=0&limit=1`
