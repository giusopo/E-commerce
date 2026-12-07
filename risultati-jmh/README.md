# Risultati JMH (Lab 6)

Output di JMH (`.txt`) e risultati in JSON (`.json`) delle esecuzioni citate in [benchmarking.md](../benchmarking.md),
con Temurin 21. Le run 01-06 sono su un portatile AMD Ryzen 7 4700U (8 core), dalla 07 su un Intel Core i7-1255U
(10 core, 12 thread). I valori assoluti di esecuzioni diverse non sono confrontabili: cambiano la macchina e le
sue condizioni, indicate qui sotto.

| File | Contenuto | Condizioni |
|---|---|---|
| `01-my-first-benchmark` | `MyFirstBenchmark` del tutorial (passi 2.2-2.4) | alimentazione non registrata |
| `02-progetto-prima` | benchmark del progetto prima delle modifiche; `escapeCandidato` è la prima alternativa a `Html.escape` (ricerca con `charAt`), poi scartata | build Docker in parallelo |
| `03-escape-candidati` | `Html.escape` originale, prima alternativa e seconda (`escapeCandidato2`, ricerca con `indexOf`), poi adottata | build Docker in parallelo |
| `04-progetto-dopo` | benchmark del progetto dopo le modifiche; `escapeOriginale` è la versione precedente di `Html.escape` | macchina scarica; alimentazione non registrata, tempi ~2,8 volte più bassi che a batteria |
| `05-amber-esempio` | `AMBERWarmupBenchmark` con `@DynamicHalt(model = "oscnn")`, `-w 100ms -r 100ms` | batteria |
| `06-strategia-*` | warm-up fisso e AMBER (`oscnn`, `fcn`, `rocket`) sugli stessi due benchmark; durate e carica in `06-durate.txt` | batteria |
| `07-riferimento` | misura di riferimento per i confronti successivi: benchmark del progetto e di JU2JMH, warm-up fisso; Intel i7-1255U, Temurin 21.0.13.1+2 (5 dicembre 2026) | alimentatore, nessun altro programma pesante |
| `08-ju2jmh-confronto` | i due benchmark di JU2JMH (`CartBeanTest` e `ProductControlTest`) nella stessa esecuzione; `CartBeanTest` risulta più lento che nella 07 (0,9-1,2 ms contro 0,5-0,6), con il jar che ora include Mockito e Tomcat: causa non verificata | alimentatore |
| `09-amber-esempio` | `AMBERWarmupBenchmark` del tutorial con oscnn, `-w 100ms -r 100ms`, come la 05 | alimentatore |
| `10-strategia-*` | warm-up fisso e AMBER (`oscnn`, `fcn`, `rocket`) su `escape` (descrizione), `contiene` (50 prodotti) e i due benchmark di JU2JMH, con `scripts/Invoke-JmhStrategie.ps1`; durate e alimentazione in `10-strategia-durate.txt` | alimentatore |
| `11-productcontrol-prima` | `ProductControlBenchmark` (0, 10, 50 recensioni), `escape` e `escapeOriginale` sulla recensione, JU2JMH `read`: codice con le stampe di debug in `ProductControl.doGet` | alimentatore |
| `12-productcontrol-dopo` | come la 11, dopo aver tolto le stampe di debug da `ProductControl.doGet`, nella stessa sessione | alimentatore |
