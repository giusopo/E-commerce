package control;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.description;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import Model.Bean.CartBean;
import Model.Bean.OrdineBean;
import Model.Bean.ProductBean;
import Model.Interface.CartModel_intf;
import Model.Interface.ProductModel_intf;
import Model.Interface.UserModel_intf;
import testutil.ServletMocks.RichiestaFinta;
import testutil.ServletMocks.RispostaFinta;
import testutil.ServletMocks.SessioneFinta;

/**
 * Test 72-77f di pianoTest.md: azioni del carrello e degli ordini (CartControl).
 *
 * Partizione per categorie: utente ospite (carrello solo in sessione) o loggato (carrello nel
 * database); prodotto nuovo o già nel carrello; quantità 1 o maggiore di 1, il valore limite che
 * decide se decrementare o togliere il prodotto; carrello vuoto o pieno per la conferma dell'ordine.
 * Le scelte di errore (azione mancante, id non numerico, database non raggiungibile) si provano una
 * volta per azione.
 *
 * I DAO sono mock che sostituiscono i campi statici della servlet; richiesta, risposta e sessione
 * sono oggetti finti. I prodotti letti dal catalogo sono oggetti diversi da quelli già nel carrello,
 * come nell'applicazione reale.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CartControl - carrello e ordini")
class CartControlTest {

    private static final int ID_UTENTE = 42;
    private static final int ID_CARRELLO = 77;
    private static final int ID_NUOVO_CARRELLO = 78;
    private static final int ID_PRODOTTO = 5;
    private static final int ID_ALTRO_PRODOTTO = 6;
    private static final String INDIRIZZO = "Via Roma 1";
    private static final String PAGINA_CARRELLO = "/Cart?action=visualizza";

    @Mock private ProductModel_intf productModel;
    @Mock private CartModel_intf cartModel;
    @Mock private UserModel_intf userModel;
    @Mock private ServletConfig config;
    @Mock private ServletContext contesto;
    @Mock private RequestDispatcher dispatcher;

    private ProductModel_intf productModelOriginale;
    private CartModel_intf cartModelOriginale;
    private UserModel_intf userModelOriginale;
    private CartControl servlet;
    private final RispostaFinta risposta = new RispostaFinta();

    @BeforeEach
    void init() throws ServletException {
        productModelOriginale = CartControl.productModel;
        cartModelOriginale = CartControl.cartModel;
        userModelOriginale = CartControl.userModel;
        CartControl.productModel = productModel;
        CartControl.cartModel = cartModel;
        CartControl.userModel = userModel;

        lenient().when(config.getServletContext()).thenReturn(contesto);
        lenient().when(contesto.getRequestDispatcher(anyString())).thenReturn(dispatcher);
        servlet = new CartControl();
        servlet.init(config);
    }

    @AfterEach
    void ripristinaModel() {
        CartControl.productModel = productModelOriginale;
        CartControl.cartModel = cartModelOriginale;
        CartControl.userModel = userModelOriginale;
    }

    private static RichiestaFinta azione(String azione) {
        return new RichiestaFinta("", "/Cart").parametro("action", azione);
    }

    private static RichiestaFinta azioneSulProdotto(String azione) {
        return azione(azione).parametro("id", String.valueOf(ID_PRODOTTO));
    }

    /** Giacenza dei prodotti dei test: abbastanza da non limitare le quantità, salvo nei test 73e e 74f. */
    private static final int GIACENZA = 10;

    private static ProductBean prodotto(int id, int quantita) {
        ProductBean p = new ProductBean();
        p.setID(id);
        p.setNome("Rossetto " + id);
        p.setPrezzo(12.5);
        p.setQTA_magazzino(GIACENZA);
        p.setQTA_ordinata(quantita);
        return p;
    }

    /** Prodotto letto dal catalogo con doRetrieveByKey: un oggetto nuovo, senza quantità ordinata. */
    private ProductBean prodottoNelCatalogo() throws SQLException {
        ProductBean p = prodotto(ID_PRODOTTO, 0);
        when(productModel.doRetrieveByKey(ID_PRODOTTO)).thenReturn(p);
        return p;
    }

    /** Carrello dell'ospite, salvato solo nella sessione. */
    private static CartBean carrelloOspite(RichiestaFinta richiesta, ProductBean... prodotti) {
        CartBean carrello = new CartBean();
        for (ProductBean p : prodotti) {
            carrello.addProduct(p);
        }
        richiesta.sessione().con("cart", carrello);
        return carrello;
    }

    /** Utente loggato: a ogni richiesta la servlet ricarica dal database i prodotti del suo carrello. */
    private void utenteLoggato(RichiestaFinta richiesta, ProductBean... prodottiNelDatabase) throws SQLException {
        richiesta.sessione()
                .con("username", "giulia01")
                .con("userID", ID_UTENTE)
                .con("cartID", ID_CARRELLO)
                .con("indirizzo", INDIRIZZO);
        when(cartModel.getProducts(ID_UTENTE)).thenReturn(new ArrayList<>(List.of(prodottiNelDatabase)));
    }

    private static CartBean carrelloInSessione(RichiestaFinta richiesta) {
        Object carrello = richiesta.sessioneCorrente().attributo("cart");
        // Guardia: senza un carrello in sessione i controlli successivi non hanno senso.
        return assertInstanceOf(CartBean.class, carrello, "La sessione deve contenere un carrello");
    }

    private void assertForward(RichiestaFinta richiesta, String pagina) throws Exception {
        verify(contesto, description("Pagina mostrata")).getRequestDispatcher(pagina);
        verify(dispatcher).forward(richiesta.get(), risposta.get());
    }

    // --- Utente ospite ---

    // Test 72
    @Test
    @DisplayName("72 - visualizza senza carrello: carrello vuoto creato in sessione e mostrato")
    void visualizza_ospiteSenzaCarrello_carrelloVuotoCreatoEMostrato() throws Exception {
        RichiestaFinta richiesta = azione("visualizza");

        servlet.doGet(richiesta.get(), risposta.get());

        CartBean carrello = carrelloInSessione(richiesta);
        assertAll(
                () -> assertTrue(carrello.getProducts().isEmpty(), "Il nuovo carrello deve essere vuoto"),
                () -> verifyNoInteractions(cartModel, userModel, productModel),
                () -> assertForward(richiesta, "/Cart.jsp"));
    }

    // Test 72b
    @ParameterizedTest(name = "[{index}] azione \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"sconosciuta"})
    @DisplayName("72b - azione mancante, vuota o sconosciuta: nessuna eccezione e carrello mostrato")
    void azioneMancanteOSconosciuta_carrelloMostrato(String azione) throws Exception {
        RichiestaFinta richiesta = azione(azione);

        servlet.doGet(richiesta.get(), risposta.get());

        assertForward(richiesta, "/Cart.jsp");
    }

    // Test 72c
    @Test
    @DisplayName("72c - richiesta POST: gestita come la GET, carrello vuoto creato e mostrato")
    void doPost_comeDoGet_carrelloMostrato() throws Exception {
        RichiestaFinta richiesta = azione("visualizza");

        servlet.doPost(richiesta.get(), risposta.get());

        assertAll(
                () -> assertTrue(carrelloInSessione(richiesta).getProducts().isEmpty(), "Il nuovo carrello deve essere vuoto"),
                () -> assertForward(richiesta, "/Cart.jsp"));
    }

    // Test 73
    @Test
    @DisplayName("73 - aggiungi un prodotto nuovo (ospite): nel carrello con quantità 1")
    void aggiungi_ospiteProdottoNuovo_aggiuntoConQuantitaUno() throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto("aggiungi");
        CartBean carrello = carrelloOspite(richiesta);
        prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        // Guardia: il prodotto deve essere nel carrello prima di controllarne la quantità.
        assertEquals(1, carrello.getProducts().size(), "Il carrello deve contenere il prodotto aggiunto");
        assertAll(
                () -> assertEquals(ID_PRODOTTO, carrello.getProducts().get(0).getID(), "Prodotto aggiunto"),
                () -> assertEquals(1, carrello.getProducts().get(0).getQTA_ordinata(), "Quantità iniziale"),
                () -> verifyNoInteractions(cartModel),
                () -> verify(risposta.get(), description("Si torna alla home")).sendRedirect("/"));
    }

    // Test 73b
    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource({"aggiungi, /", "aumentaQTA, " + PAGINA_CARRELLO})
    @DisplayName("73b - aggiungi o aumenta un prodotto già nel carrello (ospite): quantità +1, nessun duplicato")
    void aggiungiEAumenta_ospiteProdottoPresente_quantitaIncrementata(String azione, String redirect) throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto(azione);
        CartBean carrello = carrelloOspite(richiesta, prodotto(ID_PRODOTTO, 2));
        prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        // Guardia: lo stesso prodotto non deve comparire due volte.
        assertEquals(1, carrello.getProducts().size(), "Il prodotto non deve essere duplicato");
        assertAll(
                () -> assertEquals(3, carrello.getProducts().get(0).getQTA_ordinata(), "Quantità dopo l'aggiunta"),
                () -> verifyNoInteractions(cartModel),
                () -> verify(risposta.get()).sendRedirect(redirect));
    }

    // Test 73c
    @ParameterizedTest(name = "[{index}] quantità {0} → {1}")
    @CsvSource({"2, 1", "1, -1"})
    @DisplayName("73c - decrementa (ospite, valore limite 1): quantità -1, oppure prodotto tolto (-1)")
    void decrementaQTA_ospite_quantitaDiminuitaOProdottoTolto(int quantitaIniziale, int quantitaAttesa) throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto("decrementaQTA");
        CartBean carrello = carrelloOspite(richiesta, prodotto(ID_PRODOTTO, quantitaIniziale));
        ProductBean dalCatalogo = prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                // getQuantitàOrdinata restituisce -1 se il prodotto non è più nel carrello.
                () -> assertEquals(quantitaAttesa, carrello.getQuantitàOrdinata(dalCatalogo), "Quantità nel carrello"),
                () -> verifyNoInteractions(cartModel),
                () -> verify(risposta.get()).sendRedirect(PAGINA_CARRELLO));
    }

    // Test 73e
    // Valore limite della giacenza: il carrello contiene già tutti i pezzi disponibili.
    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource({"aggiungi, /", "aumentaQTA, " + PAGINA_CARRELLO})
    @DisplayName("73e - aggiungi o aumenta (ospite) con la quantità già uguale alla giacenza: quantità invariata")
    void aggiungiEAumenta_ospiteAlLimiteDellaGiacenza_quantitaInvariata(String azione, String redirect) throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto(azione);
        CartBean carrello = carrelloOspite(richiesta, prodotto(ID_PRODOTTO, GIACENZA));
        prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> assertEquals(GIACENZA, carrello.getProducts().get(0).getQTA_ordinata(),
                        "Non si possono ordinare più pezzi di quelli in magazzino"),
                () -> verify(risposta.get()).sendRedirect(redirect));
    }

    // Test 73d
    @Test
    @DisplayName("73d - elimina (ospite): tolto solo quel prodotto, gli altri restano")
    void elimina_ospite_soloQuelProdottoTolto() throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto("elimina");
        CartBean carrello = carrelloOspite(richiesta, prodotto(ID_PRODOTTO, 3), prodotto(ID_ALTRO_PRODOTTO, 1));
        prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        // Guardia: deve restare esattamente un prodotto.
        assertEquals(1, carrello.getProducts().size(), "Deve restare solo l'altro prodotto");
        assertAll(
                () -> assertEquals(ID_ALTRO_PRODOTTO, carrello.getProducts().get(0).getID(), "Prodotto rimasto"),
                () -> verifyNoInteractions(cartModel),
                () -> assertForward(richiesta, PAGINA_CARRELLO));
    }

    // --- Utente loggato ---

    // Test 74
    @Test
    @DisplayName("74 - visualizza (utente loggato): carrello caricato dal database e mostrato")
    void visualizza_utenteLoggato_carrelloCaricatoDalDatabase() throws Exception {
        RichiestaFinta richiesta = azione("visualizza");
        utenteLoggato(richiesta, prodotto(ID_PRODOTTO, 2));

        servlet.doGet(richiesta.get(), risposta.get());

        CartBean carrello = carrelloInSessione(richiesta);
        assertAll(
                () -> assertEquals(1, carrello.getProducts().size(), "Prodotti letti dal database"),
                () -> assertEquals(ID_PRODOTTO, carrello.getProducts().get(0).getID(), "Prodotto letto dal database"),
                () -> assertForward(richiesta, "/Cart.jsp"));
    }

    // Test 74b
    @ParameterizedTest(name = "[{index}] già nel carrello: {0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("74b - aggiungi (utente loggato): prodotto inserito o incrementato nel carrello del database")
    void aggiungi_utenteLoggato_inseritoOIncrementatoNelDatabase(boolean giaPresente) throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto("aggiungi");
        if (giaPresente) {
            utenteLoggato(richiesta, prodotto(ID_PRODOTTO, 1));
        } else {
            utenteLoggato(richiesta);
        }
        ProductBean dalCatalogo = prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(cartModel, description("true incrementa la quantità, false inserisce il prodotto"))
                        .addProduct(ID_CARRELLO, dalCatalogo, giaPresente, 1),
                () -> verify(risposta.get()).sendRedirect("/"));
    }

    // Test 74f
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"aggiungi", "aumentaQTA"})
    @DisplayName("74f - aggiungi o aumenta (utente loggato) con la quantità già uguale alla giacenza: database non modificato")
    void aggiungiEAumenta_utenteLoggatoAlLimiteDellaGiacenza_databaseNonModificato(String azione) throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto(azione);
        utenteLoggato(richiesta, prodotto(ID_PRODOTTO, GIACENZA));
        prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        verify(cartModel, never().description("Non si possono ordinare più pezzi di quelli in magazzino"))
                .addProduct(anyInt(), any(), anyBoolean(), anyInt());
    }

    // Test 74c
    @Test
    @DisplayName("74c - aumenta (utente loggato): quantità incrementata nel database")
    void aumentaQTA_utenteLoggato_quantitaIncrementataNelDatabase() throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto("aumentaQTA");
        utenteLoggato(richiesta, prodotto(ID_PRODOTTO, 1));
        ProductBean dalCatalogo = prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(cartModel, description("Il prodotto è già nel carrello: va incrementato"))
                        .addProduct(ID_CARRELLO, dalCatalogo, true, 1),
                () -> verify(risposta.get()).sendRedirect(PAGINA_CARRELLO));
    }

    // Test 74d
    @ParameterizedTest(name = "[{index}] quantità {0}, prodotto tolto: {1}")
    @CsvSource({"2, false", "1, true"})
    @DisplayName("74d - decrementa (utente loggato, valore limite 1): quantità -1 o prodotto tolto nel database")
    void decrementaQTA_utenteLoggato_quantitaDiminuitaOProdottoTolto(int quantita, boolean tolto) throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto("decrementaQTA");
        utenteLoggato(richiesta, prodotto(ID_PRODOTTO, quantita));
        ProductBean dalCatalogo = prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(cartModel, description("true toglie il prodotto, false decrementa la quantità"))
                        .deleteProduct(ID_CARRELLO, dalCatalogo, tolto),
                () -> verify(risposta.get()).sendRedirect(PAGINA_CARRELLO));
    }

    // Test 74e
    @Test
    @DisplayName("74e - elimina (utente loggato): prodotto tolto dal carrello del database")
    void elimina_utenteLoggato_prodottoToltoDalDatabase() throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto("elimina");
        utenteLoggato(richiesta, prodotto(ID_PRODOTTO, 3));
        ProductBean dalCatalogo = prodottoNelCatalogo();

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(cartModel, description("Il prodotto va tolto qualunque sia la quantità"))
                        .deleteProduct(ID_CARRELLO, dalCatalogo, true),
                () -> assertForward(richiesta, PAGINA_CARRELLO));
    }

    // Test 74g
    // L'errore va nel log: si mostra il carrello letto nella richiesta precedente, senza una pagina di errore.
    @Test
    @DisplayName("74g - visualizza (utente loggato) con carrello salvato non letto: carrello in sessione invariato e mostrato")
    void visualizza_carrelloSalvatoNonLetto_carrelloInvariatoEMostrato() throws Exception {
        RichiestaFinta richiesta = azione("visualizza");
        CartBean precedente = new CartBean();
        precedente.addProduct(prodotto(ID_PRODOTTO, 2));
        richiesta.sessione()
                .con("username", "giulia01")
                .con("userID", ID_UTENTE)
                .con("cartID", ID_CARRELLO)
                .con("cart", precedente);
        when(cartModel.getProducts(ID_UTENTE)).thenThrow(new SQLException("database non raggiungibile"));

        assertDoesNotThrow(() -> servlet.doGet(richiesta.get(), risposta.get()));

        CartBean carrello = carrelloInSessione(richiesta);
        assertAll(
                () -> assertEquals(1, carrello.getProducts().size(), "Il carrello in sessione non deve cambiare"),
                () -> assertEquals(2, carrello.getProducts().get(0).getQTA_ordinata(), "Quantità invariata"),
                () -> verify(risposta.get(), never()).sendError(anyInt()),
                () -> assertForward(richiesta, "/Cart.jsp"));
    }

    static Stream<Arguments> idNonValidi() {
        return Stream.of("aggiungi", "aumentaQTA", "decrementaQTA", "elimina", "getOrdineStorico")
                .flatMap(azione -> Stream.of(Arguments.of(azione, "abc"), Arguments.of(azione, null)));
    }

    // Test 75
    @ParameterizedTest(name = "[{index}] {0}, id {1}")
    @MethodSource("idNonValidi")
    @DisplayName("75 - id non numerico o mancante: risposta 400 e carrello non modificato")
    void azioniConId_idNonValido_rispostaBadRequest(String azione, String id) throws Exception {
        RichiestaFinta richiesta = azione(azione).parametro("id", id);
        utenteLoggato(richiesta, prodotto(ID_PRODOTTO, 2));

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get(), description("Una richiesta malformata va respinta con 400"))
                        .sendError(HttpServletResponse.SC_BAD_REQUEST),
                () -> verify(cartModel, never().description("Il carrello non va modificato"))
                        .addProduct(anyInt(), any(), anyBoolean(), anyInt()),
                () -> verify(cartModel, never().description("Il carrello non va modificato"))
                        .deleteProduct(anyInt(), any(), anyBoolean()),
                () -> verifyNoInteractions(productModel, userModel));
    }

    // Test 75b
    // Un id numerico che non corrisponde a nessun prodotto: doRetrieveByKey restituisce il prodotto vuoto.
    @ParameterizedTest(name = "[{index}] {0}, ospite: {1}")
    @CsvSource({"aggiungi, true", "aggiungi, false", "aumentaQTA, true", "aumentaQTA, false"})
    @DisplayName("75b - aggiungi o aumenta un prodotto inesistente: risposta 404 e carrello non modificato")
    void aggiungiEAumenta_prodottoInesistente_rispostaNotFound(String azione, boolean ospite) throws Exception {
        RichiestaFinta richiesta = azioneSulProdotto(azione);
        CartBean carrello = ospite ? carrelloOspite(richiesta) : null;
        if (!ospite) {
            utenteLoggato(richiesta);
        }
        when(productModel.doRetrieveByKey(ID_PRODOTTO)).thenReturn(new ProductBean());

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get(), description("Un prodotto inesistente non entra nel carrello"))
                        .sendError(HttpServletResponse.SC_NOT_FOUND),
                () -> verify(cartModel, never().description("Il carrello salvato non va modificato"))
                        .addProduct(anyInt(), any(), anyBoolean(), anyInt()),
                () -> assertTrue(carrello == null || carrello.getProducts().isEmpty(),
                        "Il carrello dell'ospite resta vuoto"));
    }

    // --- Ordini ---

    // Test 76
    @Test
    @DisplayName("76 - conferma ordine: ordine confermato, nuovo carrello vuoto e storico dell'ordine")
    void confermaOrdine_utenteLoggato_ordineConfermatoENuovoCarrello() throws Exception {
        RichiestaFinta richiesta = azione("confermaOrdine");
        ProductBean nelCarrello = prodotto(ID_PRODOTTO, 2);
        utenteLoggato(richiesta, nelCarrello);
        // L'id del nuovo carrello arriva dalla stessa transazione che conferma l'ordine.
        when(cartModel.confermaOrdine(INDIRIZZO, ID_CARRELLO, ID_UTENTE, List.of(nelCarrello))).thenReturn(ID_NUOVO_CARRELLO);

        servlet.doGet(richiesta.get(), risposta.get());

        SessioneFinta sessione = richiesta.sessioneCorrente();
        assertAll(
                () -> verify(cartModel, description("Ordine confermato con indirizzo e prodotti del carrello"))
                        .confermaOrdine(INDIRIZZO, ID_CARRELLO, ID_UTENTE, List.of(nelCarrello)),
                () -> assertTrue(carrelloInSessione(richiesta).getProducts().isEmpty(),
                        "Dopo la conferma il carrello in sessione deve essere vuoto"),
                () -> assertEquals(ID_NUOVO_CARRELLO, sessione.attributo("cartID"), "Id del nuovo carrello"),
                () -> verify(risposta.get(), description("Si mostra l'ordine appena confermato"))
                        .sendRedirect("/Cart?action=getOrdineStorico&id=" + ID_CARRELLO));
    }

    // Test 76b
    @Test
    @DisplayName("76b - conferma ordine con carrello vuoto: nessun ordine confermato")
    void confermaOrdine_carrelloVuoto_ordineNonConfermato() throws Exception {
        RichiestaFinta richiesta = azione("confermaOrdine");
        utenteLoggato(richiesta);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(cartModel, never().description("Un carrello vuoto non diventa un ordine"))
                        .confermaOrdine(anyString(), anyInt(), anyInt(), any()),
                () -> verifyNoInteractions(userModel),
                () -> verify(risposta.get(), description("Si torna al carrello")).sendRedirect(PAGINA_CARRELLO));
    }

    // Test 76c
    @Test
    @DisplayName("76c - conferma ordine con errore del database: carrello invariato e pagina di errore")
    void confermaOrdine_erroreDatabase_carrelloInvariatoEPaginaErrore() throws Exception {
        RichiestaFinta richiesta = azione("confermaOrdine");
        utenteLoggato(richiesta, prodotto(ID_PRODOTTO, 2));
        doThrow(new SQLException("database non raggiungibile"))
                .when(cartModel).confermaOrdine(anyString(), anyInt(), anyInt(), any());

        servlet.doGet(richiesta.get(), risposta.get());

        SessioneFinta sessione = richiesta.sessioneCorrente();
        assertAll(
                () -> assertEquals(1, carrelloInSessione(richiesta).getProducts().size(),
                        "Il carrello non confermato deve restare com'era"),
                () -> assertEquals(ID_CARRELLO, sessione.attributo("cartID"), "Il carrello resta lo stesso"),
                () -> verify(risposta.get(), never().description("L'ordine non va mostrato come confermato"))
                        .sendRedirect("/Cart?action=getOrdineStorico&id=" + ID_CARRELLO),
                () -> verify(risposta.get(), description("L'utente deve sapere che c'è stato un errore"))
                        .sendRedirect("/Error.jsp"));
    }

    // Test 76d
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"confermaOrdine", "getOrdineStorico", "StoricoCompletoOrdini"})
    @DisplayName("76d - azioni sugli ordini senza login: nessun accesso al database e redirect al login")
    void azioniOrdini_utenteNonLoggato_redirectAlLogin(String azione) throws Exception {
        RichiestaFinta richiesta = azione(azione).parametro("id", String.valueOf(ID_CARRELLO));
        carrelloOspite(richiesta, prodotto(ID_PRODOTTO, 1));

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verifyNoInteractions(cartModel, userModel),
                () -> verify(risposta.get(), description("Chi non è loggato va al login"))
                        .sendRedirect("/LoginRegistrazione.jsp"));
    }

    // Test 77
    @Test
    @DisplayName("77 - storico di un ordine: letto con l'id dell'utente loggato e mostrato")
    void getOrdineStorico_utenteLoggato_ordineDellUtenteMostrato() throws Exception {
        RichiestaFinta richiesta = azione("getOrdineStorico").parametro("id", String.valueOf(ID_CARRELLO));
        utenteLoggato(richiesta);
        OrdineBean ordine = new OrdineBean();
        ordine.setIdOrdine(ID_CARRELLO);
        // La query filtra per utente: passare l'id della sessione impedisce di leggere ordini altrui.
        when(userModel.getOrdineById(ID_UTENTE, ID_CARRELLO)).thenReturn(ordine);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(richiesta.get(), description("Ordine passato alla pagina")).setAttribute("ordine", ordine),
                () -> assertForward(richiesta, "/ordineStorico.jsp"));
    }

    // Test 77c
    // getOrdineById restituisce l'ordine vuoto (id 0) se l'ordine non esiste, non è concluso o è di un altro utente.
    @Test
    @DisplayName("77c - storico di un ordine non trovato: risposta 404 e nessuna fattura")
    void getOrdineStorico_ordineNonTrovato_rispostaNotFound() throws Exception {
        RichiestaFinta richiesta = azione("getOrdineStorico").parametro("id", "999");
        utenteLoggato(richiesta);
        when(userModel.getOrdineById(ID_UTENTE, 999)).thenReturn(new OrdineBean());

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get(), description("Non c'è una fattura da mostrare"))
                        .sendError(HttpServletResponse.SC_NOT_FOUND),
                () -> verify(dispatcher, never().description("La fattura vuota non va mostrata")).forward(any(), any()));
    }

    // Test 77d
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"getOrdineStorico", "StoricoCompletoOrdini"})
    @DisplayName("77d - storico con errore del database: redirect alla pagina di errore, non una pagina vuota")
    void storico_erroreDatabase_paginaDiErrore(String azione) throws Exception {
        RichiestaFinta richiesta = azione(azione).parametro("id", String.valueOf(ID_CARRELLO));
        utenteLoggato(richiesta);
        SQLException errore = new SQLException("database non raggiungibile");
        lenient().when(userModel.getOrdineById(ID_UTENTE, ID_CARRELLO)).thenThrow(errore);
        lenient().when(userModel.getAllOrdine(ID_UTENTE)).thenThrow(errore);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get(), description("L'utente deve sapere che c'è stato un errore"))
                        .sendRedirect("/Error.jsp"),
                () -> verify(dispatcher, never().description("Lo storico non va mostrato")).forward(any(), any()));
    }

    // Test 77b
    @Test
    @DisplayName("77b - storico completo: ordini dell'utente loggato mostrati")
    void storicoCompletoOrdini_utenteLoggato_ordiniDellUtenteMostrati() throws Exception {
        RichiestaFinta richiesta = azione("StoricoCompletoOrdini");
        utenteLoggato(richiesta);
        ArrayList<Integer> ordini = new ArrayList<>(List.of(70, 74));
        when(userModel.getAllOrdine(ID_UTENTE)).thenReturn(ordini);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(richiesta.get(), description("Ordini passati alla pagina")).setAttribute("ordini", ordini),
                () -> assertForward(richiesta, "/StoricoOrdini.jsp"));
    }

    // Test 77e
    @Test
    @DisplayName("77e - errore nel mostrare il carrello: nessuna eccezione verso Tomcat e risposta 500")
    void visualizza_forwardFallito_risposta500() throws Exception {
        doThrow(new ServletException("JSP non compilata")).when(dispatcher).forward(any(), any());

        assertDoesNotThrow(() -> servlet.doGet(azione("visualizza").get(), risposta.get()),
                "L'errore non deve uscire dalla servlet (regola S1989 di SonarQube)");

        verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    // Test 77f
    // Le righe dei catch che prima stampavano lo stack trace ora scrivono nel log (regola S4507 di SonarQube).
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"aggiungi", "decrementaQTA", "aumentaQTA", "elimina"})
    @DisplayName("77f - errore del database su un prodotto: carrello invariato e nessuna eccezione verso Tomcat")
    void azioneSulProdotto_erroreDatabase_carrelloInvariato(String azione) throws Exception {
        when(productModel.doRetrieveByKey(ID_PRODOTTO)).thenThrow(new SQLException("database non raggiungibile"));
        RichiestaFinta richiesta = azioneSulProdotto(azione);

        assertDoesNotThrow(() -> servlet.doGet(richiesta.get(), risposta.get()));

        CartBean carrello = (CartBean) richiesta.sessioneCorrente().attributo("cart");
        assertAll(
                () -> assertTrue(carrello.getProducts().isEmpty(), "Il carrello non deve cambiare"),
                () -> verifyNoInteractions(cartModel),
                () -> verify(risposta.get(), never()).sendError(anyInt()));
    }
}
