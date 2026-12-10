package control;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Collection;
import java.util.StringJoiner;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import Model.ProductModel;
import Model.Bean.ProductBean;

@WebServlet("/StarControl")
public class StarControl extends HttpServlet {
	private static final long serialVersionUID = 1L;
	/** Gli errori vanno nel log del server, non sulla console come con printStackTrace (regola S4507 di SonarQube). */
	private static final Logger LOG = Logger.getLogger(StarControl.class.getName());

    private ProductModel model = new ProductModel();

    public StarControl() {
        super();
    }

	// doGet e doPost non lasciano uscire eccezioni verso Tomcat (regola S1989 di SonarQube): il lavoro
	// lo fa scriviVotazioni, e un errore diventa una risposta 500 con ErroriServlet.
	@Override
	protected void doGet(HttpServletRequest request, HttpServletResponse response) {
		try {
			scriviVotazioni(response);
		} catch (IOException e) {
			ErroriServlet.erroreInterno(response, LOG, e);
		}
	}

	/** Le votazioni di tutti i prodotti, come array JSON. */
	private void scriviVotazioni(HttpServletResponse response) throws IOException {

        Collection<ProductBean> products;

        try {
			products = model.doRetrieveAll("ID",0,9999);
		} catch (SQLException e) {
			LOG.log(Level.SEVERE, "Prodotti non letti per le votazioni", e);
			response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
			return;
		}

        // Array JSON delle votazioni: "[]" se il catalogo è vuoto.
        StringJoiner productsJSON = new StringJoiner(",", "[", "]");
        for (ProductBean p : products) {
            productsJSON.add(p.StartoJSON());
        }

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(productsJSON.toString());
	}


	@Override
	protected void doPost(HttpServletRequest request, HttpServletResponse response) {
		doGet(request, response);
	}

}
