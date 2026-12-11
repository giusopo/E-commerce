## 1. Configurazione Mutation testing

**PIT 1.30.2** (`pitest-maven` nel `pom.xml`), con `pitest-junit5-plugin` 1.2.3 per eseguire i test JUnit 6.

| Parametro | Valore |
|---|---|
| Classi mutate | `Model.*` e `admin.AzioniAdminModel`, esclusi `UserBean`, `OrdineBean`, `RecensioneBean` |
| Soglie | `mutationThreshold` e `coverageThreshold` all'80%, come suggerisce la lab 4 |
| Mutatori | predefiniti: condizioni, chiamate `void`, operatori matematici, valori restituiti |
| Non mutate | stampe su `System.out` (`avoidCallsTo`) |
| Report | HTML e XML in `target/pit-reports/` |

Le classi mutate sono quelle che leggono e scrivono il database (i DAO di `Model` e `AzioniAdminModel`)
e i bean con logica (`CartBean`, `ProductBean`). La copertura di JaCoCo, invece, misura tutte le classi,
senza esclusioni ([coverage.md](coverage.md)).

```powershell
./mvnw test-compile org.pitest:pitest-maven:mutationCoverage
start target/pit-reports/index.html
```

Su GitHub PIT non gira a ogni push, per non consumare la quota di Actions: si avvia a mano con
[mutation.yml](.github/workflows/mutation.yml) (*Actions* → *Mutation Testing* → *Run workflow*).

- **Form** (facoltativo): classi da mutare e test da eseguire, separati da virgola (es. `Model.CartModel`);
  vuoto, valgono le classi e i test indicati nel `pom.xml`. Sono accettati solo caratteri da nome di classe.
- **Soglie**: le stesse del `pom.xml`; sotto soglia il job fallisce. La soglia vale per l'insieme delle
  classi analizzate, e ora ogni classe la supera anche da sola.
- **Esito**, anche sotto soglia: mutanti uccisi sul totale nella pagina della run, report HTML nell'artefatto
  `pit-report`.

Il risultato non blocca la CI né la pubblicazione dell'immagine Docker, che dipendono solo da `ci.yml`.

## 2. Analisi

Dei 463 casi, PIT esegue i 267 dei package `Model` e `admin`: **346 mutanti**, **332 uccisi**,
**10 sopravvissuti**, **4 senza copertura**.

| Metrica | Valore |
|---|---|
| **Mutation score** | **96%** (332/346): 55 mutanti uccisi di margine sulla soglia |
| Test strength (uccisi tra i mutanti su codice eseguito) | 97% (332/342) |
| Copertura delle righe delle classi mutate | 97% (680/701) |

I mutanti sono scesi da 575 (80%) a 543 (84%) togliendo la variabile `rs` mai usata da `CartModel`, a 497
(87%) con try-with-resources in `CartModel`, poi a 326 (95%) con try-with-resources negli altri DAO, dopo
i difetti trovati dai test sulla chiusura fallita ([metriche.md](docs/metriche.md)). PIT non muta il codice di
chiusura generato dal compilatore: sono spariti i 48 mutanti senza copertura dei `finally` annidati.
Sono saliti a 330 (96%) con le correzioni emerse ricostruendo le specifiche: `UserModel` legge la data di
nascita e `modificaSconto` restituisce l'esito al posto di un `if` vuoto. Poi a 336 (96%) con le correzioni
emerse dal confronto tra codice, schema, pagine e test ([design.md](docs/design.md)): `confermaOrdine` controlla
la giacenza e restituisce l'id del nuovo carrello, `inserisciProdotto` scrive unità e sottocategoria e legge
l'id generato, la ricerca applica l'escape JSON ai nomi. In `ProductModel` i mutanti sono invece scesi da
75 a 71, perché `doRetrieveAll` usa la stessa lettura dei prodotti delle pagine per categoria. Ora sono 346
(96%): `CartBean` passa da 17 a 25 mutanti con il codice riscritto per la verifica JML (Lab 5), `ProductModel`
a 73 con il controllo dell'ordinamento richiesto da SonarQube (Lab 8).

| Classe | Mutanti | Score |
|---|---|---|
| `CartBean` | 25 | 100% |
| `AzioniAdminModel` | 27 | 100% |
| `ProductModel` | 73 | 99% |
| `CartModel` | 53 | 98% |
| `UserModel` | 89 | 97% |
| `ProductBean` | 46 | 91% |
| **`RecensioneModel`** | 33 | **82%** |

Alcuni mutanti risultano rilevati senza essere `KILLED`, e PIT li conta comunque tra gli uccisi: in
un'esecuzione uno di `UserModel` è `RUN_ERROR`, un errore del processo che esegue i test; nell'ultima uno di
`RecensioneModel` è `TIMED_OUT`, perché la condizione negata del ciclo lo fa girare senza fine.

**Senza copertura (5):** `addSuppressed` del rollback fallito (`CartModel.annulla`, `UserModel.AddUser`)
e, in `ProductBean`, `toString`, `StartoJSON` e il ramo di `equals` che confronta un oggetto con sé stesso,
che i test di `Model` e `admin` non eseguono.

**Sopravvissuti (10):**

| Mutanti | Dove | Impatto sul comportamento |
|---|---|---|
| 7 | condizioni di `ProductModel` e `RecensioneModel` che scelgono solo quale stampa fare | secondario |
| 2 | `setCartID(-1)` in `UserModel`, uguale al valore di default | secondario |
| 1 | `hashCode()` di `ProductBean` che restituisce 0: resta coerente con `equals` | secondario |

Il sopravvissuto su `rs.close()` in `getOrdineById`, l'unica lacuna dei test, non c'è più: la chiusura del
`ResultSet` è garantita da try-with-resources. Nemmeno i 2 equivalenti dell'`if` vuoto di `modificaSconto`
ci sono più. Un sopravvissuto della nuova lettura della sottocategoria è stato ucciso aggiungendone il
controllo ai test 15, 18b e 18d. Nessuno dei 15 non uccisi riguarda la logica.

## 3. Piano di miglioramento suggerito dall'agente (claudeCode Opus5.5)

1. **Rollback fallito** in `confermaOrdine` e `AddUser`: l'errore originale deve arrivare al chiamante,
   quello del rollback tra i soppressi. Uccide 2 dei 5 mutanti senza copertura.
2. **Equivalenti.** Togliere i controlli che proteggono solo una stampa (6 in `RecensioneModel`), come già
   fatto con `rs` in `CartModel` e con l'`if` vuoto di `modificaSconto`.
3. **Estendere il perimetro** a `UserControl` e `AuthFilter` (login e controllo di accesso): il codice morto
   di `UserControl` è stato tolto, quindi l'ostacolo è solo l'esclusione per intero del package `control`.
