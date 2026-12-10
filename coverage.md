# Copertura del codice

## 1. Configurazione

**JaCoCo 0.8.16** (`jacoco-maven-plugin` nel `pom.xml`), con tre esecuzioni:

| Esecuzione | Fase | Cosa fa |
|---|---|---|
| `prepare-agent` | inizio build | aggancia l'agente di JaCoCo alla JVM dei test |
| `report` | `test` | report HTML, XML e CSV di **tutte** le classi in `target/site/jacoco/` |
| `check` | `verify` | soglie per package, solo sul perimetro: righe ≥ 80%, branch ≥ 75%, classi ≥ 100% |

### Come si misura

Mentre girano i test JUnit, l'agente di JaCoCo registra quali istruzioni del bytecode vengono eseguite.
Una **riga** è coperta se almeno un test la esegue. Un **branch** è uno dei due esiti, vero o falso, di
una condizione (`if`, `&&`, `||`, `? :`), ed è coperto se un test lo percorre. La copertura dice quanto
codice i test eseguono, non se ne controllano il risultato: per questo c'è anche il mutation testing
([mutation.md](mutation.md)). Se un metodo chiamato in una riga lancia un'eccezione, JaCoCo conta quella
riga come non eseguita.

SonarQube Cloud non esegue i test: legge `target/site/jacoco/jacoco.xml` prodotto dalla CI. Le sue
"righe da coprire" e "condizioni" sono le righe e i branch di JaCoCo, e la sua **Copertura** li unisce:
(righe coperte + branch coperti) / (righe + branch).

### Perimetro

Il **perimetro** è l'insieme delle classi su cui si calcola la copertura. Le classi escluse non entrano
nel calcolo: le loro righe non contano né come coperte né come da coprire.

Il perimetro è **tutto il Java tranne `dev.LocalServer`**, ed è lo stesso nei tre strumenti:

| Strumento | Dove si configura |
|---|---|
| JaCoCo, soglie | `<excludes>` dell'esecuzione `check` nel `pom.xml` |
| Codecov | `ignore` in [codecov.yml](codecov.yml) |
| SonarQube Cloud | `sonar.coverage.exclusions` nel passo *SonarQube Cloud Scan* di [ci.yml](.github/workflows/ci.yml) |

Fino al Lab 7 il perimetro comprendeva solo i DAO, `CartBean`, `ProductBean` e `AzioniAdminModel`:
`control` e `GestioneIMG` erano esclusi perché contenevano servlet non testate. Nel Lab 8 sono stati
aggiunti i test che mancavano (41c, 69j-69n, 71h-71k, 82d-82f, 83d in [pianoTest.md](docs/pianoTest.md)),
quindi tutte le classi dell'applicazione sono nel perimetro.

**Escluso dalla copertura, e non testato:**

| Codice | Escluso da | Perché |
|---|---|---|
| `dev.LocalServer` | JaCoCo, Codecov, SonarQube | Avvia il sito in locale con un Tomcat incorporato. Non entra nel WAR né nell'immagine Docker, quindi non è codice di produzione; si verifica usandolo. |
| JavaScript delle pagine, 5 file in `src/main/webapp/javascript` | SonarQube (JaCoCo misura solo il Java) | Gira nel browser: servirebbero un altro strumento (es. Jest con un DOM simulato) e un report LCOV. I controlli dei form sono ripetuti sul server e testati lì (41-47, 69e-69g); il resto è stato provato con l'applicazione avviata. |
| `.github/scripts/test_summary.py` | SonarQube | Non è codice dell'applicazione: scrive nella pipeline il riepilogo dei test, che si vede a ogni esecuzione della CI. |

L'esclusione vale solo per la copertura: SonarQube analizza ancora questi file per bug e vulnerabilità
(la ReDoS di `FormValidation.js` e il path traversal di `test_summary.py` sono stati trovati così,
[Security_and_Quality.md](Security_and_Quality.md)). Senza esclusione SonarQube li contava come scoperti,
perché non hanno un report di copertura, e la copertura scendeva al 67%. Le JSP e le interfacce `*_intf`
non hanno righe da coprire per nessuno dei tre strumenti.

**Pipeline** (`ci.yml`): `jacoco:report`, upload di `jacoco.xml` a Codecov, poi `jacoco:check@check`,
senza rieseguire i test. Il **blocco** è la soglia di JaCoCo: sotto soglia la CI fallisce.
Codecov dà solo un **segnale**, senza impedire l'unione: `codecov/project` se la copertura scende
rispetto al commit di base, `codecov/patch` se le righe nuove o modificate sono coperte meno dell'80%
([CICD.md](CICD.md#segnale-e-blocco-sulla-copertura)). In locale:

```powershell
./mvnw clean verify    # test, report e soglie
start target/site/jacoco/index.html
```

## 2. Analisi

Suite di 432 casi, tutti superati: le soglie sono rispettate.

| | Righe | Branch | Classi |
|---|---|---|---|
| **Perimetro** | **96,9%** (1398/1443) | **94,6%** (486/514) | 20/20 |
| `Model` (quattro DAO) | 96,3% | 96,9% | 4/4 |
| `Model.Bean` | 99,1% | 84,4% | 5/5 |
| `admin` | 98,1% | 98,6% | 2/2 |
| `control` | 96,3% | 96,2% | 7/7 |
| `GestioneIMG` | 94,7% | 100% | 2/2 |
| Totale, con `LocalServer` | 93,3% (1398/1498) | 91,0% (486/534) | 20/21 |

Su SonarQube Cloud la copertura del perimetro è (1398 + 486) / (1443 + 514) = **96,3%**.

**Codice del perimetro non testato** (45 righe e 28 branch):

| Classe | Metodo o parte | Non coperto | Perché |
|---|---|---|---|
| I sei DAO: `CartModel`, `ProductModel`, `UserModel`, `RecensioneModel`, `AzioniAdminModel`, `IMGmodel` | blocco `static`: lookup JNDI del `DataSource` | 18 righe | Funziona solo dentro Tomcat, che nei test non c'è: i test mettono al suo posto un `DataSource` finto. Si verifica avviando l'applicazione. |
| `UserControl` | registrazione e login: errore del database nel copiare o unire il carrello dell'ospite | 9 righe | L'errore va solo nel log e la registrazione o il login proseguono: non c'è un risultato diverso da verificare. |
| `UserControl.hashPassword` | `NoSuchAlgorithmException` | 2 righe | SHA-256 c'è sempre nella JVM: il ramo non si può raggiungere. |
| `CartControl` | `doPost`; errore nel leggere il carrello salvato | 4 righe | `doPost` chiama solo `doGet`, già testato. L'errore va solo nel log e resta il carrello della sessione. |
| `CartModel.annulla`, `UserModel.AddUser` | rollback fallito; in `AddUser` anche l'utente appena inserito e non ritrovato | 4 righe, 1 branch | Casi rari: servirebbe far fallire sia l'operazione sia il rollback. L'errore originale arriva comunque al chiamante. Sono nel piano (sezione 3). |
| `RecensioneModel.addRecensione`, `modificaRecensione` | ramo con almeno una riga salvata | 2 righe, 2 branch | Contiene solo una stampa. |
| `ProductControl` | azione sconosciuta | 1 riga | Contiene solo una stampa; la risposta resta vuota. |
| `AuthFilter` | `init`, `destroy` | 3 righe | Li chiama solo Tomcat all'avvio e allo spegnimento: `init` stampa un messaggio, `destroy` è vuoto. |
| `ProductBean`, `RecensioneBean` | `toString` | 2 righe | Serve solo alle stampe di debug. |
| `ProductBean`, `RecensioneBean` | `equals` e `isEmpty`: alcune combinazioni delle condizioni | 15 branch | Si provano i campi che cambiano il risultato (10, 10b, 10e, 10f, 38); le altre combinazioni danno lo stesso esito. Per questo i branch di `Model.Bean` sono all'84%. |
| `UserControl`, `ProductControl`, `CartControl`, `AdminControl` | controlli di valori mancanti: azione assente, commento assente, recensione non trovata, parte del form `null` | 10 branch | Danno lo stesso esito dei casi già provati: risposta vuota, `val 0`, immagine ignorata. |

## 3. Piano di miglioramento suggerito dall'agente (claudeCode Opus5.5)

1. **Rollback fallito.** Test per `confermaOrdine` e `AddUser`: l'errore originale deve arrivare al
   chiamante, quello del rollback tra i soppressi.
2. **Caso mancante.** Utente inserito ma non ritrovato in `AddUser`.
3. **JavaScript.** Per portarlo nella copertura servirebbero test con Jest e un DOM simulato, e il report
   LCOV passato a SonarQube con `sonar.javascript.lcov.reportPaths`; si potrebbe partire da
   `FormValidation.js`, che ha più logica.
4. **Fatto nel Lab 8.** Test di `GetPicturesControl`, `StarControl`, delle pagine per categoria e della
   ricerca di `ProductControl`, dell'inserimento dei prodotti di `AdminControl`; perimetro esteso a tutte
   le classi dell'applicazione.
