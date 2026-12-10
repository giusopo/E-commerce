package GestioneIMG;

import java.io.IOException;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.servlet.ServletOutputStream;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import control.ErroriServlet;


@WebServlet("/getPicture")
public class GetPicturesControl extends HttpServlet {
	private static final long serialVersionUID = 1L;
	/** Gli errori vanno nel log del server, non sulla console come con printStackTrace (regola S4507 di SonarQube). */
	private static final Logger LOG = Logger.getLogger(GetPicturesControl.class.getName());

    public GetPicturesControl() {
        super();
    }

    // doGet e doPost non lasciano uscire eccezioni verso Tomcat (regola S1989 di SonarQube): il lavoro
    // lo fa inviaImmagine, e un errore diventa una risposta 500 con ErroriServlet.
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
    	try {
    		inviaImmagine(request, response);
    	} catch (IOException e) {
    		ErroriServlet.erroreInterno(response, LOG, e);
    	}
    }

    /** L'immagine del prodotto indicato da IDpic, con il ruolo indicato (principale se manca). */
    private void inviaImmagine(HttpServletRequest request, HttpServletResponse response) throws IOException {

    	int idProdotto;
    	try {
    		idProdotto = Integer.parseInt(request.getParameter("IDpic"));
    	} catch (NumberFormatException e) {
    		// id mancante o non numerico: richiesta malformata
    		response.sendError(HttpServletResponse.SC_BAD_REQUEST);
    		return;
    	}
    	String ruolo = request.getParameter("ruolo") == null ? "principale" : request.getParameter("ruolo");

    	byte[] immagine;
		try {
			immagine = IMGmodel.load(idProdotto, ruolo);
		} catch (SQLException e) {
			LOG.log(Level.SEVERE, "Immagine del prodotto non letta dal database", e);
			response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
			return;
		}

		if (immagine == null) {
			// le pagine mostrano un'immagine di riserva quando questa non si carica
			response.sendError(HttpServletResponse.SC_NOT_FOUND);
			return;
		}

		// Il tipo va dichiarato prima di scrivere i byte, altrimenti la risposta può essere già inviata.
		response.setContentType(tipoImmagine(immagine));
		response.setContentLength(immagine.length);
		try (ServletOutputStream out = response.getOutputStream()) {
			out.write(immagine);
		}
	}

	/** image/png per i file che iniziano con la firma PNG, image/jpeg per gli altri. */
	/*@ normal_behavior
	  @   requires immagine != null;
	  @   ensures \result.equals("image/png") || \result.equals("image/jpeg");
	  @   ensures \result.equals("image/png") <==> (immagine.length >= 4 && (immagine[0] & 0xFF) == 0x89
	  @       && immagine[1] == 'P' && immagine[2] == 'N' && immagine[3] == 'G');
	  @ spec_pure
	  @*/
	static String tipoImmagine(byte[] immagine) {
		boolean png = immagine.length >= 4 && (immagine[0] & 0xFF) == 0x89 && immagine[1] == 'P'
				&& immagine[2] == 'N' && immagine[3] == 'G';
		return png ? "image/png" : "image/jpeg";
	}

	@Override
	protected void doPost(HttpServletRequest request, HttpServletResponse response) {
		doGet(request, response);
	}

}
