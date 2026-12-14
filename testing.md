# Strategia di test

## Come sono scelti i casi di test

I casi derivano da tecniche black-box:

- **Classi di equivalenza (criterio debole).** Le classi valide stanno nel minor numero di casi e ogni caso ha al massimo una classe non valida.
- **Valori limite.** L'ultimo valore accettato e il primo rifiutato.
- **Partizione per categorie.** Per ogni parametro, o condizione dell'ambiente, le categorie e le loro scelte:

  | Parametro | Categoria | Scelte e test |
  |---|---|---|
  | risultato di una lettura | righe trovate | nessuna: 12, 23b, 31, 33c, 33e, 38b, 38d; almeno una: 11, 23, 30, 33b, 33d, 38a, 38c |
  | `cat` di `doRetrieveByCat` e `doRetrieveBySubCat` | filtro | nessuno (`all`): 18b, 18d; categoria specifica: 18, 18c |
  | `order` di `doRetrieveAll` | ordinamento | nessuno (null o vuoto) o `ID`: 15b; non ammesso: 15c |
  | database (ambiente) | esito dell'accesso | connessione fallita o `SQLException` (17, 17b, 26b, 33h, 38e); chiamata riuscita e tutto chiuso(14b, 26c, 33i, 38f); query fallita e risorse chiuse (14, 17c, 17d, 26d, 33j); chiusura dello statement fallita ma connessione chiusa (17e-17h, 26e-26f, 33k-33n, 38g-38h) |

In `AuthFilter` e `AdminControl` "area admin", "utente loggato" e "ruolo
  admin" decidono se la richiesta va al login o prosegue.In ogni caso però `AdminControl` controlla sempre il ruolo prima svolgere operazioni.

## Codice escluso dai test

| Classe | Motivo |
|--------|--------|
| Bean: `UserBean`, `OrdineBean`, i getter e i setter di `ProductBean` e `RecensioneBean` | Contengono getter e setter. (testiamo `equals` e `hashCode` di `RecensioneBean`(10e, 10f)). |
| Interfacce `*_intf` | Non hanno codice da eseguire. |
| `dev.LocalServer` | Serve solo ad avviare l'app in locale ed è escluso dal WAR, quindi non è codice di produzione. |
| JSP (es. `Cart.jsp`) | Non si possono testare con unit test Java. La formula del prezzo scontato che contengono è comunque verificata dal test 24 su `CartModel`. |
| JavaScript delle pagine (`src/main/webapp/javascript`) | Gira nel browser: servirebbero un altro strumento (es. Jest con un DOM simulato) e un report di copertura a parte. I controlli dei form sono ripetuti sul server e testati lì (41-47, 69e-69g). |
| `.github/scripts/test_summary.py` | Script della pipeline che scrive il riepilogo dei test, non codice dell'applicazione. |

Nessuna classe Java è esclusa dal calcolo della copertura, escludiamo solo JavaScript e Python dal calcolo della copertura in generale.
Le parti non testate (es. lookup JNDI) sono in [coverage.md](coverage.md#2-analisi), con motivazione fornita.

## Strumenti

- **JUnit 6.1.3** e **Mockito 5.24.0**
- Test compilati per Java 21 (JUnit 6 richiede almeno Java 17); l'app resta compilata per Java 11.
- Surefire 3.5.4 carica Mockito come agente Java e scrive nei report il `@DisplayName`.
- **JaCoCo 0.8.16** (copertura, in CI) e **PIT 1.30.2**: [coverage.md](coverage.md), [mutation.md](mutation.md).

## Test

I dettagli di ogni test sono spiegati nel documento [piano dei test](docs/pianoTest.md). Il piano non è
richiesto dal lab, è un documento aggiuntivo, scritto per dettagliare le scelte fatte nei test.

Nei test dei DAO e di `IMGmodel` il database è sostituito da mock, si controllano
query, parametri, `commit`/`rollback` e chiusura delle risorse. Per servlet e filtro `testutil.ServletMocks` crea la richiesta, la risposta e sessione finte.

- [`CartBeanTest`](src/test/java/Model/Bean/CartBeanTest.java), [`ProductBeanTest`](src/test/java/Model/Bean/ProductBeanTest.java), [`RecensioneBeanTest`](src/test/java/Model/Bean/RecensioneBeanTest.java): 1-10l
- [`ProductModelTest`](src/test/java/Model/ProductModelTest.java): 11-19
- [`CartModelTest`](src/test/java/Model/CartModelTest.java): 20-26h
- [`UserModelTest`](src/test/java/Model/UserModelTest.java): 27-33n
- [`AzioniAdminModelTest`](src/test/java/admin/AzioniAdminModelTest.java): 34a-36b
- [`RecensioneModelTest`](src/test/java/Model/RecensioneModelTest.java): 37a-38h
- [`UserControlTest`](src/test/java/control/UserControlTest.java): 39-58c
- [`AuthFilterTest`](src/test/java/control/AuthFilterTest.java): 59-67
- [`AdminControlTest`](src/test/java/admin/AdminControlTest.java): 68a-69o
- [`ProductControlTest`](src/test/java/control/ProductControlTest.java): 70-71m
- [`CartControlTest`](src/test/java/control/CartControlTest.java): 72-77f
- [`IMGmodelTest`](src/test/java/GestioneIMG/IMGmodelTest.java): 78a-78d
- [`HtmlTest`](src/test/java/control/HtmlTest.java): 79
- [`verifica.RacTest`](src/test/java/verifica/RacTest.java): 80a-80f
- [`ErroriServletTest`](src/test/java/control/ErroriServletTest.java): 81-81c
- [`GetPicturesControlTest`](src/test/java/GestioneIMG/GetPicturesControlTest.java): 82-82f
- [`StarControlTest`](src/test/java/control/StarControlTest.java): 83-83d

I sei casi di `RacTest` non fanno parte dei 463 dell'esecuzione normale.
Controllano le violazioni che segnala RAC (JML)([verification.md](verification.md)).


## Principi FIRST

- **Fast**: niente rete né database; i 463 casi girano in pochi secondi.
- **Independent**: mock e dati nuovi in `@BeforeEach`; `DataSource` e DAO ripristinati dopo ogni test.
- **Repeatable**: dati fissi e inventati; le date limite (45 e 45b) sono calcolate rispetto a oggi.
- **Self-validating**: ogni controllo ha un messaggio; i controlli indipendenti sono raccolti in
  `assertAll` e le guardie li precedono.
- **Thorough**: ogni test verifica un solo comportamento; i test parametrizzati coprono più classi.

## Copertura e adeguatezza

Ogni classe di equivalenza ha almeno un caso, e `./mvnw verify` fallisce se il progetto scende sotto
l'80% delle righe o il 75% dei branch. Le soglie valgono per l'intero progetto, senza classi escluse:
con 463 casi le righe coperte sono il 94,3% e i branch il 95,1% ([coverage.md](coverage.md)).

Mutation score con PIT: 96% (332/346), dettagli in [mutation.md](mutation.md). Come sono cambiate le due
metriche durante il lavoro è in [docs/metriche.md](docs/metriche.md).

## Integrazione nella pipeline

`ci.yml` esegue `./mvnw clean test` a ogni push e pull request verso `main`. Se un test fallisce, WAR e
immagine Docker non vengono prodotti. I risultati sono pubblicati anche quando i test falliscono:

- **artefatto `test-results`**: i report XML di Surefire;
- **riepilogo nella pagina della run** ([`test_summary.py`](.github/scripts/test_summary.py)): conteggio per
  esito, i test non superati con il loro messaggio e la tabella di tutti i test, in ordine di numero del
  piano. Non usa azioni esterne né permessi;
- **check *Maven Test Results*** (`dorny/test-reporter`), visibile nella pull request: è l'unico passo che
  richiede un permesso in più, `checks: write`;
- **Codecov**: riceve anche i risultati dei test (`test-results-action`), oltre alla copertura.

## Esecuzione

```powershell
./mvnw test     # test e report di copertura
./mvnw verify   # in più, controllo delle soglie di copertura
```

I risultati sono in `target/surefire-reports/`, la copertura in `target/site/jacoco/index.html`.