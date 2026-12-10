package GestioneIMG;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.sql.SQLException;

import javax.servlet.http.HttpServletResponse;
import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import testutil.JdbcMocks;
import testutil.ServletMocks.RichiestaFinta;
import testutil.ServletMocks.RispostaFinta;

/**
 * Test 82-82c di pianoTest.md: errori della servlet che invia le immagini dei prodotti
 * (GetPicturesControl). Categorie: id dell'immagine mancante o non numerico; database non
 * raggiungibile; risposta di errore non inviata. Il DataSource di IMGmodel si sostituisce come in
 * IMGmodelTest.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("GetPicturesControl - errori nell'invio delle immagini")
class GetPicturesControlTest {

    @Mock private DataSource ds;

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

    @ParameterizedTest(name = "[{index}] IDpic = {0}")
    @NullSource
    @ValueSource(strings = {"abc"})
    @DisplayName("82 - id mancante o non numerico: risposta 400 senza accedere al database")
    void immagine_idNonValido_rispostaBadRequest(String id) throws IOException {
        servlet.doGet(immagine(id).get(), risposta.get());

        verify(risposta.get()).sendError(HttpServletResponse.SC_BAD_REQUEST);
        verifyNoInteractions(ds);
    }

    @Test
    @DisplayName("82b - database non raggiungibile: errore nel log e risposta 500")
    void immagine_erroreDatabase_risposta500() throws Exception {
        when(ds.getConnection()).thenThrow(new SQLException("database non raggiungibile"));

        assertDoesNotThrow(() -> servlet.doGet(immagine("12").get(), risposta.get()));

        verify(risposta.get()).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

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
}
