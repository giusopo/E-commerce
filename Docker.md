## Lab2 Docker

Per BeautyBlind utilizziamo due container orchestrati da [`docker-compose.yml`](docker-compose.yml): `app` (Tomcat 9)
e `db` (MariaDB). L'immagine dell'app viene pubblicata su Docker Hub da
[`docker-build.yml`](.github/workflows/docker-build.yml):
[`dependability/beautyblind`](https://hub.docker.com/r/dependability/beautyblind).

Ultima versione verificata dalla CI:
```powershell
docker pull dependability/beautyblind:latest
```
Versione di un commit preciso:
```powershell
docker pull dependability/beautyblind:sha-<commit>
```

## Dockerfile

- **Immagine di partenza** (`FROM`): `tomcat:9.0.124-jre21-temurin-noble`(Tomcat 9 e Java 21)
- **File copiati:** `ROOT.war` va in `webapps/`. Il driver MySQL va anche in `tomcat/lib`, il datasource JNDI lo crea Tomcat.
- **Tomcat** non gira come root ma come `beautyblind` che
  può scrivere solo su `webapps`, `work`, `temp` e `logs`; la configurazione in `conf/` resta in sola
  lettura. 
- **Avvio:** l'`ENTRYPOINT` è uno script che legge la password del database dai secrets (vedi
  [Gestione dei segreti](#gestione-dei-segreti)) e poi avvia Tomcat con `exec`, che diventa il processo 1 del container, quindi riceve direttamente il `SIGTERM` di
  `docker stop`.
- **Contesto di build:** `.dockerignore` esclude tutto tranne i tre file copiati (WAR, driver ed
  entrypoint), quindi sorgenti, `.git` e credenziali locali (`dev.properties`) non arrivano al builder.

**Anti-pattern evitati:** tag `:latest` per l'immagine base; `ADD` per file locali; esecuzione come root; segreti
nell'immagine o nel codice; `CMD` in forma shell; contesto di build con `.git` o file locali.

## docker-compose.yml

| Servizio | Healthcheck | Ripristino | Dati |
|---|---|---|---|
| `db` `mariadb:11.4.14` | `healthcheck.sh --connect --innodb_initialized` | `restart: on-failure` | volume `db_data` |
| `app` | `curl` sulla home, che legge il catalogo dal DB | `restart: on-failure` | - |

- `app` parte solo con `db` sano (`depends_on: condition: service_healthy`).
- In CI il job `docker-smoke-test` di `ci.yml` avvia i servizi con `docker compose up --wait` e controlla che tutto
  diventi `healthy`, altrimenti la pipeline fallisce e l'immagine non viene pubblicata.
- Al primo avvio, con il volume vuoto, MariaDB importa `ecommerce.sql`; `02-privileges.sql` riduce l'utente
  `beautyblind_app` a `SELECT/INSERT/UPDATE/DELETE`. `root` accede solo da `localhost` nel container.
- La porta del database non è pubblicata.
- Un volume creato con lo schema precedente va aggiornato una volta: vedi [design.md §3.5](docs/design.md#35-ambiente).

### Gestione dei segreti
`scripts/New-DockerSecrets.ps1` genera password casuali in `secrets/` e Compose le mette
in `/run/secrets`. MariaDB le legge con `MARIADB_*_PASSWORD_FILE`. Per Tomcat, `docker/app/entrypoint.sh`
scrive la password in una copia privata (`0600`) di `catalina.properties`, passata con `-Dcatalina.config`.
La password non compare in `docker inspect`, nelle variabili d'ambiente o negli argomenti dei processi.

## Esperimento di fault injection

1. `docker compose stop db`: la home restituisce 500 e il log mostra `Communications link failure`.
   `app` resta attivo e dopo circa un minuto diventa `unhealthy`.
2. `docker compose start db`: con `db` di nuovo `healthy`, l'app si riconnette da sola entro 5 s. Lo permettono `testOnBorrow` e `validationQuery` del pool in `context.xml`.
3. `docker compose down` e `up -d`: account e dati creati prima persistono grazie al volume.

**Limite:** `restart: on-failure` interviene solo se il processo termina: un'app `unhealthy` ma ancora attiva non viene riavviata da Docker Compose, il ripristino dipende dalla riconnessione del pool.

**Difetto emerso:** nel container il login falliva. Le query usavano `Ordine` per la tabella `ordine`.
MariaDB su Windows, a differenza di Linux, ignora le maiuscole nei nomi delle tabelle: nel container,
che è Linux, vale `lower_case_table_names=0` e `Ordine` non esiste. Ora le query usano `ordine`.

## Workflow Docker Build

1. **Trigger:** `workflow_run` su `CI/CD Pipeline`, branch `main`, con
   `if: conclusion == 'success'`. Pubblica solo codice compilato e testato. Costruisce lo stesso
   commit verificato (`head_sha`). Avvio manuale con `workflow_dispatch`.
2. **Credenziali:** `docker/login-action` usa i secrets `DOCKER_USERNAME` e `DOCKER_PASSWORD`;
   `DOCKER_PASSWORD` è un access token revocabile (Read & Write), non la password dell'account. Nei log sono mascherati e il `GITHUB_TOKEN`
   ha solo `contents: read`.
3. **Piattaforme:** `linux/amd64` e `linux/arm64`, così la stessa immagine gira su PC e server x86,
   Mac Apple Silicon e server ARM. QEMU emula arm64 per le istruzioni `RUN`.
4. **Cache:** Buildx salva i livelli nella cache di GitHub Actions (`type=gha`, `mode=max`). Si
   ricostruiscono solo i livelli cambiati, di solito il WAR.
5. **Tag:** `docker/metadata-action` crea i tag `latest` e `sha-<commit>`. I tag pubblicati sono nella
   [scheda Tags](https://hub.docker.com/r/dependability/beautyblind/tags) di Docker Hub.

## Comandi

```powershell
powershell -File scripts/New-DockerSecrets.ps1
./mvnw package -DskipTests
docker compose up -d --build
```
