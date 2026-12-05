package Model.Bean;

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
 * Generato da JU2JMH in modalità runner (--ju-runner-benchmark) da CartBeanTest e rivisto a mano (passo 3.4 del
 * Lab 6). Ogni benchmark esegue un test JUnit 5 con il Launcher di JUnit, quindi misura il test intero: ricerca
 * del metodo, creazione dell'istanza, @BeforeEach, corpo con le asserzioni e notifica del risultato.
 *
 * Comando, dalla cartella di junit-to-jmh, dopo ./mvnw test-compile nel progetto (P = cartella del progetto):
 *   ./gradlew :converter:run --args="P/src/test/java P/target/test-classes;P/target/classes P/src/jmh/java
 *       Model.Bean.CartBeanTest --ju-runner-benchmark"
 *
 * Modifiche al codice generato:
 * - restano 4 dei 10 test generati: aggiunta, rimozione, incremento e decremento, cioè le operazioni del
 *   carrello. JU2JMH in modalità runner ignora sia la sintassi Classe#metodo sia l'opzione -m e converte tutti i
 *   @Test della classe; i @ParameterizedTest non li converte;
 * - warm-up, misura, fork, modalità e unità di tempo, assenti nel codice generato (JMH userebbe i valori
 *   predefiniti: 5 fork da 5 iterazioni di warm-up e 5 di misura da 10 secondi l'una);
 * - verificaTest: il Launcher non lancia eccezioni se un test fallisce o non viene trovato, quindi il benchmark
 *   misurerebbe in silenzio un test rotto o nessun test. Prima delle misure ogni test viene eseguito una volta
 *   e il benchmark si ferma se non passa;
 * - System.out scartato durante le misure: prima del Lab 6 CartBean.addProduct stampava una riga a ogni chiamata.
 */
@Warmup(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
public class CartBeanTest_JU5Benchmark {

    private static final String CLASSE_DI_TEST = "Model.Bean.CartBeanTest";
    private static final String[] TEST = {
            "addProduct_prodottoNuovo_vieneAggiuntoAllaLista",
            "deleteProduct_stessoIdPrezzoDiverso_prodottoRimosso",
            "incrementa_prodottoIdentico_quantitaDaUnoADue",
            "decrementa_quantitaUno_prodottoRimosso"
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
    public void benchmark_addProduct_prodottoNuovo_vieneAggiuntoAllaLista() {
        this.runBenchmark(CLASSE_DI_TEST, "addProduct_prodottoNuovo_vieneAggiuntoAllaLista");
    }

    @Benchmark
    public void benchmark_deleteProduct_stessoIdPrezzoDiverso_prodottoRimosso() {
        this.runBenchmark(CLASSE_DI_TEST, "deleteProduct_stessoIdPrezzoDiverso_prodottoRimosso");
    }

    @Benchmark
    public void benchmark_incrementa_prodottoIdentico_quantitaDaUnoADue() {
        this.runBenchmark(CLASSE_DI_TEST, "incrementa_prodottoIdentico_quantitaDaUnoADue");
    }

    @Benchmark
    public void benchmark_decrementa_quantitaUno_prodottoRimosso() {
        this.runBenchmark(CLASSE_DI_TEST, "decrementa_quantitaUno_prodottoRimosso");
    }
}
