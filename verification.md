# Lab 5 · Verifica JML di BeautyBlind

## Verification Setup

OpenJML 21.0.29 per Windows, con JDK 21 e prover Z3 5.1.0 inclusi.
[`scripts/Invoke-OpenJml.ps1`](scripts/Invoke-OpenJml.ps1) compila con Maven e lancia:

- **ESC** (`--esc --timeout=10`) su tutti i 101 metodi dei 5 bean;
- **RAC** (`--rac`) sui 5 bean, usa i test di unità con il profilo Maven `openjml-rac`.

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

**Componenti verificati**: i 5 bean.
**Componenti Esclusi**: servlet e `AuthFilter` (controller,
delegano ad altre classi), `Html` (presentazione, formatta l'output) e DAO (integrazione con un servizio
esterno, il database).

## Specifications Added

Annotazioni JML nei bean, spiegate in dettaglio in [design.md §7.2](docs/design.md#72-bean). I costruttori
creano l'oggetto vuoto; getter e setter non hanno precondizioni, salvo quelle indicate. Getter, ricerche,
`isEmpty`, `equals`, `hashCode` e `toString` non modificano nulla; tutti i metodi, esclusi costruttori e `isEmpty`, sono
`normal_behavior` (niente eccezioni).

### `CartBean`

Invariante: lista dei prodotti non null, dimensione ≥ 0.

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| `addProduct(p)` | `p` non null; meno di `Integer.MAX_VALUE` prodotti presenti | `p` in fondo, gli altri invariati |
| `setProducts(l)` | `l` non null | la lista diventa `l` |
| `indicePerId`, `contiene`, `getQuantitàOrdinata` | nessun null nel carrello; `p` non null | posizione, presenza o quantità; −1 se manca |
| `incrementaQuantitàOrdinata(p)` | come sopra; quantità < `Integer.MAX_VALUE` | quantità +1 |
| `rimuoviSingolaQuantitàOrdinata(p)`, `deleteProduct(p)` | come sopra | quantità −1 o prodotto tolto (sempre con `deleteProduct`); gli altri in ordine |

Con un ID assente nessun metodo modifica il carrello.

### `ProductBean`

Invarianti: sconto da 0 a 100; giacenza e quantità ordinata ≥ 0.

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| setter di sconto, giacenza, quantità | valore ammesso dall'invariante | il campo vale quel valore |
| `isEmpty()` | testi non null | vero solo per il prodotto vuoto |
| `equals`, `hashCode` | — | stessi 10 campi; uguali ⇒ stesso `hashCode` (solo RAC) |
| `toString`, `StartoJSON` | per `StartoJSON`: data non null | testo non null |

### `RecensioneBean`

Invarianti: data non null; voto −1 (recensione vuota) oppure da 1 a 5.

| Metodo | Precondizione | Postcondizione |
|---|---|---|
| `setDataInserimento(d)`, `setVotazione(v)` | valore ammesso dall'invariante | il campo vale quel valore |
| `isEmpty()` | — | vero solo per la recensione vuota |
| `equals`, `hashCode`, `toString` | — | come in `ProductBean`, sui 6 campi |

`OrdineBean` e `UserBean` hanno solo costruttore (oggetto vuoto, ID 0), getter e setter.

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
