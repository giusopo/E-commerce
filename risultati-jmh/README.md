# Risultati JMH (Lab 6)

Output di JMH (`.txt`) e risultati in JSON (`.json`) delle esecuzioni citate in [benchmarking.md](../benchmarking.md),
tutte sullo stesso portatile (AMD Ryzen 7 4700U, 8 core, Temurin 21). I valori assoluti di esecuzioni diverse non
sono confrontabili: cambiano le condizioni della macchina, indicate qui sotto.

| File | Contenuto | Condizioni |
|---|---|---|
| `01-my-first-benchmark` | `MyFirstBenchmark` del tutorial (passi 2.2-2.4) | alimentazione non registrata |
| `02-progetto-prima` | benchmark del progetto prima delle modifiche; `escapeCandidato` è la prima alternativa a `Html.escape` (ricerca con `charAt`), poi scartata | build Docker in parallelo |
| `03-escape-candidati` | `Html.escape` originale, prima alternativa e seconda (`escapeCandidato2`, ricerca con `indexOf`), poi adottata | build Docker in parallelo |
| `04-progetto-dopo` | benchmark del progetto dopo le modifiche; `escapeOriginale` è la versione precedente di `Html.escape` | macchina scarica; alimentazione non registrata, tempi ~2,8 volte più bassi che a batteria |
| `05-amber-esempio` | `AMBERWarmupBenchmark` con `@DynamicHalt(model = "oscnn")`, `-w 100ms -r 100ms` | batteria |
| `06-strategia-*` | warm-up fisso e AMBER (`oscnn`, `fcn`, `rocket`) sugli stessi due benchmark; durate e carica in `06-durate.txt` | batteria |
