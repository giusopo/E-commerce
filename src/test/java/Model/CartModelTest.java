package Model;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.description;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import javax.sql.DataSource;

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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import Model.Bean.ProductBean;
import testutil.JdbcMocks;
import testutil.JdbcMocks.ChiamataDao;

/**
 * Test 20-26f del piano: carrello salvato nel database.
 *
 * Le guardie (tipo di query, numero di righe, valori catturati) sono controllate per prime;
 * gli altri controlli, indipendenti tra loro, sono raccolti in assertAll.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CartModel - carrello salvato nel database")
class CartModelTest {

    private static final int ID_ORDINE = 5;
    private static final int ID_UTENTE = 30;
    private static final int ID_PRODOTTO = 12;
    private static final String INDIRIZZO = "Via Roma 1, Salerno";

    @Mock private DataSource dataSource;
    @Mock private Connection connection;
    @Mock private PreparedStatement statement;

    // Uno statement per ognuno dei quattro passi di confermaOrdine.
    @Mock private PreparedStatement prezziStatement;
    @Mock private PreparedStatement giacenzaStatement;
    @Mock private PreparedStatement ordineStatement;
    @Mock private PreparedStatement carrelloStatement;
    /** Chiavi generate dall'INSERT del nuovo carrello. */
    @Mock private ResultSet chiaviNuovoCarrello;

    private static final int ID_NUOVO_CARRELLO = 6;

    private CartModel model;
    private DataSource dataSourceOriginale;

    @BeforeEach
    void setUp() throws SQLException {
        lenient().when(dataSource.getConnection()).thenReturn(connection);
        dataSourceOriginale = JdbcMocks.sostituisciDataSource(CartModel.class, dataSource);
        model = new CartModel();
    }

    @AfterEach
    void ripristinaDataSource() {
        JdbcMocks.sostituisciDataSource(CartModel.class, dataSourceOriginale);
    }

    // Test 20
    @Test
    @DisplayName("20 - addProduct con prodotto già nel carrello aumenta la quantità della riga di qta, senza subquery")
    void addProduct_giaPresente_eseguiUpdate() throws SQLException {
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        model.addProduct(ID_ORDINE, prodotto(ID_PRODOTTO, 9.90, 0, 1), true, 2);

        String sql = sqlPreparato();
        // Guardia: se la query non è l'UPDATE, controllarne i parametri non ha senso.
        assertTrue(sql.startsWith("UPDATE contiene"), "Atteso un UPDATE su contiene, trovato: " + sql);
        assertAll(
            () -> assertTrue(sql.contains("QTAordinata = QTAordinata + ?"),
                    "L'UPDATE deve aumentare la quantità della riga: " + sql),
            // Una subquery sulla tabella che si aggiorna non è accettata da MySQL (errore 1093).
            () -> assertFalse(sql.contains("SELECT"), "L'UPDATE non deve contenere una subquery: " + sql),
            () -> verify(statement).setInt(1, 2),
            () -> verify(statement).setInt(2, ID_ORDINE),
            () -> verify(statement).setInt(3, ID_PRODOTTO),
            () -> verify(statement, times(3)).setInt(anyInt(), anyInt()),
            () -> verify(statement).executeUpdate());
    }

    // Test 21
    @Test
    @DisplayName("21 - addProduct con prodotto nuovo esegue l'INSERT con la quantità indicata")
    void addProduct_nuovo_eseguiInsertConQuantita() throws SQLException {
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        model.addProduct(ID_ORDINE, prodotto(ID_PRODOTTO, 9.90, 0, 0), false, 3);

        String sql = sqlPreparato();
        // Guardia: se la query non è l'INSERT, controllarne i parametri non ha senso.
        assertTrue(sql.startsWith("INSERT INTO `contiene`"), "Atteso un INSERT su contiene, trovato: " + sql);
        assertAll(
            () -> verify(statement).setInt(1, ID_ORDINE),
            () -> verify(statement).setInt(2, ID_PRODOTTO),
            () -> verify(statement).setInt(3, 3),
            () -> verify(statement, times(3)).setInt(anyInt(), anyInt()),
            () -> verify(statement).executeUpdate());
    }

    // Test 22
    @ParameterizedTest(quoteTextArguments = false, name = "[{index}] isUltimo={0} → {1}")
    @CsvSource({
        "true,  DELETE FROM contiene, DELETE FROM",
        "false, UPDATE contiene,      QTAordinata = QTAordinata - 1"
    })
    @DisplayName("22 - deleteProduct esegue DELETE sull'ultimo pezzo, altrimenti toglie 1 alla quantità senza subquery")
    void deleteProduct_ultimoONonUltimo_deleteOppureUpdate(boolean isUltimo, String inizioQuery,
            String operazione) throws SQLException {
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        model.deleteProduct(ID_ORDINE, prodotto(ID_PRODOTTO, 9.90, 0, 1), isUltimo);

        String sql = sqlPreparato();
        // Guardia: se il tipo di query è sbagliato, controllarne contenuto e parametri non ha senso.
        assertTrue(sql.startsWith(inizioQuery), "Atteso " + inizioQuery + ", trovato: " + sql);
        assertAll(
            () -> assertTrue(sql.contains(operazione), "La query deve contenere '" + operazione + "': " + sql),
            () -> assertFalse(sql.contains("SELECT"), "La query non deve contenere una subquery: " + sql),
            () -> verify(statement).setInt(1, ID_ORDINE),
            () -> verify(statement).setInt(2, ID_PRODOTTO),
            () -> verify(statement, times(2)).setInt(anyInt(), anyInt()),
            () -> verify(statement).executeUpdate());
    }

    // Test 23
    @Test
    @DisplayName("23 - getProducts copia nei bean i campi di ogni riga, quantità ordinata compresa")
    void getProducts_righePresenti_prodottiMappati() throws SQLException {
        ResultSet righe = JdbcMocks.resultSet(List.of(
            Map.<String, Object>of("ID", 7, "nome", "Rossetto opaco", "descrizione", "Lunga tenuta", "categoria", "labbra",
                   "prezzo", 12.99, "grammatura", 3.5, "QTAmagazzino", 40, "percentualeSconto", 10,
                   "colorazione", "rosso", "QTAordinata", 2),
            Map.<String, Object>of("ID", 8, "nome", "Mascara volume", "prezzo", 8.50, "QTAordinata", 1)));
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(righe);

        List<ProductBean> prodotti = model.getProducts(ID_UTENTE);

        // Guardia: prodotti.get(0) e prodotti.get(1) richiedono due elementi.
        assertEquals(2, prodotti.size(), "Attesi due prodotti, uno per riga");
        ProductBean primo = prodotti.get(0);
        ProductBean secondo = prodotti.get(1);
        assertAll(
            () -> verify(statement).setInt(1, ID_UTENTE),
            () -> assertEquals(7, primo.getID(), "ID"),
            () -> assertEquals("Rossetto opaco", primo.getNome(), "nome"),
            () -> assertEquals("Lunga tenuta", primo.getDescrizione(), "descrizione"),
            () -> assertEquals("labbra", primo.getCategoria(), "categoria"),
            () -> assertEquals("rosso", primo.getColorazione(), "colorazione"),
            () -> assertEquals(12.99, primo.getPrezzo(), 0.0001, "prezzo"),
            () -> assertEquals(3.5, primo.getGrammatura(), 0.0001, "grammatura"),
            () -> assertEquals(40, primo.getQTA_magazzino(), "quantità in magazzino"),
            () -> assertEquals(10, primo.getPercentualeSconto(), "percentuale di sconto"),
            () -> assertEquals(2, primo.getQTA_ordinata(), "quantità ordinata"),
            () -> assertEquals(8, secondo.getID(), "ID del secondo prodotto"),
            () -> assertEquals(8.50, secondo.getPrezzo(), 0.0001, "prezzo del secondo prodotto"),
            () -> assertEquals(1, secondo.getQTA_ordinata(), "quantità ordinata del secondo prodotto"),
            () -> verify(righe, description("Il ResultSet letto va chiuso")).close());
    }

    // Test 23b
    @Test
    @DisplayName("23b - getProducts con il carrello vuoto restituisce una lista vuota")
    void getProducts_nessunaRiga_listaVuota() throws SQLException {
        ResultSet nessunaRiga = JdbcMocks.resultSet(List.of());
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(nessunaRiga);

        List<ProductBean> prodotti = model.getProducts(ID_UTENTE);

        assertAll(
            () -> verify(statement).setInt(1, ID_UTENTE),
            () -> assertTrue(prodotti.isEmpty(), "Senza righe il carrello deve essere vuoto"));
    }

    // Test 24
    @ParameterizedTest(quoteTextArguments = false, name = "[{index}] sconto {0}% → prezzi {1} e {2}, totale {3}")
    @CsvSource({
        "0,   10.00, 4.50, 39.00",
        "50,  5.00,  2.25, 19.50",
        "100, 0.00,  0.00, 0.00"
    })
    @DisplayName("24 - confermaOrdine applica lo sconto al prezzo fatturato e calcola il totale")
    void confermaOrdine_scontiDiversi_totaleEPrezziCorretti(int sconto, double prezzoA, double prezzoB,
            double totale) throws SQLException {
        preparaConfermaOrdine();
        // 3 pezzi da 10,00 € e 2 pezzi da 4,50 €.
        List<ProductBean> carrello = List.of(prodotto(1, 10.00, sconto, 3), prodotto(2, 4.50, sconto, 2));

        LocalDate prima = LocalDate.now();
        model.confermaOrdine(INDIRIZZO, ID_ORDINE, ID_UTENTE, carrello);
        LocalDate dopo = LocalDate.now();

        // Guardia: servono i due prezzi catturati per poterli confrontare.
        ArgumentCaptor<Double> prezzi = ArgumentCaptor.forClass(Double.class);
        verify(prezziStatement, times(2)).setDouble(eq(1), prezzi.capture());
        ArgumentCaptor<Double> prezzoTotale = ArgumentCaptor.forClass(Double.class);
        // Guardia: serve il totale catturato per poterlo confrontare.
        verify(ordineStatement).setDouble(eq(1), prezzoTotale.capture());
        // Guardia: serve la data di inoltro passata al DB per confrontarla con quella di oggi.
        ArgumentCaptor<String> data = ArgumentCaptor.forClass(String.class);
        verify(ordineStatement).setString(eq(3), data.capture());
        assertAll(
            () -> assertEquals(prezzoA, prezzi.getAllValues().get(0), 0.0001, "Prezzo fatturato del primo prodotto"),
            () -> assertEquals(prezzoB, prezzi.getAllValues().get(1), 0.0001, "Prezzo fatturato del secondo prodotto"),
            () -> verify(prezziStatement, times(2).description("Ogni prezzo appartiene all'ordine confermato"))
                    .setInt(2, ID_ORDINE),
            () -> verify(prezziStatement, description("prezzo del primo prodotto")).setInt(3, 1),
            () -> verify(prezziStatement, description("prezzo del secondo prodotto")).setInt(3, 2),
            () -> assertEquals(totale, prezzoTotale.getValue(), 0.0001, "Totale dell'ordine"),
            () -> verify(prezziStatement, times(2)).executeUpdate(),
            () -> verify(ordineStatement, description("IVA del 20%")).setInt(2, 20),
            () -> {
                // Intervallo e non uguaglianza: il test resta ripetibile anche se gira a mezzanotte.
                LocalDate inoltro = LocalDate.parse(data.getValue());
                assertFalse(inoltro.isBefore(prima) || inoltro.isAfter(dopo),
                        "La data di inoltro deve essere quella di oggi: " + data.getValue());
            },
            () -> verify(ordineStatement).setString(4, INDIRIZZO),
            () -> verify(ordineStatement).setInt(5, ID_ORDINE),
            () -> verify(ordineStatement).executeUpdate());
    }

    // Test 24b
    @Test
    @DisplayName("24b - confermaOrdine riuscito conferma la transazione con commit e ripristina l'autocommit")
    void confermaOrdine_ordineValido_transazioneConfermata() throws SQLException {
        preparaConfermaOrdine();

        model.confermaOrdine(INDIRIZZO, ID_ORDINE, ID_UTENTE, List.of(prodotto(1, 10.00, 0, 3)));

        InOrder ordine = inOrder(connection, carrelloStatement);
        assertAll(
            () -> verify(connection, never().description("Un ordine riuscito non va annullato")).rollback(),
            // Il commit arriva dopo l'ultimo passo, poi l'autocommit torna attivo (InOrder non accetta description).
            () -> {
                ordine.verify(connection).setAutoCommit(false);
                ordine.verify(carrelloStatement).executeUpdate();
                ordine.verify(connection).commit();
                ordine.verify(connection).setAutoCommit(true);
            });
    }

    // Test 24c
    @Test
    @DisplayName("24c - confermaOrdine toglie dalla giacenza di ogni prodotto la quantità ordinata, solo se basta")
    void confermaOrdine_giacenzaSufficiente_giacenzaDiminuita() throws SQLException {
        preparaConfermaOrdine();

        model.confermaOrdine(INDIRIZZO, ID_ORDINE, ID_UTENTE,
                List.of(prodotto(1, 10.00, 0, 3), prodotto(2, 4.50, 0, 2)));

        // Guardia: la condizione sulla giacenza deve essere nella query, altrimenti potrebbe diventare negativa.
        // tre query con prepareStatement(sql); l'INSERT del carrello usa l'overload con le chiavi generate
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection, times(3)).prepareStatement(sql.capture());
        String queryGiacenza = sql.getAllValues().stream().filter(q -> q.startsWith("UPDATE prodotto"))
                .findFirst().orElse("");
        assertTrue(queryGiacenza.contains("QTAmagazzino >= ?"),
                "La giacenza va diminuita solo se basta: " + queryGiacenza);
        assertAll(
            () -> verify(giacenzaStatement, description("3 pezzi del prodotto 1")).setInt(1, 3),
            () -> verify(giacenzaStatement, description("prodotto 1")).setInt(2, 1),
            () -> verify(giacenzaStatement, description("bastano almeno 3 pezzi del prodotto 1")).setInt(3, 3),
            () -> verify(giacenzaStatement, description("2 pezzi del prodotto 2")).setInt(1, 2),
            () -> verify(giacenzaStatement, description("prodotto 2")).setInt(2, 2),
            () -> verify(giacenzaStatement, description("bastano almeno 2 pezzi del prodotto 2")).setInt(3, 2),
            () -> verify(giacenzaStatement, times(2)).executeUpdate());
    }

    // Test 24d
    @Test
    @DisplayName("24d - confermaOrdine restituisce l'id del nuovo carrello generato dal database")
    void confermaOrdine_ordineValido_idNuovoCarrelloRestituito() throws SQLException {
        preparaConfermaOrdine();

        int nuovoCarrello = model.confermaOrdine(INDIRIZZO, ID_ORDINE, ID_UTENTE, List.of(prodotto(1, 10.00, 0, 3)));

        assertAll(
            () -> assertEquals(ID_NUOVO_CARRELLO, nuovoCarrello, "Id del nuovo carrello"),
            () -> verify(chiaviNuovoCarrello, description("Il ResultSet delle chiavi va chiuso")).close());
    }

    // Test 25
    @Test
    @DisplayName("25 - confermaOrdine con carrello vuoto salva totale 0 e crea comunque il nuovo carrello")
    void confermaOrdine_carrelloVuoto_totaleZeroENuovoCarrello() throws SQLException {
        preparaConfermaOrdine();

        model.confermaOrdine(INDIRIZZO, ID_ORDINE, ID_UTENTE, List.of());

        assertAll(
            () -> verify(prezziStatement, never().description("Senza prodotti non si scrivono prezzi"))
                    .executeUpdate(),
            () -> verify(giacenzaStatement, never().description("Senza prodotti la giacenza non cambia"))
                    .executeUpdate(),
            () -> verify(ordineStatement, description("Il totale di un carrello vuoto deve essere 0"))
                    .setDouble(1, 0.0),
            () -> verify(ordineStatement, description("L'ordine deve essere confermato")).executeUpdate(),
            () -> verify(carrelloStatement, description("Il nuovo carrello deve appartenere all'utente"))
                    .setInt(1, ID_UTENTE),
            () -> verify(carrelloStatement, description("Il nuovo carrello deve essere creato")).executeUpdate());
    }

    // Test 26
    @Test
    @DisplayName("26 - confermaOrdine annulla i prezzi già scritti se la conferma dell'ordine fallisce")
    void confermaOrdine_erroreSecondoPasso_nessunaModificaParziale() throws SQLException {
        preparaConfermaOrdine();
        when(ordineStatement.executeUpdate()).thenThrow(new SQLException("errore simulato sulla conferma"));
        List<ProductBean> carrello = List.of(prodotto(1, 10.00, 0, 3), prodotto(2, 4.50, 0, 2));

        // Guardia: le verifiche sulla transazione hanno senso solo se il metodo è fallito.
        assertThrows(SQLException.class,
                () -> model.confermaOrdine(INDIRIZZO, ID_ORDINE, ID_UTENTE, carrello),
                "L'errore deve arrivare al chiamante");

        InOrder ordine = inOrder(connection, prezziStatement);
        assertAll(
            () -> verify(connection, description("I prezzi già scritti devono essere annullati con rollback()"))
                    .rollback(),
            () -> verify(connection, never().description("Un ordine fallito non deve essere confermato con commit()"))
                    .commit(),
            () -> verify(carrelloStatement, never().description("Dopo l'errore non va creato un nuovo carrello"))
                    .executeUpdate(),
            // La transazione va aperta prima di scrivere i prezzi (InOrder non accetta description).
            () -> {
                ordine.verify(connection).setAutoCommit(false);
                ordine.verify(prezziStatement, times(2)).executeUpdate();
            });
    }

    // Test 26g
    // Valore limite della giacenza: il prodotto 2 ne ha meno della quantità ordinata, quindi l'UPDATE
    // condizionato non modifica righe. L'ordine non va confermato e i prezzi già scritti vanno annullati.
    @Test
    @DisplayName("26g - confermaOrdine con giacenza insufficiente: errore, rollback e nessun nuovo carrello")
    void confermaOrdine_giacenzaInsufficiente_nessunaModifica() throws SQLException {
        preparaConfermaOrdine();
        when(giacenzaStatement.executeUpdate()).thenReturn(1, 0);
        List<ProductBean> carrello = List.of(prodotto(1, 10.00, 0, 3), prodotto(2, 4.50, 0, 2));

        // Guardia: le verifiche sulla transazione hanno senso solo se il metodo è fallito.
        SQLException errore = assertThrows(SQLException.class,
                () -> model.confermaOrdine(INDIRIZZO, ID_ORDINE, ID_UTENTE, carrello),
                "La giacenza insufficiente deve arrivare al chiamante come errore");
        assertAll(
            () -> assertTrue(errore.getMessage().endsWith("prodotto 2"), "L'errore indica il prodotto: " + errore.getMessage()),
            () -> verify(connection, description("Prezzi e giacenza già scritti vanno annullati")).rollback(),
            () -> verify(connection, never().description("L'ordine non va confermato")).commit(),
            () -> verify(ordineStatement, never().description("L'ordine non va chiuso")).executeUpdate(),
            () -> verify(carrelloStatement, never().description("Non va creato un nuovo carrello")).executeUpdate());
    }

    // Test 26h
    @Test
    @DisplayName("26h - confermaOrdine senza l'id del nuovo carrello: errore e rollback, la sessione non riceverebbe un carrello valido")
    void confermaOrdine_idNuovoCarrelloMancante_rollback() throws SQLException {
        preparaConfermaOrdine();
        when(chiaviNuovoCarrello.next()).thenReturn(false);

        // Guardia: le verifiche sulla transazione hanno senso solo se il metodo è fallito.
        assertThrows(SQLException.class,
                () -> model.confermaOrdine(INDIRIZZO, ID_ORDINE, ID_UTENTE, List.of(prodotto(1, 10.00, 0, 3))),
                "Senza l'id del nuovo carrello la conferma deve fallire");
        assertAll(
            () -> verify(connection, description("L'ordine va annullato")).rollback(),
            () -> verify(connection, never().description("L'ordine non va confermato")).commit());
    }

    // Classe [error] della partizione per categorie: la connessione fallita si prova una volta per ognuno dei
    // tre metodi che chiudevano le risorse a mano, prima di passare a try-with-resources.
    static Stream<Arguments> metodi() {
        ProductBean prodotto = prodotto(ID_PRODOTTO, 9.90, 0, 1);
        return Stream.of(
            chiamata("addProduct", m -> m.addProduct(ID_ORDINE, prodotto, false, 1)),
            chiamata("deleteProduct", m -> m.deleteProduct(ID_ORDINE, prodotto, true)),
            chiamata("getProducts", m -> m.getProducts(ID_UTENTE)));
    }

    // Test 26b
    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("metodi")
    @DisplayName("26b - se la connessione al database fallisce, addProduct, deleteProduct e getProducts propagano la SQLException")
    void metodi_connessioneFallita_lancianoSQLException(ChiamataDao<CartModel> chiamata) throws SQLException {
        doThrow(new SQLException("database non raggiungibile")).when(dataSource).getConnection();

        assertThrows(SQLException.class, () -> chiamata.esegui(model),
                "Dovrebbe propagare la SQLException, non una NullPointerException");
    }

    // Test 26c
    // Categoria "chiamata riuscita" per la chiusura delle risorse, sugli stessi tre metodi.
    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("metodi")
    @DisplayName("26c - dopo una chiamata riuscita addProduct, deleteProduct e getProducts chiudono statement e connessione")
    void metodi_chiamataRiuscita_risorseChiuse(ChiamataDao<CartModel> chiamata) throws SQLException {
        ResultSet nessunaRiga = JdbcMocks.resultSet(List.of());
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        // Solo getProducts esegue una query di lettura; addProduct e deleteProduct usano executeUpdate.
        lenient().when(statement.executeQuery()).thenReturn(nessunaRiga);

        chiamata.esegui(model);

        assertAll(
            () -> verify(statement, description("Lo statement va chiuso")).close(),
            () -> verify(connection, description("La connessione va chiusa")).close());
    }

    // Test 26d
    // Categoria "query fallita": statement e connessione sono già aperti quando la query lancia l'errore.
    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("metodi")
    @DisplayName("26d - se la query fallisce, l'errore arriva al chiamante e statement e connessione vengono chiusi")
    void metodi_queryFallita_errorePropagatoERisorseChiuse(ChiamataDao<CartModel> chiamata) throws SQLException {
        SQLException errore = new SQLException("query fallita");
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        // Ogni metodo usa solo uno dei due: addProduct e deleteProduct scrivono, getProducts legge.
        lenient().when(statement.executeUpdate()).thenThrow(errore);
        lenient().when(statement.executeQuery()).thenThrow(errore);

        // Guardia: le verifiche sulla chiusura hanno senso solo se il metodo è fallito con l'errore della query.
        SQLException lanciata = assertThrows(SQLException.class, () -> chiamata.esegui(model),
                "L'errore della query deve arrivare al chiamante");
        assertAll(
            () -> assertSame(errore, lanciata, "L'errore della query non deve essere sostituito da un altro"),
            () -> verify(statement, description("Lo statement della query fallita va chiuso")).close(),
            () -> verify(connection, description("La connessione va chiusa")).close());
    }

    // Test 26e
    // Categoria "chiusura dello statement fallita": close() dello statement lancia un errore, una volta dopo
    // una query riuscita (26e) e una dopo una query fallita (26f). La connessione va chiusa in entrambi i casi.
    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("metodi")
    @DisplayName("26e - se dopo una query riuscita fallisce la chiusura dello statement, l'errore arriva al chiamante e la connessione viene chiusa")
    void metodi_chiusuraStatementFallita_errorePropagatoEConnessioneChiusa(ChiamataDao<CartModel> chiamata)
            throws SQLException {
        SQLException erroreChiusura = new SQLException("chiusura dello statement fallita");
        ResultSet nessunaRiga = JdbcMocks.resultSet(List.of());
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        // Solo getProducts esegue una query di lettura; addProduct e deleteProduct usano executeUpdate.
        lenient().when(statement.executeQuery()).thenReturn(nessunaRiga);
        doThrow(erroreChiusura).when(statement).close();

        // Guardia: la verifica sulla connessione ha senso solo se il metodo è fallito.
        SQLException lanciata = assertThrows(SQLException.class, () -> chiamata.esegui(model),
                "L'errore della chiusura deve arrivare al chiamante");
        assertAll(
            () -> assertSame(erroreChiusura, lanciata, "Deve arrivare l'errore della chiusura dello statement"),
            () -> verify(connection, description("La connessione va chiusa anche se la chiusura dello statement fallisce"))
                    .close());
    }

    // Test 26f
    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("metodi")
    @DisplayName("26f - se falliscono la query e poi la chiusura dello statement, arriva al chiamante l'errore della query e la connessione viene chiusa")
    void metodi_queryEChiusuraStatementFallite_erroreDellaQueryPropagato(ChiamataDao<CartModel> chiamata)
            throws SQLException {
        SQLException erroreQuery = new SQLException("query fallita");
        SQLException erroreChiusura = new SQLException("chiusura dello statement fallita");
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        // Ogni metodo usa solo uno dei due: addProduct e deleteProduct scrivono, getProducts legge.
        lenient().when(statement.executeUpdate()).thenThrow(erroreQuery);
        lenient().when(statement.executeQuery()).thenThrow(erroreQuery);
        doThrow(erroreChiusura).when(statement).close();

        // Guardia: le verifiche sugli errori hanno senso solo se il metodo è fallito.
        SQLException lanciata = assertThrows(SQLException.class, () -> chiamata.esegui(model),
                "L'errore deve arrivare al chiamante");
        assertAll(
            () -> assertSame(erroreQuery, lanciata, "L'errore della query non deve essere sostituito da quello della chiusura"),
            () -> assertTrue(List.of(lanciata.getSuppressed()).contains(erroreChiusura),
                    "L'errore della chiusura va conservato tra i soppressi"),
            () -> verify(connection, description("La connessione va chiusa")).close());
    }

    private static Arguments chiamata(String metodo, ChiamataDao<CartModel> chiamata) {
        return Arguments.of(Named.of(metodo, chiamata));
    }

    /**
     * Collega ogni query di confermaOrdine al suo statement. La giacenza basta (l'UPDATE modifica una riga)
     * e il database restituisce l'id del nuovo carrello.
     */
    private void preparaConfermaOrdine() throws SQLException {
        lenient().when(connection.prepareStatement(startsWith("UPDATE contiene"))).thenReturn(prezziStatement);
        lenient().when(connection.prepareStatement(startsWith("UPDATE prodotto"))).thenReturn(giacenzaStatement);
        lenient().when(connection.prepareStatement(startsWith("UPDATE ordine"))).thenReturn(ordineStatement);
        lenient().when(connection.prepareStatement(startsWith("INSERT INTO ordine"), eq(Statement.RETURN_GENERATED_KEYS)))
                .thenReturn(carrelloStatement);
        lenient().when(giacenzaStatement.executeUpdate()).thenReturn(1);
        lenient().when(carrelloStatement.getGeneratedKeys()).thenReturn(chiaviNuovoCarrello);
        lenient().when(chiaviNuovoCarrello.next()).thenReturn(true);
        lenient().when(chiaviNuovoCarrello.getInt(1)).thenReturn(ID_NUOVO_CARRELLO);
    }

    /** Guardia: verifica che sia stata preparata una sola query e la restituisce. */
    private String sqlPreparato() throws SQLException {
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        return sql.getValue();
    }

    private static ProductBean prodotto(int id, double prezzo, int sconto, int quantita) {
        ProductBean bean = new ProductBean();
        bean.setID(id);
        bean.setNome("Prodotto " + id);
        bean.setPrezzo(prezzo);
        bean.setPercentualeSconto(sconto);
        bean.setQTA_ordinata(quantita);
        return bean;
    }
}
