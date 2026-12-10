# Lab 5 · Verifica JML di BeautyBlind

## Verification Setup

OpenJML 21.0.29 per Windows, con JDK 21 e prover Z3 5.1.0 inclusi.
[`scripts/Invoke-OpenJml.ps1`](scripts/Invoke-OpenJml.ps1) compila con Maven e lancia:

- **ESC** (`--esc --timeout=10`) su tutti i 101 metodi dei 5 bean;
- **RAC** (`--rac`) sui 5 bean, usa i test di unità con il profilo Maven `openjml-rac`.

Opzioni: `-encoding UTF-8` e `--nullable-by-default`, perché il codice usa `null` di proposito. 
In CI la verifica è nel workflow manuale [*OpenJML Verification*](.github/workflows/openjml.yml), che lancia
lo stesso script su `windows-latest` con OpenJML scaricato dalla release ufficiale (SHA-256 controllato).
Fallisce per errori di compilazione JML o test RAC falliti, non per gli obblighi che ESC lascia aperti, che
sono attesi e spiegati in [ESC Results](#esc-results). Nella pagina della run scrive il riepilogo di ESC, i
metodi con obblighi aperti o in timeout e il numero di test RAC; log e report sono nell'artefatto `openjml-results`. Sul runner, più lento,
qualche metodo in più può andare in timeout.

**Componenti verificati**: i 5 bean.Esclusi (Step 7.1: Identify Verifiable Components): servlet e `AuthFilter` (controller,
delegano ad altre classi), `Html` (presentazione, formatta l'output) e DAO (integrazione con un servizio
esterno, il database).

## Specifications Added

In tutti i bean i getter restituiscono il campo; i setter operano senza precondizioni sul proprio campo. Getter, ricerche, `isEmpty`, `equals`, `hashCode` e `toString` sono puri: non modificano nulla. Tutti i metodi tranne i costruttori e `isEmpty` sono `normal_behavior`, quindi
terminano senza eccezioni.

### `CartBean`

Invariante: la lista dei prodotti non è null e ha dimensione ≥ 0.

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| `CartBean()` | — | Carrello vuoto. |
| `addProduct(p)` | `p` non null; meno di `Integer.MAX_VALUE` prodotti. | `p` è in fondo; gli altri restano uguali e in ordine. |
| `setProducts(l)` | `l` non null. | La lista interna diventa `l`. |
| `indicePerId(id)` (privato), `contiene(p)`, `getQuantitàOrdinata(p)` | Nessun elemento null nel carrello; `p` non null. | Posizione del primo prodotto con quell'ID, −1 se manca; `contiene` è vero se c'è; la quantità è −1 se manca. |
| `incrementaQuantitàOrdinata(p)` | Nessun elemento null nel carrello; p non null; quantità < `Integer.MAX_VALUE`. | La quantità del prodotto aumenta di 1, nient'altro cambia. |
| `rimuoviSingolaQuantitàOrdinata(p)`, `deleteProduct(p)` | Nessun elemento null nel carrello; p non null. | Il primo diminuisce la quantità di 1 se è > 1, altrimenti toglie il prodotto; `deleteProduct` lo toglie sempre. Gli altri restano in ordine. |

Se l'ID non c'è, nessun metodo modifica il carrello.

### `ProductBean`

Invarianti: sconto tra 0 e 100; giacenza e quantità ordinata ≥ 0.

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| `ProductBean()` | — | Prodotto vuoto: ID −1, testi vuoti, numeri a 0, data null. |
| `setPercentualeSconto(s)` | 0 ≤ `s` ≤ 100. | Lo sconto vale `s`. |
| `setQTA_magazzino(q)`, `setQTA_ordinata(q)` | `q` ≥ 0. | Giacenza o quantità valgono `q`. |
| `isEmpty()` | Campi di testo non null. | Vero se e solo se ID −1, testi vuoti e prezzo, grammatura, giacenza e sconto a 0. |
| `equals(o)`, `hashCode()` | — | Uguali se `o` è della stessa classe con gli stessi 10 campi; `hashCode` usa `Objects.hash` sugli stessi campi. Oggetti uguali hanno lo stesso `hashCode` (solo RAC). |
| `toString()`, `StartoJSON()` | Per `StartoJSON`: data non null. | Testo non null, `MyClass{…}` e `{"ID":…"}`. |

### `RecensioneBean`

Invarianti: data di inserimento non null; voto −1 (recensione vuota) oppure da 1 a 5.

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| `RecensioneBean()` | — | Recensione vuota. |
| `setDataInserimento(d)` | `d` non null. | La data vale `d`. |
| `setVotazione(v)` | `v` = −1 oppure 1 ≤ `v` ≤ 5. | Il voto vale `v`. |
| `isEmpty()` | — | Vero se e solo se ID, voto, prodotto e utente valgono −1, la data è l'istante 0 e il commento è vuoto o null. |
| `equals`, `hashCode`, `toString` | — | Come in `ProductBean`, sui 6 campi della recensione; `toString` inizia con `RecensioneBean{`. |

### `OrdineBean` e `UserBean`

Hanno solo costruttore, getter e setter. Il costruttore crea l'oggetto vuoto: l'ordine ha ID 0 e lista dei
prodotti null; l'utente ha ID 0, carrello −1, testi vuoti e data di nascita all'istante 0.

## ESC Results

ESC dimostra **90 metodi su 101**, compresa tutta `OrdineBean`. Gli altri 11 non indicano errori nel
codice: dipendono da come OpenJML descrive le librerie Java.

| Problema trovato | Soluzione adottata |
|---|---|
| Il ciclo di `indicePerId` non si dimostrava: il modello di `ArrayList` non garantisce `size() ≥ 0`. | `size() ≥ 0` dichiarato nell'invariante di `CartBean`. |
| L'invariante "nessun elemento null nella lista" faceva fallire 5 prove di `CartBean`. | Lasciato come precondizione dei metodi che lo usano. |
| Modelli delle librerie: `List.remove` può lanciare eccezioni (rimozioni dal carrello); `List.get` può restituire `null` con `--nullable-by-default` (`indicePerId`); `Date` (costruttori di `RecensioneBean` e `UserBean`, `isEmpty` di `RecensioneBean`); `Objects.hash` (`hashCode`); `Object.toString` (`toString`, `StartoJSON`). | Nessuna modifica. RAC controlla questi metodi durante i test, tranne `toString` e `StartoJSON`, che nessun test esegue. |

## RAC Results

RAC gira sui test di unità del progetto (JUnit e Mockito), con i bean compilati da OpenJML: **387 test
superati**, cioè i 383 della suite e i 4 di `verifica.RacTest`. Controlla solo i casi che i test eseguono;
nei test dei DAO i dati vengono da Mockito.

| Problema trovato | Soluzione adottata |
|---|---|
| Superare i test non provava che i controlli fossero attivi. | `verifica.RacTest` si aspetta le violazioni: precondizioni (`setProducts(null)`, sconto 101) e invariante (sconto 150 scritto con la riflessione). |
| `\old` leggeva la quantità di un prodotto assente. | La quantità si legge solo se il prodotto esiste. |
| `prodottoDalForm` di `AdminControl` creava un prodotto con sconto 101 prima di scartarlo, violando l'invariante. | Ora controlla i valori prima di creare il prodotto. |

## Verification Success

- **Dimostrati (90)**: creazione, aggiunta, ricerca e incremento del carrello; costruttore, `isEmpty` ed
  `equals` di `ProductBean`; `equals` di `RecensioneBean`; tutta `OrdineBean`; 80 getter e setter.
- **Solo con RAC (8)**: rimozioni dal carrello, `indicePerId`, `hashCode`, costruttori di `RecensioneBean`
  e `UserBean`, `isEmpty` di `RecensioneBean`.
- **Non verificati (3)**: i due `toString` e `StartoJSON`.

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
