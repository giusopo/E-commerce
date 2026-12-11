# BeautyBlind

[![CI/CD Pipeline](https://github.com/giusopo/E-commerce/actions/workflows/ci.yml/badge.svg)](https://github.com/giusopo/E-commerce/actions/workflows/ci.yml)
[![Docker Build](https://github.com/giusopo/E-commerce/actions/workflows/docker-build.yml/badge.svg)](https://github.com/giusopo/E-commerce/actions/workflows/docker-build.yml)
[![codecov](https://codecov.io/gh/giusopo/E-commerce/branch/main/graph/badge.svg)](https://codecov.io/gh/giusopo/E-commerce)
[![Mutation score](https://img.shields.io/badge/mutation%20score-96%25-brightgreen)](mutation.md)

Applicazione e-commerce Java con Servlet, JSP, JDBC e database MySQL/MariaDB.
Gestisce catalogo, immagini, ricerca, recensioni, utenti, carrello, ordini e area amministrativa.

I report richiesti dai laboratori del corso sono nella radice del progetto e sono indicati con *(richiesto, Lab N)*, dove N è il numero del tutorial;
gli altri documenti sono in `docs/`.

## Integrazione continua

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/pipeline-cicd-dark.svg">
  <img src="docs/img/pipeline-cicd-light.svg" width="100%" alt="Pipeline CI/CD: una pull request verso main (a ogni push sul suo branch) e il suo merge avviano quattro job in parallelo (Build &amp; Test, Docker smoke test, GitGuardian, Snyk); dopo Build &amp; Test girano CodeQL e Dependabot; se tutti i job sono verdi, dopo il merge su main l'immagine Docker viene pubblicata su Docker Hub.">
</picture>

Ogni pull request verso `main`, a ogni push sul suo branch, e ogni merge su `main` vengono compilati e testati
automaticamente con GitHub Actions, che produce il pacchetto `ROOT.war` come artefatto.
Fasi della pipeline, riproducibilità della build e controlli di qualità sono descritti in [CICD.md](CICD.md) *(richiesto, Lab 1)*.

La sicurezza del codice (Lab 7) è descritta in [security.md](security.md) *(richiesto, Lab 7)*: analisi con CodeQL, secret scanning,
Dependabot, controlli di sicurezza nella pipeline e regole che bloccano il merge su `main`.

Segreti, vulnerabilità delle dipendenze e qualità del codice (Lab 8) sono descritti in
[Security_and_Quality.md](Security_and_Quality.md): GitGuardian, Snyk e SonarQube Cloud nella pipeline, issue
trovate e corrette, metriche di SonarQube.

## Test

I test di unità usano JUnit 6 e Mockito 5 e si trovano in `src/test/java`. Il database non viene usato:
connessioni, query e risultati sono simulati con Mockito, quindi i test sono veloci, indipendenti e
ripetibili. Coprono carrello e giacenza, ordini, catalogo, immagini, utenti, recensioni, escape HTML e
azioni dell'amministratore, con attenzione ai casi limite e agli errori. La pipeline li esegue a ogni push e pull request e mostra nella
pagina della run una tabella dei risultati.

```powershell
./mvnw test
```

Strategia, principi FIRST, difetti trovati e limiti sono descritti in [testing.md](testing.md) *(richiesto, Lab 3)*.
L'elenco dei singoli test è in [pianoTest.md](docs/pianoTest.md).
Il design ricostruito dal codice, con le regole del sistema, la loro fonte e i test che le verificano, è in
[design.md](docs/design.md).

La configurazione OpenJML e i risultati ESC e RAC del Lab 5 sono in
[verification.md](verification.md) *(richiesto, Lab 5)*; la verifica si riesegue in locale con `scripts/Invoke-OpenJml.ps1` o dal
workflow *OpenJML Verification*.

I microbenchmark JMH del Lab 6, con JU2JMH e il warm-up dinamico di AMBER, sono descritti in
[benchmarking.md](benchmarking.md) *(richiesto, Lab 6)*: metodi misurati e perché, configurazione, risultati e miglioramenti di
prestazioni. Si eseguono con il profilo Maven `jmh`:

```powershell
./mvnw -Pjmh clean package -DskipTests
java -jar target/jmh/benchmarks.jar HtmlEscapeBenchmark
```

Script PowerShell per i comandi più lunghi (`Get-Help scripts/<nome>.ps1` per opzioni ed esempi):
`Invoke-Jmh.ps1` esegue i benchmark e salva i risultati in `risultati-jmh/`; `Start-JptService.ps1` avvia il
servizio dei modelli di AMBER; `Invoke-JmhStrategie.ps1` confronta warm-up fisso e AMBER; `Invoke-Ju2Jmh.ps1`
converte una classe di test con JU2JMH.

### Copertura e mutation testing

JaCoCo misura la copertura a ogni push: la pipeline la invia a Codecov e fallisce se le soglie non sono
raggiunte. PIT misura il mutation score ed è lento, quindi non gira a ogni push: si avvia a mano dal
workflow *Mutation Testing* nella scheda *Actions* (vedi [mutation.md](mutation.md)), oppure in locale.

- [coverage.md](coverage.md) *(richiesto, Lab 4)*: configurazione di JaCoCo e Codecov, analisi, codice non testato con il motivo e piano di miglioramento.
- [mutation.md](mutation.md) *(richiesto, Lab 4)*: configurazione di PIT, analisi dei mutanti sopravvissuti e piano di miglioramento.
- [metriche.md](docs/metriche.md): andamento di copertura e mutation score nelle varie fasi del lavoro.

## Avvio con Docker

L'applicazione e il database MariaDB si avviano con Docker Compose; le password sono gestite con i secrets
di Compose e non sono nel repository. Dalla radice del progetto:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/New-DockerSecrets.ps1
./mvnw package -DskipTests
docker compose up -d --build
```

L'applicazione è su http://localhost:8080/. Dopo ogni push su `main` che supera la pipeline, l'immagine viene
pubblicata su Docker Hub. Scelte, gestione dei segreti ed esperimento di fault injection sono descritti
in [Docker.md](Docker.md) *(richiesto, Lab 2a)*.

## Esecuzione in locale da VS Code (Non fa parte del corso)

Per lo sviluppo quotidiano, con debug (F5) e riavvii rapidi, il progetto si può avviare anche senza Docker,
con un database MariaDB portabile. Avvio, credenziali locali, comandi PowerShell, uso di un database
esistente e risoluzione dei problemi sono descritti in [esecuzioneLocaleVS.md](docs/esecuzioneLocaleVS.md).

## Struttura

- `src/main/java/control`: servlet di catalogo, carrello, utenti e votazioni, filtro di accesso all'area admin
  ed escape HTML (`Html`).
- `src/main/java/admin`: servlet e DAO delle azioni dell'amministratore.
- `src/main/java/GestioneIMG`: servlet e DAO delle immagini dei prodotti.
- `src/main/java/Model`: DAO JDBC di carrello, catalogo, utenti e recensioni, con i bean e le interfacce.
- `src/main/webapp`: JSP, CSS, JavaScript e configurazione JNDI.
- `src/main/db/ecommerce.sql`: schema e dati iniziali; `aggiornamento-schema.sql` aggiorna un database creato
  con lo schema precedente.
- `src/main/java/dev/LocalServer.java`: launcher Tomcat per sviluppo e debug, escluso dal WAR.
- `.vscode/`: configurazioni F5, task di build e gestione del database.
- `src/jmh/java`: microbenchmark JMH (Lab 6); risultati in `risultati-jmh/`, AMBER in `libs/`.
- `pom.xml`, `mvnw`, `mvnw.cmd`: build e dipendenze riproducibili.

Architettura, dati, stato della sessione e contratti dei componenti sono descritti in [design.md](docs/design.md).

Il progetto usa `javax.servlet` e richiede **Tomcat 9**. Il launcher include Tomcat 9.0.123.
Il driver MySQL è gestito da Maven.
