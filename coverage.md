# Copertura del codice

## 1. Configurazione

**JaCoCo 0.8.16** (`jacoco-maven-plugin` nel `pom.xml`), con tre esecuzioni:

| Esecuzione | Fase | Cosa fa |
|---|---|---|
| `prepare-agent` | inizio build | aggancia l'agente di JaCoCo alla JVM dei test |
| `report` | `test` | report HTML, XML e CSV in `target/site/jacoco/` |
| `check` | `verify` | soglie sull'intero progetto: righe ≥ 80%, branch ≥ 75% |

Una **riga** è coperta se un test la esegue; un **branch** è un esito, vero o falso, di una condizione
(`if`, `&&`, `||`, `? :`). La copertura dice quale codice i test eseguono, non se ne controllano il
risultato: per questo c'è anche il mutation testing ([mutation.md](mutation.md)).

**Pipeline** (`ci.yml`): `jacoco:report`, invio di `jacoco.xml` a Codecov, `jacoco:check@check`, poi
SonarQube Cloud, che legge lo stesso report. Il **blocco** è la soglia di JaCoCo: sotto soglia la CI
fallisce. Codecov dà solo un **segnale** ([codecov.yml](codecov.yml)): l'app GitHub di Codecov, installata sul
repository, mette una ✗ su commit e pull request e commenta la PR con le differenze di copertura.

| Controllo | ✗ quando |
|---|---|
| `codecov/project` | la copertura del progetto scende rispetto al commit di base (qualsiasi calo) |
| `codecov/patch` | le righe nuove o modificate sono coperte meno dell'80% |

I due controlli non sono obbligatori su `main`: avvisano, ma l'unione resta possibile. Il blocco è nella CI
e vale anche se l'invio a Codecov non riesce (`fail_ci_if_error: false`). In locale:

```powershell
./mvnw clean verify    # test, report e soglie
start target/site/jacoco/index.html
```

## 2. Analisi

Suite di 463 casi, tutti superati: le soglie sono rispettate. Nel Lab 8 sono stati aggiunti i casi per
il codice prima scoperto: immagini, votazioni, catalogo, ricerca, inserimento dei prodotti, errori nel
carrello dell'ospite, valori e azioni mancanti, `equals` e `isEmpty` dei bean ([pianoTest.md](docs/pianoTest.md):
10g-10l, 40c, 40d, 41c, 52, 53e-53g, 58c, 69j-69o, 70e, 71h-71m, 72c, 74g, 82d-82f, 83d).

| | Righe | Branch | Classi |
|---|---|---|---|
| **Totale** | **94,3%** (1412/1498) | **95,1%** (508/534) | 20/21 |
| `Model` (DAO) | 96,3% | 96,9% | 4/4 |
| `Model.Bean` | 99,1% | 100% | 5/5 |
| `admin` | 98,1% | 100% | 2/2 |
| `control` | 99,0% | 98,7% | 7/7 |
| `GestioneIMG` | 94,7% | 100% | 2/2 |
| `dev` | 0% | 0% | 0/1 |

**SonarQube Cloud** legge lo stesso report e unisce righe e branch: (1412 + 508) / (1498 + 534) = **94,5%**.
Dalla sua copertura sono esclusi i file JavaScript e Python (`sonar.coverage.exclusions`), cioè il
JavaScript delle pagine e lo script della CI: nessuno strumento del progetto ne misura la copertura, e
senza un report SonarQube li conterebbe come non coperti in ogni caso. Restano analizzati per bug e
vulnerabilità e sono nella tabella qui sotto.

**Classi meno coperte**: `LocalServer` (0%), `AuthFilter` (righe 82%), `IMGmodel` (88%),
`AzioniAdminModel` (92%), `RecensioneModel` (93%, branch 83%).

**Codice non testato e perché.** Oltre ai due casi del piano (sezione 3), un caso resta senza test solo
se non può succedere, non si può eseguire nei test unitari, non fa parte dell'applicazione o serve solo
al debug. Non basta che un caso simile sia testato: quel test non verifica la condizione mancante.

| Dove | Non coperto | Perché non è testato |
|---|---|---|
| `dev.LocalServer` | tutta la classe (55 righe, 20 branch) | Avvia il sito in locale; non entra nel WAR né nell'immagine Docker. Si verifica usandolo. |
| JavaScript delle pagine | 5 file (567 righe) | Gira nel browser: servirebbe un altro strumento. I controlli dei form sono ripetuti sul server e testati lì. |
| `.github/scripts/test_summary.py` | 66 righe | Script della CI, non dell'applicazione; il suo risultato si vede a ogni esecuzione. |
| blocco `static` dei sei DAO | lookup JNDI (18 righe) | Funziona solo dentro Tomcat; nei test il `DataSource` è un mock. |
| `UserControl.hashPassword` | `NoSuchAlgorithmException` (2 righe) | Irraggiungibile: SHA-256 c'è sempre nella JVM. |
| `ProductControl`, `UserControl`, `CartControl` | 3 controlli di `null` (3 branch) | Irraggiungibili: i DAO restituiscono un oggetto vuoto, mai `null`, e il login salva `username` e `userID` insieme. |
| `CartModel.annulla`, `UserModel.AddUser` | rollback fallito, utente inserito non ritrovato (4 righe, 1 branch) | Non ancora testati: si possono simulare con il database finto e sono i punti 1 e 2 del piano. |
| `RecensioneModel`, `AuthFilter` | stampe su console, `init` e `destroy` del filtro (5 righe, 2 branch) | Solo stampe, o metodi chiamati da Tomcat. |
| `toString` di `ProductBean` e `RecensioneBean` | 2 righe | Il primo non è mai chiamato, il secondo solo da una stampa di debug in `productView.jsp`. |

## 3. Piano di miglioramento suggerito dall'agente (claudeCode Opus5.5)

1. **Rollback fallito.** Test per `confermaOrdine` e `AddUser`: l'errore originale deve arrivare al
   chiamante, quello del rollback tra i soppressi.
2. **Caso mancante.** Utente inserito ma non ritrovato in `AddUser`.
3. **JavaScript.** Test con Jest e un DOM simulato, a partire da `FormValidation.js`, e report LCOV
   passato a SonarQube (`sonar.javascript.lcov.reportPaths`): così il JavaScript potrebbe rientrare nella
   copertura.
