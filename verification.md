# Lab 5 · Verifica JML di BeautyBlind

## Verification Setup

OpenJML 21.0.29 per Windows, con JDK 21 e prover Z3 5.1.0 inclusi.
[`scripts/Invoke-OpenJml.ps1`](scripts/Invoke-OpenJml.ps1) compila con Maven e lancia:

- **ESC** (`--esc --timeout=10`) sui 121 metodi con un contratto: i 101 dei 5 bean e i 20 delle altre
  classi, cioè i 19 elencati sotto e il costruttore privato di `Html` (scelti con `--method`);
- **RAC** (`--rac`) sulle stesse classi, con i test di unità e il profilo Maven `openjml-rac`, tranne
  `ProductModel` e i metodi `skiprac` (vedi [RAC Results](#rac-results)).

Opzioni: `-encoding UTF-8` e `--nullable-by-default`: il codice usa `null` di proposito, quindi un
riferimento può essere `null` se la specifica non dice il contrario.

**In CI** la verifica è nel workflow manuale [*OpenJML Verification*](.github/workflows/openjml.yml). Gira su
Windows per usare lo stesso script e la stessa distribuzione di OpenJML del locale; OpenJML viene scaricato
dalla release ufficiale e confrontato con il suo SHA-256, così non si usa un file alterato.

- **Fallisce** se le specifiche JML non compilano o se un test RAC fallisce.
- **Non fallisce** per i metodi che ESC non riesce a dimostrare (dipendono da come OpenJML descrive le
  librerie Java, non da errori nel codice ([ESC Results](#esc-results)). Sul runner, più lento, qualche
  metodo in più può superare il limite di 10 s).
- **Risultati**: riepilogo nella pagina della run, log e report nell'artefatto `openjml-results`.

**Componenti**, divisi secondo le categorie dello step 7.1:

| Categoria | Verificati con JML | Esclusi |
|---|---|---|
| Service classes | nessuno: il progetto non ha uno strato di servizi | DAO, dove stanno le regole: integrazione con il database (JDBC) |
| Data validation | vincoli dei bean; controlli dei form di `AdminControl`, `ProductControl`, `CartControl` e `UserControl`; `tipoImmagine`; `Html.escape` | — |
| State management | `CartBean`, il carrello tenuto in sessione | — |
| Security checks | `AuthFilter.isAreaAdmin`, `UserControl.hashPassword`, `ProductModel.ordinaPerId` | `doFilter` e il controllo del ruolo in `AdminControl` (test 59-68b) |

Restano esclusi anche la gestione delle richieste nelle servlet (controller) e le JSP (presentazione).

## Specifications Added

Annotazioni JML nel codice; i contratti dei bean sono spiegati in dettaglio in [design.md §7.2](docs/design.md#72-bean).
I costruttori creano l'oggetto vuoto; getter e setter non hanno precondizioni, salvo quelle indicate. Getter,
ricerche e funzioni di controllo non modificano nulla (`spec_pure`); tutti i metodi sono `normal_behavior`
(niente eccezioni), tranne `ordinaPerId`, che ha anche un caso `exceptional_behavior`.

### State management: `CartBean`

Invariante: lista dei prodotti non null, dimensione ≥ 0.

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| `addProduct(p)` | `p` non null; meno di `Integer.MAX_VALUE` prodotti presenti | `p` in fondo, gli altri invariati |
| `setProducts(l)` | `l` non null | la lista diventa `l` |
| `indicePerId`, `contiene`, `getQuantitàOrdinata` | nessun null nel carrello; `p` non null | posizione, presenza o quantità; −1 se manca |
| `incrementaQuantitàOrdinata(p)` | come sopra; quantità < `Integer.MAX_VALUE` | quantità +1 |
| `rimuoviSingolaQuantitàOrdinata(p)`, `deleteProduct(p)` | come sopra | quantità −1 o prodotto tolto (sempre con `deleteProduct`); gli altri in ordine |

Con un ID assente nessun metodo modifica il carrello.

### Data validation: vincoli dei bean

`ProductBean`, invarianti: sconto da 0 a 100; giacenza e quantità ordinata ≥ 0.
`RecensioneBean`, invarianti: data non null; voto −1 (recensione vuota) oppure da 1 a 5.

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| setter di sconto, giacenza, quantità, data, voto | valore ammesso dall'invariante | il campo vale quel valore |
| `isEmpty()` | per `ProductBean`: testi non null | vero solo per l'oggetto vuoto |
| `equals`, `hashCode` | — | stessi campi (10 e 6); uguali ⇒ stesso `hashCode` (solo RAC) |
| `toString`, `StartoJSON` | per `StartoJSON`: data non null | testo non null |

`OrdineBean` e `UserBean` hanno solo costruttore (oggetto vuoto, ID 0), getter e setter.

### Data validation: controlli dei form e dei dati

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| `AdminControl.scontoValido(s)` | — | vero sse 0 ≤ `s` ≤ 100 |
| `AdminControl.prodottoDalForm(r)` | `r` non null | null, oppure un prodotto con testi non vuoti, unità `g` o `ml`, prezzo e grammatura > 0, giacenza ≥ 0, sconto da 0 a 100 |
| `ProductControl.punteggioValido(v)` | — | vero sse 1 ≤ `v` ≤ 5 |
| `ProductControl.interoPositivo(s, d)` | — | `d`, oppure un intero ≥ 1 |
| `CartControl.sottoGiacenza(c, p)` | `c`, `p` non null; nessun null nel carrello | vero sse la quantità nel carrello (0 se manca) è sotto la giacenza |
| `UserControl.datiRegistrazioneValidi` | — | vero sse nessun campo è vuoto e tutti i controlli sotto sono veri |
| `vuoto(t)` | — | vero sse `t` è null o di soli spazi |
| `passwordIsValid(p)` | `p` non null | vero sse 8-20 caratteri, senza fine riga, con maiuscola, minuscola, cifra e carattere speciale |
| `isAllLetter`, `isAlphanumeric` | testo non null | vero sse solo lettere ASCII (o lettere e cifre) |
| `emailIsValid`, `phoneNumberIsValid`, `birthDateIsValid` | testo non null | se vero: una sola `@`, non iniziale; 10-14 caratteri; 10 caratteri (`aaaa-mm-gg`) |
| `GetPicturesControl.tipoImmagine(b)` | `b` non null | `image/png` sse `b` inizia con la firma PNG, altrimenti `image/jpeg` |
| `Html.escape(t)` (e `primoDaSostituire`) | — | non null; vuoto se `t` è null; senza `<`, `>`, `"`, `'` |

### Security checks

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| `AuthFilter.isAreaAdmin(r)` | `r` e il suo `servletPath` non null | vero sse il percorso, in minuscolo, inizia con `/admin` |
| `UserControl.hashPassword(p)` | `p` non null | se non null: 64 cifre esadecimali minuscole (SHA-256) |
| `ProductModel.ordinaPerId(o)` | — | vero sse `o` è `"ID"`, falso se null o vuoto; ogni altro valore: `IllegalArgumentException` |

## ESC Results

ESC dimostra **97 metodi su 121**: 90 dei bean, compresa tutta `OrdineBean`, e 7 delle altre classi. Gli
altri 24 non indicano errori nel codice: dipendono da come OpenJML descrive le librerie Java o dal limite di 10 s.

| Problema trovato | Soluzione adottata |
|---|---|
| OpenJML leggeva come JML il commento `//@WebServlet(...)` di `ProductControl` e `UserControl`. | Uno spazio: `// @WebServlet`. |
| Il ciclo di `indicePerId` non si dimostrava: il modello di `ArrayList` non garantisce `size() ≥ 0`. | `size() ≥ 0` dichiarato nell'invariante di `CartBean`. |
| L'invariante "nessun elemento null nella lista" faceva fallire 5 prove di `CartBean`. | Lasciato come precondizione dei metodi che lo usano. |
| Modelli delle librerie nei bean: `List.remove` può lanciare eccezioni (rimozioni dal carrello); `List.get` può restituire `null` con `--nullable-by-default` (`indicePerId`); `Date` (costruttori di `RecensioneBean` e `UserBean`, `isEmpty` di `RecensioneBean`); `Objects.hash` (`hashCode`); `Object.toString` (`toString`, `StartoJSON`). | Nessuna modifica. RAC controlla questi metodi durante i test, tranne `toString` e `StartoJSON`, che nessun test esegue. |
| Modelli delle librerie nei controlli: espressioni regolari (`Pattern`) nei controlli di `UserControl`; `LocalDate` (`birthDateIsValid`); `String.trim` (`vuoto`); `indexOf` (`primoDaSostituire`); `MessageDigest` e `String.format` (`hashPassword`); `toLowerCase(Locale)` (`isAreaAdmin`); `Integer.parseInt`, il cui modello vieta `null` (`interoPositivo`, che gestisce l'errore). | Nessuna modifica: RAC controlla tutti questi metodi durante i test. |
| `Html.escape` e `prodottoDalForm` superano i 10 s. | Lasciati a RAC (test 79, 69f e 69g). |

## RAC Results

RAC gira sui test di unità del progetto (JUnit e Mockito), con le classi elencate sopra compilate da
OpenJML: **414 test superati**, cioè i 408 della suite e i 6 di `verifica.RacTest`. Controlla solo i casi
che i test eseguono; nei test di DAO, servlet e filtro i dati vengono da Mockito.

| Problema trovato | Soluzione adottata |
|---|---|
| Superare i test non provava che i controlli fossero attivi. | `verifica.RacTest` si aspetta le violazioni: precondizioni (`setProducts(null)`, sconto 101, `tipoImmagine(null)`, `isAreaAdmin` senza percorso) e invariante (sconto 150 scritto con la riflessione). |
| `\old` leggeva la quantità di un prodotto assente. | La quantità si legge solo se il prodotto esiste. |
| `prodottoDalForm` di `AdminControl` creava un prodotto con sconto 101 prima di scartarlo, violando l'invariante. | Ora controlla i valori prima di creare il prodotto. |
| Con i controlli, `eseguiAzione` di `UserControl` e `CartControl` e `gestisciCarrello` superavano il limite di 64 KB di bytecode per metodo. | `//@ skiprac` su questi tre metodi; i metodi che chiamano restano controllati. |
| RAC riscrive i try-with-resources di `ProductModel` e perde le eccezioni soppresse: fallivano i test con query e chiusura entrambe fallite (17f, 17h). | `ProductModel` resta fuori da RAC; il suo contratto, `ordinaPerId`, è dimostrato da ESC. |

## Verification Success

| Categoria | Dimostrati da ESC | Solo con RAC | Non verificati |
|---|---|---|---|
| State management | 7: creazione, aggiunta, ricerca e incremento del carrello | 3: rimozioni dal carrello, `indicePerId` | — |
| Data validation: vincoli dei bean | 83: tutta `OrdineBean`; costruttore, `isEmpty` ed `equals` di `ProductBean`; `equals` di `RecensioneBean`; getter e setter | 5: `hashCode`, costruttori di `RecensioneBean` e `UserBean`, `isEmpty` di `RecensioneBean` | 3: i due `toString` e `StartoJSON` |
| Data validation: controlli | 6: `scontoValido`, `punteggioValido`, `sottoGiacenza`, `datiRegistrazioneValidi`, `tipoImmagine`, costruttore di `Html` | 11: `escape`, `primoDaSostituire`, `prodottoDalForm`, `interoPositivo`, gli altri 7 controlli di `UserControl` | — |
| Security checks | 1: `ordinaPerId` | 2: `isAreaAdmin`, `hashPassword` | — |
| **Totale** | **97** | **21** | **3** |

## Lessons Learned

- **Non ogni invariante aiuta.** "Nessun null nel carrello" impediva al prover di dimostrare cinque metodi;
  scritto come precondizione dice la stessa cosa senza bloccarlo.
- **Un invariante vincola anche chi usa la classe.** Quando `ProductBean` ha ricevuto l'invariante (0 <= sconto <= 100), `prodottoDalForm` di `AdminControl` non poteva più creare prima un prodotto con lo sconto ricevuto dal
form e poi scartarlo dopo il controllo se il valore non rispettava la condizione (comportamento originale ed erroneo del codice). Ciò ci ha portato ad invertire l'ordine delle operazioni (prima si controllano i valori,
poi si crea il prodotto), evitando di istanziare ogni volta un oggetto per poi eliminarlo subito dopo se errato.
- **I contratti fanno leggere il codice con attenzione.** Sono emersi la lista null di `OrdineBean` e il
  `MyClass{` del `toString` di `ProductBean`.
- **RAC vale quanto i test.** Controlla i contratti di ogni bean che i test attraversano, ma non i metodi che
  nessun test esegue, per quello si usa ESC.
- **ESC dimostra il codice che non dipende dalle librerie.** Confronti tra interi, byte e chiamate a
  metodi già specificati si dimostrano in pochi secondi; regex, date, hash e stringhe dipendono dai modelli
  di OpenJML e restano a RAC. Dove la regola completa è una regex o dipende dalla data di oggi
  (`emailIsValid`, `phoneNumberIsValid`, `birthDateIsValid`) il contratto è parziale.
- **Anche gli strumenti hanno limiti.** I commenti `//@` sono letti come JML, i controlli RAC fanno
  superare ai metodi lunghi il limite del bytecode e cambiano la gestione dei try-with-resources: ogni
  limite ha richiesto una scelta, descritta sopra.
