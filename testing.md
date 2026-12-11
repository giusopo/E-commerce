# Strategia di test

## Come sono scelti i casi di test

I casi derivano da tecniche black-box:

- **Classi di equivalenza (criterio debole).**
- **Valori limite.**
- **Partizione per categorie.**
  categoria `all` o specifica). Per le risorse dei DAO le scelte sono: connessione fallita (17, 17b, 26b,
  33h, 38e), chiamata riuscita (14b, 26c, 33i, 38f: tutto chiuso), query fallita (14, 17c, 17d, 26d, 33j:
  errore invariato, risorse chiuse) e chiusura dello statement fallita (17e-17h, 26e-26f, 33k-33n,
  38g-38h: connessione chiusa, errore della query conservato). Le ultime tre scelte vengono dal mutation
  testing e mirano alle chiusure scritte a mano (la query fallita dove c'erano `finally` annidati). La
  chiusura fallita ha trovato difetti in tutti i DAO, ora con try-with-resources: i test restano come regressione.
- **Tabella di decisione.** In `AuthFilter` e `AdminControl` "area admin", "utente loggato" e "ruolo
  admin" decidono se la richiesta prosegue o va al login. `AdminControl` controlla il ruolo prima di
  leggere l'azione, quindi per l'admin basta provarne una.

## Codice escluso dai test

| Classe | Motivo |
|--------|--------|
| Bean: `UserBean`, `OrdineBean`, i getter e i setter di `ProductBean` e `RecensioneBean` | Contengono solo getter e setter, quindi i test sarebbero poco utili. Di `RecensioneBean` si testano `equals` e `hashCode` (10e, 10f). |
| Interfacce `*_intf` | Non contengono codice da eseguire. |
| `dev.LocalServer` | Serve solo ad avviare l'app in locale ed è escluso dal WAR, quindi non è codice di produzione. |
| JSP (es. `Cart.jsp`) | Non si possono testare con unit test Java. La formula del prezzo scontato che contengono è comunque verificata dal test 24 su `CartModel`. |
| JavaScript delle pagine (`src/main/webapp/javascript`) | Gira nel browser: servirebbero un altro strumento (es. Jest con un DOM simulato) e un report di copertura a parte. I controlli dei form sono ripetuti sul server e testati lì (41-47, 69e-69g). |
| `.github/scripts/test_summary.py` | Script della pipeline che scrive il riepilogo dei test, non codice dell'applicazione. |

Nessuna classe Java è esclusa dal calcolo della copertura: il codice senza test abbassa la percentuale.
SonarQube esclude dalla sua copertura solo JavaScript e Python, che nessuno strumento del progetto misura.
Le parti non testate delle classi testate (es. lookup JNDI, `catch` che scrivono solo nel log), con il
motivo, sono in [coverage.md](coverage.md#2-analisi).

## Strumenti

- **JUnit 6.1.3** e **Mockito 5.24.0**, in scope `test`: non entrano nel WAR.
- Test compilati per Java 21 (JUnit 6 richiede almeno Java 17); l'app resta compilata per Java 11.
- Surefire 3.5.4 carica Mockito come agente Java e scrive nei report il `@DisplayName`.
- **JaCoCo 0.8.16** (copertura, in CI) e **PIT 1.30.2**: [coverage.md](coverage.md), [mutation.md](mutation.md).

## Cosa testiamo

| Classe di test | Test | Oggetto |
|---|---|---|
| `CartBeanTest`, `ProductBeanTest`, `RecensioneBeanTest` | 1-10f | carrello ospite, `equals`/`hashCode`, `isEmpty` |
| `ProductModelTest` | 11-19 | catalogo: lettura, ricerca, eliminazione |
| `CartModelTest` | 20-26h | carrello salvato, conferma dell'ordine e giacenza |
| `UserModelTest` | 27-33 | registrazione, login, utenti, ordini |
| `AzioniAdminModelTest` | 34-36 | inserimento prodotti con id generato e sconti |
| `RecensioneModelTest` | 37-38 | recensioni |
| `UserControlTest` | 39-58b | registrazione, login con unione del carrello dell'ospite, dati utente, logout |
| `AuthFilterTest` | 59-67 | accesso all'area `/admin` e alla servlet `/Admin` |
| `AdminControlTest` | 68a-69n | ruolo, sconto, inserimento dei prodotti con le immagini, elenchi, azione sconosciuta ed errori |
| `ProductControlTest` | 70-71k | recensioni, scheda del prodotto, home, pagine per categoria, ricerca ed errori |
| `CartControlTest` | 72-77f | azioni del carrello, giacenza, conferma e storico degli ordini |
| `IMGmodelTest` | 78a-78d | lettura e salvataggio delle immagini |
| `HtmlTest` | 79 | escape HTML del testo mostrato nelle pagine |
| `verifica.RacTest` | 80a-80f | solo con OpenJML: i controlli JML sono attivi (vedi sotto) |
| `ErroriServletTest` | 81-81c | errore di una servlet: log e risposta 500 |
| `GetPicturesControlTest` | 82-82f | invio delle immagini dei prodotti e loro tipo |
| `StarControlTest` | 83-83d | votazioni dei prodotti in JSON |

I sei casi di `RacTest` hanno il tag `rac` e non fanno parte dei 463 dell'esecuzione normale: si
aspettano le violazioni che segnala RAC, cioè le classi compilate da OpenJML con i controlli delle
specifiche JML, quindi li esegue solo il profilo Maven `openjml-rac`. In quel profilo girano anche tutti
gli altri casi, che diventano un controllo dei contratti JML ([verification.md](verification.md)).

## Isolamento da database e server

Nei test dei DAO e di `IMGmodel` il database è sostituito da mock di Mockito (`testutil.JdbcMocks`); i test verificano
query, parametri, `commit`/`rollback` e chiusura delle risorse. Per servlet e filtro,
`testutil.ServletMocks` crea richiesta, risposta e sessione finte che imitano Tomcat.

## Principi FIRST

- **Fast**: niente rete né database; i 463 casi girano in pochi secondi.
- **Independent**: mock e dati nuovi in `@BeforeEach`; `DataSource` e DAO ripristinati dopo ogni test.
- **Repeatable**: dati fissi e inventati; le date limite (45 e 45b) sono calcolate rispetto a oggi.
- **Self-validating**: ogni controllo ha un messaggio; i controlli indipendenti sono raccolti in
  `assertAll` e le guardie li precedono.
- **Thorough**: ogni test verifica un solo comportamento; i test parametrizzati coprono più classi.

## Copertura e adeguatezza

Ogni classe di equivalenza ha almeno un caso, e `./mvnw verify` fallisce se il progetto scende sotto
l'80% delle righe o il 75% dei branch. Dal Lab 8 le soglie valgono per l'intero progetto, senza classi
escluse: con 463 casi le righe coperte sono il 94,3% e i branch il 95,1% ([coverage.md](coverage.md)).
Prima del Lab 8 si misuravano solo DAO, `CartBean`, `ProductBean` e `AzioniAdminModel`; per queste classi,
copertura prima (67 casi) e dopo (408 casi):

| Package | Righe | Branch |
|---|---|---|
| `Model` | 69% → 96% | 47% → 97% |
| `Model.Bean` | 89% → 97% | 65% → 98% |
| `admin` | 90% → 92% | 75% → 100% |

Mutation score con PIT: 96% (332/346), dettagli in [mutation.md](mutation.md).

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