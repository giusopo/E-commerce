package control;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.io.OutputStream;
import java.io.PrintStream;
import java.sql.Date;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletConfig;
import javax.servlet.ServletContext;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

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

import Model.Bean.ProductBean;
import Model.Bean.RecensioneBean;
import Model.Interface.ProductModel_intf;
import Model.Interface.RecensioneModel_intf;

/**
 * Scheda del prodotto (ProductControl.doGet con action=read), la pagina più visitata del sito, senza database e
 * senza JSP. Scritto a mano dopo ProductControlTest_JU5Benchmark: lì il tempo del test (circa 1 ms) è quasi tutto
 * JUnit e Mockito e nasconde quello della servlet.
 *
 * Collo di bottiglia misurato: a ogni richiesta doGet stampava su System.out righe di debug, tra cui l'intero elenco
 * delle recensioni del prodotto (toString di ogni RecensioneBean, con il commento). Il costo cresce con il numero di
 * recensioni, quindi il benchmark le varia: 0, 10 e 50. System.out è uno stream che scarta tutto, come per la stampa
 * di CartBean.addProduct: il costo misurato è quello di costruire, codificare e sincronizzare le righe, non della
 * scrittura su console o su file, che in Tomcat costa di più.
 *
 * Richiesta, sessione, risposta, contesto e DAO sono proxy di java.lang.reflect.Proxy creati una volta sola: niente
 * Mockito, il cui costo per chiamata coprirebbe quello della servlet. Il forward alla JSP non fa nulla.
 */
@Warmup(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(2)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
public class ProductControlBenchmark {

    private static final int ID_PRODOTTO = 7;

    /** Commento tipico, salvato già sottoposto a escape come fa ProductControl. */
    private static final String COMMENTO = Html.escape("L'ho provato per una settimana: il colore e' \"wow\" & dura "
            + "tutto il giorno, ma l'applicatore <non> e' il massimo. Consigliato a chi cerca un rossetto che non "
            + "sbava, un po' meno a chi ha le labbra secche.");

    @Param({"0", "10", "50"})
    public int recensioni;

    private ProductControl servlet;
    private HttpServletRequest richiesta;
    private HttpServletResponse risposta;
    private final Map<String, Object> attributi = new HashMap<>();

    private ProductModel_intf modelOriginale;
    private RecensioneModel_intf recensioniOriginale;
    private PrintStream outOriginale;

    @Setup(Level.Trial)
    public void prepara() throws ServletException {
        ProductBean prodotto = new ProductBean();
        prodotto.setID(ID_PRODOTTO);
        prodotto.setNome("Rossetto Matte Velvet lunga durata 24h");
        ArrayList<RecensioneBean> elenco = new ArrayList<>();
        for (int i = 0; i < recensioni; i++) {
            RecensioneBean r = new RecensioneBean();
            r.setID(i + 1);
            r.setUserID(i + 100);
            r.setPRODOTTO_ID(ID_PRODOTTO);
            r.setVotazione(1 + i % 5);
            r.setDataInserimento(Date.valueOf("2026-11-20"));
            r.setCommento(COMMENTO);
            elenco.add(r);
        }
        RecensioneBean nessuna = new RecensioneBean();

        modelOriginale = ProductControl.model;
        recensioniOriginale = ProductControl.modelRecensione;
        ProductControl.model = finto(ProductModel_intf.class,
                (p, m, a) -> m.getName().equals("doRetrieveByKey") ? prodotto : null);
        ProductControl.modelRecensione = finto(RecensioneModel_intf.class, (p, m, a) -> {
            switch (m.getName()) {
                case "getRecensione": return nessuna;
                case "getAllRecensioni": return elenco;
                default: return null;
            }
        });

        // Ospite (userID assente dalla sessione) che apre la scheda del prodotto.
        HttpSession sessione = finto(HttpSession.class, (p, m, a) -> null);
        richiesta = finto(HttpServletRequest.class, (p, m, a) -> {
            switch (m.getName()) {
                case "getParameter":
                    if ("action".equals(a[0])) return "read";
                    if ("ProductID".equals(a[0])) return String.valueOf(ID_PRODOTTO);
                    return null;
                case "getSession": return sessione;
                case "setAttribute": attributi.put((String) a[0], a[1]); return null;
                case "getAttribute": return attributi.get(a[0]);
                default: return null;
            }
        });
        risposta = finto(HttpServletResponse.class, (p, m, a) -> null);
        RequestDispatcher dispatcher = finto(RequestDispatcher.class, (p, m, a) -> null);
        ServletContext contesto = finto(ServletContext.class,
                (p, m, a) -> m.getName().equals("getRequestDispatcher") ? dispatcher : null);
        ServletConfig config = finto(ServletConfig.class,
                (p, m, a) -> m.getName().equals("getServletContext") ? contesto : null);

        servlet = new ProductControl();
        servlet.init(config);

        outOriginale = System.out;
        System.setOut(new PrintStream(OutputStream.nullOutputStream()));
    }

    @TearDown(Level.Trial)
    public void ripristina() {
        System.setOut(outOriginale);
        ProductControl.model = modelOriginale;
        ProductControl.modelRecensione = recensioniOriginale;
    }

    /** Restituisce l'elenco messo nella richiesta, così il JIT non può eliminare la chiamata. */
    @Benchmark
    public Object read() throws Exception {
        servlet.doGet(richiesta, risposta);
        return attributi.get("listaRecensioni");
    }

    @SuppressWarnings("unchecked")
    private static <T> T finto(Class<T> tipo, InvocationHandler gestore) {
        return (T) Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] {tipo}, gestore);
    }
}
