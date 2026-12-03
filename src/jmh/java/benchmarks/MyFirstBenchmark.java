package benchmarks;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Lab 6, passo 2.2: il primo benchmark del tutorial, con la stessa configurazione.
 * Confronta la creazione di una lista con un elemento con ArrayList e con LinkedList.
 *
 * Unica differenza dal tutorial: i metodi restituiscono la lista. Un risultato mai usato può essere eliminato
 * dal JIT (dead code elimination) e il benchmark misurerebbe un metodo vuoto; JMH consuma il valore restituito
 * con un Blackhole, quindi il lavoro viene sempre fatto.
 */
@Warmup(iterations = 3, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@State(Scope.Benchmark)
public class MyFirstBenchmark {

    @Benchmark
    public List<String> testArrayListAdd() {
        List<String> list = new ArrayList<>();
        list.add("test");
        return list;
    }

    @Benchmark
    public List<String> testLinkedListAdd() {
        List<String> list = new LinkedList<>();
        list.add("test");
        return list;
    }
}
