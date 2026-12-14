package control;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Test 81-81c di pianoTest.md: risposta comune agli errori delle servlet (ErroriServlet, regola S1989
 * di SonarQube). Categorie: risposta non ancora inviata o già inviata; invio della pagina di errore
 * riuscito o fallito.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ErroriServlet - errori delle servlet nel log e risposta 500")
class ErroriServletTest {

    @Mock private HttpServletResponse risposta;

    /** Logger del test: i messaggi restano in memoria invece di andare sulla console. */
    private final Logger log = Logger.getLogger(ErroriServletTest.class.getName());
    private final List<LogRecord> registrati = new ArrayList<>();
    private final Handler raccoglitore = new Handler() {
        @Override
        public void publish(LogRecord record) {
            registrati.add(record);
        }

        @Override
        public void flush() {
            // niente da svuotare: i messaggi sono già nella lista
        }

        @Override
        public void close() {
            // niente da chiudere
        }
    };

    @BeforeEach
    void init() {
        log.setUseParentHandlers(false);
        log.addHandler(raccoglitore);
    }

    @AfterEach
    void ripristinaLogger() {
        log.removeHandler(raccoglitore);
        log.setUseParentHandlers(true);
    }

    // Test 81
    @Test
    @DisplayName("81 - risposta non ancora inviata: errore nel log come SEVERE e risposta 500")
    void erroreInterno_rispostaNonInviata_logERisposta500() throws IOException {
        ServletException errore = new ServletException("JSP non compilata");

        ErroriServlet.erroreInterno(risposta, log, errore);

        assertAll(
                () -> verify(risposta).sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR),
                () -> assertEquals(1, registrati.size(), "L'errore va registrato una volta"),
                () -> assertEquals(Level.SEVERE, registrati.get(0).getLevel()),
                () -> assertSame(errore, registrati.get(0).getThrown(), "Nel log serve l'eccezione originale"));
    }

    // Test 81b
    @Test
    @DisplayName("81b - risposta già inviata: errore nel log, lo stato non si cambia")
    void erroreInterno_rispostaGiaInviata_soloLog() throws IOException {
        when(risposta.isCommitted()).thenReturn(true);

        ErroriServlet.erroreInterno(risposta, log, new IOException("connessione interrotta"));

        assertAll(
                () -> verify(risposta, never()).sendError(anyInt()),
                () -> assertEquals(1, registrati.size(), "L'errore va comunque registrato"));
    }

    // Test 81c
    @Test
    @DisplayName("81c - invio della pagina di errore fallito: nessuna eccezione, anche questo errore nel log")
    void erroreInterno_sendErrorFallisce_nessunaEccezione() throws IOException {
        IOException chiusa = new IOException("client disconnesso");
        doThrow(chiusa).when(risposta).sendError(anyInt());

        assertDoesNotThrow(() -> ErroriServlet.erroreInterno(risposta, log, new IOException("errore")));

        assertAll(
                () -> assertEquals(2, registrati.size(), "Vanno registrati l'errore e l'invio fallito"),
                () -> assertEquals(Level.WARNING, registrati.get(1).getLevel()),
                () -> assertSame(chiusa, registrati.get(1).getThrown()));
    }
}
