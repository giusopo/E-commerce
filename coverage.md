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
([mutation.md](mutation.md)).

SonarQube Cloud non esegue i test: legge `target/site/jacoco/jacoco.xml` prodotto dalla CI. Le sue
"righe da coprire" e "condizioni" sono le righe e i branch di JaCoCo, e la sua **Copertura** li unisce:
(righe coperte + branch coperti) / (righe + branch).

### Perimetro

Il **perimetro** è l'insieme delle classi su cui si calcolano le soglie e la copertura mostrata da
Codecov e da SonarQube. Le classi escluse non entrano nel calcolo: le loro righe non contano né come
coperte né come da coprire, quindi non abbassano la percentuale. La copertura del perimetro misura solo
il codice che abbiamo scelto di testare; quella del progetto intero, con tutte le classi, è nella
sezione 2. Non tutte le classi vanno testate: quelle fuori dal perimetro non ricevono test nuovi.

Nel perimetro ci sono 7 classi: i DAO `CartModel`, `ProductModel`, `UserModel` e `RecensioneModel`,
`CartBean`, `ProductBean` e `AzioniAdminModel`. Le esclusioni sono le `<excludes>` di `check`, ripetute
nelle voci `ignore` di [codecov.yml](codecov.yml) e in `sonar.coverage.exclusions`
([ci.yml](.github/workflows/ci.yml)):

| Esclusi | Test | Perché |
|---|---|---|
| `LocalServer` | nessuno | Avvia il sito in locale e non entra nel WAR né nell'immagine Docker: non è codice di produzione. |
| `UserBean`, `OrdineBean` | solo attraverso DAO e servlet | Contengono solo getter e setter. |
| `RecensioneBean` | `equals` e `hashCode` (10e, 10f) | Bean di soli dati, escluso come gli altri. |
| `StarControl`, `GetPicturesControl` | solo i casi di errore (82-83c, Lab 8) | Poca logica propria: leggono un DAO e scrivono la risposta. Il resto è stato provato con l'applicazione avviata. |
| `ProductControl` | recensioni, scheda, parametri della home, errori | Le pagine per categoria e la ricerca passano solo i dati del DAO alla pagina. |
| `AdminControl` | ruolo, sconto, controlli del form, errori | L'inserimento riuscito con le immagini e gli elenchi di prodotti e utenti passano solo i dati tra form, DAO e pagina. |
| `UserControl`, `AuthFilter`, `CartControl`, `Html`, `ErroriServlet`, `IMGmodel` | sì | `control` e `GestioneIMG` sono esclusi per intero perché contengono servlet testate solo in parte. |

Solo SonarQube analizza anche file che non sono Java; dalla sua copertura sono esclusi:

| Esclusi | Perché |
|---|---|
| JavaScript delle pagine (`src/main/webapp/javascript`) | Gira nel browser: servirebbero un altro strumento (es. Jest con un DOM simulato) e un report di copertura a parte. I controlli dei form sono ripetuti sul server e testati lì (41-47, 69e-69g). |
| `.github/scripts/test_summary.py` | Script della pipeline che scrive il riepilogo dei test, non codice dell'applicazione. |

L'esclusione vale solo per la copertura: SonarQube analizza ancora questi file per bug e vulnerabilità
(così ha trovato la ReDoS di `FormValidation.js` e il path traversal di `test_summary.py`,
[Security_and_Quality.md](Security_and_Quality.md)). Senza esclusioni contava come scoperto tutto ciò che
non ha un report di copertura, e mostrava il 67%.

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

Suite di 408 casi, tutti superati: le soglie sono rispettate.

| | Righe | Branch | Classi |
|---|---|---|---|
| **Perimetro** | **96,3%** (624/648) | **97,7%** (168/172) | 7/7 |
| `Model` (quattro DAO) | 96,3% | 96,9% | 4/4 |
| `Model.Bean` (`CartBean`, `ProductBean`) | 97,4% | 98,4% | 2/2 |
| `admin` (`AzioniAdminModel`) | 92,1% | 100% | 1/1 |
| Totale | 89,2% (1336/1498) | 85,8% (458/534) | 20/21 |

Su SonarQube Cloud la copertura del perimetro è (624 + 168) / (648 + 172) = **96,6%**.

Il totale è più basso perché include le classi escluse; le più scoperte sono `LocalServer` (55 righe
mai eseguite), `ProductControl` (pagine per categoria e ricerca, 30), `AdminControl` (inserimento riuscito
con le immagini ed elenchi, 17) e `GetPicturesControl` (invio dell'immagine, 12).

**Codice non coperto nel perimetro** (24 righe e 4 branch):

| Dove | Cosa manca | Perché |
|---|---|---|
| blocco `static` dei cinque DAO | lookup JNDI riuscito (15 righe) | nei test non c'è Tomcat: i test mettono al suo posto un `DataSource` finto |
| `CartModel.annulla`, `UserModel.AddUser` | `addSuppressed` del rollback (4 righe) | nessun test fa fallire il rollback |
| `UserModel.AddUser` | utente inserito non ritrovato (1 branch) | caso non provato |
| `RecensioneModel.addRecensione`, `modificaRecensione` | ramo con almeno una riga salvata (2 righe, 2 branch) | entrambi i rami stampano solo un messaggio |
| `ProductBean.StartoJSON` | metodo mai chiamato (2 righe) | lo usa solo `StarControl`, fuori dal perimetro |
| `ProductBean.toString` | metodo mai chiamato (1 riga) | serve solo per le stampe di debug |
| `ProductBean.equals` | confronto con sé stesso (1 branch) | caso banale, non provato |

Il branch di `admin` è al 100%: l'`if` vuoto di `modificaSconto` è stato sostituito dall'esito del
metodo (test 35b e 69b-69d), e i rami nuovi di `inserisciProdotto`, sottocategoria vuota e id generato
mancante, sono provati dai test 34d e 34e.

## 3. Piano di miglioramento suggerito dall'agente (claudeCode Opus5.5)

1. **Rollback fallito.** Test per `confermaOrdine` e `AddUser`: l'errore originale deve arrivare al
   chiamante, quello del rollback tra i soppressi.
2. **Caso mancante.** Utente inserito ma non ritrovato in `AddUser`. L'ordinamento vuoto di
   `doRetrieveByCat` e `doRetrieveBySubCat` ora è coperto (`ProductModel` ha il 100% dei branch).
3. **Perimetro.** Resta quello scelto nel piano dei test: le classi escluse non ricevono test nuovi.
