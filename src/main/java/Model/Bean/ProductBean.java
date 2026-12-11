package Model.Bean;

import java.io.Serializable;
import java.sql.Date;
import java.util.Objects;

public class ProductBean implements Serializable {

    private static final long serialVersionUID = 1L;

    private /*@ spec_public @*/ int ID;
    private /*@ spec_public @*/ String nome;
    private /*@ spec_public @*/ String descrizione;
    private /*@ spec_public @*/ double prezzo;
    private /*@ spec_public @*/ double grammatura;
    private /*@ spec_public @*/ String unita;
    private /*@ spec_public @*/ String categoria;
    // Non entra in equals, hashCode e isEmpty: può essere null, perché nel database è facoltativa.
    private /*@ spec_public @*/ String subCategoria;
    private /*@ spec_public @*/ int QTAmagazzino;
    private /*@ spec_public @*/ int QTAordinata;
    private /*@ spec_public @*/ int percentualeSconto;
    private /*@ spec_public @*/ String colorazione;
    private /*@ spec_public @*/ int Nrecensioni;
    private /*@ spec_public @*/ double votazione;
    private /*@ spec_public @*/ Date DataInserimento;
    private /*@ spec_public @*/ double prezzoAllAcquisto;

    // Vincoli di dominio (design.md, 7.2): lo sconto è una percentuale, le quantità non sono negative.
    // Per i prodotti nuovi li controlla AdminControl, la giacenza la mantiene CartModel.confermaOrdine.
    //@ public invariant 0 <= percentualeSconto && percentualeSconto <= 100;
    //@ public invariant QTAmagazzino >= 0 && QTAordinata >= 0;

    //@ public normal_behavior
    //@ ensures isEmpty() && QTAordinata == 0 && DataInserimento == null;
    //@ ensures subCategoria.isEmpty() && prezzoAllAcquisto == 0.0 && Nrecensioni == 0 && votazione == 0.0;
    public ProductBean() {

    	this.ID = -1;
        this.nome = "";
        this.descrizione = "";
        this.prezzo = 0.0;
        this.grammatura = 0.0;
        this.unita = "";
        this.categoria = "";
        this.subCategoria = "";
        this.QTAmagazzino = 0;
        this.QTAordinata = 0;
        this.percentualeSconto = 0;
        this.colorazione = "";
        this.prezzoAllAcquisto = 0;
    }

    //@ public normal_behavior
    //@ requires nome != null && descrizione != null && unita != null && categoria != null && colorazione != null;
    //@ ensures \result == (ID == -1 && nome.isEmpty() && descrizione.isEmpty()
    //@     && prezzo == 0.0 && grammatura == 0.0 && unita.isEmpty() && categoria.isEmpty()
    //@     && QTAmagazzino == 0 && percentualeSconto == 0 && colorazione.isEmpty());
    //@ spec_pure
    public boolean isEmpty() {
        return this.ID == -1 &&
                this.nome.isEmpty() &&
                this.descrizione.isEmpty() &&
                this.prezzo == 0.0 &&
                this.grammatura == 0.0 &&
                this.unita.isEmpty() &&
                this.categoria.isEmpty() &&
                this.QTAmagazzino == 0 &&
                this.percentualeSconto == 0 &&
                this.colorazione.isEmpty();
    }

    //@ public normal_behavior
    //@   ensures Double.compare(\result, prezzoAllAcquisto) == 0;
    //@ spec_pure
    public double getPrezzoAllAcquisto() {
        return prezzoAllAcquisto;
    }

    //@ public normal_behavior
    //@   assignable this.prezzoAllAcquisto;
    //@   ensures Double.compare(this.prezzoAllAcquisto, prezzoAllAcquisto) == 0;
    public void setPrezzoAllAcquisto(double prezzoAllAcquisto) {
        this.prezzoAllAcquisto = prezzoAllAcquisto;
    }

    //@ public normal_behavior
    //@   ensures \result == ID;
    //@ spec_pure
    public int getID() {
        return ID;
    }

    //@ public normal_behavior
    //@   assignable this.ID;
    //@ ensures this.ID == ID;
    public void setID(int ID) {
        this.ID = ID;
    }

    //@ public normal_behavior
    //@   ensures \result == nome;
    //@ spec_pure
    public String getNome() {
        return nome;
    }

    //@ public normal_behavior
    //@   assignable this.nome;
    //@ ensures this.nome == nome;
    public void setNome(String nome) {
        this.nome = nome;
    }

    //@ public normal_behavior
    //@   ensures \result == descrizione;
    //@ spec_pure
    public String getDescrizione() {
        return descrizione;
    }

    //@ public normal_behavior
    //@   assignable this.descrizione;
    //@ ensures this.descrizione == descrizione;
    public void setDescrizione(String descrizione) {
        this.descrizione = descrizione;
    }

    //@ public normal_behavior
    //@   ensures Double.compare(\result, prezzo) == 0;
    //@ spec_pure
    public double getPrezzo() {
        return prezzo;
    }

    //@ public normal_behavior
    //@   assignable this.prezzo;
    //@ ensures Double.compare(this.prezzo, prezzo) == 0;
    public void setPrezzo(double prezzo) {
        this.prezzo = prezzo;
    }

    //@ public normal_behavior
    //@   ensures Double.compare(\result, grammatura) == 0;
    //@ spec_pure
    public double getGrammatura() {
        return grammatura;
    }

    //@ public normal_behavior
    //@   assignable this.grammatura;
    //@ ensures Double.compare(this.grammatura, grammatura) == 0;
    public void setGrammatura(double grammatura) {
        this.grammatura = grammatura;
    }

    //@ public normal_behavior
    //@   ensures \result == unita;
    //@ spec_pure
    public String getUnita() {
        return unita;
    }

    //@ public normal_behavior
    //@   assignable this.unita;
    //@ ensures this.unita == unita;
    public void setUnita(String unita) {
        this.unita = unita;
    }

    //@ public normal_behavior
    //@   ensures \result == categoria;
    //@ spec_pure
    public String getCategoria() {
        return categoria;
    }

    //@ public normal_behavior
    //@   assignable this.categoria;
    //@ ensures this.categoria == categoria;
    public void setCategoria(String categoria) {
        this.categoria = categoria;
    }

    //@ public normal_behavior
    //@   ensures \result == subCategoria;
    //@ spec_pure
    public String getSubCategoria() {
        return subCategoria;
    }

    //@ public normal_behavior
    //@   assignable this.subCategoria;
    //@   ensures this.subCategoria == subCategoria;
    public void setSubCategoria(String subCategoria) {
        this.subCategoria = subCategoria;
    }

    //@ public normal_behavior
    //@   ensures \result == QTAmagazzino;
    //@ spec_pure
    public int getQTA_magazzino() {
        return QTAmagazzino;
    }

    //@ public normal_behavior
    //@   requires QTA_magazzino >= 0;
    //@   assignable QTAmagazzino;
    //@ ensures QTAmagazzino == QTA_magazzino;
    public void setQTA_magazzino(int QTA_magazzino) {
        this.QTAmagazzino = QTA_magazzino;
    }

    //@ public normal_behavior
    //@   ensures \result == percentualeSconto;
    //@ spec_pure
    public int getPercentualeSconto() {
        return percentualeSconto;
    }

    //@ public normal_behavior
    //@   requires 0 <= percentualeSconto && percentualeSconto <= 100;
    //@   assignable this.percentualeSconto;
    //@ ensures this.percentualeSconto == percentualeSconto;
    public void setPercentualeSconto(int percentualeSconto) {
        this.percentualeSconto = percentualeSconto;
    }

    //@ public normal_behavior
    //@   ensures \result == colorazione;
    //@ spec_pure
    public String getColorazione() {
        return colorazione;
    }

    //@ public normal_behavior
    //@   assignable this.colorazione;
    //@ ensures this.colorazione == colorazione;
    public void setColorazione(String colorazione) {
        this.colorazione = colorazione;
    }

    //@ public normal_behavior
    //@   ensures Double.compare(\result, votazione) == 0;
    //@ spec_pure
    public double getVotazione() {
    	return this.votazione;
    }

    //@ public normal_behavior
    //@   assignable this.votazione;
    //@   ensures Double.compare(this.votazione, votazione) == 0;
    public void setVotazione(double votazione) {
    	this.votazione = votazione;
    }

    //@ public normal_behavior
    //@   ensures \result == Nrecensioni;
    //@ spec_pure
    public int getNrecensioni() {
		return Nrecensioni;
	}


	//@ public normal_behavior
	//@   assignable Nrecensioni;
	//@   ensures Nrecensioni == nrecensioni;
	public void setNrecensioni(int nrecensioni) {
		Nrecensioni = nrecensioni;
	}


	// da aggiornare
    //@ also public normal_behavior
    //@   ensures \result != null && \result.startsWith("MyClass{") && \result.endsWith("}");
    //@ pure
    @Override
    public String toString() {
        return "MyClass{" +
                "ID=" + ID +
                ", nome='" + nome + '\'' +
                ", descrizione='" + descrizione + '\'' +
                ", prezzo=" + prezzo +
                ", grammatura=" + grammatura +
                ", unita=" + unita +
                ", categoria='" + categoria + '\'' +
                ", QTA_magazzino=" + QTAmagazzino +
                ", percentualeSconto=" + percentualeSconto +
                ", colorazione='" + colorazione + '\'' +
                '}';
    }

    /*@ also public normal_behavior
      @   ensures \result == (obj == this || (obj instanceof ProductBean && getClass() == obj.getClass()
      @       && ID == ((ProductBean) obj).ID
      @       && Double.compare(((ProductBean) obj).prezzo, prezzo) == 0
      @       && Double.compare(((ProductBean) obj).grammatura, grammatura) == 0
      @       && QTAmagazzino == ((ProductBean) obj).QTAmagazzino
      @       && percentualeSconto == ((ProductBean) obj).percentualeSconto
      @       && Objects.equals(nome, ((ProductBean) obj).nome)
      @       && Objects.equals(descrizione, ((ProductBean) obj).descrizione)
      @       && Objects.equals(categoria, ((ProductBean) obj).categoria)
      @       && Objects.equals(colorazione, ((ProductBean) obj).colorazione)
      @       && Objects.equals(unita, ((ProductBean) obj).unita)));
      @*/
    // Contratto di Object: oggetti uguali hanno lo stesso hashCode. ESC non sa calcolare Objects.hash,
    // quindi la clausola è solo per RAC, che la controlla a ogni equals eseguito dai test.
    //+RAC@ ensures \result ==> hashCode() == obj.hashCode();
    //@ spec_pure
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        ProductBean other = (ProductBean) obj;
        return ID == other.ID &&
                Double.compare(other.prezzo, prezzo) == 0 &&
                Double.compare(other.grammatura, grammatura) == 0 &&
                QTAmagazzino == other.QTAmagazzino &&
                percentualeSconto == other.percentualeSconto &&
                Objects.equals(nome, other.nome) &&
                Objects.equals(descrizione, other.descrizione) &&
                Objects.equals(categoria, other.categoria) &&
                Objects.equals(colorazione, other.colorazione) &&
                Objects.equals(unita, other.unita);
    }

    // Usa gli stessi campi di equals(): oggetti uguali devono avere lo stesso hashCode.
    //@ also public normal_behavior
    //@   ensures \result == Objects.hash(ID, prezzo, grammatura, QTAmagazzino, percentualeSconto,
    //@       nome, descrizione, categoria, colorazione, unita);
    //@ spec_pure
    @Override
    public int hashCode() {
        return Objects.hash(ID, prezzo, grammatura, QTAmagazzino, percentualeSconto,
                nome, descrizione, categoria, colorazione, unita);
    }

    // Oggetto JSON con ID, voto medio, numero di recensioni e data di inserimento (aaaa-mm-gg).
    //@ public normal_behavior
    //@   requires DataInserimento != null;
    //@   ensures \result != null && \result.startsWith("{\"ID\":") && \result.endsWith("\"}");
    //@ pure
    public String StartoJSON() {
        return 
            "{"
                + "\"ID\":" + ID + ","
                + "\"votazione\":" + votazione + ","
                + "\"Nrecensioni\":" + Nrecensioni + ","
                + "\"DataInserimento\":\"" + DataInserimento.toString() + "\""
            + "}";
    }


	//@ public normal_behavior
	//@   ensures \result == DataInserimento;
	//@ spec_pure
	public Date getDataInserimento() {
		return DataInserimento;
	}


	//@ public normal_behavior
	//@   assignable DataInserimento;
	//@ ensures DataInserimento == dataInserimento;
	public void setDataInserimento(Date dataInserimento) {
		DataInserimento = dataInserimento;
	}


	//@ public normal_behavior
	//@   ensures \result == QTAordinata;
	//@ spec_pure
	public int getQTA_ordinata() {
		return QTAordinata;
	}


	//@ public normal_behavior
	//@   requires qTAordinata >= 0;
	//@   assignable QTAordinata;
	//@ ensures QTAordinata == qTAordinata;
	public void setQTA_ordinata(int qTAordinata) {
		QTAordinata = qTAordinata;
	}
}
