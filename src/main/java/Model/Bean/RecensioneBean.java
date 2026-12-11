package Model.Bean;

import java.sql.Date;
import java.util.Objects;

public class RecensioneBean {
    private /*@ spec_public @*/ int ID;
    private /*@ spec_public @*/ Date dataInserimento;
    private /*@ spec_public @*/ int votazione;
    private /*@ spec_public @*/ String commento;
    private /*@ spec_public @*/ int PRODOTTO_ID;
    private /*@ spec_public @*/ int userID;

    // La data c'è sempre (NOT NULL nello schema) e il voto è -1 per la recensione vuota, altrimenti
    // da 1 a 5 come controllano ProductControl e RecensioneModel.
    //@ public invariant dataInserimento != null;
    //@ public invariant votazione == -1 || (1 <= votazione && votazione <= 5);

    // Costruttore con valori di default
    //@ public normal_behavior
    //@ ensures isEmpty();
    public RecensioneBean() {
        this.ID = -1;
        this.dataInserimento = new Date(0);
        this.votazione = -1;
        this.commento = "";
        this.PRODOTTO_ID = -1;
        this.userID = -1;
    }

    // Getters
    //@ public normal_behavior
    //@   ensures \result == ID;
    //@ spec_pure
    public int getID() {
        return ID;
    }

    //@ public normal_behavior
    //@   ensures \result == dataInserimento;
    //@ spec_pure
    public Date getDataInserimento() {
        return dataInserimento;
    }

    //@ public normal_behavior
    //@   ensures \result == votazione;
    //@ spec_pure
    public int getVotazione() {
        return votazione;
    }

    //@ public normal_behavior
    //@   ensures \result == commento;
    //@ spec_pure
    public String getCommento() {
        return commento;
    }

    //@ public normal_behavior
    //@   ensures \result == PRODOTTO_ID;
    //@ spec_pure
    public int getPRODOTTO_ID() {
        return PRODOTTO_ID;
    }

    // Setters
    //@ public normal_behavior
    //@   assignable this.ID;
    //@   ensures this.ID == ID;
    public void setID(int ID) {
        this.ID = ID;
    }

    //@ public normal_behavior
    //@   requires dataInserimento != null;
    //@   assignable this.dataInserimento;
    //@   ensures this.dataInserimento == dataInserimento;
    public void setDataInserimento(Date dataInserimento) {
        this.dataInserimento = dataInserimento;
    }

    //@ public normal_behavior
    //@   requires votazione == -1 || (1 <= votazione && votazione <= 5);
    //@   assignable this.votazione;
    //@   ensures this.votazione == votazione;
    public void setVotazione(int votazione) {
        this.votazione = votazione;
    }

    //@ public normal_behavior
    //@   assignable this.commento;
    //@   ensures this.commento == commento;
    public void setCommento(String commento) {
        this.commento = commento;
    }

    //@ public normal_behavior
    //@   assignable this.PRODOTTO_ID;
    //@   ensures this.PRODOTTO_ID == PRODOTTO_ID;
    public void setPRODOTTO_ID(int PRODOTTO_ID) {
        this.PRODOTTO_ID = PRODOTTO_ID;
    }
    
    // Vuota = valori di default del costruttore (-1), cioè nessuna recensione letta dal database.
    //@ public normal_behavior
    //@ ensures \result == (ID == -1 && dataInserimento.getTime() == 0 && votazione == -1
    //@     && (commento == null || commento.isEmpty()) && PRODOTTO_ID == -1 && userID == -1);
    //@ spec_pure
    public boolean isEmpty() {
        return this.ID == -1 &&
            this.dataInserimento.equals(new Date(0)) &&
            this.votazione == -1 &&
            (this.commento == null || this.commento.isEmpty()) &&
            this.PRODOTTO_ID == -1 &&
            this.userID == -1;
    }

    // toString
    //@ also public normal_behavior
    //@   ensures \result != null && \result.startsWith("RecensioneBean{") && \result.endsWith("}");
    //@ pure
    @Override
    public String toString() {
        return "RecensioneBean{" +
                "ID=" + ID +
                ", dataInserimento=" + dataInserimento +
                ", votazione=" + votazione +
                ", commento='" + commento + '\'' +
                ", PRODOTTO_ID=" + PRODOTTO_ID +
                '}';
    }

    // equals e hashCode usano gli stessi campi: oggetti uguali hanno lo stesso hashCode
    /*@ also public normal_behavior
      @   ensures \result == (o == this || (o instanceof RecensioneBean && getClass() == o.getClass()
      @       && ID == ((RecensioneBean) o).ID && votazione == ((RecensioneBean) o).votazione
      @       && PRODOTTO_ID == ((RecensioneBean) o).PRODOTTO_ID && userID == ((RecensioneBean) o).userID
      @       && Objects.equals(dataInserimento, ((RecensioneBean) o).dataInserimento)
      @       && Objects.equals(commento, ((RecensioneBean) o).commento)));
      @*/
    // Contratto di Object, solo per RAC come in ProductBean: oggetti uguali hanno lo stesso hashCode.
    //+RAC@ ensures \result ==> hashCode() == o.hashCode();
    //@ spec_pure
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        RecensioneBean that = (RecensioneBean) o;
        return ID == that.ID &&
                votazione == that.votazione &&
                PRODOTTO_ID == that.PRODOTTO_ID &&
                userID == that.userID &&
                Objects.equals(dataInserimento, that.dataInserimento) &&
                Objects.equals(commento, that.commento);
    }

    //@ also public normal_behavior
    //@   ensures \result == Objects.hash(ID, votazione, PRODOTTO_ID, userID, dataInserimento, commento);
    //@ spec_pure
    @Override
    public int hashCode() {
        return Objects.hash(ID, votazione, PRODOTTO_ID, userID, dataInserimento, commento);
    }

	//@ public normal_behavior
	//@   ensures \result == userID;
	//@ spec_pure
	public int getUserID() {
		return userID;
	}

	//@ public normal_behavior
	//@   assignable this.userID;
	//@   ensures this.userID == userID;
	public void setUserID(int userID) {
		this.userID = userID;
	}

}
