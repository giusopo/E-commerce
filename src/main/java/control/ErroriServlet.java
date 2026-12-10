package control;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.servlet.http.HttpServletResponse;

/**
 * Risposta comune agli errori che arrivano fino a doGet e doPost (regola S1989 di SonarQube).
 *
 * Le servlet non lasciano uscire IOException e ServletException verso Tomcat, che di default può
 * mostrare all'utente stack trace e dettagli interni: le registrano nel log del server e rispondono
 * con l'errore 500, che web.xml mostra con Error500.jsp, senza informazioni sull'errore.
 */
public final class ErroriServlet {

    private ErroriServlet() {
    }

    /**
     * Registra l'errore e risponde 500. Se la risposta è già stata inviata, anche solo in parte, lo
     * stato non si può più cambiare e l'errore resta solo nel log.
     */
    public static void erroreInterno(HttpServletResponse response, Logger log, Exception errore) {
        log.log(Level.SEVERE, "Richiesta non completata", errore);
        if (response.isCommitted()) {
            return;
        }
        try {
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        } catch (IOException e) {
            // Di solito il client ha chiuso la connessione: non c'è più nessuno a cui rispondere.
            log.log(Level.WARNING, "Pagina di errore non inviata", e);
        }
    }
}
