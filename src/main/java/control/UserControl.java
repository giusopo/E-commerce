package control;

import Model.Bean.CartBean;
import Model.Bean.ProductBean;
import Model.Bean.UserBean;
import Model.CartModel;
import Model.UserModel;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;


// @WebServlet(name = "User", urlPatterns = "/User")
public class UserControl extends HttpServlet {

	private static final long serialVersionUID = 1L;
	/** Gli errori vanno nel log del server, non sulla console come con printStackTrace (regola S4507 di SonarQube). */
	private static final Logger LOG = Logger.getLogger(UserControl.class.getName());
	static UserModel model = new UserModel();
	static CartModel cartModel = new CartModel();


    // doGet e doPost non lasciano uscire eccezioni verso Tomcat (regola S1989 di SonarQube): il lavoro
    // lo fa eseguiAzione, e un errore diventa una risposta 500 con ErroriServlet.
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) {
        try {
            eseguiAzione(request, response);
        } catch (ServletException | IOException e) {
            ErroriServlet.erroreInterno(response, LOG, e);
        }
    }

    /** Registrazione, login, dati dell'utente o logout, secondo il parametro action. */
    // RAC (Lab 5): con i controlli il metodo supererebbe il limite di 64 KB del bytecode.
    //@ skiprac
    private void eseguiAzione(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        String action = request.getParameter("action");
        HttpSession session = request.getSession();

        if (action != null) {

            if (action.equals("register")) {
            	int cartId = -1;
                UserBean user = new UserBean();

                String nome = request.getParameter("nome");
                String cognome = request.getParameter("cognome");
                String username = request.getParameter("new_username");
                String phoneNumber = request.getParameter("phoneNumber");
                String dataNascita = request.getParameter("dataNascita");
                String email = request.getParameter("email");
                String indirizzo = request.getParameter("indirizzo");
                // la password arriva in chiaro: viene controllata così e salvata solo come hash SHA-256 (hashPassword)
                String password = request.getParameter("new_password");

                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");

                // I controlli del form vanno ripetuti sul server: una richiesta HTTP diretta
                // salta il JavaScript. La password si controlla in chiaro, prima dell'hash.
                if (!datiRegistrazioneValidi(nome, cognome, username, phoneNumber, dataNascita, email, indirizzo, password)) {
                    System.out.println("utente inserito non valido");
                    response.getWriter().write("{\"val\": \"0\"}");
                    return;
                }

                user.setNome(nome);
                user.setCognome(cognome);
                user.setUserName(username);
                user.setPhoneNumber(phoneNumber);
                // la data è già stata controllata da birthDateIsValid: è nel formato aaaa-mm-gg
                user.setDataNascita(java.sql.Date.valueOf(LocalDate.parse(dataNascita)));
                user.setEmail(email);
                user.setIndirizzoBase(indirizzo);
                user.setPassword(hashPassword(password));

                try {
                	model.AddUser(user);
                } catch (SQLException e) {
                	// utente non salvato (es. username già esistente): la registrazione non è riuscita
                	LOG.log(Level.SEVERE, "Utente non registrato", e);
                	response.getWriter().write("{\"val\": \"0\"}");
                	return;
                }

       		 	// controllo se ci sono carrelli pieni in sessione
            	CartBean cart = (CartBean) request.getSession().getAttribute("cart");

            	if(cart != null) {
                	List<ProductBean> prodottiCarrello = cart.getProducts();
                	try {
						cartId = model.getIdCart(username, hashPassword(password));
					} catch (SQLException e) {
						LOG.log(Level.WARNING, "Carrello del nuovo utente non trovato: i prodotti scelti da ospite non vengono copiati", e);
					}
                	if(prodottiCarrello.size() > 0 && cartId != -1)
                		for(ProductBean p : prodottiCarrello)
							try {
								cartModel.addProduct(cartId, p, false,p.getQTA_ordinata());
							} catch (SQLException e) {
								LOG.log(Level.WARNING, "Prodotto scelto da ospite non copiato nel carrello del nuovo utente", e);
							}
            	}
        		response.getWriter().write("{\"val\": \"1\"}");
            }

            else if (action.equals("login")) {
            	// Se c'era già un utente la sua sessione si invalida, così i dati del nuovo login non si
            	// mescolano con i suoi. Se invece c'era un ospite, il suo carrello si unisce a quello salvato.
            	CartBean carrelloOspite = null;
            	if(!(session.getAttribute("userID") == null)) {
            		session.invalidate();
            		session = request.getSession();
            	} else {
            		carrelloOspite = (CartBean) session.getAttribute("cart");
            	}

                // USER_NAME è UNIQUE nello schema (ecommerce.sql): username e password identificano al più un utente.
                // L'email non è unica: due utenti possono avere la stessa.

                String username = request.getParameter("username");
                String password = request.getParameter("password");

                if(username != null && password != null && this.isAlphanumeric(username) && this.passwordIsValid(password)) {

                	UserBean user;

                	try {
    					user = model.getUserTramiteCredenziali(username,hashPassword(password));

    					response.setContentType("application/json");
                        response.setCharacterEncoding("UTF-8");

    					// nel database c'è solo l'hash: si confronta con l'hash della password inserita
    	                if (user != null && hashPassword(password).equals(user.getPassword())) {

    	                	// Nuovo identificativo di sessione: chi conosceva quello dell'ospite non diventa
    	                	// l'utente appena entrato.
    	                	request.changeSessionId();

    	                    // L'utente esiste e la password è corretta
    	                    // quindi setto i valori di sessione utili
    	                    session.setAttribute("username", user.getUserName());
    	                    session.setAttribute("userID", user.getID());
    	                    session.setAttribute("cartID", user.getCartID());
							session.setAttribute("indirizzo", user.getIndirizzoBase());

    	                    // distingue se admin o meno con valore di sessione
    	                    if(user.getPermessiAdmin()) {
    	        				request.getSession().setAttribute("adminRoles", true);
    	                    }
    	                    else {
    	        				request.getSession().setAttribute("adminRoles", false);
    	                    }

    	                    unisciCarrelloOspite(carrelloOspite, user);
    	                    // Il carrello in sessione ora è quello salvato: CartControl lo ricarica dal database.
    	                    session.removeAttribute("cart");

	                    	response.getWriter().write("{\"val\":\"1\"}");
    	                }else {
	                		response.getWriter().write("{\"val\":\"0\"}");
    	                }
    				} catch (Exception e) {
    					LOG.log(Level.SEVERE, "Login non riuscito", e);
    			        response.sendRedirect(request.getContextPath() + "/Error.jsp");
    				}
                } else {
                	// gli input non sono conformi alle regole
                	RequestDispatcher dispatcher = getServletContext().getRequestDispatcher("/LoginRegistrazione.jsp");
                    dispatcher.forward(request, response);
                }
            }
            else if (action.equals("DatiUtente")) {
                UserBean user;
            	Integer ID;

            	ID = (Integer) request.getSession().getAttribute("userID");

            	//contollo che effettivamente sia loggato (prima di usare ID, che senza login è null)
            	if(!(ID == null)) {
            		System.out.println("Id recuperato: " + ID);
            		try {
						user = model.getUserTramiteID(ID.intValue());
					} catch (SQLException e) {
						LOG.log(Level.SEVERE, "Dati dell'utente non letti", e);
						response.sendRedirect(request.getContextPath() + "/Error.jsp");
						return;
					}
					request.setAttribute("datiUtente", user);
                    RequestDispatcher dispatcher = getServletContext().getRequestDispatcher("/AreaUtente.jsp");
                    dispatcher.forward(request, response);
            	} else {
            		// senza login non ci sono dati da mostrare: si torna alla pagina di accesso
            		RequestDispatcher dispatcher = getServletContext().getRequestDispatcher("/LoginRegistrazione.jsp");
            		dispatcher.forward(request, response);
            	}

            }
            else if (action.equals("logout")) {

                // il logout cancella la sessione, e con lei utente e carrello
            	request.getSession().invalidate();
            	System.out.println("Sessione invalidata");

                RequestDispatcher dispatcher = getServletContext().getRequestDispatcher("/LoginRegistrazione.jsp");
                dispatcher.forward(request, response);
            }
	         else {
	            RequestDispatcher dispatcher = getServletContext().getRequestDispatcher("/Home.jsp");
	            dispatcher.forward(request, response);
            }
        } // senza azione non c'è niente da fare
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        doPost(req, resp);
    }

	// Copia nel carrello salvato i prodotti scelti da ospite: se un prodotto c'è già, le quantità si sommano.
	// Un prodotto non copiato non annulla il login: l'errore va nel log, come nella registrazione.
	private void unisciCarrelloOspite(CartBean ospite, UserBean user) {
		if (ospite == null || ospite.getProducts().isEmpty()) {
			return;
		}
		CartBean salvato = new CartBean();
		try {
			salvato.setProducts(cartModel.getProducts(user.getID()));
		} catch (SQLException e) {
			LOG.log(Level.WARNING, "Carrello salvato non letto: il carrello dell'ospite non viene unito", e);
			return;
		}
		for (ProductBean p : ospite.getProducts()) {
			try {
				cartModel.addProduct(user.getCartID(), p, salvato.contiene(p), p.getQTA_ordinata());
			} catch (SQLException e) {
				LOG.log(Level.WARNING, "Prodotto scelto da ospite non copiato nel carrello salvato", e);
			}
		}
	}

	// Stesse regole del form di registrazione (FormValidation.js): campi obbligatori, nome e cognome
	// solo lettere, username alfanumerico, telefono, data di nascita, email e password validi.
	// L'indirizzo è solo obbligatorio: nel browser è composto da regione, provincia e comune.
	/*@ private normal_behavior
	  @   ensures \result <==> (!vuoto(nome) && !vuoto(cognome) && !vuoto(username) && !vuoto(telefono)
	  @       && !vuoto(dataNascita) && !vuoto(email) && !vuoto(indirizzo) && !vuoto(password)
	  @       && isAllLetter(nome) && isAllLetter(cognome) && isAlphanumeric(username)
	  @       && phoneNumberIsValid(telefono) && birthDateIsValid(dataNascita)
	  @       && emailIsValid(email) && passwordIsValid(password));
	  @*/
	private boolean datiRegistrazioneValidi(String nome, String cognome, String username, String telefono,
			String dataNascita, String email, String indirizzo, String password) {

		if (vuoto(nome) || vuoto(cognome) || vuoto(username) || vuoto(telefono) || vuoto(dataNascita)
				|| vuoto(email) || vuoto(indirizzo) || vuoto(password)) {
			return false;
		}

		return isAllLetter(nome) && isAllLetter(cognome) && isAlphanumeric(username)
				&& phoneNumberIsValid(telefono) && birthDateIsValid(dataNascita)
				&& emailIsValid(email) && passwordIsValid(password);
	}

	//@ private normal_behavior
	//@   ensures \result <==> (valore == null || valore.trim().isEmpty());
	//@ spec_pure
	private static boolean vuoto(String valore) {
		return valore == null || valore.trim().isEmpty();
	}

	// Caratteri cercati nella password. Prima erano regex del tipo ".*[A-Z].*" con Pattern.matches, lente
	// su un testo lungo (CodeQL, java/polynomial-redos): ora si cerca il singolo carattere con find().
	private static final Pattern MAIUSCOLA = Pattern.compile("[A-Z]");
	private static final Pattern MINUSCOLA = Pattern.compile("[a-z]");
	private static final Pattern CIFRA = Pattern.compile("[0-9]");
	private static final Pattern SPECIALE = Pattern.compile("[^a-zA-Z0-9 ]");
	// I fine riga che "." non riconosce: con le vecchie regex una password che li conteneva non era valida.
	private static final Pattern FINE_RIGA = Pattern.compile("[\\n\\r\\u0085\\u2028\\u2029]");

	// Lab 5, data validation: la regola completa della password, carattere per carattere.
	/*@ private normal_behavior
	  @   requires password != null;
	  @   ensures \result <==> (8 <= password.length() && password.length() <= 20
	  @       && (\forall int i; 0 <= i && i < password.length(); password.charAt(i) != '\n'
	  @           && password.charAt(i) != '\r' && password.charAt(i) != '\u0085'
	  @           && password.charAt(i) != '\u2028' && password.charAt(i) != '\u2029')
	  @       && (\exists int i; 0 <= i && i < password.length(); 'A' <= password.charAt(i) && password.charAt(i) <= 'Z')
	  @       && (\exists int i; 0 <= i && i < password.length(); 'a' <= password.charAt(i) && password.charAt(i) <= 'z')
	  @       && (\exists int i; 0 <= i && i < password.length(); '0' <= password.charAt(i) && password.charAt(i) <= '9')
	  @       && (\exists int i; 0 <= i && i < password.length(); !(('A' <= password.charAt(i) && password.charAt(i) <= 'Z')
	  @           || ('a' <= password.charAt(i) && password.charAt(i) <= 'z')
	  @           || ('0' <= password.charAt(i) && password.charAt(i) <= '9') || password.charAt(i) == ' ')));
	  @ spec_pure
	  @*/
	private boolean passwordIsValid(String password) {
        // Da 8 a 20 caratteri. La lunghezza si controlla per prima: la password arriva dalla richiesta e
        // può essere lunghissima.
        if (password.length() < 8 || password.length() > 20 || FINE_RIGA.matcher(password).find()) {
            return false;
        }

        // Almeno una maiuscola, una minuscola, un numero e un carattere speciale.
        return MAIUSCOLA.matcher(password).find() && MINUSCOLA.matcher(password).find()
                && CIFRA.matcher(password).find() && SPECIALE.matcher(password).find();
    }

 	/*@ private normal_behavior
 	  @   requires inputtxt != null;
 	  @   ensures \result <==> (\forall int i; 0 <= i && i < inputtxt.length();
 	  @       ('A' <= inputtxt.charAt(i) && inputtxt.charAt(i) <= 'Z') || ('a' <= inputtxt.charAt(i) && inputtxt.charAt(i) <= 'z'));
 	  @ spec_pure
 	  @*/
 	private boolean isAllLetter(String inputtxt) {
        return Pattern.matches("^[A-Za-z]*$", inputtxt);
    }

 	/*@ private normal_behavior
 	  @   requires inputtxt != null;
 	  @   ensures \result <==> (\forall int i; 0 <= i && i < inputtxt.length();
 	  @       ('A' <= inputtxt.charAt(i) && inputtxt.charAt(i) <= 'Z') || ('a' <= inputtxt.charAt(i) && inputtxt.charAt(i) <= 'z')
 	  @       || ('0' <= inputtxt.charAt(i) && inputtxt.charAt(i) <= '9'));
 	  @ spec_pure
 	  @*/
 	private boolean isAlphanumeric(String inputtxt) {
        return Pattern.matches("^[0-9a-zA-Z]*$", inputtxt);
    }

	// Parole separate da un solo punto o trattino, una @ e un dominio che finisce con "." e 2 o 3 caratteri.
	// Accetta le stesse email della regex di prima, "^\w+([\.-]?\w+)*@\w+([\.-]?\w+)*(\.\w{2,3})+$", che
	// con il separatore facoltativo dentro il gruppo ripetuto poteva impiegare un tempo esponenziale
	// (CodeQL, java/redos).
	private static final Pattern EMAIL = Pattern.compile("^\\w+([.-]\\w+)*@\\w+([.-]\\w+)*\\.\\w{2,3}$");

 	// Contratto parziale: una sola @, non in prima posizione (la regex completa è sopra).
 	//@ private normal_behavior
 	//@   requires inputtxt != null;
 	//@   ensures \result ==> inputtxt.indexOf('@') > 0 && inputtxt.indexOf('@') == inputtxt.lastIndexOf('@');
 	//@ spec_pure
 	private boolean emailIsValid(String inputtxt) {
        return EMAIL.matcher(inputtxt).matches();
    }

 	// Contratto parziale: + facoltativo, 10 cifre e al più due separatori e una parentesi.
 	//@ private normal_behavior
 	//@   requires inputtxt != null;
 	//@   ensures \result ==> 10 <= inputtxt.length() && inputtxt.length() <= 14;
 	//@ spec_pure
 	private boolean phoneNumberIsValid(String inputtxt) {
        return Pattern.matches("^\\+?([0-9]{2})\\)?[-. ]?([0-9]{4})[-. ]?([0-9]{4})$", inputtxt);
    }

 	// La data deve essere una data esistente nel formato aaaa-mm-gg, senza altro testo, non futura e più
 	// recente di 100 anni fa: oggi è accettata, esattamente 100 anni fa no.
 	// Contratto parziale: dipende dalla data di oggi; una data valida è nel formato aaaa-mm-gg.
 	//@ private normal_behavior
 	//@   requires birthDate != null;
 	//@   ensures \result ==> birthDate.length() == 10;
 	//@ spec_pure
 	private boolean birthDateIsValid(String birthDate) {
        try {
            LocalDate nascita = LocalDate.parse(birthDate);
            LocalDate oggi = LocalDate.now();

            return !nascita.isAfter(oggi) && nascita.isAfter(oggi.minusYears(100));
        } catch (DateTimeParseException e) {
            return false;
        }
    }

 	// Lab 5, security checks: si salva solo l'hash SHA-256, 64 cifre esadecimali minuscole.
 	/*@ private normal_behavior
 	  @   requires password != null;
 	  @   ensures \result != null ==> \result.length() == 64 && (\forall int i; 0 <= i && i < 64;
 	  @       ('0' <= \result.charAt(i) && \result.charAt(i) <= '9') || ('a' <= \result.charAt(i) && \result.charAt(i) <= 'f'));
 	  @*/
 	private String hashPassword(String password) {
        String hashedPassword = null;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = md.digest(password.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            hashedPassword = sb.toString();
        } catch (NoSuchAlgorithmException e) {
            LOG.log(Level.SEVERE, "Algoritmo SHA-256 non disponibile", e);
        }
        return hashedPassword;
    }
}
