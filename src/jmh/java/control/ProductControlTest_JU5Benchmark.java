package control;

import static org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.concurrent.TimeUnit;

import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Generato da JU2JMH in modalità runner (--ju-runner-benchmark) da ProductControlTest e rivisto a mano (passi 3.4 e
 * 5.2 del Lab 6). Ogni benchmark esegue un test JUnit 5 con il Launcher di JUnit, quindi misura il test intero:
 * ricerca del metodo, creazione dell'istanza, @BeforeEach con i mock di Mockito, chiamata della servlet, asserzioni.
 *
 * Scelta: è l'unica classe di test con tutti i casi sopra 1 ms (step 3.2), mentre CartBeanTest_JU5Benchmark misura
 * operazioni da pochi ns. Il confronto tra i due è in benchmarking.md.
 *
 * Comando, dalla cartella di junit-to-jmh, dopo ./mvnw test-compile dependency:build-classpath nel progetto
 * (P = cartella del progetto, CP = classpath delle dipendenze):
 *   ./gradlew :converter:run --args="P/src/test/java P/target/test-classes;P/target/classes;CP P/src/jmh/java
 *       control.ProductControlTest --ju-runner-benchmark"
 * A differenza di CartBeanTest servono anche le dipendenze (Mockito, API delle servlet) per caricare la classe.
 *
 * Modifiche al codice generato:
 * - JU2JMH converte solo i 2 @Test (71 e 71d); i 9 @ParameterizedTest della classe non sono convertiti;
 * - warm-up, misura, fork, modalità e unità di tempo, come in CartBeanTest_JU5Benchmark (senza, JMH userebbe
 *   5 fork da 5 + 5 iterazioni di 10 secondi);
 * - verificaTest: il Launcher non segnala i test falliti o non trovati, quindi prima delle misure ogni test viene
 *   eseguito una volta e il benchmark si ferma se non passa. Ha già trovato un errore: senza Mockito e le API delle
 *   servlet nel jar (profilo jmh del pom.xml) JUnit non caricava la classe e trovava 0 test;
 * - System.out scartato durante le misure: ProductControl stampa righe di debug a ogni richiesta, che finirebbero
 *   sulla console di JMH e nel tempo misurato.
 */
@Warmup(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
public class ProductControlTest_JU5Benchmark {

    private static final String CLASSE_DI_TEST = "control.ProductControlTest";
    private static final String[] TEST = {
            "modificaRecensione_recensioneDellUtente_modificataERispostaPositiva",
            "read_prodottoEsistente_attributiEForward"
    };

    private final Launcher launcher = LauncherFactory.create();

    private PrintStream outOriginale;

    @Setup(Level.Trial)
    public void verificaTest() {
        outOriginale = System.out;
        System.setOut(new PrintStream(OutputStream.nullOutputStream()));
        for (String metodo : TEST) {
            SummaryGeneratingListener riepilogo = new SummaryGeneratingListener();
            launcher.execute(richiesta(CLASSE_DI_TEST, metodo), riepilogo);
            TestExecutionSummary esito = riepilogo.getSummary();
            if (esito.getTestsSucceededCount() != 1) {
                throw new IllegalStateException(CLASSE_DI_TEST + "#" + metodo + " non è passato: trovati "
                        + esito.getTestsFoundCount() + ", falliti " + esito.getTestsFailedCount());
            }
        }
    }

    @TearDown(Level.Trial)
    public void ripristinaOutput() {
        System.setOut(outOriginale);
    }

    private static LauncherDiscoveryRequest richiesta(String className, String methodName) {
        return LauncherDiscoveryRequestBuilder.request().selectors(selectMethod(className, methodName)).build();
    }

    private void runBenchmark(String className, String methodName) {
        this.launcher.execute(richiesta(className, methodName));
    }

    @Benchmark
    public void benchmark_modificaRecensione_recensioneDellUtente_modificataERispostaPositiva() {
        this.runBenchmark(CLASSE_DI_TEST, "modificaRecensione_recensioneDellUtente_modificataERispostaPositiva");
    }

    @Benchmark
    public void benchmark_read_prodottoEsistente_attributiEForward() {
        this.runBenchmark(CLASSE_DI_TEST, "read_prodottoEsistente_attributiEForward");
    }
}
