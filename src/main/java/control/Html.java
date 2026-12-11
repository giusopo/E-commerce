package control;

/**
 * Escape dei caratteri speciali dell'HTML. Serve a stampare nelle pagine, senza che venga interpretato come
 * codice, il testo scritto da utenti e amministratori, e a salvare già sottoposti a escape i commenti delle
 * recensioni.
 */
public final class Html {

	private Html() {
	}

	private static final char[] SPECIALI = {'&', '<', '>', '"', '\''};

	/**
	 * Sostituisce {@code & < > " '} con le entità HTML corrispondenti; {@code null} diventa la stringa vuota.
	 *
	 * Il testo senza caratteri speciali, il caso più comune, è restituito così com'è, senza copie; negli altri
	 * casi la parte che precede il primo carattere speciale è copiata in blocco. Scelta e misure con JMH sono in
	 * benchmarking.md (Lab 6).
	 */
	// Lab 5, data validation (trasformazione dei dati): nel risultato non restano < > " ' da interpretare.
	/*@ public normal_behavior
	  @   ensures \result != null;
	  @   ensures testo == null ==> \result.isEmpty();
	  @   ensures (\forall int i; 0 <= i && i < \result.length(); \result.charAt(i) != '<'
	  @       && \result.charAt(i) != '>' && \result.charAt(i) != '"' && \result.charAt(i) != '\'');
	  @ spec_pure
	  @*/
	public static String escape(String testo) {
		if (testo == null) {
			return "";
		}
		int primo = primoDaSostituire(testo);
		if (primo < 0) {
			return testo;
		}
		char[] caratteri = testo.toCharArray();
		StringBuilder risultato = new StringBuilder(caratteri.length + 32);
		risultato.append(caratteri, 0, primo);
		for (int i = primo; i < caratteri.length; i++) {
			char c = caratteri[i];
			switch (c) {
				case '&': risultato.append("&amp;"); break;
				case '<': risultato.append("&lt;"); break;
				case '>': risultato.append("&gt;"); break;
				case '"': risultato.append("&quot;"); break;
				case '\'': risultato.append("&#039;"); break;
				default: risultato.append(c);
			}
		}
		return risultato.toString();
	}

	/** Posizione del primo carattere speciale, -1 se non ce ne sono. indexOf usa istruzioni vettoriali della JVM. */
	/*@ private normal_behavior
	  @   requires testo != null;
	  @   ensures -1 <= \result && \result < testo.length();
	  @   ensures (\forall int i; 0 <= i && i < (\result < 0 ? testo.length() : \result);
	  @       testo.charAt(i) != '&' && testo.charAt(i) != '<' && testo.charAt(i) != '>'
	  @       && testo.charAt(i) != '"' && testo.charAt(i) != '\'');
	  @ spec_pure
	  @*/
	private static int primoDaSostituire(String testo) {
		int primo = -1;
		for (char speciale : SPECIALI) {
			int i = testo.indexOf(speciale);
			if (i >= 0 && (primo < 0 || i < primo)) {
				primo = i;
			}
		}
		return primo;
	}
}
