# Microbenchmark con JMH (Lab 6)

## 1. Setup

Benchmark in `src/jmh/java`, compilati dal profilo Maven `jmh`: il progetto è un war, il profilo passa a jar e
lavora in `target/jmh`. JMH è AMBER (JMH 1.37 esteso), da installare una volta: [libs/README.md](libs/README.md).

```powershell
./mvnw -Pjmh clean package -DskipTests
java -jar target/jmh/benchmarks.jar HtmlEscapeBenchmark
```

Output e JSON di ogni esecuzione sono in [risultati-jmh/](risultati-jmh/).

## 2. Metodi misurati e perché

- `Html.escape`: gira su ogni testo delle JSP (nomi, descrizioni, dati utente, recensioni). Testi: nome (38
  caratteri), descrizione (410), recensione con 9 caratteri speciali.
- `CartBean`: ogni azione sul carrello dell'ospite cerca il prodotto per ID scorrendo la lista. Carrelli da 1,
  10 e 50 prodotti, prodotto cercato in fondo.
- test di `CartBeanTest` e `ProductControlTest` convertiti con JU2JMH (sezione 5).

Esclusi i DAO: il loro tempo è quello del database.

## 3. Warm-up e misura

5 iterazioni di warm-up e 5 di misura da 1 s, 2 fork, tempo medio in ns. Nei log i tempi di `escape` e
`CartBean` sono stabili dalla prima iterazione di warm-up, quindi 5 s bastano. Ogni benchmark restituisce il
risultato (niente dead code elimination), legge l'input da un campo dello stato (niente constant folding) e
lascia lo stato com'era. Si confrontano solo numeri della stessa esecuzione: tra due esecuzioni i valori
assoluti cambiano fino a 2,8 volte (condizioni in [risultati-jmh/](risultati-jmh/README.md)).

## 4. Risultati e miglioramenti

| Benchmark (run 04) | Prima | Dopo |
|---|---|---|
| `escape` nome | 64,6 ± 2,3 ns | 27,4 ± 2,7 ns |
| `escape` descrizione | 624 ± 30 ns | 72,9 ± 5,2 ns |
| `escape` recensione | 1000 ± 62 ns | 970 ± 52 ns |

**Collo di bottiglia: `CartBean.addProduct`.** Stampava una riga su `System.out`, sincronizzato: anche verso
uno stream che scarta tutto costava ~90 ns, contro 8,5 dello stesso lavoro senza stampa (run 02). Tolta la
stampa, i due costano uguale (run 04 e 07).

**`Html.escape`.** Copiava sempre il testo e lo ricostruiva carattere per carattere, anche senza nulla da
sostituire. Una prima alternativa con `charAt` era più lenta del 25% sulla recensione (run 02) ed è stata
scartata. Quella adottata cerca il primo carattere speciale con `indexOf`, vettorizzato dalla JVM: se non c'è restituisce il testo, altrimenti copia in blocco la parte prima
e sostituisce da lì. L'uscita è identica su un milione di testi casuali e un caso nuovo di `HtmlTest`.

La ricerca per ID cresce di ~0,8 ns per prodotto (41 ns con 50): non serve cambiarla.

## 5. JU2JMH

Con JUnit 5 funziona solo la modalità in cui ogni test è eseguito da JUnit, che non converte i
`@ParameterizedTest`. A ogni classe generata abbiamo aggiunto warm-up, misura e fork e una verifica che i test
passino prima di misurare: senza Mockito e le API delle servlet nel jar, JUnit trovava 0 test.

- `CartBeanTest`, 4 test su 10: operazioni da pochi ns, test da circa 1 ms, si misura quasi solo JUnit.
- `ProductControlTest`, i suoi 2 `@Test`: tutti i suoi casi superano 1 ms (step 3.2). Nella run 08 costa
  2,4-2,5 ms (± 12%) contro 0,9-1,2 ms (± 30-40%) di `CartBeanTest`: la differenza è soprattutto Mockito.

JU2JMH conviene con test pesanti; i metodi critici vanno misurati a mano. `CartBeanTest` resta utile per
AMBER: il suo tempo cala ancora durante la misura.

## 6. AMBER

Correzioni necessarie: il generatore deve usare il jmh-core di AMBER, altrimenti la lista dei benchmark è
illeggibile (`pom.xml`). Il jar precompilato, diversamente dal sorgente, non imposta le iterazioni da 100 ms:
servono `-w 100ms -r 100ms`. Infine il servizio va in crash all'avvio, registra FCN anche come OSCNN e Rocket
e manda OSCNN su GPU in float64: [scripts/jpt_service_avvio.py](scripts/jpt_service_avvio.py).

`AMBERWarmupBenchmark` (oscnn): warm-up fermato in tutti i 3 fork dopo 100-101 iterazioni, 38 s in tutto.
Strategie a confronto, nella stessa sessione a batteria (run 06):

| Warm-up | `escape` descrizione | JU2JMH `addProduct` | Iterazioni di warm-up | Durata |
|---|---|---|---|---|
| fisso | 202 ± 11 ns | 3806 ± 650 µs | 5 | 47 s |
| oscnn | 213 ± 16 ns | 3889 ± 411 µs | 100 / 104-166 | 66 s |
| fcn | 206 ± 4 ns | 3264 ± 375 µs | 100 / 130-201 | 85 s |
| rocket | 206 ± 5 ns | 3206 ± 135 µs | 100 / 162-169 | 68 s |

Su `escape`, già stabile, tutte le strategie concordano e AMBER si ferma al minimo (100 iterazioni): costa più
del nostro warm-up fisso, ma molto meno dei 50 s per fork predefiniti di JMH. Sul benchmark JU2JMH, che non si
stabilizza, AMBER allunga il warm-up a 10-20 s; fcn e rocket danno tempi più bassi e più precisi del warm-up
fisso, oscnn si ferma prima, ma il tempo scende ancora all'arresto.

## 7. CI e limiti

`.github/workflows/benchmarks.yml` gira ogni settimana o a mano ([CICD.md](CICD.md)): sui runner condivisi
serve solo a notare regressioni grandi. Misure da un solo portatile: valgono per confronti relativi.
