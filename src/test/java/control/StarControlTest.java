package control;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static testutil.JdbcMocks.resultSet;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Date;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import Model.ProductModel;
import testutil.JdbcMocks;
import testutil.ServletMocks.RichiestaFinta;
import testutil.ServletMocks.RispostaFinta;

/**
 * Test 83-83d di pianoTest.md: votazioni dei prodotti in JSON (StarControl). Categorie: catalogo vuoto,
 * con prodotti recensiti e non, oppure database non raggiungibile; risposta scritta oppure scrittura
 * fallita. La servlet crea da sé il
 * suo ProductModel, quindi si sostituisce il DataSource del DAO come in ProductModelTest.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("StarControl - votazioni dei prodotti in JSON")
class StarControlTest {

    @Mock private DataSource ds;
    @Mock private Connection conn;
    @Mock private PreparedStatement ps;

    private DataSource dsOriginale;
    private final StarControl servlet = new StarControl();
    private final RispostaFinta risposta = new RispostaFinta();

    @BeforeEach
    void init() {
        dsOriginale = JdbcMocks.sostituisciDataSource(ProductModel.class, ds);
    }

    @AfterEach
    void ripristinaDataSource() {
        JdbcMocks.sostituisciDataSource(ProductModel.class, dsOriginale);
    }

    /** La servlet non legge parametri: basta una richiesta a /StarControl. */
    private static HttpServletRequest richiesta() {
        return new RichiestaFinta("", "/StarControl").get();
    }

    /** Il database risponde con un catalogo vuoto, sia ai prodotti sia alle votazioni. */
    private void catalogoVuoto() throws SQLException {
        when(ds.getConnection()).thenReturn(conn);
        when(conn.prepareStatement(anyString())).thenReturn(ps);
        lenient().when(ps.executeQuery()).thenAnswer(inv -> resultSet(List.of()));
    }

    // Test 83
    @Test
    @DisplayName("83 - catalogo vuoto: risposta JSON con un array vuoto")
    void votazioni_catalogoVuoto_arrayVuoto() throws SQLException {
        catalogoVuoto();

        servlet.doGet(richiesta(), risposta.get());

        assertAll(
                () -> verify(risposta.get()).setContentType("application/json"),
                () -> assertEquals("[]", risposta.testo()));
    }

    // Test 83b
    @Test
    @DisplayName("83b - database non raggiungibile: errore nel log e risposta 500")
    void votazioni_erroreDatabase_risposta500() throws Exception {
        when(ds.getConnection()).thenThrow(new SQLException("database non raggiungibile"));

        assertDoesNotThrow(() -> servlet.doGet(richiesta(), risposta.get()));

        verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    // Test 83c
    @Test
    @DisplayName("83c - risposta non scritta: nessuna eccezione verso Tomcat e risposta 500")
    void votazioni_scritturaFallita_risposta500() throws Exception {
        catalogoVuoto();
        when(risposta.get().getWriter()).thenThrow(new IOException("connessione chiusa"));

        // doPost risponde come doGet
        assertDoesNotThrow(() -> servlet.doPost(richiesta(), risposta.get()),
                "L'errore non deve uscire dalla servlet (regola S1989 di SonarQube)");

        verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    // Test 83d
    @Test
    @DisplayName("83d - catalogo con prodotti: un oggetto JSON per prodotto, con media e numero dei voti (0 senza recensioni)")
    void votazioni_prodottiRecensitiENo_unOggettoPerProdotto() throws SQLException {
        when(ds.getConnection()).thenReturn(conn);
        when(conn.prepareStatement(anyString())).thenReturn(ps);
        // Prima query: i prodotti; seconda: media e numero dei voti, solo per il prodotto 7.
        when(ps.executeQuery())
                .thenAnswer(inv -> resultSet(List.of(
                        Map.of("ID", 7, "DataInserimento", Date.valueOf("2024-03-01")),
                        Map.of("ID", 8, "DataInserimento", Date.valueOf("2024-03-02")))))
                .thenAnswer(inv -> resultSet(List.of(
                        Map.of("PRODOTTO_ID", 7, "MediaValutazione", 4.5, "numValut", 2))));

        servlet.doGet(richiesta(), risposta.get());

        assertEquals("[{\"ID\":7,\"votazione\":4.5,\"Nrecensioni\":2,\"DataInserimento\":\"2024-03-01\"},"
                + "{\"ID\":8,\"votazione\":0.0,\"Nrecensioni\":0,\"DataInserimento\":\"2024-03-02\"}]",
                risposta.testo());
    }
}
