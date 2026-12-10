# Copertura del codice

## 1. Configurazione

**JaCoCo 0.8.16** (`jacoco-maven-plugin` nel `pom.xml`), con tre esecuzioni:

| Esecuzione | Fase | Cosa fa |
|---|---|---|
| `prepare-agent` | inizio build | aggancia l'agente di JaCoCo alla JVM dei test |
| `report` | `test` | report HTML, XML e CSV in `target/site/jacoco/` |
| `check` | `verify` | soglie sull'intero progetto: righe ≥ 80%, branch ≥ 75% |

**Nessuna classe è esclusa dal calcolo**: il codice senza test resta nel totale e abbassa la percentuale.
Le soglie valgono per l'intero progetto e non per package, come nell'esempio del Lab 4, perché il package
`dev` non ha test di proposito e starebbe sempre sotto soglia; per lo stesso motivo non c'è la soglia del
100% delle classi.

Una **riga** è coperta se un test la esegue; un **branch** è un esito, vero o falso, di una condizione
(`if`, `&&`, `||`, `? :`). La copertura dice quale codice i test eseguono, non se ne controllano il
risultato: per questo c'è anche il mutation testing ([mutation.md](mutation.md)).

**Pipeline** (`ci.yml`): `jacoco:report`, invio di `jacoco.xml` a Codecov, `jacoco:check@check`, poi
SonarQube Cloud, che legge lo stesso report. Il **blocco** è la soglia di JaCoCo: sotto soglia la CI
fallisce. Codecov dà solo un **segnale** ([CICD.md](CICD.md#segnale-e-blocco-sulla-copertura)). In locale:

```powershell
./mvnw clean verify    # test, report e soglie
start target/site/jacoco/index.html
```

## 2. Analisi

Suite di 432 casi, tutti superati: le soglie sono rispettate. Nel Lab 8 sono stati aggiunti i casi per
parti prima scoperte: immagini, votazioni, pagine per categoria, ricerca, inserimento dei prodotti e
password con un fine riga (41c, 69j-69n, 71h-71k, 82d-82f, 83d in [pianoTest.md](docs/pianoTest.md)).

| | Righe | Branch | Classi |
|---|---|---|---|
| **Totale** | **93,3%** (1398/1498) | **91,0%** (486/534) | 20/21 |
| `Model` (DAO) | 96,3% | 96,9% | 4/4 |
| `Model.Bean` | 99,1% | 84,4% | 5/5 |
| `admin` | 98,1% | 98,6% | 2/2 |
| `control` | 96,3% | 96,2% | 7/7 |
| `GestioneIMG` | 94,7% | 100% | 2/2 |
| `dev` | 0% | 0% | 0/1 |

**SonarQube Cloud** conta anche il JavaScript delle pagine (567 righe) e lo script Python della CI (66),
che non hanno test, e unisce righe e branch: (1398 + 486) / (2131 + 534) = **70,7%**.

**Classi meno coperte**: `LocalServer` (0%), `AuthFilter` (righe 82%), `IMGmodel` (88%),
`AzioniAdminModel` (92%), `RecensioneModel` e `UserControl` (93%); nei branch `RecensioneBean` (56%).

**Codice non testato e perché:**

| Dove | Non coperto | Perché non è testato |
|---|---|---|
| `dev.LocalServer` | tutta la classe (55 righe, 20 branch) | Avvia il sito in locale; non entra nel WAR né nell'immagine Docker. Si verifica usandolo. |
| JavaScript delle pagine | 5 file (567 righe) | Gira nel browser: servirebbe un altro strumento. I controlli dei form sono ripetuti sul server e testati lì. |
| `.github/scripts/test_summary.py` | 66 righe | Script della CI, non dell'applicazione; il suo risultato si vede a ogni esecuzione. |
| blocco `static` dei sei DAO | lookup JNDI (18 righe) | Funziona solo dentro Tomcat; nei test il `DataSource` è un mock. |
| `UserControl` | errori nel copiare o unire il carrello dell'ospite (9 righe) | Vanno solo nel log e l'operazione prosegue: non c'è un risultato da verificare. |
| `UserControl.hashPassword` | `NoSuchAlgorithmException` (2 righe) | Irraggiungibile: SHA-256 c'è sempre nella JVM. |
| `CartControl` | `doPost` ed errore nel leggere il carrello salvato (4 righe) | `doPost` chiama solo `doGet`, già testato; l'errore va solo nel log. |
| `CartModel.annulla`, `UserModel.AddUser` | rollback fallito, utente inserito non ritrovato (4 righe, 1 branch) | Non ancora testati: si possono simulare con il database finto e sono i punti 1 e 2 del piano (sezione 3). |
| `RecensioneModel`, `ProductControl`, `AuthFilter` | stampe su console, `init` e `destroy` del filtro (6 righe, 2 branch) | Solo stampe, o metodi chiamati da Tomcat. |
| `toString` di `ProductBean` e `RecensioneBean` | 2 righe | Usati solo nelle stampe di debug. |
| `equals` e `isEmpty` dei bean | alcune combinazioni (15 branch) | Si provano i campi che cambiano il risultato; le altre danno lo stesso esito. |
| servlet | controlli di valori mancanti (10 branch) | Stesso esito dei casi già provati: risposta vuota o `val 0`. |

## 3. Piano di miglioramento suggerito dall'agente (claudeCode Opus5.5)

1. **Rollback fallito.** Test per `confermaOrdine` e `AddUser`: l'errore originale deve arrivare al
   chiamante, quello del rollback tra i soppressi.
2. **Caso mancante.** Utente inserito ma non ritrovato in `AddUser`.
3. **JavaScript.** Test con Jest e un DOM simulato, a partire da `FormValidation.js`, e report LCOV
   passato a SonarQube (`sonar.javascript.lcov.reportPaths`): è ciò che pesa di più sul 70,7%.
