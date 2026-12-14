package GestioneIMG;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import javax.servlet.ServletOutputStream;
import javax.servlet.WriteListener;
import javax.servlet.http.HttpServletResponse;
import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import testutil.JdbcMocks;
import testutil.ServletMocks.RichiestaFinta;
import testutil.ServletMocks.RispostaFinta;

/**
 * Test 82-82f di pianoTest.md: la servlet che invia le immagini dei prodotti (GetPicturesControl).
 * Categorie: id dell'immagine mancante o non numerico; database non raggiungibile; risposta di errore
 * non inviata; immagine presente (PNG o JPEG, ruolo indicato o predefinito) oppure assente.
 * Il DataSource di IMGmodel si sostituisce come in IMGmodelTest.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("GetPicturesControl - invio delle immagini dei prodotti")
class GetPicturesControlTest {

    /** I primi byte di un file PNG (firma 0x89 P N G) e di un file JPEG (0xFF 0xD8). */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

    @Mock private DataSource ds;
    @Mock private Connection conn;
    @Mock private PreparedStatement ps;
    @Mock private ResultSet rs;

    private DataSource dsOriginale;
    private final GetPicturesControl servlet = new GetPicturesControl();
    private final RispostaFinta risposta = new RispostaFinta();

    @BeforeEach
    void init() {
        dsOriginale = JdbcMocks.sostituisciDataSource(IMGmodel.class, ds);
    }

    @AfterEach
    void ripristinaDataSource() {
        JdbcMocks.sostituisciDataSource(IMGmodel.class, dsOriginale);
    }

    private static RichiestaFinta immagine(String id) {
        return new RichiestaFinta("", "/getPicture").parametro("IDpic", id);
    }

    /** Il database restituisce l'immagine indicata, oppure nessuna riga se è null. */
    private void nelDatabase(byte[] immagine) throws SQLException {
        when(ds.getConnection()).thenReturn(conn);
        when(conn.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(immagine != null);
        if (immagine != null) {
            when(rs.getBytes("IMMAGINE")).thenReturn(immagine);
        }
    }

    /** Raccoglie i byte che la servlet scrive nella risposta. */
    private ByteArrayOutputStream corpoDellaRisposta() throws IOException {
        ByteArrayOutputStream corpo = new ByteArrayOutputStream();
        when(risposta.get().getOutputStream()).thenReturn(new ServletOutputStream() {
            @Override
            public void write(int b) {
                corpo.write(b);
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setWriteListener(WriteListener listener) {
                // la risposta è scritta in modo sincrono
            }
        });
        return corpo;
    }

    // Test 82
    @ParameterizedTest(name = "[{index}] IDpic = {0}")
    @NullSource
    @ValueSource(strings = {"abc"})
    @DisplayName("82 - id mancante o non numerico: risposta 400 senza accedere al database")
    void immagine_idNonValido_rispostaBadRequest(String id) throws IOException {
        servlet.doGet(immagine(id).get(), risposta.get());

        verify(risposta.get()).sendError(HttpServletResponse.SC_BAD_REQUEST);
        verifyNoInteractions(ds);
    }

    // Test 82b
    @Test
    @DisplayName("82b - database non raggiungibile: errore nel log e risposta 500")
    void immagine_erroreDatabase_risposta500() throws Exception {
        when(ds.getConnection()).thenThrow(new SQLException("database non raggiungibile"));

        assertDoesNotThrow(() -> servlet.doGet(immagine("12").get(), risposta.get()));

        verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    // Test 82c
    @Test
    @DisplayName("82c - risposta di errore non inviata: nessuna eccezione verso Tomcat e risposta 500")
    void immagine_rispostaFallita_risposta500() throws Exception {
        doThrow(new IOException("connessione chiusa")).when(risposta.get())
                .sendError(HttpServletResponse.SC_BAD_REQUEST);

        // doPost risponde come doGet
        assertDoesNotThrow(() -> servlet.doPost(immagine(null).get(), risposta.get()),
                "L'errore non deve uscire dalla servlet (regola S1989 di SonarQube)");

        verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    // Test 82d
    // Ruolo assente (vale "principale") oppure indicato; immagine PNG oppure JPEG.
    @ParameterizedTest(name = "[{index}] ruolo={0}, {2}")
    @CsvSource(value = {"NULL, principale, png", "secondaria, secondaria, jpeg"}, nullValues = "NULL")
    @DisplayName("82d - immagine presente: tipo, lunghezza e byte dell'immagine del ruolo richiesto")
    void immagine_presente_byteInviatiConIlTipoGiusto(String ruolo, String ruoloCercato, String tipo)
            throws Exception {
        byte[] attesa = tipo.equals("png") ? PNG : JPEG;
        nelDatabase(attesa);
        ByteArrayOutputStream corpo = corpoDellaRisposta();

        servlet.doGet(immagine("12").parametro("ruolo", ruolo).get(), risposta.get());

        assertAll(
                () -> verify(ps).setInt(1, 12),
                () -> verify(ps).setString(2, ruoloCercato),
                () -> verify(risposta.get()).setContentType("image/" + tipo),
                () -> verify(risposta.get()).setContentLength(attesa.length),
                () -> assertArrayEquals(attesa, corpo.toByteArray()),
                () -> verify(risposta.get(), never()).sendError(anyInt()));
    }

    // Test 82e
    @Test
    @DisplayName("82e - immagine assente: risposta 404 e nessun byte inviato")
    void immagine_assente_rispostaNotFound() throws Exception {
        nelDatabase(null);

        servlet.doGet(immagine("12").get(), risposta.get());

        assertAll(
                () -> verify(risposta.get()).sendError(HttpServletResponse.SC_NOT_FOUND),
                () -> verify(risposta.get(), never()).getOutputStream());
    }

    // Test 82f
    // Classi del contenuto: firma PNG completa; meno di 4 byte; uno dei 4 byte della firma diverso
    // (il primo diverso è un JPEG).
    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource({"firma PNG, 89504E47, image/png", "PNG troncato, 89504E, image/jpeg",
                "JPEG, FFD8FFE0, image/jpeg", "secondo byte diverso, 89414E47, image/jpeg",
                "terzo byte diverso, 89504147, image/jpeg", "quarto byte diverso, 89504E48, image/jpeg"})
    @DisplayName("82f - tipo dell'immagine: image/png solo con la firma PNG completa, altrimenti image/jpeg")
    void tipoImmagine_firmaDelFile_tipoMime(String caso, String esadecimale, String atteso) {
        byte[] immagine = new byte[esadecimale.length() / 2];
        for (int i = 0; i < immagine.length; i++) {
            immagine[i] = (byte) Integer.parseInt(esadecimale.substring(2 * i, 2 * i + 2), 16);
        }

        assertEquals(atteso, GetPicturesControl.tipoImmagine(immagine), caso);
    }
}
