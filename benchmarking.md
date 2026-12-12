# Microbenchmark con JMH (Lab 6)

## 1. Setup

Benchmark in `src/jmh/java`, compilati dal profilo Maven `jmh`: il progetto è un war, il profilo passa a jar e
lavora in `target/jmh`. Come `jmh-core` si usa AMBER: non è su Maven Central, quindi `libs/jmh-core-1.37-all.jar`
va installato nel repository Maven locale come `jmh-core:1.37-extended`. Output e JSON di ogni esecuzione sono
in [risultati-jmh/](risultati-jmh/).

## 2. Metodi misurati

I componenti più sollecitati tra quelli che non dipendono dal database: sono chiamati di continuo durante la
navigazione e il loro costo cresce con i testi da mostrare, i prodotti nel carrello e le recensioni.

- `Html.escape`: lavora su ogni testo mostrato nelle pagine, e ne abbiamo molti (nomi, descrizioni, recensioni);
- `CartBean`: ogni azione sul carrello cerca i prodotti per ID in una lista;
- `ProductControl.doGet`: la scheda prodotto, con 0, 10 e 50 recensioni, senza database né JSP;
- test di `CartBeanTest` e `ProductControlTest` convertiti con JU2JMH.

Esclusi i DAO: il loro tempo dipende dal database, non dal codice Java.

## 3. Warm-up e misura

5 iterazioni di warm-up e 5 di misura da 1 s, 2 fork, tempo medio per operazione. Nei log i tempi di `escape` e
`CartBean` sono stabili già con 5 s di warm-up. Ogni benchmark restituisce il
risultato (niente dead code elimination), legge l'input da un campo dello stato (niente constant folding) e
lascia lo stato com'era. Si confrontano i numeri di una stessa esecuzione di JMH.

## 4. Risultati e miglioramenti

| Benchmark (run 04) | Prima | Dopo |
|---|---|---|
| `escape` nome | 64,6 ± 2,3 ns | 27,4 ± 2,7 ns |
| `escape` descrizione | 624 ± 30 ns | 72,9 ± 5,2 ns |

**`CartBean.addProduct`.** Stampava una riga su `System.out` a ogni chiamata: ~90 ns contro
8,5 senza stampa (run 02). Stampa tolta.

**`Html.escape`.** Ricopiava sempre il testo, anche senza nulla da sostituire: ora cerca il primo carattere
speciale con `indexOf` e, se non c'è, restituisce il testo così com'è. Sulla recensione, che ha un carattere
speciale già in seconda posizione, non c'è guadagno: nelle run 07 e 12 la nuova versione è più lenta del 6-12%.

**`ProductControl.doGet`.** Le stampe di debug della scheda prodotto includevano l'intero
elenco delle recensioni, quindi il costo cresceva con il loro numero. Senza stampe (run 11 e 12, stessa sessione):

| Recensioni | Prima | Dopo |
|---|---|---|
| 0 | 268 ± 11 ns | 41 ± 1 ns |
| 10 | 2378 ± 128 ns | 40 ± 3 ns |
| 50 | 10324 ± 229 ns | 39 ± 4 ns |

Il benchmark JU2JMH dello stesso test non si nota la differenza siccome si perde più per JUnit e mockito.

## 5. JU2JMH

A ogni classe generata abbiamo aggiunto warm-up, misura, fork e una verifica dei test prima di
misurare: senza Mockito e le API delle servlet nel jar, JUnit trovava 0 test.

- `CartBeanTest`, 4 test su 10: operazioni da pochi ns in test da circa 1 ms, si misura quasi solo JUnit.
- `ProductControlTest`, i suoi 2 `@Test`: tutti i suoi casi superano 1 ms. Nella run 08 costa
  2,4-2,5 ms contro 0,9-1,2 ms di `CartBeanTest`, soprattutto per Mockito.

## 6. AMBER

Il generatore usa il jmh-core di AMBER, altrimenti l'elenco dei benchmark è illeggibile.

**Con AMBER non c'è fase di misura.** Quando il modello ferma il warm-up, JMH non misura quindi lo Score è calcolato sulle ultime 100 iterazioni di warm-up di ogni fork (`Cnt` = 100 × fork). Se il modello si
ferma mentre i tempi scendono ancora, la discesa entra nel risultato; l'intervallo di confidenza, calcolato su 200
iterazioni da 100 ms invece che su 10 da 1 s.

### Confronto tra strategie (run 10)

Stessa sessione, 2 fork per benchmark; AMBER con iterazioni da 100 ms (`-w 100ms -r 100ms`).

| Benchmark | fisso | oscnn | fcn | rocket |
|---|---|---|---|---|
| `escape` descrizione | 51,6 ± 1,4 ns | 52,9 ± 0,6 ns | 52,1 ± 0,5 ns | 51,5 ± 0,5 ns |
| `contiene`, 50 prodotti | 25,4 ± 0,4 ns | 25,7 ± 0,2 ns | 25,3 ± 0,2 ns | 25,4 ± 0,2 ns |
| JU2JMH `addProduct` | 368 ± 69 µs | 302 ± 6 µs | 461 ± 59 µs | 299 ± 4 µs |
| Durata totale | 87 s | 128 s | 120 s | 128 s |

Sui benchmark già stabili, `escape` e `contiene`, le quattro strategie danno lo stesso risultato (entro il 3%).
AMBER si ferma sempre dopo 100 iterazioni, il minimo: non migliora la misura e richiede più tempo.

Su `addProduct` con il warm-up fisso il tempo scende senza stabilizzarsi; oscnn e rocket portano il warm-up fino
a 180-213 iterazioni e si fermano quando i tempi sono stabili (circa 300 µs).

fcn invece si ferma troppo presto: nel fork 2 di `addProduct` dopo 120 iterazioni, con un risultato
(461 µs) circa il 50% più alto.

Con JU2JMH `read` il tempo continua a scendere con tutte le strategie: nessun valore è affidabile.

In sintesi, il warm-up fisso di 5 s basta per `escape` e `CartBean`; per i benchmark di JU2JMH AMBER allunga il
warm-up quando serve. Con AMBER va sempre controllato se i tempi scendono ancora nelle ultime 100 iterazioni,
perché sono quelle che formano il risultato.

## 7. CI e limiti

[`benchmarks.yml`](.github/workflows/benchmarks.yml) gira ogni domenica alle 00:00 UTC (`HtmlEscape` e
`CartBean`, con oscnn) o a mano, scegliendo benchmark (espressione regolare) e modello di AMBER (`oscnn`,
`fcn`, `rocket`, oppure `none` per il warm-up fisso). Risultati nella pagina della run e nell'artefatto
`benchmark-results`.

**jpt_service**: il servizio con i modelli è costruito dal repository di AMBER, a un commit fissato, e avviato
in Docker. Se si sceglie `none`, il passo viene saltato. Il workflow aspetta fino a 15 minuti che i modelli
siano caricati (in locale circa 75 s, sul runner 5-6 minuti); se il container termina, si ferma subito e
riporta log e codice di uscita. L'avvio originale non funziona: [`scripts/jpt_service_avvio.py`](scripts/jpt_service_avvio.py)
lo sostituisce, senza modificare AMBER, con tre correzioni:

1. importa torch prima di TensorFlow: nell'ordine originale il processo termina all'avvio
   (`random_device could not be read`);
2. registra ogni modello sotto il proprio endpoint: AMBER registra FCN anche come OSCNN e Rocket, quindi
   `/predict/oscnn` e `/predict/rocket` risponderebbero con FCN;
3. fa girare OSCNN sulla CPU con dati float32, il tipo dei pesi: altrimenti usa `cuda:0` e riceve float64.

**Limiti**: sui runner condivisi i tempi variano tra una run e l'altra, quindi il workflow serve solo a notare
regressioni grandi; i confronti fini si fanno in locale. Misure da un solo portatile: valgono per confronti
relativi.
