package benchmarks;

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
import org.openjdk.jmh.annotations.Warmup;

import control.Html;

/**
 * Html.escape è chiamato per ogni testo stampato nelle JSP: nome, descrizione, colorazione e unità di ogni
 * prodotto del catalogo, dati dell'utente, commenti delle recensioni. È il metodo puro più usato a ogni pagina.
 *
 * Tre testi tipici: un nome breve e una descrizione lunga, senza caratteri speciali (il caso più comune), e un
 * commento di recensione con apostrofi, virgolette e simboli. Il testo è un campo non final dello stato e non una
 * costante: così il JIT non può calcolare il risultato una volta sola (constant folding).
 *
 * escapeOriginale è la versione di Html.escape precedente al Lab 6, tenuta come termine di confronto per la
 * versione attuale (benchmarking.md, sezione 5).
 */
@Warmup(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Benchmark)
public class HtmlEscapeBenchmark {

    @Param({"NOME", "DESCRIZIONE", "RECENSIONE"})
    public String tipo;

    private String testo;

    @Setup(Level.Trial)
    public void preparaTesto() {
        switch (tipo) {
            case "NOME":
                testo = "Rossetto Matte Velvet lunga durata 24h";
                break;
            case "DESCRIZIONE":
                testo = "Rossetto dal finish opaco e vellutato con una formula cremosa che scivola sulle labbra "
                        + "senza seccarle. Arricchito con burro di karite e vitamina E, garantisce un colore intenso "
                        + "e uniforme fino a ventiquattro ore. Non trasferisce, non si secca e resiste a cibi e "
                        + "bevande. Disponibile in dodici tonalita, dal nude al rosso classico. Applicare partendo "
                        + "dal centro del labbro superiore e sfumare verso gli angoli.";
                break;
            case "RECENSIONE":
                testo = "L'ho provato per una settimana: il colore e' \"wow\" & dura tutto il giorno, "
                        + "ma l'applicatore <non> e' il massimo. Consigliato a chi cerca un rossetto che non "
                        + "sbava, un po' meno a chi ha le labbra secche.";
                break;
            default:
                throw new IllegalArgumentException("Tipo di testo sconosciuto: " + tipo);
        }
    }

    @Benchmark
    public String escape() {
        return Html.escape(testo);
    }

    @Benchmark
    public String escapeOriginale() {
        return escapeOriginale(testo);
    }

    /** Html.escape prima del Lab 6: copia sempre il testo in un char[] e lo ricostruisce carattere per carattere. */
    static String escapeOriginale(String testo) {
        if (testo == null) {
            return "";
        }
        StringBuilder risultato = new StringBuilder(testo.length());
        for (char c : testo.toCharArray()) {
            switch (c) {
                case '&': risultato.append("&amp;"); break;
                case '<': risultato.append("&lt;"); break;
                case '>': risultato.append("&gt;"); break;
                case '"': risultato.append("&quot;"); break;
                case '\'': risultato.append("&#039;"); break;
                default: risultato.append(c);
            }
        }
        return risultato.toString();
    }
}
