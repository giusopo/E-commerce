# Pipeline CI/CD

La pipeline ([`ci.yml`](.github/workflows/ci.yml), GitHub Actions) verifica che ogni modifica superi test e
controlli prima del deploy. in questo documento sono riportate le fasi, i dettagli di ogni strumento sono nei report dedicati.

## Quando parte

- **`push`** sui branch `main` o `master`;
- **`pull_request`** verso `main` o `master`.

## Job di `ci.yml`

| Job | Cosa fa | Dettagli |
|---|---|---|
| `Build and Test with Java 21` | test, copertura, SonarQube, WAR | sotto |
| `Docker Compose Smoke Test` | avvia app e database con Docker Compose e controlla la home | [Docker.md](Docker.md) |
| `Secret Scanning (GitGuardian)` | segreti nei commit | [Security_and_Quality.md](Security_and_Quality.md) |
| `Vulnerability Scan (Snyk)` | vulnerabilità high o critical nelle dipendenze Maven | [Security_and_Quality.md](Security_and_Quality.md) |
| `Security Checks`, `Security Checks (Dependabot)` | CodeQL e avvisi di Dependabot high o critical, dopo i test | [security.md](security.md) |

Se un job fallisce, fallisce la pipeline e [`docker-build.yml`](.github/workflows/docker-build.yml) non
pubblica l'immagine.

### Fasi di `build-and-test`

1. **Checkout** e **JDK 21** (Temurin), con le dipendenze Maven in cache.
2. **Run tests** (`./mvnw -B -ntp clean test`): compila ed esegue la suite; se un test fallisce, il job fallisce.
3. **Report dei test**, anche con test falliti: artefatto `test-results`, riepilogo nella pagina della run
   e check *Maven Test Results* ([testing.md](testing.md)).
4. **Copertura**: report JaCoCo, invio a Codecov, soglie di `jacoco:check`; sotto soglia il job fallisce
   ([coverage.md](coverage.md)).
5. **SonarQube Cloud Scan**: fallisce se il Quality Gate non è superato
   ([Security_and_Quality.md](Security_and_Quality.md)).
6. **Build application** (`package -DskipTests`): `target/ROOT.war`, senza rieseguire i test.
7. **Upload WAR artifact**: artefatto `beautyblind-<sha del commit>`.

## Altri workflow

| Workflow | Quando parte | Dettagli |
|---|---|---|
| [`mutation.yml`](.github/workflows/mutation.yml) | a mano | [mutation.md](mutation.md) |
| [`openjml.yml`](.github/workflows/openjml.yml) | a mano | [verification.md](verification.md) |
| [`benchmarks.yml`](.github/workflows/benchmarks.yml) | ogni domenica e a mano | [benchmarking.md](benchmarking.md) |
| [`docker-build.yml`](.github/workflows/docker-build.yml) | dopo una pipeline riuscita su `main`, e a mano | [Docker.md](Docker.md) |
| [`codeql-analysis.yml`](.github/workflows/codeql-analysis.yml) | da `ci.yml`, ogni lunedì e a mano | [security.md](security.md) |
| [`dependabot-alerts.yml`](.github/workflows/dependabot-alerts.yml) | da `ci.yml`, ogni giorno e a mano | [security.md](security.md) |

Quelli a mano si avviano da *Actions* siccome sono lenti e costosi da un punto di vista di tempi e quota GitHub.

## Riproducibilità della build

- **Maven Wrapper**: la pipeline usa `./mvnw`e scarica Maven 3.10.3 come indicato in
  `.mvn/wrapper/maven-wrapper.properties`. La build non dipende dal Maven installato sul runner o sul PC.
- **Versioni fissate**: nel `pom.xml` sono definite le versioni delle dipendenze (Tomcat 9.0.123,
  MySQL Connector/J 8.4.0) e dei plugin (compiler, war, exec). Il target di compilazione è Java 11
  (`maven.compiler.release`).
- **JDK fissato**: in CI usiamo sempre la distribuzione Temurin 21.
- **Runner effimeri**: ogni run parte da una nuova macchina virtuale, che viene distrutta alla fine, in questo modo non restano file, configurazioni o stato dai run precedenti.
- **Artefatti immutabili**: il WAR viene costruito una sola volta dalla pipeline e il nome dell'artefatto contiene lo SHA del commit.

## Qualità del codice e dependability

- **Verifica automatica e feedback rapido**: ogni push e ogni pull request vengono compilati e testati senza
  interventi manuali. Nella scheda *Actions* è visibile il risultato.
- **Fallimento esplicito**: Una versione che non supera i controlli non viene distribuita.
- **Privilegio minimo**: il workflow dichiara `permissions: contents: read`, quindi il `GITHUB_TOKEN` può
  solo leggere il repository; i job che ne hanno bisogno aggiungono solo il permesso necessario.
