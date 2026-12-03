package benchmarks;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.DynamicHalt;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * Lab 6, passo 4.2: l'esempio di AMBER del tutorial. Non c'è @Warmup: con @DynamicHalt il warm-up non ha un
 * numero fisso di iterazioni, lo ferma il modello (qui oscnn) quando giudica stabili le ultime 100 misure.
 * Richiede il servizio jpt_service in esecuzione su localhost:5001 (vedi benchmarking.md).
 *
 * Va eseguito con iterazioni da 100 ms: java -jar target/jmh/benchmarks.jar AMBERWarmupBenchmark -w 100ms -r 100ms.
 * Il sorgente di AMBER le imposta da solo, ma il jar precompilato (libs/) no: senza le opzioni ogni iterazione
 * di warm-up dura i 10 s predefiniti di JMH e la prima decisione del modello, dopo 100 iterazioni, arriva dopo
 * più di 16 minuti per fork.
 *
 * La lista è ricreata a ogni iterazione, come nel tutorial. In più viene svuotata a ogni chiamata: un'iterazione
 * esegue il metodo milioni di volte e, aggiungendo 50 elementi per chiamata, la lista crescerebbe fino a
 * esaurire la memoria; ogni chiamata misurerebbe inoltre una lista più grande della precedente.
 */
@Measurement(iterations = 10, time = 3, timeUnit = TimeUnit.SECONDS)
@Fork(3)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
@DynamicHalt(model = "oscnn")
public class AMBERWarmupBenchmark {

    private List<String> list;

    @Setup(Level.Iteration)
    public void setup() {
        list = new ArrayList<>();
    }

    @Benchmark
    public List<String> testWithAMBERWarmup() {
        list.clear();
        for (int i = 0; i < 50; i++) {
            list.add("element" + i);
        }
        return list;
    }
}
