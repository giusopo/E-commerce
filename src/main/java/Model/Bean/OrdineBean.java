package Model.Bean;

import java.util.ArrayList;

public class OrdineBean {
    private /*@ spec_public @*/ int idOrdine;
    private /*@ spec_public @*/ double prezzoTot;
    private /*@ spec_public @*/ int percentualeIva;
    private /*@ spec_public @*/ String dataInoltro;
    private /*@ spec_public @*/ String indirizzoConsegna;
    private /*@ spec_public @*/ ArrayList<ProductBean> prodotti;

    // Costruttore
    // La lista dei prodotti non viene creata: resta null finché non la imposta setProdotti.
    //@ public normal_behavior
    //@ ensures idOrdine == 0 && prezzoTot == 0.0 && percentualeIva == 0;
    //@ ensures dataInoltro.isEmpty() && indirizzoConsegna.isEmpty() && prodotti == null;
    public OrdineBean() {
        this.idOrdine = 0;
        this.prezzoTot = 0;
        this.percentualeIva = 0;
        this.dataInoltro = "";
        this.indirizzoConsegna = "";
    }

	// Getter e Setter
    //@ public normal_behavior
    //@   ensures \result == prodotti;
    //@ spec_pure
    public ArrayList<ProductBean> getProdotti() {
        return prodotti;
    }

    //@ public normal_behavior
    //@   assignable this.prodotti;
    //@   ensures this.prodotti == prodotti;
    public void setProdotti(ArrayList<ProductBean> prodotti) {
        this.prodotti = prodotti;
    }

    //@ public normal_behavior
    //@   ensures \result == idOrdine;
    //@ spec_pure
    public int getIdOrdine() {
        return idOrdine;
    }

    //@ public normal_behavior
    //@   assignable this.idOrdine;
    //@   ensures this.idOrdine == idOrdine;
    public void setIdOrdine(int idOrdine) {
        this.idOrdine = idOrdine;
    }

    //@ public normal_behavior
    //@   ensures Double.compare(\result, prezzoTot) == 0;
    //@ spec_pure
    public double getPrezzoTot() {
        return prezzoTot;
    }

    //@ public normal_behavior
    //@   assignable this.prezzoTot;
    //@   ensures Double.compare(this.prezzoTot, prezzoTot) == 0;
    public void setPrezzoTot(double prezzoTot) {
        this.prezzoTot = prezzoTot;
    }

    //@ public normal_behavior
    //@   ensures \result == percentualeIva;
    //@ spec_pure
    public int getPercentualeIva() {
        return percentualeIva;
    }

    //@ public normal_behavior
    //@   assignable this.percentualeIva;
    //@   ensures this.percentualeIva == percentualeIva;
    public void setPercentualeIva(int percentualeIva) {
        this.percentualeIva = percentualeIva;
    }

    //@ public normal_behavior
    //@   ensures \result == dataInoltro;
    //@ spec_pure
    public String getDataInoltro() {
        return dataInoltro;
    }

    //@ public normal_behavior
    //@   assignable this.dataInoltro;
    //@   ensures this.dataInoltro == dataInoltro;
    public void setDataInoltro(String dataInoltro) {
        this.dataInoltro = dataInoltro;
    }

    //@ public normal_behavior
    //@   ensures \result == indirizzoConsegna;
    //@ spec_pure
    public String getIndirizzoConsegna() {
        return indirizzoConsegna;
    }

    //@ public normal_behavior
    //@   assignable this.indirizzoConsegna;
    //@   ensures this.indirizzoConsegna == indirizzoConsegna;
    public void setIndirizzoConsegna(String indirizzoConsegna) {
        this.indirizzoConsegna = indirizzoConsegna;
    }
}
