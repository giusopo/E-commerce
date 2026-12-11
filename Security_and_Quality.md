# Sicurezza e qualità con GitGuardian, Snyk e SonarQube Cloud (Lab 8)

## 1. Integrazione nella CI/CD

[`ci.yml`](.github/workflows/ci.yml) esegue i tre strumenti a ogni push e pull request su `main`:

| Strumento | Job | Controlla | Fallisce con |
|---|---|---|---|
| GitGuardian | Secret Scanning (GitGuardian) | segreti nei commit del push o della PR | un segreto |
| Snyk | Vulnerability Scan (Snyk) | dipendenze Maven, anche transitive | vulnerabilità high o critical |
| SonarQube Cloud | passo di Build and Test | codice e workflow | Quality Gate non superato |

- **GitGuardian**: `ggshield/actions/secret` con tutta la storia (`fetch-depth: 0`).
- **Snyk**: `snyk/actions/maven-3-jdk-21`; soglia `high` come CodeQL e Dependabot.
- **SonarQube Cloud**: scanner per Maven, per riusare classi compilate e report JaCoCo. Con
  `sonar.qualitygate.wait` la CI fallisce se il Quality Gate (*Sonar way*) non passa. Esclusi i JSON del form
  dell'indirizzo: sono dati, non codice.
- **Secrets**: `GITGUARDIAN_API_KEY`, `SNYK_TOKEN` e `SONAR_TOKEN` tra i secrets di Actions e di Dependabot,
  perché le PR di Dependabot non ricevono quelli di Actions.

Il ruleset su `main` richiede *Build and Test*, quindi anche il Quality Gate.

## 2. Risultati di sicurezza

- **GitGuardian**: nessun segreto nei commit analizzati.
- **Snyk**: nessuna vulnerabilità high o critical nelle dipendenze.
- **SonarQube Cloud**, issue di sicurezza:

| Regola | N. | Dove | Correzione |
|---|---|---|---|
| S7637, action senza SHA | 5 | `ci.yml` | Le action sono indicate con lo SHA del commit, che non cambia, invece che con un tag, che si può spostare. |
| S7631, codice di un fork con i secrets | 1 | `docker-build.yml` | L'immagine Docker si pubblica solo dopo un push su questo repository, mai per una pull request. |
| S5852, regex con ReDoS | 1 | `FormValidation.js` | Stessa regex dell'email del server: accetta le stesse email, ma un input costruito apposta non la blocca più. |
| S8707, path traversal | 1 | `test_summary.py` | Lo script legge i report dei test solo se la cartella indicata è dentro il progetto. |
| S2077, SQL concatenato | 3 | `ProductModel` | Si ordina solo per ID, con un testo fisso nel codice; ogni altro ordinamento è rifiutato. |
| S4507, `printStackTrace` | 23 | servlet | Gli errori vanno nel log del server invece che sulla console. |
| S1989, eccezioni dalle servlet | 49 | servlet | Ogni servlet gestisce i propri errori: li scrive nel log e risponde 500, senza mostrare dettagli interni. |

**S7631** era la più grave: `docker-build.yml` ha le credenziali di Docker Hub e filtrava solo il nome del
branch, quindi una PR da un fork con un branch `main` avrebbe pubblicato la sua immagine.

Dopo le correzioni l'analisi di `main` non ha più issue di sicurezza aperte (Security A, 0 issue) e il
Quality Gate è superato:

![Riepilogo di SonarQube Cloud su main](docs/img/lab8/sonarqube-riepilogo-main.png)

## 3. Metriche di qualità

Analisi di SonarQube Cloud su `main`:

| Metrica | Valore |
|---|---|
| Righe di codice | 7.456 |
| Copertura | 94,5% (Java, calcolata) |
| Duplicazioni | 2,6% |
| Sicurezza | A, 0 vulnerabilità |
| Affidabilità | E, 40 bug |
| Manutenibilità | A, 6 code smell |
| Security hotspot | 0 |
| Quality Gate | superato |

- **Quality Gate**: guarda solo il codice nuovo (copertura ≥ 80%, duplicazioni ≤ 3%, rating A). I 40 bug (CSS, accessibilità delle JSP, bean in sessione non
  serializzabili) restano da correggere.
- **Copertura**: solo codice Java, dal report di JaCoCo ([coverage.md](coverage.md)); il 94,5% è calcolato e va
  confermato dall'analisi dopo il merge. JavaScript e Python sono esclusi solo dalla copertura, che nessuno
  strumento misura: restano analizzati per bug e vulnerabilità.

**Codice non testato**:

| Dove | Perché |
|---|---|
| `dev.LocalServer` | Avvia il sito in locale, non è nel WAR. |
| JavaScript, `test_summary.py` | Gira nel browser, e i form sono ricontrollati e testati sul server; script della CI. |
| Blocco `static` dei DAO | Lookup JNDI, funziona solo in Tomcat. |
| `NoSuchAlgorithmException`, 3 controlli di `null` nelle servlet | Irraggiungibili: SHA-256 c'è sempre, i valori controllati non sono mai `null`. |
| Rollback fallito in `CartModel` e `UserModel`, utente non ritrovato in `AddUser` | Non ancora testati, nel piano di miglioramento. |
| `toString`, stampe, `init` e `destroy` di `AuthFilter` | Non usati, solo debug o chiamati da Tomcat. |

Per correggere gli errori riportati da SonarQube Cloud sono stati scritti nuovi casi di test e aggiornato quindi [pianoTest.md](docs/pianoTest.md): 15c, 58b, 69h-69i, 71f-71g, 77e-77f, 81-83c; per il codice prima scoperto: 10g-10l, 40c, 40d, 41c, 52, 53e-53g, 58c, 69j-69o, 70e, 71h-71m, 72c, 74g, 82d-82f, 83d.

## 4. Lezioni apprese

- **Strumenti complementari**: CodeQL (Lab 7) aveva trovato la regex dell'email nel server, SonarQube anche nel
  JavaScript e nei workflow; GitGuardian guarda i segreti, Snyk le dipendenze: nessuno copre tutto.
- **La pipeline va protetta come il codice**: la vulnerabilità più grave (S7631) era in un workflow, non
  nell'applicazione.
- **Un controllo serve se blocca**: con `sonar.qualitygate.wait` e il ruleset il Quality Gate ferma davvero il
  merge.
