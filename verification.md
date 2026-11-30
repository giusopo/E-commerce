# Lab 5 · Verifica JML di BeautyBlind

## Verification Setup

OpenJML 21.0.29 per Windows (JDK 21 e prover Z3 5.1.0 inclusi) in `C:\ojml`.
[`scripts/Invoke-OpenJml.ps1`](scripts/Invoke-OpenJml.ps1) compila con Maven, ricava il classpath e lancia:

- **ESC**: `--esc --timeout=10` su tutti i 101 metodi dei 5 bean, log in `target/openjml-esc.log`;
- **RAC**: `--rac` sui 5 bean, poi tutti i test JUnit con il profilo Maven `openjml-rac` (JDK e
  `jmlruntime.jar` di OpenJML): ogni test che usa un bean ne controlla i contratti.

Opzioni comuni: `-encoding UTF-8` (nomi con la "à") e `--nullable-by-default`, perché il codice usa `null`
di proposito (es. sottocategoria). In CI: workflow manuale *OpenJML Verification* ([CICD.md](CICD.md)).

### Componenti verificati

Lo step 7.1 del Lab indica come adatti alla verifica formale quattro tipi di componenti: classi di servizio
(*service classes*), validazione dei dati (*data validation*), gestione dello stato (*state management*) e
controlli di sicurezza (*security checks*). Sconsiglia invece controller, logica di presentazione e classi
che si integrano con servizi esterni.

| Componente | Categoria dello step 7.1 | Motivo |
|---|---|---|
| `CartBean` | State management | Gestisce il carrello dell'ospite, che `CartControl` conserva nella sessione HTTP: è stato dell'applicazione, come il `SessionManager` citato dal Lab. |
| `ProductBean` | State management | Il carrello è una lista di `ProductBean` e la quantità ordinata è un campo del prodotto, che `CartBean` modifica: i suoi invarianti (quantità ≥ 0, sconto da 0 a 100) fanno parte dello stato del carrello. |
| `RecensioneBean`, `OrdineBean`, `UserBean` | Nessuna delle quattro | Oggetti del dominio che contengono solo dati. Sono specificati come la classe `User` dell'esempio dello Stage 5 del Lab, con getter puri come chiede lo step 7.2; `RecensioneBean` ha anche due invarianti. |

Le altre tre categorie non hanno componenti verificati, perché nel progetto si trovano in componenti che lo
step 7.1 sconsiglia:

- **Service classes**: non c'è uno strato di servizi; la logica applicativa è nei DAO, che parlano con il
  database via JDBC (integrazione con un servizio esterno).
- **Data validation**: la validazione dell'input è nelle servlet (controller).
- **Security checks**: i controlli di accesso sono in `AuthFilter` e `AdminControl` (controller).

## Specifications Added

### `CartBean` (carrello)

| Metodo | Precondizione | Postcondizione | Invariante |
|---|---|---|---|
| `CartBean()` (costruttore) | — | Il carrello è vuoto. | Stabilisce: lista dei prodotti non null e di dimensione ≥ 0. |
| `addProduct(p)` | `p` non null; il carrello ha meno di `Integer.MAX_VALUE` prodotti. | `p` è aggiunto in fondo; gli altri prodotti restano gli stessi e nello stesso ordine. Nessuna eccezione. | Mantiene: lista non null e di dimensione ≥ 0. |
| `deleteProduct(product)` | `product` non null; nessun elemento null nel carrello. | Se c'è un prodotto con l'ID di `product`, il primo è tolto e gli altri restano nello stesso ordine; altrimenti il carrello non cambia. Nessuna eccezione. | Mantiene: lista non null e di dimensione ≥ 0. |
| `getProducts()` | — | Restituisce la lista interna, non una copia. Nessuna eccezione. | Pure (`spec_pure`): non modifica nulla. |
| `setProducts(carrello)` | `carrello` non null e di dimensione ≥ 0 (fatto ovvio, richiesto dal prover). | La lista interna diventa `carrello`; cambia solo questo campo. Nessuna eccezione. | Mantiene: la nuova lista è non null e di dimensione ≥ 0 per la precondizione. |
| `contiene(bean)` | `bean` non null; nessun elemento null nel carrello. | Vero se e solo se c'è un prodotto con l'ID di `bean`; prezzo e sconto non contano. Nessuna eccezione. | Pure (`spec_pure`): non modifica nulla. |
| `incrementaQuantitàOrdinata(bean)` | `bean` non null; nessun elemento null nel carrello; se il prodotto c'è, la sua quantità è minore di `Integer.MAX_VALUE`. | Se c'è un prodotto con l'ID di `bean`, la quantità del primo aumenta di 1 e nient'altro cambia; altrimenti il carrello non cambia. Nessuna eccezione. | Mantiene; la quantità ordinata del prodotto resta ≥ 0, come chiede l'invariante di `ProductBean`. |
| `rimuoviSingolaQuantitàOrdinata(bean)` | `bean` non null; nessun elemento null nel carrello. | Se c'è un prodotto con l'ID di `bean`: con quantità maggiore di 1 la quantità diminuisce di 1 e nient'altro cambia; con quantità al più 1 il prodotto è tolto e gli altri restano nello stesso ordine. Se non c'è, il carrello non cambia. Nessuna eccezione. | Mantiene; la quantità ordinata che diminuisce resta ≥ 1, quindi rispetta l'invariante di `ProductBean`. |
| `getQuantitàOrdinata(product)` | `product` non null; nessun elemento null nel carrello. | Quantità del primo prodotto con l'ID di `product`, −1 se non c'è. Nessuna eccezione. | Pure (`spec_pure`): non modifica nulla. |
| `indicePerId(id)` (privato) | Nessun elemento null nel carrello. | Posizione del primo prodotto con ID `id`: tutti quelli prima hanno un ID diverso. −1 se non c'è. Nessuna eccezione. | Pure (`spec_pure`): non modifica nulla. |

### `ProductBean` (prodotto)

| Metodo | Precondizione | Postcondizione | Invariante |
|---|---|---|---|
| `ProductBean()` (costruttore) | — | Prodotto vuoto (`isEmpty()` vero), quantità ordinata 0, data di inserimento null, sottocategoria vuota; prezzo all'acquisto, voto medio e numero di recensioni a 0. | Stabilisce: sconto tra 0 e 100, giacenza ≥ 0, quantità ordinata ≥ 0 (valgono tutti 0). |
| `isEmpty()` | Nome, descrizione, unità, categoria e colorazione non null. | Vero se e solo se l'ID è −1; nome, descrizione, unità, categoria e colorazione sono vuoti; prezzo, grammatura, giacenza e sconto valgono 0. | Pure (`spec_pure`): non modifica nulla. |
| `setPercentualeSconto(percentualeSconto)` | 0 ≤ `percentualeSconto` ≤ 100. | Lo sconto diventa `percentualeSconto`; cambia solo questo campo. Nessuna eccezione. | Mantiene 0 ≤ sconto ≤ 100 grazie alla precondizione. |
| `setQTA_magazzino(QTA_magazzino)` | `QTA_magazzino` ≥ 0. | La giacenza diventa `QTA_magazzino`; cambia solo questo campo. Nessuna eccezione. | Mantiene giacenza ≥ 0 grazie alla precondizione. |
| `setQTA_ordinata(qTAordinata)` | `qTAordinata` ≥ 0. | La quantità ordinata diventa `qTAordinata`; cambia solo questo campo. Nessuna eccezione. | Mantiene quantità ordinata ≥ 0 grazie alla precondizione. |
| `setID`, `setNome`, `setDescrizione`, `setPrezzo`, `setGrammatura`, `setUnita`, `setCategoria`, `setSubCategoria`, `setColorazione`, `setDataInserimento`, `setPrezzoAllAcquisto`, `setVotazione`, `setNrecensioni` | — | Il campo diventa il valore ricevuto; cambia solo quel campo. Nessuna eccezione. | Mantiene: non modificano sconto, giacenza e quantità ordinata. |
| `getID`, `getNome`, `getDescrizione`, `getPrezzo`, `getGrammatura`, `getUnita`, `getCategoria`, `getSubCategoria`, `getColorazione`, `getQTA_magazzino`, `getQTA_ordinata`, `getPercentualeSconto`, `getDataInserimento`, `getPrezzoAllAcquisto`, `getVotazione`, `getNrecensioni` | — | Restituiscono il campo. Nessuna eccezione. | Pure (`spec_pure`): non modificano nulla. |
| `equals(obj)` | — | Vero se e solo se `obj` è lo stesso oggetto, oppure un oggetto della stessa classe con ID, prezzo, grammatura, giacenza, sconto, nome, descrizione, categoria, colorazione e unità uguali. Se vero, i due `hashCode` coincidono (solo RAC). Nessuna eccezione. | Pure (`spec_pure`): non modifica nulla. |
| `hashCode()` | — | `Objects.hash` degli stessi campi di `equals`. Nessuna eccezione. | Pure (`spec_pure`): non modifica nulla. |
| `toString()` | — | Testo non null che inizia con `MyClass{` e finisce con `}`. Nessuna eccezione. | Pure (`pure`): non modifica nulla. |
| `StartoJSON()` | Data di inserimento non null. | Testo JSON non null che inizia con `{"ID":` e finisce con `"}`. Nessuna eccezione. | Pure (`pure`): non modifica nulla. |

### `RecensioneBean` (recensione)

| Metodo | Precondizione | Postcondizione | Invariante |
|---|---|---|---|
| `RecensioneBean()` (costruttore) | — | Recensione vuota (`isEmpty()` vero). | Stabilisce: data di inserimento non null (l'istante 0) e voto −1. |
| `isEmpty()` | — | Vero se e solo se ID, voto, prodotto e utente valgono −1, la data è l'istante 0 (1° gennaio 1970) e il commento è null o vuoto. | Pure (`spec_pure`): non modifica nulla. |
| `setDataInserimento(dataInserimento)` | `dataInserimento` non null. | La data diventa `dataInserimento`; cambia solo questo campo. Nessuna eccezione. | Mantiene data non null grazie alla precondizione. |
| `setVotazione(votazione)` | `votazione` uguale a −1 oppure 1 ≤ `votazione` ≤ 5. | Il voto diventa `votazione`; cambia solo questo campo. Nessuna eccezione. | Mantiene voto −1 o da 1 a 5 grazie alla precondizione. |
| `setID`, `setCommento`, `setPRODOTTO_ID`, `setUserID` | — | Il campo diventa il valore ricevuto; cambia solo quel campo. Nessuna eccezione. | Mantiene: non modificano data e voto. |
| `getID`, `getDataInserimento`, `getVotazione`, `getCommento`, `getPRODOTTO_ID`, `getUserID` | — | Restituiscono il campo. Nessuna eccezione. | Pure (`spec_pure`): non modificano nulla. |
| `equals(o)` | — | Vero se e solo se `o` è lo stesso oggetto, oppure un oggetto della stessa classe con ID, voto, prodotto, utente, data e commento uguali. Se vero, i due `hashCode` coincidono (solo RAC). Nessuna eccezione. | Pure (`spec_pure`): non modifica nulla. |
| `hashCode()` | — | `Objects.hash` degli stessi campi di `equals`. Nessuna eccezione. | Pure (`spec_pure`): non modifica nulla. |
| `toString()` | — | Testo non null che inizia con `RecensioneBean{` e finisce con `}`. Nessuna eccezione. | Pure (`pure`): non modifica nulla. |

### `OrdineBean` (ordine)

| Metodo | Precondizione | Postcondizione | Invariante |
|---|---|---|---|
| `OrdineBean()` (costruttore) | — | ID 0, prezzo totale 0, IVA 0, data di inoltro e indirizzo vuoti; la lista dei prodotti resta null, perché il costruttore non la crea. | — |
| `setIdOrdine`, `setPrezzoTot`, `setPercentualeIva`, `setDataInoltro`, `setIndirizzoConsegna`, `setProdotti` | — | Il campo diventa il valore ricevuto; cambia solo quel campo. Nessuna eccezione. | — |
| `getIdOrdine`, `getPrezzoTot`, `getPercentualeIva`, `getDataInoltro`, `getIndirizzoConsegna`, `getProdotti` | — | Restituiscono il campo. Nessuna eccezione. | Pure (`spec_pure`): non modificano nulla. |

### `UserBean` (utente)

| Metodo | Precondizione | Postcondizione | Invariante |
|---|---|---|---|
| `UserBean()` (costruttore) | — | ID 0, nessun carrello (ID −1), non amministratore; nome, cognome, username, email, password, telefono e indirizzo vuoti; data di nascita all'istante 0 (1° gennaio 1970). | — |
| `setID`, `setCartID`, `setNome`, `setCognome`, `setUserName`, `setDataNascita`, `setEmail`, `setIndirizzoBase`, `setPhoneNumber`, `setPermessiAdmin`, `setPassword` | — | Il campo diventa il valore ricevuto; cambia solo quel campo. Nessuna eccezione. | — |
| `getID`, `getCartID`, `getNome`, `getCognome`, `getUserName`, `getDataNascita`, `getEmail`, `getIndirizzoBase`, `getPhoneNumber`, `getPermessiAdmin`, `getPassword` | — | Restituiscono il campo. Nessuna eccezione. | Pure (`spec_pure`): non modificano nulla. |

## ESC Results

ESC dimostra **90 metodi su 101**: per questi il contratto vale per ogni input possibile. `OrdineBean` è
dimostrata per intero. Degli altri 11, dieci restano con obblighi aperti e uno (`toString` di
`ProductBean`) non si conclude entro il limite del prover. Nessuno indica un errore nel codice: dipendono
da come OpenJML descrive le librerie Java che i metodi usano.

| Problema trovato | Soluzione adottata |
|---|---|
| Il ciclo di `indicePerId` non si dimostrava: il modello di `ArrayList` di OpenJML non garantisce che `size()` sia ≥ 0. | Dichiarato `products.size() ≥ 0` nell'invariante di `CartBean`. |
| Con l'invariante "nessun elemento null nella lista", 5 metodi di `CartBean` non si dimostravano più. | La condizione è rimasta una precondizione dei metodi che la usano. |
| `deleteProduct` e `rimuoviSingolaQuantitàOrdinata`: per il modello di OpenJML `List.remove` può lanciare `UnsupportedOperationException`, anche su un `ArrayList`. | Nessuna modifica: è un limite del modello. RAC controlla i due metodi durante i test. |
| `indicePerId`: con `--nullable-by-default` il modello di `List.get` può restituire `null`; senza l'opzione il metodo è dimostrato. | Opzione mantenuta, perché senza RAC segnalerebbe ogni `null` che il codice usa di proposito. RAC controlla il metodo durante i test. |
| Costruttori di `RecensioneBean` e `UserBean`, `isEmpty` di `RecensioneBean`: per il modello, creare una `java.util.Date` può modificare qualunque oggetto, quindi il prover perde ciò che sapeva sugli altri campi. | Nessuna modifica: è un limite del modello. RAC controlla i tre metodi durante i test. |
| `hashCode` dei due bean: `Objects.hash` non è modellato. | Nessuna modifica per ESC. RAC controlla, a ogni `equals` eseguito dai test, che oggetti uguali abbiano lo stesso `hashCode`. |
| `toString` dei due bean e `StartoJSON`: la concatenazione di stringhe usa `Object.toString`, il cui modello non esclude eccezioni; per `toString` di `ProductBean` il prover non si conclude. | Nessuna modifica: è un limite del modello. Nessun test esegue questi tre metodi, quindi neanche RAC li controlla. |

## RAC Results

Con i controlli JML attivi sui bean, **tutti i 387 test passano**: i 383 della suite e i 4 di
`verifica.RacTest`. Ogni test che crea o modifica un bean ne controlla i contratti; RAC però verifica solo
i casi che i test eseguono, e nei test dei DAO i bean contengono dati simulati da Mockito.

| Problema trovato | Soluzione adottata |
|---|---|
| Superare i test non bastava a dimostrare che i controlli fossero attivi: lo stesso risultato si avrebbe senza nessun controllo. | Aggiunto `verifica.RacTest`, che si aspetta le violazioni: precondizioni violate da `setProducts(null)` e da uno sconto di 101, invariante violato da uno sconto di 150 scritto con la riflessione. |
| Errore su `\old` con prodotto assente: la specifica leggeva la quantità di un prodotto che non c'era. | La quantità precedente si legge solo se il prodotto esiste. |
| L'invariante dello sconto era incompatibile con `prodottoDalForm` di `AdminControl`, che creava il prodotto con sconto 101 prima di scartarlo. | `prodottoDalForm` controlla i valori prima di creare il prodotto. |
| 5 avvisi di compilazione: le specifiche usano `ArrayList.toArray` e `Object.hashCode`, che la libreria di OpenJML non dichiara puri. | Nessuna modifica: sono avvisi, non errori; la compilazione termina e i test passano. |

## Verification Success

- **Dimostrati per ogni input (90)**: costruttori di `CartBean`, `ProductBean` e `OrdineBean`; aggiunta,
  ricerca e incremento del carrello (la ricerca assume il contratto di `indicePerId`); stato vuoto di
  `ProductBean`; `equals` dei due bean; 80 getter e setter, compresi quelli che preservano gli invarianti.
- **Controllati solo a runtime (8)**: rimozioni dal carrello, `indicePerId`, `hashCode` dei due bean,
  costruttore e `isEmpty` di `RecensioneBean`, costruttore di `UserBean`.
- **Non verificati (3)**: `toString` dei due bean e `StartoJSON`, che ESC non dimostra e nessun test esegue.
- **Esclusi**: controller, presentazione e DAO, come suggerisce lo step 7.1.

## Lessons Learned

**Non ogni invariante aiuta.** Sembrava naturale dire, come invariante di `CartBean`, che nel carrello non
ci sono mai elementi null. Però ESC doveva dimostrarlo dopo ogni operazione sulla lista, e non ci riusciva:
cinque metodi che prima erano dimostrati non lo erano più. La stessa condizione, scritta come precondizione
dei soli metodi che ne hanno bisogno, dice la stessa cosa a chi legge e non blocca il prover.

**Un invariante vincola anche chi usa la classe.** Quando `ProductBean` ha ricevuto l'invariante "sconto da
0 a 100", `prodottoDalForm` di `AdminControl` non poteva più creare un prodotto con lo sconto ricevuto dal
form e scartarlo solo dopo il controllo. Abbiamo dovuto invertire l'ordine: prima si controllano i valori,
poi si crea il prodotto. Un contratto, insomma, non riguarda solo la classe in cui è scritto.

**Specificare tutto non conviene.** All'inizio avevamo scritto contratti anche per servlet, filtro e DAO.
Questi dipendono dalla Servlet API e da JDBC, che ESC non sa modellare, e per far funzionare RAC avevamo
dovuto dividere in due i metodi dei DAO. Seguendo lo step 7.1, abbiamo tenuto le specifiche sui bean,
dove ESC dimostra quasi tutto, e lasciato il resto ai test di unità.

**Scrivere i contratti fa leggere il codice con attenzione.** Annotando ogni metodo dei bean sono emersi
dettagli che i test non mostravano: il costruttore di `OrdineBean` lascia la lista dei prodotti a null, e
il `toString` di `ProductBean` scrive ancora `MyClass{`. Non sono errori gravi, ma ora sono documentati.

**RAC trasforma i test in controlli dei contratti, ma vale quanto i test.** Con RAC ogni test, anche quello
di una servlet, controlla tutti i contratti dei bean che attraversa, non solo le sue asserzioni. In
compenso RAC non vede i metodi che nessun test esegue, come i `toString`: per quelli serve ESC o un nuovo
test.
