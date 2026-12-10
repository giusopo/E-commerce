package Model.Bean;

import java.util.ArrayList;
import java.util.List;

public class CartBean {
    private /*@ spec_public @*/ ArrayList<ProductBean> products;
    // La lista c'è sempre. Che la sua dimensione non sia negativa è ovvio in Java, ma il modello di
    // ArrayList di OpenJML non lo dice: dichiararlo qui permette a ESC di usarlo.
    //@ public invariant products != null && products.size() >= 0;

	//@ public normal_behavior
	//@ ensures products.isEmpty();
	public CartBean() {
		this.products = new ArrayList<ProductBean>();
	}

    /*@ public normal_behavior
      @   requires p != null && products.size() < Integer.MAX_VALUE;
      @   old Object[] prima = products.toArray();
      @   assignable products.objectState;
      @   ensures products.size() == prima.length + 1 && products.get(prima.length) == p;
      @   ensures (\forall int i; 0 <= i && i < prima.length; products.get(i) == prima[i]);
      @*/
    // Niente stampa di debug su System.out: costava circa dieci volte l'aggiunta stessa (benchmarking.md, Lab 6).
    public void addProduct(ProductBean p) {
        products.add(p);
    }
    
	/*@ public normal_behavior
	  @   requires product != null;
	  @   requires (\forall int i; 0 <= i && i < products.size(); products.get(i) != null);
	  @   old int indice = indicePerId(product.getID());
	  @   {|
	  @     requires indice < 0;
	  @     assignable \nothing;
	  @   also
	  @     requires indice >= 0;
	  @     old Object[] prima = products.toArray();
	  @     assignable products.objectState;
	  @     ensures products.size() == prima.length - 1;
	  @     ensures (\forall int i; 0 <= i && i < products.size();
	  @         products.get(i) == prima[i < indice ? i : i + 1]);
	  @   |}
	  @*/
	public void deleteProduct(ProductBean product) {
		int indice = indicePerId(product.getID());
		if (indice >= 0) {
			products.remove(indice);
		}
 	}

    //@ public normal_behavior
    //@   ensures \result == products;
    //@ spec_pure
    public List<ProductBean> getProducts() {
        return products;
    }

    /*@ public normal_behavior
      @   requires carrello != null && carrello.size() >= 0;
      @   assignable products;
      @   ensures products == carrello;
      @*/
    public void setProducts(/*@ nullable @*/ ArrayList<ProductBean> carrello) {
        this.products = carrello;
    }
    
    // I prodotti si confrontano per ID: il servlet passa un prodotto appena ricaricato dal DB,
    // che può avere prezzo, sconto o magazzino diversi da quello salvato nel carrello.
    //@ public normal_behavior
    //@ requires bean != null;
    //@ requires (\forall int i; 0 <= i && i < products.size(); products.get(i) != null);
    //@ ensures \result == (indicePerId(bean.getID()) >= 0);
    //@ spec_pure
    public boolean contiene(ProductBean bean) {
        return indicePerId(bean.getID()) >= 0;
    }

    /*@ public normal_behavior
      @   requires bean != null;
      @   requires (\forall int i; 0 <= i && i < products.size(); products.get(i) != null);
      @   old int indice = indicePerId(bean.getID());
      @   old ProductBean voce = indice < 0 ? null : products.get(indice);
      @   old int quantita = voce == null ? 0 : voce.getQTA_ordinata();
      @   {|
      @     requires indice < 0;
      @     assignable \nothing;
      @   also
      @     requires indice >= 0;
      @     requires quantita < Integer.MAX_VALUE;
      @     assignable voce.QTAordinata;
      @     ensures voce.getQTA_ordinata() == quantita + 1;
      @   |}
      @*/
    public void incrementaQuantitàOrdinata(ProductBean bean) {
        int indice = indicePerId(bean.getID());
        if (indice >= 0) {
            ProductBean voce = products.get(indice);
            voce.setQTA_ordinata(voce.getQTA_ordinata() + 1);
        }
    }

    /*@ public normal_behavior
      @   requires bean != null;
      @   requires (\forall int i; 0 <= i && i < products.size(); products.get(i) != null);
      @   old int indice = indicePerId(bean.getID());
      @   {|
      @     requires indice < 0;
      @     assignable \nothing;
      @   also
      @     requires indice >= 0;
      @     old ProductBean voce = products.get(indice);
      @     old int quantita = voce.getQTA_ordinata();
      @     requires quantita > 1;
      @     assignable voce.QTAordinata;
      @     ensures voce.getQTA_ordinata() == quantita - 1;
      @   also
      @     requires indice >= 0;
      @     old ProductBean voce = products.get(indice);
      @     old int quantita = voce.getQTA_ordinata();
      @     requires quantita <= 1;
      @     old Object[] prima = products.toArray();
      @     assignable products.objectState;
      @     ensures voce.getQTA_ordinata() == quantita;
      @     ensures products.size() == prima.length - 1;
      @     ensures (\forall int i; 0 <= i && i < products.size();
      @         products.get(i) == prima[i < indice ? i : i + 1]);
      @   |}
      @*/
    public void rimuoviSingolaQuantitàOrdinata(ProductBean bean) {
        int indice = indicePerId(bean.getID());
        if (indice >= 0) {
            ProductBean voce = products.get(indice);
            int quantità = voce.getQTA_ordinata();
            if (quantità <= 1) {
                products.remove(indice);
            } else {
                voce.setQTA_ordinata(quantità - 1);
            }
        }
    }
    
    /*@ public normal_behavior
      @   requires product != null;
      @   requires (\forall int i; 0 <= i && i < products.size(); products.get(i) != null);
      @   old int indice = indicePerId(product.getID());
      @   ensures \result == (indice < 0 ? -1 : products.get(indice).getQTA_ordinata());
      @*/
    //@ spec_pure
    public int getQuantitàOrdinata(ProductBean product) {
        int indice = indicePerId(product.getID());
        return indice < 0 ? -1 : products.get(indice).getQTA_ordinata();
    }

    //@ public normal_behavior
    //@ requires (\forall int i; 0 <= i && i < products.size(); products.get(i) != null);
    //@ ensures -1 <= \result && \result < products.size();
    //@ ensures \result >= 0 ==> products.get(\result).getID() == id;
    //@ ensures (\forall int i; 0 <= i && i < (\result < 0 ? products.size() : \result);
    //@     products.get(i).getID() != id);
    //@ spec_pure
    private /*@ spec_public @*/ int indicePerId(int id) {
        int size = products.size();
        int i = 0;
        //@ maintaining 0 <= i && i <= size;
        //@ maintaining (\forall int j; 0 <= j && j < i; products.get(j).getID() != id);
        //@ loop_writes i;
        //@ decreases size - i;
        while (i < size && products.get(i).getID() != id) {
            i++;
        }
        return i < size ? i : -1;
    }
}
