package Model.Bean;

import java.sql.Date;

public class UserBean {

    private /*@ spec_public @*/ int ID;
    private /*@ spec_public @*/ String Nome;
    private /*@ spec_public @*/ String Cognome;
    private /*@ spec_public @*/ String UserName;
    private /*@ spec_public @*/ Date DataNascita;
    private /*@ spec_public @*/ String email;
    private /*@ spec_public @*/ String password;
    private /*@ spec_public @*/ String indirizzoBase;
    private /*@ spec_public @*/ String numeroDiTelefono;
    private /*@ spec_public @*/ boolean permessiAdmin;
    private /*@ spec_public @*/ int cartID;

    // Utente vuoto: ID 0, testi vuoti, data di nascita all'istante 0, nessun carrello (-1), non admin.
    //@ public normal_behavior
    //@ ensures ID == 0 && cartID == -1 && !permessiAdmin;
    //@ ensures Nome.isEmpty() && Cognome.isEmpty() && UserName.isEmpty() && email.isEmpty() && password.isEmpty();
    //@ ensures numeroDiTelefono.isEmpty() && indirizzoBase.isEmpty();
    //@ ensures DataNascita != null && DataNascita.getTime() == 0;
    public UserBean() {

        this.ID = 0;
        this.Nome = "";
        this.Cognome = "";
        this.UserName = "";
        this.DataNascita = new Date(0); // Imposta la data su Epoch (1 gennaio 1970)
        this.email = "";
        this.password = "";
        this.cartID = -1;
        this.numeroDiTelefono = "";
        this.indirizzoBase = "";
        this.permessiAdmin = false;
    }

    //@ public normal_behavior
    //@   ensures \result == ID;
    //@ spec_pure
    public int getID() {
        return ID;
    }

    //@ public normal_behavior
    //@   assignable this.ID;
    //@   ensures this.ID == ID;
    public void setID(int ID) {
        this.ID = ID;
    }

    //@ public normal_behavior
    //@   ensures \result == cartID;
    //@ spec_pure
    public int getCartID() {
        return cartID;
    }

    //@ public normal_behavior
    //@   assignable this.cartID;
    //@   ensures this.cartID == cartID;
    public void setCartID(int cartID) {
        this.cartID = cartID;
    }

    //@ public normal_behavior
    //@   ensures \result == Nome;
    //@ spec_pure
    public String getNome() {
        return Nome;
    }

    //@ public normal_behavior
    //@   assignable this.Nome;
    //@   ensures this.Nome == Nome;
    public void setNome(String Nome) {
        this.Nome = Nome;
    }

    //@ public normal_behavior
    //@   ensures \result == Cognome;
    //@ spec_pure
    public String getCognome() {
        return Cognome;
    }

    //@ public normal_behavior
    //@   assignable this.Cognome;
    //@   ensures this.Cognome == Cognome;
    public void setCognome(String Cognome) {
        this.Cognome = Cognome;
    }

    //@ public normal_behavior
    //@   ensures \result == UserName;
    //@ spec_pure
    public String getUserName() {
        return UserName;
    }

    //@ public normal_behavior
    //@   assignable this.UserName;
    //@   ensures this.UserName == user;
    public void setUserName(String user) {
        this.UserName = user;
    }

    //@ public normal_behavior
    //@   ensures \result == DataNascita;
    //@ spec_pure
    public Date getDataNascita() {
        return DataNascita;
    }

    //@ public normal_behavior
    //@   assignable this.DataNascita;
    //@   ensures this.DataNascita == DataNascita;
    public void setDataNascita(Date DataNascita) {
        this.DataNascita = DataNascita;
    }

    //@ public normal_behavior
    //@   ensures \result == email;
    //@ spec_pure
    public String getEmail() {
        return email;
    }

    //@ public normal_behavior
    //@   assignable this.email;
    //@   ensures this.email == email;
    public void setEmail(String email) {
        this.email = email;
    }

    //@ public normal_behavior
    //@   ensures \result == indirizzoBase;
    //@ spec_pure
    public String getIndirizzoBase() {
        return indirizzoBase;
    }

    //@ public normal_behavior
    //@   assignable this.indirizzoBase;
    //@   ensures this.indirizzoBase == indirizzoBase;
    public void setIndirizzoBase(String indirizzoBase) {
        this.indirizzoBase = indirizzoBase;
    }

    //@ public normal_behavior
    //@   ensures \result == numeroDiTelefono;
    //@ spec_pure
    public String getPhoneNumber() {
        return numeroDiTelefono;
    }

    //@ public normal_behavior
    //@   assignable this.numeroDiTelefono;
    //@   ensures this.numeroDiTelefono == numeroDiTelefono;
    public void setPhoneNumber(String numeroDiTelefono) {
        this.numeroDiTelefono = numeroDiTelefono;
    }

    //@ public normal_behavior
    //@   ensures \result == permessiAdmin;
    //@ spec_pure
    public boolean getPermessiAdmin() {
        return permessiAdmin;
    }

    //@ public normal_behavior
    //@   assignable this.permessiAdmin;
    //@   ensures this.permessiAdmin == permessiAdmin;
    public void setPermessiAdmin(boolean permessiAdmin) {
        this.permessiAdmin = permessiAdmin;
    }

    //@ public normal_behavior
    //@   ensures \result == password;
    //@ spec_pure
    public String getPassword() {
        return password;
    }

    //@ public normal_behavior
    //@   assignable this.password;
    //@   ensures this.password == password;
    public void setPassword(String password) {
        this.password = password;
    }
}
