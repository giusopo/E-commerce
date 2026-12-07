package benchmarks;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

import Model.Bean.CartBean;
import Model.Bean.ProductBean;

/**
 * Carrello dell'utente non loggato: CartControl chiama questi metodi a ogni aggiunta, incremento, decremento e
 * rimozione. Ogni operazione cerca il prodotto per ID scorrendo la lista (indicePerId), quindi il costo dipende
 * dal numero di prodotti diversi nel carrello: 1, 10 (carrello tipico) e 50 (caso limite).
 *
 * Come fa CartControl, il prodotto passato al carrello è un oggetto nuovo con lo stesso ID, ricaricato dal
 * database, e cercato in ultima posizione (caso peggiore della ricerca). Ogni benchmark lascia il carrello come
 * l'ha trovato, così tutte le chiamate misurano la stessa situazione.
 *
 * aggiungiERimuoviSenzaStampa è il controllo di aggiungiERimuovi: fa lo stesso lavoro sulla lista senza passare da
 * addProduct. Prima del Lab 6 addProduct stampava una riga su System.out e la differenza tra i due era il costo
 * della stampa (benchmarking.md, sezione 4); ora i due devono costare uguale.
 * System.out è sostituito da uno stream che scarta tutto, perché nessuna stampa arrivi alla console di JMH: con
 * la stampa, il costo misurato era un limite inferiore di quello reale, in cui Tomcat scrive su file o console.
 */
@Warmup(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
public class CartBeanBenchmark {

    @Param({"1", "10", "50"})
    public int prodotti;

    private CartBean carrello;
    /** Ultimo prodotto del carrello, come lo restituirebbe il database: stesso ID, oggetto diverso. */
    private ProductBean ultimoRicaricato;
    /** Prodotto che non è nel carrello. */
    private ProductBean nuovo;

    private PrintStream outOriginale;

    @Setup(Level.Trial)
    public void preparaCarrello() {
        outOriginale = System.out;
        System.setOut(new PrintStream(OutputStream.nullOutputStream()));

        carrello = new CartBean();
        for (int id = 1; id <= prodotti; id++) {
            carrello.getProducts().add(prodotto(id));
        }
        ultimoRicaricato = prodotto(prodotti);
        nuovo = prodotto(prodotti + 1);
    }

    @TearDown(Level.Trial)
    public void ripristinaOutput() {
        System.setOut(outOriginale);
    }

    private static ProductBean prodotto(int id) {
        ProductBean p = new ProductBean();
        p.setID(id);
        p.setNome("Prodotto " + id);
        p.setPrezzo(10.0 + id);
        p.setQTA_magazzino(50);
        p.setQTA_ordinata(1);
        return p;
    }

    @Benchmark
    public boolean contiene() {
        return carrello.contiene(ultimoRicaricato);
    }

    @Benchmark
    public int getQuantitaOrdinata() {
        return carrello.getQuantitàOrdinata(ultimoRicaricato);
    }

    /** Quantità da 1 a 2 e di nuovo a 1: il prodotto resta nel carrello. */
    @Benchmark
    public CartBean incrementaEDecrementa() {
        carrello.incrementaQuantitàOrdinata(ultimoRicaricato);
        carrello.rimuoviSingolaQuantitàOrdinata(ultimoRicaricato);
        return carrello;
    }

    @Benchmark
    public CartBean aggiungiERimuovi() {
        carrello.addProduct(nuovo);
        carrello.deleteProduct(nuovo);
        return carrello;
    }

    @Benchmark
    public CartBean aggiungiERimuoviSenzaStampa() {
        carrello.getProducts().add(nuovo);
        carrello.deleteProduct(nuovo);
        return carrello;
    }
}
