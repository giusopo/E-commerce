package control;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.description;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletConfig;
import javax.servlet.ServletContext;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import Model.Bean.ProductBean;
import Model.Bean.RecensioneBean;
import Model.Interface.ProductModel_intf;
import Model.Interface.RecensioneModel_intf;
import testutil.ServletMocks.RichiestaFinta;
import testutil.ServletMocks.RispostaFinta;

/**
 * Test 70-71m di pianoTest.md: inserimento e modifica delle recensioni (doPost di ProductControl), scheda
 * del prodotto, home, pagine per categoria e barra di ricerca (doGet), azioni sconosciute.
 *
 * La risposta JSON {"val":"1"} dice al client che la recensione è stata salvata, {"val":"0"} che non lo
 * è stata. Classi di equivalenza del punteggio: valido (valori limite 1 e 5), sotto l'intervallo (0),
 * sopra (6), non numerico. Le scelte di errore (utente non loggato, database non raggiungibile) si
 * provano una volta per ognuna delle due azioni.
 *
 * Una recensione può essere modificata solo da chi l'ha scritta: l'id inviato dal client non basta.
 *
 * I DAO sono mock che sostituiscono i campi statici della servlet; richiesta, risposta e sessione
 * sono oggetti finti.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ProductControl - recensioni, scheda, catalogo e ricerca")
class ProductControlTest {

    private static final int ID_UTENTE = 42;
    private static final int ID_PRODOTTO = 12;
    private static final int ID_RECENSIONE_PROPRIA = 7;
    /** Recensione scritta da un altro utente sullo stesso prodotto. */
    private static final int ID_RECENSIONE_ALTRUI = 99;
    private static final String COMMENTO = "Ottima tenuta anche dopo otto ore";

    @Mock private ProductModel_intf productModel;
    @Mock private RecensioneModel_intf recensioni;
    @Mock private ServletConfig config;
    @Mock private ServletContext contesto;
    @Mock private RequestDispatcher dispatcher;

    private ProductModel_intf productModelOriginale;
    private RecensioneModel_intf recensioniOriginale;
    private ProductControl servlet;
    private final RispostaFinta risposta = new RispostaFinta();

    @BeforeEach
    void init() throws ServletException {
        productModelOriginale = ProductControl.model;
        recensioniOriginale = ProductControl.modelRecensione;
        ProductControl.model = productModel;
        ProductControl.modelRecensione = recensioni;

        lenient().when(config.getServletContext()).thenReturn(contesto);
        lenient().when(contesto.getRequestDispatcher(anyString())).thenReturn(dispatcher);
        servlet = new ProductControl();
        servlet.init(config);
    }

    @AfterEach
    void ripristinaModel() {
        ProductControl.model = productModelOriginale;
        ProductControl.modelRecensione = recensioniOriginale;
    }

    /**
     * Form della recensione come lo invia recensioniProdotto.js: per una recensione nuova
     * recensioneID vale -1, per una modifica è l'id della recensione mostrata nella pagina.
     */
    private static RichiestaFinta recensione(String azione, String punteggio, int recensioneID) {
        return new RichiestaFinta("", "/")
                .parametro("action", azione)
                .parametro("productID", String.valueOf(ID_PRODOTTO))
                .parametro("punteggio", punteggio)
                .parametro("commento", COMMENTO)
                .parametro("recensioneID", String.valueOf(recensioneID));
    }

    private static RichiestaFinta recensione(String azione, String punteggio) {
        int recensioneID = azione.equals("modificaRecensione") ? ID_RECENSIONE_PROPRIA : -1;
        return recensione(azione, punteggio, recensioneID);
    }

    private static RichiestaFinta daUtenteLoggato(RichiestaFinta richiesta) {
        richiesta.sessione().con("userID", ID_UTENTE);
        return richiesta;
    }

    /** Recensione salvata nel database, come la restituisce getRecensione. */
    private static RecensioneBean recensioneSalvata(int id, int autore) {
        RecensioneBean r = new RecensioneBean();
        r.setID(id);
        r.setUserID(autore);
        r.setPRODOTTO_ID(ID_PRODOTTO);
        return r;
    }

    /** La recensione che l'utente loggato ha già scritto sul prodotto. */
    private void utenteHaRecensitoIlProdotto() throws SQLException {
        lenient().when(recensioni.getRecensione(ID_UTENTE, ID_PRODOTTO))
                .thenReturn(recensioneSalvata(ID_RECENSIONE_PROPRIA, ID_UTENTE));
    }

    private void assertNienteSalvato() {
        assertAll(
                () -> verify(recensioni, never().description("Nessuna recensione va inserita"))
                        .addRecensione(anyInt(), anyInt(), anyInt(), any()),
                () -> verify(recensioni, never().description("Nessuna recensione va modificata"))
                        .modificaRecensione(anyInt(), anyInt(), any()),
                () -> assertEquals("0", risposta.val(), "Se la recensione non è salvata la risposta deve essere val 0"));
    }

    // Test 70
    @ParameterizedTest(name = "[{index}] punteggio {0}")
    @ValueSource(ints = {1, 5})
    @DisplayName("70 - recensione con punteggio valido (valori limite 1 e 5): salvata e risposta val 1")
    void recensione_punteggioValido_salvataERispostaPositiva(int punteggio) throws Exception {
        servlet.doPost(daUtenteLoggato(recensione("recensione", String.valueOf(punteggio))).get(), risposta.get());

        assertAll(
                () -> verify(recensioni, description("La recensione va salvata a nome dell'utente loggato"))
                        .addRecensione(ID_UTENTE, ID_PRODOTTO, punteggio, COMMENTO),
                () -> assertEquals("1", risposta.val(), "Una recensione salvata deve dare val 1"));
    }

    static Stream<Arguments> punteggiNonValidi() {
        return Stream.of("recensione", "modificaRecensione").flatMap(azione -> Stream.of(
                Arguments.of(azione, Named.of("0 (sotto l'intervallo)", "0")),
                Arguments.of(azione, Named.of("6 (sopra l'intervallo)", "6")),
                Arguments.of(azione, Named.of("non numerico", "abc"))));
    }

    // Test 70b
    @ParameterizedTest(name = "[{index}] {0}, punteggio {1}")
    @MethodSource("punteggiNonValidi")
    @DisplayName("70b - punteggio non valido: recensione né inserita né modificata e risposta val 0")
    void azioniRecensione_punteggioNonValido_nienteSalvatoERispostaNegativa(String azione, String punteggio)
            throws Exception {
        // Per la modifica l'utente ha già una recensione sul prodotto: l'unico dato sbagliato è il punteggio.
        utenteHaRecensitoIlProdotto();

        servlet.doPost(daUtenteLoggato(recensione(azione, punteggio)).get(), risposta.get());

        assertNienteSalvato();
    }

    // Test 70c
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"recensione", "modificaRecensione"})
    @DisplayName("70c - errore del database: risposta val 0 e non val 1")
    void azioniRecensione_erroreDatabase_rispostaNegativa(String azione) throws Exception {
        utenteHaRecensitoIlProdotto();
        SQLException errore = new SQLException("database non raggiungibile");
        lenient().doThrow(errore).when(recensioni).addRecensione(anyInt(), anyInt(), anyInt(), any());
        lenient().doThrow(errore).when(recensioni).modificaRecensione(anyInt(), anyInt(), any());

        servlet.doPost(daUtenteLoggato(recensione(azione, "4")).get(), risposta.get());

        assertEquals("0", risposta.val(), "Se il database fallisce il client non deve ricevere val 1");
    }

    // Test 70d
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"recensione", "modificaRecensione"})
    @DisplayName("70d - utente non loggato: nessun accesso al database e risposta val 0")
    void azioniRecensione_utenteNonLoggato_nienteSalvatoERispostaNegativa(String azione) throws Exception {
        servlet.doPost(recensione(azione, "4").get(), risposta.get());

        assertAll(
                () -> verifyNoInteractions(recensioni),
                () -> assertEquals("0", risposta.val(), "Senza login la recensione non può essere salvata"));
    }

    // Test 70e
    // recensioniProdotto.js manda sempre il commento, anche vuoto; una richiesta scritta a mano può ometterlo.
    @Test
    @DisplayName("70e - recensione senza il campo commento: salvata con un commento vuoto e risposta val 1")
    void recensione_commentoAssente_salvataConCommentoVuoto() throws Exception {
        RichiestaFinta richiesta = daUtenteLoggato(recensione("recensione", "4").parametro("commento", null));

        servlet.doPost(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(recensioni, description("La recensione va salvata con un commento vuoto, non null"))
                        .addRecensione(ID_UTENTE, ID_PRODOTTO, 4, ""),
                () -> assertEquals("1", risposta.val(), "Una recensione salvata deve dare val 1"));
    }

    // Test 71
    @Test
    @DisplayName("71 - modifica della propria recensione: modificata e risposta val 1")
    void modificaRecensione_recensioneDellUtente_modificataERispostaPositiva() throws Exception {
        utenteHaRecensitoIlProdotto();

        servlet.doPost(daUtenteLoggato(recensione("modificaRecensione", "3")).get(), risposta.get());

        assertAll(
                () -> verify(recensioni, description("La recensione dell'utente va modificata"))
                        .modificaRecensione(ID_RECENSIONE_PROPRIA, 3, COMMENTO),
                () -> assertEquals("1", risposta.val(), "Una modifica riuscita deve dare val 1"));
    }

    static Stream<Arguments> recensioniDellUtente() {
        return Stream.of(
                Arguments.of(Named.of("l'utente non ha recensito il prodotto", new RecensioneBean())),
                Arguments.of(Named.of("l'utente ha un'altra recensione sul prodotto",
                        recensioneSalvata(ID_RECENSIONE_PROPRIA, ID_UTENTE))));
    }

    // --- Scheda del prodotto e home (doGet) ---

    // Test 71c
    // ProductID assente, non numerico o di un prodotto che non esiste (doRetrieveByKey restituisce il bean vuoto).
    @ParameterizedTest(name = "[{index}] ProductID = {0}")
    @CsvSource(value = {"NULL", "abc", "999"}, nullValues = "NULL")
    @DisplayName("71c - scheda di un prodotto mancante o inesistente: risposta 404 e nessuna pagina")
    void read_prodottoMancanteOInesistente_rispostaNotFound(String productID) throws Exception {
        lenient().when(productModel.doRetrieveByKey(999)).thenReturn(new ProductBean());
        RichiestaFinta richiesta = new RichiestaFinta("", "/").parametro("action", "read").parametro("ProductID", productID);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get(), description("Non c'è una scheda da mostrare"))
                        .sendError(HttpServletResponse.SC_NOT_FOUND),
                () -> verify(dispatcher, never().description("La scheda non va mostrata")).forward(any(), any()),
                () -> verifyNoInteractions(recensioni));
    }

    // Test 71d
    @Test
    @DisplayName("71d - scheda di un prodotto esistente (ospite): prodotto, recensione vuota e recensioni passati alla pagina")
    void read_prodottoEsistente_attributiEForward() throws Exception {
        ProductBean prodotto = new ProductBean();
        prodotto.setID(ID_PRODOTTO);
        prodotto.setNome("Rossetto");
        RecensioneBean nessuna = new RecensioneBean();
        ArrayList<RecensioneBean> elenco = new ArrayList<>(List.of(recensioneSalvata(ID_RECENSIONE_ALTRUI, 3)));
        when(productModel.doRetrieveByKey(ID_PRODOTTO)).thenReturn(prodotto);
        // Per l'ospite si cerca la recensione dell'utente -1, che non esiste.
        when(recensioni.getRecensione(-1, ID_PRODOTTO)).thenReturn(nessuna);
        when(recensioni.getAllRecensioni(ID_PRODOTTO)).thenReturn(elenco);
        RichiestaFinta richiesta = new RichiestaFinta("", "/").parametro("action", "read")
                .parametro("ProductID", String.valueOf(ID_PRODOTTO));

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(richiesta.get()).setAttribute("product", prodotto),
                () -> verify(richiesta.get()).setAttribute("recensione", nessuna),
                () -> verify(richiesta.get()).setAttribute("listaRecensioni", elenco),
                () -> verify(contesto, description("Si va alla scheda")).getRequestDispatcher("/productView.jsp"),
                () -> verify(dispatcher).forward(richiesta.get(), risposta.get()));
    }

    // Test 71e
    // Pagina e limite mancanti, non numerici o minori di 1 valgono come la prima pagina da 15 prodotti.
    @ParameterizedTest(name = "[{index}] page={0}, limit={1} → offset {2}, limit {3}")
    @CsvSource(value = {"NULL, NULL, 0, 15", "3, 10, 20, 10", "0, -5, 0, 15", "abc, abc, 0, 15", "2, NULL, 15, 15"},
            nullValues = "NULL")
    @DisplayName("71e - home: pagina e limite non validi diventano la prima pagina da 15 prodotti")
    void home_paginaELimite_offsetCalcolato(String page, String limit, int offset, int limiteAtteso) throws Exception {
        when(productModel.doRetrieveAll("ID", offset, limiteAtteso)).thenReturn(new ArrayList<>());
        RichiestaFinta richiesta = new RichiestaFinta("", "/").parametro("page", page).parametro("limit", limit);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(productModel).doRetrieveAll("ID", offset, limiteAtteso),
                () -> verify(contesto, description("Si va alla home")).getRequestDispatcher("/Home.jsp"),
                () -> verify(dispatcher).forward(richiesta.get(), risposta.get()));
    }

    // Test 71b
    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("recensioniDellUtente")
    @DisplayName("71b - modifica con l'id della recensione di un altro utente: nessuna modifica e risposta val 0")
    void modificaRecensione_recensioneDiUnAltroUtente_nonModificataERispostaNegativa(RecensioneBean recensioneDellUtente)
            throws Exception {
        // Il client invia l'id della recensione di un altro utente: la richiesta va respinta.
        when(recensioni.getRecensione(ID_UTENTE, ID_PRODOTTO)).thenReturn(recensioneDellUtente);
        RichiestaFinta richiesta = daUtenteLoggato(recensione("modificaRecensione", "1", ID_RECENSIONE_ALTRUI));

        servlet.doPost(richiesta.get(), risposta.get());

        assertNienteSalvato();
    }

    // Test 71f
    @Test
    @DisplayName("71f - errore del database nella home per categoria: risposta 500, non una RuntimeException")
    void readall_erroreDatabase_risposta500() throws Exception {
        when(productModel.doRetrieveByCat("all", "ID")).thenThrow(new SQLException("database non raggiungibile"));

        assertDoesNotThrow(() -> servlet.doGet(new RichiestaFinta("", "/").parametro("action", "readall").get(),
                risposta.get()), "L'errore non deve uscire dalla servlet (regola S1989 di SonarQube)");

        assertAll(
                () -> verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR),
                () -> verify(dispatcher, never()).forward(any(), any()));
    }

    // Test 71g
    @Test
    @DisplayName("71g - risposta alla recensione non scritta: nessuna eccezione verso Tomcat e risposta 500")
    void recensione_scritturaFallita_risposta500() throws Exception {
        when(risposta.get().getWriter()).thenThrow(new IOException("connessione chiusa"));

        assertDoesNotThrow(() -> servlet.doPost(recensione("recensione", "4").get(), risposta.get()),
                "L'errore non deve uscire dalla servlet (regola S1989 di SonarQube)");

        verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    // Test 71h
    // Le tre pagine del catalogo raggiungibili dal menu: tutti i prodotti, una categoria, una
    // categoria con la sottocategoria. Ognuna chiede al DAO i prodotti giusti e li passa alla home.
    @ParameterizedTest(name = "[{index}] action={0}, category={1}, subcategory={2}")
    @CsvSource(value = {"readall, NULL, NULL", "readbycat, Viso, NULL", "readbysubcat, Viso, Fondotinta"},
            nullValues = "NULL")
    @DisplayName("71h - pagine del catalogo: prodotti della categoria richiesta passati alla home")
    void catalogo_categoriaRichiesta_prodottiPassatiAllaHome(String azione, String categoria, String sottocategoria)
            throws Exception {
        ProductBean prodotto = new ProductBean();
        prodotto.setID(ID_PRODOTTO);
        List<ProductBean> catalogo = new ArrayList<>(List.of(prodotto));
        if (sottocategoria != null) {
            when(productModel.doRetrieveBySubCat(categoria, sottocategoria, "ID")).thenReturn(catalogo);
        } else {
            // readall non ha parametri: chiede tutte le categorie
            when(productModel.doRetrieveByCat(categoria == null ? "all" : categoria, "ID")).thenReturn(catalogo);
        }
        RichiestaFinta richiesta = new RichiestaFinta("", "/").parametro("action", azione)
                .parametro("category", categoria).parametro("subcategory", sottocategoria);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(richiesta.get()).setAttribute("products", catalogo),
                () -> verify(contesto, description("Si va alla home")).getRequestDispatcher("/Home.jsp"),
                () -> verify(dispatcher).forward(richiesta.get(), risposta.get()));
    }

    // Test 71i
    @Test
    @DisplayName("71i - barra di ricerca: il JSON dei prodotti trovati è la risposta, in UTF-8")
    void ricerca_testoInserito_rispostaJson() throws Exception {
        String trovati = "[{\"ID\":12,\"nome\":\"Rossetto\"}]";
        when(productModel.doRetrieveByInput("ross")).thenReturn(new StringBuilder(trovati));
        RichiestaFinta richiesta = new RichiestaFinta("", "/").parametro("action", "dettagliBarraRicercaJSON")
                .parametro("input", "ross");

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get()).setContentType("application/json"),
                () -> verify(risposta.get()).setCharacterEncoding("UTF-8"),
                () -> assertEquals(trovati, risposta.testo()),
                () -> verify(dispatcher, never().description("La ricerca non cambia pagina")).forward(any(), any()));
    }

    // Test 71j
    @Test
    @DisplayName("71j - errore del database nella home: risposta 500 e nessuna pagina")
    void home_erroreDatabase_risposta500() throws Exception {
        when(productModel.doRetrieveAll("ID", 0, 15)).thenThrow(new SQLException("database non raggiungibile"));

        servlet.doGet(new RichiestaFinta("", "/").get(), risposta.get());

        assertAll(
                () -> verify(risposta.get()).sendError(eq(HttpServletResponse.SC_INTERNAL_SERVER_ERROR), anyString()),
                () -> verify(dispatcher, never()).forward(any(), any()));
    }

    // Test 71k
    @Test
    @DisplayName("71k - scheda vista da un utente loggato: la pagina riceve la sua recensione del prodotto")
    void read_utenteLoggato_recensioneDellUtente() throws Exception {
        ProductBean prodotto = new ProductBean();
        prodotto.setID(ID_PRODOTTO);
        prodotto.setNome("Rossetto");
        RecensioneBean propria = recensioneSalvata(ID_RECENSIONE_PROPRIA, ID_UTENTE);
        when(productModel.doRetrieveByKey(ID_PRODOTTO)).thenReturn(prodotto);
        when(recensioni.getRecensione(ID_UTENTE, ID_PRODOTTO)).thenReturn(propria);
        RichiestaFinta richiesta = daUtenteLoggato(new RichiestaFinta("", "/").parametro("action", "read")
                .parametro("ProductID", String.valueOf(ID_PRODOTTO)));

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(richiesta.get()).setAttribute("recensione", propria),
                () -> verify(dispatcher).forward(richiesta.get(), risposta.get()));
    }

    // --- Azioni che le pagine non inviano ---

    // Test 71l
    @Test
    @DisplayName("71l - azione sconosciuta nella GET: nessun accesso al database, nessuna pagina e risposta vuota")
    void doGet_azioneSconosciuta_nessunaPagina() throws Exception {
        RichiestaFinta richiesta = new RichiestaFinta("", "/").parametro("action", "sconosciuta");

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verifyNoInteractions(productModel, recensioni, dispatcher),
                () -> verify(risposta.get(), never()).sendError(anyInt()),
                () -> assertEquals("", risposta.testo(), "Per un'azione sconosciuta non c'è niente da rispondere"));
    }

    // Test 71m
    @ParameterizedTest(name = "[{index}] action = {0}")
    @NullSource
    @ValueSource(strings = "sconosciuta")
    @DisplayName("71m - azione mancante o sconosciuta nella POST: nessun accesso al database e risposta vuota")
    void doPost_azioneMancanteOSconosciuta_nessunaRisposta(String azione) throws Exception {
        RichiestaFinta richiesta = daUtenteLoggato(new RichiestaFinta("", "/").parametro("action", azione));

        servlet.doPost(richiesta.get(), risposta.get());

        assertAll(
                () -> verifyNoInteractions(productModel, recensioni),
                () -> assertEquals("", risposta.testo(), "Senza un'azione sulle recensioni non c'è niente da rispondere"));
    }
}
