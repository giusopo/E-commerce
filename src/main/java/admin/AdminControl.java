package admin;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

import GestioneIMG.IMGmodel;
import control.ErroriServlet;
import Model.*;
import Model.Bean.ProductBean;
import Model.Interface.*;

@MultipartConfig(
    fileSizeThreshold = 1024 * 1024 * 1, // 1 MB
    maxFileSize = 1024 * 1024 * 10,      // 10 MB
    maxRequestSize = 1024 * 1024 * 50    // 50 MB
)
public class AdminControl extends HttpServlet {
    private static final long serialVersionUID = 1L;
    /** Gli errori vanno nel log del server, non sulla console come con printStackTrace (regola S4507 di SonarQube). */
    private static final Logger LOG = Logger.getLogger(AdminControl.class.getName());
    /** Pagina di errore dell'applicazione (il nome del file distingue le maiuscole). */
    private static final String PAGINA_ERRORE = "/Error.jsp";
    /** Unità di misura ammesse per la grammatura (colonna unita, varchar(2)). */
    private static final Set<String> UNITA = Set.of("g", "ml");

    static AzioniAdminModel_intf model = new AzioniAdminModel();
    static UserModel_intf userModel = new UserModel();
    static ProductModel_intf productModel = new ProductModel();
    public AdminControl() {
        super();
    }

    // doGet e doPost non lasciano uscire eccezioni verso Tomcat (regola S1989 di SonarQube): il lavoro
    // lo fa eseguiAzioneAdmin, e un errore (anche un'immagine non salvata) diventa una risposta 500
    // con ErroriServlet.
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
        try {
            eseguiAzioneAdmin(request, response);
        } catch (ServletException | IOException e) {
            ErroriServlet.erroreInterno(response, LOG, e);
        }
    }

    /** Inserimento di un prodotto, modifica dei prezzi e degli sconti, elenco degli utenti. */
    private void eseguiAzioneAdmin(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        // Difesa in profondità: anche se AuthFilter non fosse applicato, solo un admin esegue le azioni.
        HttpSession session = request.getSession(false);
        if (session == null || !Boolean.TRUE.equals(session.getAttribute("adminRoles"))) {
            response.sendRedirect(request.getContextPath() + "/LoginRegistrazione.jsp");
            return;
        }

        String action = request.getParameter("action");
        System.out.println("action vale : " + action);

        if (action != null) {
            if (action.equalsIgnoreCase("inserisciProdotto")) {
                // I controlli del form vanno ripetuti sul server: una richiesta diretta salta quelli del browser.
                ProductBean p = prodottoDalForm(request);
                boolean esito = false;

                if (p != null) {
                    try {
                        esito = model.inserisciProdotto(p);
                    } catch (SQLException e) {
                        LOG.log(Level.SEVERE, "Prodotto non inserito", e);
                    }
                }

                if (esito) {
                    // l'id è quello generato dal database, scritto nel bean da inserisciProdotto
                    insImmagine(p.getID(), "principale", request.getPart("immagine1"));
                    insImmagine(p.getID(), "secondaria", request.getPart("immagine2"));

                    response.sendRedirect(request.getContextPath() + "/?action=read&ProductID=" + p.getID());
                } else {
                    response.sendRedirect(request.getContextPath() + "/admin/InserisciProdotto.jsp");
                }
            }
            else if (action.equalsIgnoreCase("readallEditPrice")) {
            	request.getSession().removeAttribute("products");
            	try {
					request.getSession().setAttribute("products", productModel.doRetrieveByCat("all", "ID"));
				} catch (SQLException e) {
					LOG.log(Level.SEVERE, "Prodotti non letti per la modifica dei prezzi", e);
				}
                response.sendRedirect(request.getContextPath() + "/admin/modificaProdotto.jsp");

            } else if (action.equalsIgnoreCase("visualizzaUtenti")) {
                request.getSession().removeAttribute("listaUtenti");

                try {
                    request.getSession().setAttribute("listaUtenti", userModel.getUtenti());
                } catch (SQLException e) {
                    LOG.log(Level.SEVERE, "Utenti non letti", e);
                }

                response.sendRedirect(request.getContextPath() + "/admin/visualizzaUtenti.jsp");

            } else if (action.equalsIgnoreCase("impostaSconto")) {
                int id;
                int sconto;
                try {
                    id = Integer.parseInt(request.getParameter("id"));
                    sconto = Integer.parseInt(request.getParameter("sconto"));
                } catch (NumberFormatException e) {
                    response.sendRedirect(request.getContextPath() + PAGINA_ERRORE);
                    return;
                }

                // Uno sconto fuori da 0-100 non viene salvato, come uno non numerico.
                boolean salvato = false;
                if (scontoValido(sconto)) {
                    try {
                        salvato = model.modificaSconto(id, sconto);
                    } catch (SQLException e) {
                        LOG.log(Level.SEVERE, "Sconto non salvato", e);
                    }
                }

                // Prodotto inesistente, sconto non valido o errore del database: lo sconto non è stato
                // salvato e non va mostrato come se lo fosse.
                if (!salvato) {
                    response.sendRedirect(request.getContextPath() + PAGINA_ERRORE);
                    return;
                }

                RequestDispatcher dispatcher = getServletContext().getRequestDispatcher("/admin/modificaProdotto.jsp");
                dispatcher.forward(request, response);
            } else {
                // Azione sconosciuta: pagina di errore
                response.sendRedirect(request.getContextPath() + PAGINA_ERRORE);
            }
        } else {
            // Azione mancante: pagina di errore
            response.sendRedirect(request.getContextPath() + PAGINA_ERRORE);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        doGet(req, resp);
    }

    /** Uno sconto è una percentuale intera da 0 a 100. */
    // Lab 5, data validation: lo sconto ammesso è lo stesso dell'invariante di ProductBean.
    //@ normal_behavior
    //@   ensures \result <==> (0 <= sconto && sconto <= 100);
    //@ spec_pure
    static boolean scontoValido(int sconto) {
        return sconto >= 0 && sconto <= 100;
    }

    /**
     * Il prodotto descritto dal form di inserimento, con la data di oggi, oppure null se un campo
     * obbligatorio manca o un valore non è valido: nome, descrizione, categoria e colorazione non vuoti;
     * prezzo e grammatura numeri maggiori di 0; giacenza intera non negativa; sconto intero da 0 a 100
     * (0 se manca); unità "g" o "ml". La sottocategoria è facoltativa.
     */
    // Lab 5, data validation: o null, o un prodotto che rispetta tutti i controlli del form.
    /*@ normal_behavior
      @   requires request != null;
      @   ensures \result == null || (!\result.getNome().isEmpty() && !\result.getDescrizione().isEmpty()
      @       && !\result.getCategoria().isEmpty() && !\result.getColorazione().isEmpty()
      @       && (\result.getUnita().equals("g") || \result.getUnita().equals("ml"))
      @       && \result.getPrezzo() > 0 && \result.getGrammatura() > 0 && \result.getQTA_magazzino() >= 0
      @       && 0 <= \result.getPercentualeSconto() && \result.getPercentualeSconto() <= 100);
      @*/
    static ProductBean prodottoDalForm(HttpServletRequest request) {
        String nome = testo(request, "nome");
        String descrizione = testo(request, "descrizione");
        String categoria = testo(request, "categoria");
        String colorazione = testo(request, "colorazione");
        String unita = testo(request, "unita");
        String sottocategoria = testo(request, "subCategoria");
        String sconto = testo(request, "percentualeSconto");

        if (nome.isEmpty() || descrizione.isEmpty() || categoria.isEmpty() || colorazione.isEmpty()
                || !UNITA.contains(unita)) {
            return null;
        }

        // I valori si controllano prima di metterli nel bean: ProductBean non ammette sconti fuori
        // da 0-100 né giacenze negative (invarianti JML), nemmeno per un istante.
        double prezzo;
        double grammatura;
        int giacenza;
        int percentualeSconto;
        try {
            prezzo = Double.parseDouble(testo(request, "prezzo"));
            grammatura = Double.parseDouble(testo(request, "grammatura"));
            giacenza = Integer.parseInt(testo(request, "QTAmagazzino"));
            percentualeSconto = sconto.isEmpty() ? 0 : Integer.parseInt(sconto);
        } catch (NumberFormatException e) {
            return null;
        }

        boolean valido = Double.isFinite(prezzo) && prezzo > 0
                && Double.isFinite(grammatura) && grammatura > 0
                && giacenza >= 0 && scontoValido(percentualeSconto);
        if (!valido) {
            return null;
        }

        ProductBean p = new ProductBean();
        p.setPrezzo(prezzo);
        p.setGrammatura(grammatura);
        p.setQTA_magazzino(giacenza);
        p.setPercentualeSconto(percentualeSconto);
        p.setNome(nome);
        p.setDescrizione(descrizione);
        p.setCategoria(categoria);
        p.setSubCategoria(sottocategoria);
        p.setColorazione(colorazione);
        p.setUnita(unita);
        p.setDataInserimento(Date.valueOf(LocalDate.now()));
        return p;
    }

    /** Il parametro senza spazi iniziali e finali; "" se manca. */
    private static String testo(HttpServletRequest request, String nome) {
        String valore = request.getParameter(nome);
        return valore == null ? "" : valore.trim();
    }

    /**
     * Salva nel database l'immagine caricata nel form, se c'è. I byte passano dalla richiesta al database
     * senza essere scritti su disco: il nome del file scelto dal browser non diventa mai un percorso.
     */
    protected void insImmagine(int id, String ruolo, Part part) throws ServletException, IOException {
        // Nessun file scelto nel form: il browser manda comunque la parte, ma vuota.
        if (part == null || part.getSize() <= 0) {
            return;
        }

        try (InputStream contenuto = part.getInputStream()) {
            IMGmodel.updatePhoto(id, ruolo, contenuto, part.getSize());
        } catch (SQLException sqlException) {
            // Il prodotto c'è ma l'immagine no: l'admin deve saperlo.
            throw new ServletException("Immagine " + ruolo + " del prodotto " + id + " non salvata", sqlException);
        }
    }
}
