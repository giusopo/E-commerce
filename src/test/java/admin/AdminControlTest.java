package admin;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.description;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletConfig;
import javax.servlet.ServletContext;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;
import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import GestioneIMG.IMGmodel;
import Model.Bean.ProductBean;
import Model.Bean.UserBean;
import Model.Interface.ProductModel_intf;
import Model.Interface.UserModel_intf;
import testutil.JdbcMocks;
import testutil.ServletMocks.RichiestaFinta;
import testutil.ServletMocks.RispostaFinta;

/**
 * Test 68a-69o di pianoTest.md: la servlet delle azioni dell'amministratore verifica da sola il ruolo,
 * come difesa in profondità nel caso in cui AuthFilter non venga applicato.
 *
 * Tabella di decisione: utente anonimo (68a) o non admin (68b) → accesso negato; utente admin (69)
 * → azione eseguita. Per l'admin: sconto non salvato (69b, 69c) o azione mancante o sconosciuta (69d)
 * → pagina di errore. Inserimento di un prodotto: riuscito con le immagini (69j) o senza (69o), immagine
 * non salvata (69k), errore del database (69l). Elenchi di prodotti e utenti letti (69m, 69n) o non letti (69i).
 *
 * I DAO sono mock che sostituiscono i campi statici della servlet; richiesta, risposta e sessione
 * sono oggetti finti.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AdminControl - azioni dell'amministratore")
class AdminControlTest {

    @Mock private AzioniAdminModel_intf azioniModel;
    @Mock private UserModel_intf userModel;
    @Mock private ProductModel_intf productModel;
    @Mock private ServletConfig config;
    @Mock private ServletContext contesto;
    @Mock private RequestDispatcher dispatcher;
    /** Database delle immagini: IMGmodel ha metodi statici, quindi si sostituisce il suo DataSource. */
    @Mock private DataSource dsImmagini;
    @Mock private Connection connImmagini;
    @Mock private PreparedStatement psImmagini;

    private DataSource dsImmaginiOriginale;
    private AzioniAdminModel_intf azioniModelOriginale;
    private UserModel_intf userModelOriginale;
    private ProductModel_intf productModelOriginale;
    private AdminControl servlet;
    private final RispostaFinta risposta = new RispostaFinta();

    @BeforeEach
    void init() throws ServletException {
        azioniModelOriginale = AdminControl.model;
        userModelOriginale = AdminControl.userModel;
        productModelOriginale = AdminControl.productModel;
        AdminControl.model = azioniModel;
        AdminControl.userModel = userModel;
        AdminControl.productModel = productModel;
        dsImmaginiOriginale = JdbcMocks.sostituisciDataSource(IMGmodel.class, dsImmagini);

        lenient().when(config.getServletContext()).thenReturn(contesto);
        lenient().when(contesto.getRequestDispatcher(anyString())).thenReturn(dispatcher);
        servlet = new AdminControl();
        servlet.init(config);
    }

    @AfterEach
    void ripristinaModel() {
        AdminControl.model = azioniModelOriginale;
        AdminControl.userModel = userModelOriginale;
        AdminControl.productModel = productModelOriginale;
        JdbcMocks.sostituisciDataSource(IMGmodel.class, dsImmaginiOriginale);
    }

    /** Richiesta a /Admin con i parametri di tutte le azioni provate. */
    private static RichiestaFinta azione(String azione) {
        return new RichiestaFinta("", "/Admin")
                .parametro("action", azione)
                .parametro("id", "5")
                .parametro("sconto", "50");
    }

    /** Richiesta di un utente admin. */
    private static RichiestaFinta azioneDaAdmin(String azione) {
        RichiestaFinta richiesta = azione(azione);
        richiesta.sessione().con("userID", 1).con("adminRoles", true);
        return richiesta;
    }

    private void assertAccessoNegato() {
        assertAll(
                () -> verifyNoInteractions(azioniModel, userModel, productModel),
                () -> verify(risposta.get(), description("Chi non è admin va rimandato al login"))
                        .sendRedirect("/LoginRegistrazione.jsp"));
    }

    // Test 68a
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"impostaSconto", "visualizzaUtenti", "readallEditPrice"})
    @DisplayName("68a - azione admin senza login: nessun accesso al DB e redirect al login")
    void azioneAdmin_utenteAnonimo_nessunaModificaERedirect(String azione) throws Exception {
        RichiestaFinta richiesta = azione(azione);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAccessoNegato();
    }

    // Test 68b
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"impostaSconto", "visualizzaUtenti", "readallEditPrice"})
    @DisplayName("68b - azione admin con utente loggato non admin: nessun accesso al DB e redirect al login")
    void azioneAdmin_utenteNonAdmin_nessunaModificaERedirect(String azione) throws Exception {
        RichiestaFinta richiesta = azione(azione);
        richiesta.sessione().con("userID", 42).con("adminRoles", false);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAccessoNegato();
    }

    // Test 69
    // Il ruolo viene controllato prima di leggere l'azione: nella tabella di decisione l'azione è
    // indifferente, quindi basta un'azione per verificare che un admin superi il controllo.
    @Test
    @DisplayName("69 - impostaSconto con ruolo admin: lo sconto viene salvato")
    void azioneAdmin_utenteAdmin_azioneEseguita() throws Exception {
        when(azioniModel.modificaSconto(5, 50)).thenReturn(true);
        RichiestaFinta richiesta = azioneDaAdmin("impostaSconto");

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(azioniModel, description("Lo sconto deve essere salvato")).modificaSconto(5, 50),
                () -> verify(contesto, description("Si torna alla pagina dei prodotti"))
                        .getRequestDispatcher("/admin/modificaProdotto.jsp"),
                () -> verify(dispatcher).forward(richiesta.get(), risposta.get()));
    }

    // Test 69b
    @Test
    @DisplayName("69b - impostaSconto su un prodotto inesistente: pagina di errore, non la pagina dei prodotti")
    void impostaSconto_prodottoInesistente_paginaDiErrore() throws Exception {
        when(azioniModel.modificaSconto(5, 50)).thenReturn(false);
        RichiestaFinta richiesta = azioneDaAdmin("impostaSconto");

        servlet.doGet(richiesta.get(), risposta.get());

        assertScontoNonMostratoComeSalvato();
    }

    // Test 69c
    @Test
    @DisplayName("69c - impostaSconto con errore del database: pagina di errore, non la pagina dei prodotti")
    void impostaSconto_erroreDatabase_paginaDiErrore() throws Exception {
        when(azioniModel.modificaSconto(5, 50)).thenThrow(new SQLException("database non raggiungibile"));
        RichiestaFinta richiesta = azioneDaAdmin("impostaSconto");

        servlet.doGet(richiesta.get(), risposta.get());

        assertScontoNonMostratoComeSalvato();
    }

    // Test 69d
    @ParameterizedTest(name = "[{index}] azione \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"azioneInesistente"})
    @DisplayName("69d - azione mancante, vuota o sconosciuta: redirect alla pagina di errore Error.jsp")
    void azioneMancanteOSconosciuta_utenteAdmin_paginaDiErrore(String azione) throws Exception {
        RichiestaFinta richiesta = azioneDaAdmin(azione);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get(), description("La pagina di errore si chiama Error.jsp"))
                        .sendRedirect("/Error.jsp"),
                () -> verifyNoInteractions(azioniModel, userModel, productModel));
    }

    // Test 69e
    // Valori limite dello sconto: -1 e 101 sono appena fuori dall'intervallo 0-100; più un valore non numerico
    // e un id non numerico. Il controllo è sul server: una richiesta diretta salta i limiti del form.
    @ParameterizedTest(name = "[{index}] id {0}, sconto {1}")
    @CsvSource({"5, -1", "5, 101", "5, abc", "abc, 50"})
    @DisplayName("69e - impostaSconto con sconto fuori da 0-100 o non numerico: pagina di errore, niente salvato")
    void impostaSconto_valoreNonValido_paginaDiErroreSenzaDao(String id, String sconto) throws Exception {
        RichiestaFinta richiesta = azioneDaAdmin("impostaSconto").parametro("id", id).parametro("sconto", sconto);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get(), description("Uno sconto non valido porta alla pagina di errore"))
                        .sendRedirect("/Error.jsp"),
                () -> verifyNoInteractions(azioniModel));
    }

    // Test 69f
    // Una classe non valida per caso, sui campi del form di inserimento; gli altri campi sono validi.
    @ParameterizedTest(name = "[{index}] {0} = \"{1}\"")
    @CsvSource(value = {
            "nome, ''",
            "descrizione, '   '",
            "categoria, NULL",
            "colorazione, ''",
            "prezzo, 0",
            "prezzo, abc",
            "prezzo, Infinity",
            "grammatura, 0",
            "grammatura, Infinity",
            "QTAmagazzino, -1",
            "QTAmagazzino, 2.5",
            "percentualeSconto, 101",
            "unita, kg"
    }, nullValues = "NULL")
    @DisplayName("69f - inserisciProdotto con un campo mancante o non valido: ritorno al form, niente salvato")
    void inserisciProdotto_campoNonValido_ritornoAlFormSenzaDao(String campo, String valore) throws Exception {
        RichiestaFinta richiesta = formInserimento().parametro(campo, valore);

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(risposta.get(), description("Si torna al form di inserimento"))
                        .sendRedirect("/admin/InserisciProdotto.jsp"),
                () -> verifyNoInteractions(azioniModel));
    }

    // Test 69g
    // Valori limite validi del form: sconto 0 e 100, sconto lasciato vuoto (vale 0), giacenza 0.
    @ParameterizedTest(name = "[{index}] {0} = \"{1}\"")
    @CsvSource({"percentualeSconto, 0", "percentualeSconto, 100", "percentualeSconto, ''", "QTAmagazzino, 0"})
    @DisplayName("69g - inserisciProdotto con valori al limite: il prodotto viene passato al DAO")
    void inserisciProdotto_valoriAlLimite_prodottoPassatoAlDao(String campo, String valore) throws Exception {
        // Il DAO non inserisce, così la servlet non tocca le immagini del form multipart.
        when(azioniModel.inserisciProdotto(any())).thenReturn(false);
        RichiestaFinta richiesta = formInserimento().parametro(campo, valore);

        servlet.doGet(richiesta.get(), risposta.get());

        verify(azioniModel, description("I valori al limite sono validi")).inserisciProdotto(any());
    }

    /** Form di inserimento di un prodotto con tutti i campi validi. */
    private static RichiestaFinta formInserimento() {
        return azioneDaAdmin("inserisciProdotto")
                .parametro("nome", "Fondotinta fluido")
                .parametro("descrizione", "Copertura media")
                .parametro("prezzo", "19.90")
                .parametro("grammatura", "30")
                .parametro("unita", "ml")
                .parametro("categoria", "Viso")
                .parametro("subCategoria", "Fondotinta")
                .parametro("QTAmagazzino", "25")
                .parametro("percentualeSconto", "10")
                .parametro("colorazione", "Beige");
    }

    private void assertScontoNonMostratoComeSalvato() {
        assertAll(
                () -> verify(risposta.get(), description("Uno sconto non salvato porta alla pagina di errore"))
                        .sendRedirect("/Error.jsp"),
                () -> verify(dispatcher, never().description("La pagina dei prodotti non va mostrata"))
                        .forward(any(), any()));
    }

    // Test 69h
    @Test
    @DisplayName("69h - errore nel redirect al login: nessuna eccezione verso Tomcat e risposta 500")
    void azioneAdmin_redirectFallito_risposta500() throws Exception {
        doThrow(new IOException("connessione chiusa")).when(risposta.get()).sendRedirect(anyString());

        assertDoesNotThrow(() -> servlet.doPost(azione("impostaSconto").get(), risposta.get()),
                "L'errore non deve uscire dalla servlet (regola S1989 di SonarQube)");

        verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    // Test 69i
    // Le righe dei catch che prima stampavano lo stack trace ora scrivono nel log (regola S4507 di SonarQube).
    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource({"readallEditPrice, products, /admin/modificaProdotto.jsp",
                "visualizzaUtenti, listaUtenti, /admin/visualizzaUtenti.jsp"})
    @DisplayName("69i - errore del database negli elenchi: nessuna eccezione, nessun elenco e ritorno alla pagina")
    void elenchiAdmin_erroreDatabase_nessunElenco(String azione, String attributo, String pagina) throws Exception {
        SQLException errore = new SQLException("database non raggiungibile");
        lenient().when(productModel.doRetrieveByCat("all", "ID")).thenThrow(errore);
        lenient().when(userModel.getUtenti()).thenThrow(errore);
        RichiestaFinta richiesta = azioneDaAdmin(azione);

        assertDoesNotThrow(() -> servlet.doGet(richiesta.get(), risposta.get()));

        assertAll(
                () -> assertNull(richiesta.sessione().attributo(attributo), "Nessun elenco in sessione"),
                () -> verify(risposta.get()).sendRedirect(pagina));
    }

    // --- Inserimento riuscito e salvataggio delle immagini ---

    private static final int ID_GENERATO = 77;
    private static final byte[] IMMAGINE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

    /** Il DAO inserisce il prodotto e scrive nel bean l'id generato dal database. */
    private void prodottoInserito() throws SQLException {
        when(azioniModel.inserisciProdotto(any())).thenAnswer(inv -> {
            inv.<ProductBean>getArgument(0).setID(ID_GENERATO);
            return true;
        });
    }

    /** Parte del form multipart: un file con i byte indicati, oppure vuota se nessun file è stato scelto. */
    private static Part parte(byte[] contenuto) throws IOException {
        Part parte = mock(Part.class);
        lenient().when(parte.getSize()).thenReturn((long) contenuto.length);
        lenient().when(parte.getInputStream()).thenReturn(new ByteArrayInputStream(contenuto));
        return parte;
    }

    /** Il form con l'immagine principale scelta e la secondaria lasciata vuota. */
    private static RichiestaFinta formConImmagine() throws Exception {
        RichiestaFinta richiesta = formInserimento();
        Part principale = parte(IMMAGINE);
        Part secondaria = parte(new byte[0]);
        when(richiesta.get().getPart("immagine1")).thenReturn(principale);
        // Se la prima immagine non si salva, la seconda non viene nemmeno letta (69k).
        lenient().when(richiesta.get().getPart("immagine2")).thenReturn(secondaria);
        return richiesta;
    }

    // Test 69j
    @Test
    @DisplayName("69j - inserisciProdotto riuscito: immagine scelta salvata con l'id generato, vuota ignorata, scheda del prodotto")
    void inserisciProdotto_riuscito_immaginiSalvateERedirectAllaScheda() throws Exception {
        prodottoInserito();
        when(dsImmagini.getConnection()).thenReturn(connImmagini);
        when(connImmagini.prepareStatement(anyString())).thenReturn(psImmagini);
        RichiestaFinta richiesta = formConImmagine();

        servlet.doPost(richiesta.get(), risposta.get());

        assertAll(
                () -> verify(psImmagini).setBinaryStream(eq(1), any(InputStream.class), eq((long) IMMAGINE.length)),
                () -> verify(psImmagini).setString(2, "principale"),
                () -> verify(psImmagini).setInt(3, ID_GENERATO),
                () -> verify(psImmagini, times(1).description("La seconda immagine non è stata scelta"))
                        .executeUpdate(),
                () -> verify(risposta.get(), description("Si va alla scheda del nuovo prodotto"))
                        .sendRedirect("/?action=read&ProductID=" + ID_GENERATO));
    }

    // Test 69k
    @Test
    @DisplayName("69k - prodotto inserito ma immagine non salvata: risposta 500, non la scheda del prodotto")
    void inserisciProdotto_immagineNonSalvata_risposta500() throws Exception {
        prodottoInserito();
        when(dsImmagini.getConnection()).thenThrow(new SQLException("database non raggiungibile"));
        RichiestaFinta richiesta = formConImmagine();

        assertDoesNotThrow(() -> servlet.doPost(richiesta.get(), risposta.get()));

        assertAll(
                () -> verify(risposta.get(), description("L'admin deve sapere che l'immagine manca"))
                        .sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR),
                () -> verify(risposta.get(), never()).sendRedirect(anyString()));
    }

    // Test 69l
    @Test
    @DisplayName("69l - inserisciProdotto con errore del database: ritorno al form e nessuna immagine salvata")
    void inserisciProdotto_erroreDatabase_ritornoAlForm() throws Exception {
        when(azioniModel.inserisciProdotto(any())).thenThrow(new SQLException("database non raggiungibile"));

        assertDoesNotThrow(() -> servlet.doGet(formInserimento().get(), risposta.get()));

        assertAll(
                () -> verify(risposta.get()).sendRedirect("/admin/InserisciProdotto.jsp"),
                () -> verifyNoInteractions(dsImmagini));
    }

    // Test 69m
    @Test
    @DisplayName("69m - readallEditPrice: tutti i prodotti in sessione e pagina della modifica dei prezzi")
    void readallEditPrice_prodottiLetti_inSessione() throws Exception {
        ArrayList<ProductBean> prodotti = new ArrayList<>(List.of(new ProductBean()));
        when(productModel.doRetrieveByCat("all", "ID")).thenReturn(prodotti);
        RichiestaFinta richiesta = azioneDaAdmin("readallEditPrice");

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> assertSame(prodotti, richiesta.sessione().attributo("products")),
                () -> verify(risposta.get()).sendRedirect("/admin/modificaProdotto.jsp"));
    }

    // Test 69n
    @Test
    @DisplayName("69n - visualizzaUtenti: elenco degli utenti in sessione e pagina degli utenti")
    void visualizzaUtenti_utentiLetti_inSessione() throws Exception {
        ArrayList<UserBean> utenti = new ArrayList<>(List.of(new UserBean()));
        when(userModel.getUtenti()).thenReturn(utenti);
        RichiestaFinta richiesta = azioneDaAdmin("visualizzaUtenti");

        servlet.doGet(richiesta.get(), risposta.get());

        assertAll(
                () -> assertSame(utenti, richiesta.sessione().attributo("listaUtenti")),
                () -> verify(risposta.get()).sendRedirect("/admin/visualizzaUtenti.jsp"));
    }

    // Test 69o
    // Il form del sito manda sempre le due parti, anche vuote (69j); una richiesta scritta a mano può ometterle.
    @Test
    @DisplayName("69o - inserisciProdotto senza le immagini nella richiesta: prodotto inserito, nessuna immagine, scheda del prodotto")
    void inserisciProdotto_immaginiAssenti_prodottoInseritoSenzaImmagini() throws Exception {
        prodottoInserito();
        // getPart restituisce null: la richiesta non contiene i campi immagine1 e immagine2.
        RichiestaFinta richiesta = formInserimento();

        assertDoesNotThrow(() -> servlet.doPost(richiesta.get(), risposta.get()));

        assertAll(
                () -> verifyNoInteractions(dsImmagini),
                () -> verify(risposta.get(), description("Si va alla scheda del nuovo prodotto"))
                        .sendRedirect("/?action=read&ProductID=" + ID_GENERATO));
    }
}
