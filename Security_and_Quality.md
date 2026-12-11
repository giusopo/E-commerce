# Sicurezza e qualità con GitGuardian, Snyk e SonarQube Cloud (Lab 8)

## 1. Integrazione nella CI/CD

[`ci.yml`](.github/workflows/ci.yml) esegue i tre strumenti a ogni push e pull request su `main`:

| Strumento | Job | Controlla | Fallisce con |
|---|---|---|---|
| GitGuardian | Secret Scanning (GitGuardian) | segreti nei commit del push o della PR | un segreto |
| Snyk | Vulnerability Scan (Snyk) | dipendenze Maven, anche transitive | vulnerabilità high o critical |
| SonarQube Cloud | passo di Build and Test | codice e workflow | Quality Gate non superato |

- **GitGuardian**: `ggshield` con tutta la storia (`fetch-depth: 0`). Il percorso del tutorial
  (`ggshield/action@v1`) non esiste: l'action è `ggshield/actions/secret`. L'app GitHub aggiunge il controllo
  *GitGuardian Security Checks* alle PR.
- **Snyk**: `snyk/actions/maven-3-jdk-21`, con il JDK del progetto; soglia `high` come CodeQL e Dependabot.
- **SonarQube Cloud**: scanner per Maven invece di `sonarqube-scan-action`, per riusare classi compilate e
  report JaCoCo (la copertura compare su SonarQube). Con `sonar.qualitygate.wait` la CI fallisce se il Quality
  Gate (*Sonar way*) non passa; Automatic Analysis disattivata. Esclusi i JSON del form dell'indirizzo
  (`src/main/webapp/json/**`): sono dati, non codice.
- **Secrets**: `GITGUARDIAN_API_KEY`, `SNYK_TOKEN` e `SONAR_TOKEN` tra i secrets di Actions e di Dependabot,
  perché le PR di Dependabot non ricevono quelli di Actions.

Se un job fallisce, fallisce la pipeline e [`docker-build.yml`](.github/workflows/docker-build.yml) non pubblica
l'immagine. Il ruleset su `main` richiede *Build and Test*, quindi anche il Quality Gate.

## 2. Risultati di sicurezza

- **GitGuardian**: nessun segreto nei commit analizzati.
- **Snyk**: nessuna vulnerabilità high o critical nelle dipendenze.
- **SonarQube Cloud**, issue di sicurezza:

| Regola | N. | Dove | Correzione |
|---|---|---|---|
| S7637, action senza SHA | 5 | `ci.yml` | Le action esterne sono indicate con lo SHA del commit, che non cambia, invece che con un tag, che si può spostare su altro codice. La versione resta in un commento per Dependabot. |
| S7631, codice di un fork con i secrets | 1 | `docker-build.yml` | L'immagine Docker si pubblica solo dopo un push su questo repository, mai per una pull request. |
| S5852, regex con ReDoS | 1 | `FormValidation.js` | La regex dell'email è la stessa del server: accetta le stesse email, ma un input costruito apposta non la blocca più. |
| S8707, path traversal | 1 | `test_summary.py` | Lo script legge i report dei test solo se la cartella indicata è dentro il progetto. |
| S2077, SQL concatenato | 3 | `ProductModel` | La query si ordina solo per ID, con un testo scritto nel codice; un altro ordinamento viene rifiutato. |
| S4507, `printStackTrace` | 23 | servlet | Gli errori vanno nel log del server invece che sulla console. |
| S1989, eccezioni dalle servlet | 49 | servlet | Ogni servlet gestisce da sé i propri errori: li scrive nel log e risponde con la pagina di errore 500, senza mostrare dettagli interni. |

**S7631** era la più grave. `docker-build.yml` parte con `workflow_run`, quindi con le credenziali di Docker Hub,
e il filtro `branches: [main]` guarda solo il nome del branch. Una PR da un fork con un branch `main` avrebbe
eseguito il suo `mvnw` e pubblicato la sua immagine.

**S2077** non era sfruttabile, perché i chiamanti passano sempre `"ID"`: lo sarebbe diventato con un ordinamento
scelto dall'utente. Ora un valore diverso è rifiutato.

I casi di errore hanno nuovi test (15c, 58b, 69h-69i, 71f-71g, 77e-77f, 81-83c in
[pianoTest.md](docs/pianoTest.md)).

Dopo le correzioni l'analisi di `main` non ha più issue di sicurezza aperte (Security A, 0 issue) e il
Quality Gate è superato:

![Riepilogo di SonarQube Cloud su main](docs/img/lab8/sonarqube-riepilogo-main.png)

## 3. Metriche di qualità

Analisi di SonarQube Cloud su `main`, eseguita dalla CI:

| Metrica | Valore |
|---|---|
| Righe di codice | 7.351 |
| Copertura | 64,4% |
| Duplicazioni | 2,7% |
| Sicurezza | D, 77 vulnerabilità |
| Affidabilità | E, 40 bug |
| Manutenibilità | A, 6 code smell (21 minuti di debito) |
| Security hotspot | 0 |
| Quality Gate | superato |

- **Quality Gate**: guarda solo il codice nuovo (copertura almeno 80%, duplicazioni al massimo 3%, rating A),
  quindi le issue esistenti non bloccavano il merge. Le 77 di sicurezza sono state corrette lo stesso; i 40 bug
  (CSS, accessibilità delle JSP, bean in sessione non serializzabili) restano da correggere.

## 4. Lezioni apprese

- **Strumenti complementari**: CodeQL (Lab 7) aveva corretto la regex dell'email nel server, SonarQube l'ha
  trovata anche nel JavaScript e ha analizzato i workflow. GitGuardian guarda i segreti, Snyk le dipendenze:
  nessuno copre tutto.
- **La pipeline va protetta come il codice**: la vulnerabilità più grave non era nell'applicazione ma in un
  workflow, e avrebbe esposto le credenziali di Docker Hub.
- **Un controllo serve se blocca**: con `sonar.qualitygate.wait` e il ruleset il Quality Gate ferma davvero il
  merge.