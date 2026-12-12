## Lab2 Docker
Per il nostro progetto sono necessari due container gestiti da [`docker-compose.yml`](docker-compose.yml), uno per `app` (Tomcat 9) ed un'altro per il database (MariaDB). 

L'immagine dell'app è pubblicata su Docker Hub da
[`docker-build.yml`](.github/workflows/docker-build.yml):
[`dependability/beautyblind`](https://hub.docker.com/r/dependability/beautyblind).

## Avvio

Servono Docker Engine 23.0+ (BuildKit, per `COPY --chmod`), JDK 21+ e PowerShell. Dalla radice del progetto:

```powershell
# Password del database in secrets/ (non cambia quelle già create)
powershell -ExecutionPolicy Bypass -File scripts/New-DockerSecrets.ps1
# WAR in target/ROOT.war
./mvnw package -DskipTests
# Build dell'immagine e avvio di db e app su http://localhost:8080/
docker compose up -d --build
```

Con l'immagine pubblicata su Docker Hub bastano Docker e lo script dei segreti, senza JDK né build:

```powershell
$env:APP_IMAGE = 'dependability/beautyblind:latest'
docker compose pull app
docker compose up -d --no-build
```

## Dockerfile

Partiamo con `tomcat:9.0.125-jre21-temurin-noble` (Tomcat 9 per usare `javax.servlet`): la 9.0.124 aveva una
vulnerabilità alta in glibc, segnalata da Docker Scout. Il WAR viene
copiato come `ROOT.war`, quindi l'app risponde su `/`. 
Tomcat gestisce il datasource e non vede le librerie del WAR quindi ha bisogno del driver MySQL nella sua cartella dedicata alle librerie.
Tomcat può scrivere solo nelle cartelle necessarie durante l'esecuzione,`conf/` resta in
sola lettura.
All'avvio l'`ENTRYPOINT` sfrutta i secrets per accedere al db e successivamente lancia Tomcat in modo da renderlo con PID 1, quindi riceve direttamente il `SIGTERM` di `docker stop`.
`.dockerignore` lascia arrivare al builder solo WAR, driver ed entrypoint.

## docker-compose.yml

| Servizio | Healthcheck | Ripristino | Dati |
|---|---|---|---|
| `db` `mariadb:11.4.14` | `healthcheck.sh --connect --innodb_initialized` | `restart: on-failure` | volume `db_data` |
| `app` | legge il catalogo dalla homepage | `restart: on-failure` | - |

- `app` parte solo se `db` non da problemi.
- In CI il job `docker-smoke-test` avvia i servizi con --wait, quindi se non diventano healthy la pipeline fallisce e l'immagine non viene pubblicata.
- Al primo avvio MariaDB esegue `ecommerce.sql` e `02-privileges.sql`.
- `mariadb:11.4.14` è l'ultima 11.4 ufficiale, ma Docker Scout (11/12/2026) vi trova 4 vulnerabilità critiche e
  31 alte: 34 sono nella libreria standard di Go 1.24.6 con cui è compilato `gosu`, che l'entrypoint usa solo
  all'avvio per passare all'utente `mysql`, una è in glibc. Sono dell'immagine ufficiale e non ancora corrette:
  Dependabot propone la nuova versione appena esce. Intanto la porta del database non è pubblicata.

### Gestione dei segreti
Le password del database non sono scritte in chiaro, ma vengono generate
in locale e passate ai container come *secrets* di Compose.

1. `scripts/New-DockerSecrets.ps1` crea in `secrets/` (cartella esclusa da Git) due password
   casuali di 32 caratteri: `db_root_password` per l'utente `root` di MariaDB e `db_password` per
   `beautyblind_app` (Tomcat). Se i file esistono già non li sovrascrive.
2. In `docker-compose.yml` ogni secret è collegato al suo file e Compose lo imposta come file
   in `/run/secrets/<nome>`, solo nei container che ne hanno bisogno. `db` riceve entrambe le password (deve accedere e creare l'utente beautyblind al primo avvio), `app`
   solo `db_password`.
3. **MariaDB:** l'immagine ufficiale accetta `MARIADB_PASSWORD_FILE` e `MARIADB_ROOT_PASSWORD_FILE`, variabili
   che contengono il percorso del file e non la password.
4. Per **Tomcat:**, all'avvio del container `docker/app/entrypoint.sh` legge la password dal secret, la scrive in un file di
   configurazione privato (una copia di `catalina.properties` leggibile solo dall'utente di Tomcat) e poi
   avvia Tomcat dicendogli di usare quel file. Tomcat trova lì la password e la usa per collegarsi al
   database.

## Anti-pattern evitati

- **Segreti in Dockerfile o compose:** nessuna password in file versionati, immagine o codice.
- Versioni fisse di Tomcat e MariaDB.
- Utilizziamo solo `COPY`, che non estrae archivi e non fa cose strane oltre al copiare.
- **Esecuzione come `root`:** Tomcat usa il database soltanto con le operazionu `SELECT/INSERT/UPDATE/DELETE`, e `root` accede solo da `localhost`.
- La base ha già tutto, compreso curl per l'healthcheck, non istalla nuovamente pacchetti. Le due RUN che abbiamo uniscono i comandi con &&.
- **`CMD` in forma shell:** `ENTRYPOINT` e `CMD` in forma exec.
- **Contesto di build completo:** fuori sorgenti, `.git` e credenziali (`dev.properties`).
- **Database esposto:** la porta di `db` non è pubblicata.

## Esperimento di fault injection

1. `docker compose stop db`: viene restituito 500 ed il log mostra `Communications link failure`, `app`
   resta attivo e dopo circa un minuto diventa `unhealthy`.
2. `docker compose start db`: con `db` che torna `healthy`, l'app si riconnette da sola entro 5 s, questo per via di `testOnBorrow` e `validationQuery` del pool in `context.xml`.
3. `docker compose down` e `up -d`: account e dati creati precedentemente persistono grazie al volume.

**Limite:** un'app `unhealthy` ma ancora attiva non viene riavviata da Compose, il ripristino
dipende dalla riconnessione del pool.

**Difetto emerso:** nel container il login falliva perché le query usavano `Ordine` per la tabella
`ordine`: MariaDB su Windows non distingue le maiuscole nei nomi delle tabelle, su Linux sì. Ora le query
usano `ordine`.

## Workflow Docker Build

1. **Trigger:** `workflow_run` su `CI/CD Pipeline` (branch `main`,`if: conclusion == 'success'`) pubblica codice compilato e testato.
2. **Secrets:** `docker` sfrutta i secrets `DOCKER_USERNAME` e `DOCKER_PASSWORD` e non la password dell'account. Nei log sono mascherati, il `GITHUB_TOKEN` ha solo `contents: read`.
3. **Piattaforme:** `linux/amd64` e `linux/arm64`.
4. **Cache:** una build successiva esegue nuovamente solo le parti dell'immagine che sono cambiate.
5. **Tag:** `docker/metadata-action` crea `latest` (ultima versione verificata dalla CI) e `sha-<commit>`
   (versione di un commit preciso).
