# Sicurezza del codice con GitHub (Lab 7)

## 1. Code scanning con CodeQL

[`codeql-analysis.yml`](.github/workflows/codeql-analysis.yml) analizza il codice Java a ogni push e pull request su
`main` (lo richiama `ci.yml` dopo i test), ogni lunedì e a mano.

- **Build**: Java 21 e `./mvnw clean compile`, come nella CI; i test non si analizzano.
- **Query**: suite `security-and-quality` del tutorial: regole di sicurezza e di qualità.
- **Configurazione Advanced**: la Default resta spenta, perché se attiva GitHub rifiuta i risultati di un
  workflow proprio.
- **Versione**: `codeql-action@v4`, più recente della v3 del tutorial.
- **Quality gate**: l'ultimo passo fallisce se c'è un avviso aperto high o critical (un avviso chiuso non blocca).

## 2. Secret scanning

Attivi **secret scanning**, che segnala i segreti già nella storia, e **push protection**, che blocca il push di
un segreto. Nessun custom pattern: non sono disponibili per i repository di un account personale.

## 3. Dependabot

**Alert** e **security updates** sono attivi. [`dependabot.yml`](.github/dependabot.yml) aggiunge
gli aggiornamenti di versione con le opzioni del tutorial: controllo giornaliero, fino a 10 PR, prefisso `deps`.

- **Ecosistemi**: Maven, GitHub Actions, immagine del `Dockerfile` e MariaDB del compose.
- **Gruppi**: minor e patch di Maven in una PR, tutte le Actions in un'altra.
- **Esclusioni**: Tomcat oltre la 9 (dalla 10 `jakarta.servlet`), `jmh-core` di AMBER (non è su Maven Central),
  MariaDB fuori dalla LTS 11.4.
- **Revisori**: [`CODEOWNERS`](.github/CODEOWNERS) su `pom.xml`, file Docker e `.github/`: l'opzione
  `reviewers` del tutorial non esiste più. Assegnatari: entrambi.

## 4. Integrazione nella CI/CD

[`ci.yml`](.github/workflows/ci.yml), dopo i test, esegue due job:

- **Security Checks**: richiama `codeql-analysis.yml` (analisi e quality gate) invece di copiarne i passi.
- **Security Checks (Dependabot)**: richiama [`dependabot-alerts.yml`](.github/workflows/dependabot-alerts.yml), che
  fallisce con avvisi di Dependabot aperti high o critical, o se non riesce a leggerli; gira anche ogni giorno. Il token usa `vulnerability-alerts: read`: `security-events` del tutorial vale solo per il code scanning.

Se un controllo fallisce, fallisce la pipeline e [`docker-build.yml`](.github/workflows/docker-build.yml) non
pubblica l'immagine. Le gravità minori non bloccano: seguono i tempi della policy.

**Ruleset su `main`**: si unisce solo con una PR approvata da un revisore 
(un code owner per `pom.xml`, file
Docker e `.github/`), con i tre job della CI superati; *Require code scanning results* blocca le PR con nuovi
avvisi CodeQL high o critical. Niente push forzati né cancellazione del branch.

**Verifica**: la [PR #18](https://github.com/giusopo/E-commerce/pull/18), chiusa senza merge, rimette la vecchia
regex dell'email: CodeQL trova 3 avvisi high, il quality gate fallisce e il merge resta bloccato.

![Merge bloccato nella PR #18](docs/img/lab7/merge-bloccato.png)

Altre schermate: [avvisi](docs/img/lab7/avvisi-codeql.png), [run](docs/img/lab7/riepilogo-run.png).

## 5. Policy di sicurezza

**Tempi di correzione** degli avvisi di CodeQL e Dependabot:

| Gravità | Entro |
|---|---|
| critical | 2 giorni |
| high | 7 giorni |
| medium | 30 giorni |
| low, note | alla prima modifica del codice interessato |

Un avviso si chiude senza correzione solo con una motivazione scritta (falso positivo, codice di test, rischio
accettato).

**PR di Dependabot**: prima del merge si leggono note di rilascio e changelog; CI e CodeQL devono passare e un
revisore approva (ruleset).

**Segreti**
- Password del database: secrets di Docker Compose generati da `scripts/New-DockerSecrets.ps1` in `secrets/`,
  esclusa da Git; `context.xml` ha solo il segnaposto `${db.password}`.
- `DOCKER_USERNAME`, `DOCKER_PASSWORD`, `CODECOV_TOKEN`: secrets di GitHub Actions; i workflow hanno di base
  solo `contents: read`.
- Rotazione: nuovo token e aggiornamento del secret; per il database si rigenera il file e si aggiorna la
  password nel database. Un segreto finito in un commit si ruota subito.

**Nel codice**: `PreparedStatement`, escape HTML nelle JSP (`Html.escape`), area admin protetta da
`AuthFilter`. Limite noto: password degli utenti con SHA-256 senza salt; servirebbe bcrypt o PBKDF2.

## 6. Metriche

| Strumento | Avvisi | Corretti | Chiusi con motivazione | Tempo di correzione |
|---|---|---|---|---|
| CodeQL | 43: 8 high, 2 warning, 33 note | 38 | 5 falsi positivi | circa 1h30 |
| Secret scanning | 0 | | | |
| Dependabot | 0 | | | |

- **High**: 7 ReDoS nelle regex di email e password (`UserControl`), riscritte in forma equivalente; 1 path
  injection nell'upload delle immagini, che ora vanno al database senza passare dal disco.
- **Falsi positivi**: `NumberFormatException` non gestita, che `CartControl.doGet` invece gestisce (risposta 400).
- **Dependabot**: 4 PR di aggiornamento (#11-#14), riviste prima del merge.
