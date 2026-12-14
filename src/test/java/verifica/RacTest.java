package verifica;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.servlet.http.HttpServletRequest;

import Model.Bean.CartBean;
import Model.Bean.ProductBean;
import control.AuthFilter;
import GestioneIMG.GetPicturesControl;

/**
 * Test 80 di pianoTest.md: dimostrano che i controlli JML sono davvero attivi nelle classi compilate da
 * OpenJML con --rac. Senza questi casi, i test superati non distinguerebbero "nessun contratto violato"
 * da "nessun contratto controllato".
 *
 * Hanno il tag "rac": nell'esecuzione normale sono esclusi, perché senza RAC le violazioni non vengono
 * segnalate; li esegue solo il profilo Maven openjml-rac (scripts/Invoke-OpenJml.ps1).
 */
@Tag("rac")
@DisplayName("RAC - controlli JML attivi (solo profilo openjml-rac)")
class RacTest {

    // Test 80a
    @Test
    @DisplayName("80a - un uso corretto dei contratti non solleva violazioni")
    void usoCorretto_nessunaViolazione() {
        CartBean carrello = new CartBean();
        ArrayList<ProductBean> prodotti = new ArrayList<>();
        ProductBean prodotto = new ProductBean();
        prodotto.setID(7);

        assertDoesNotThrow(() -> {
            carrello.setProducts(prodotti);
            carrello.addProduct(prodotto);
            carrello.incrementaQuantitàOrdinata(prodotto);
        }, "Nessun contratto è violato");
        assertAll(
            () -> assertSame(prodotti, carrello.getProducts(), "Il getter restituisce la lista del setter"),
            () -> assertTrue(carrello.contiene(prodotto), "Il prodotto aggiunto è nel carrello"));
    }

    // Test 80b
    @Test
    @DisplayName("80b - setProducts(null) viola la precondizione di CartBean")
    void setProductsNull_violazionePrecondizione() {
        CartBean carrello = new CartBean();

        AssertionError violazione = assertThrows(AssertionError.class, () -> carrello.setProducts(null));
        assertTrue(violazione.getMessage().contains("JML precondition is false"),
                "Messaggio di RAC: " + violazione.getMessage());
    }

    // Test 80c
    @Test
    @DisplayName("80c - uno sconto di 101 viola la precondizione che protegge l'invariante di ProductBean")
    void scontoFuoriIntervallo_violazionePrecondizione() {
        ProductBean prodotto = new ProductBean();

        AssertionError violazione = assertThrows(AssertionError.class, () -> prodotto.setPercentualeSconto(101));
        assertTrue(violazione.getMessage().contains("JML precondition is false"),
                "Messaggio di RAC: " + violazione.getMessage());
    }

    // Test 80d
    @Test
    @DisplayName("80d - un oggetto reso incoerente senza passare dai setter viola l'invariante")
    void statoIncoerente_violazioneInvariante() throws ReflectiveOperationException {
        ProductBean prodotto = new ProductBean();
        // La riflessione aggira i setter e i loro controlli: è l'unico modo di rompere l'invariante
        // dall'esterno, e RAC se ne accorge alla chiamata successiva.
        Field sconto = ProductBean.class.getDeclaredField("percentualeSconto");
        sconto.setAccessible(true);
        sconto.setInt(prodotto, 150);

        AssertionError violazione = assertThrows(AssertionError.class, () -> prodotto.setNome("Rossetto"));
        // RAC lo segnala come "JML assumed invariant is false on entering method ...setNome".
        assertTrue(violazione.getMessage().contains("invariant is false"),
                "Messaggio di RAC: " + violazione.getMessage());
    }

    // Test 80e
    @Test
    @DisplayName("80e - tipoImmagine(null) viola la precondizione di GetPicturesControl (data validation)")
    void tipoImmagineNull_violazionePrecondizione() throws ReflectiveOperationException {
        // Metodo di una servlet, visibile solo nel suo package: lo si chiama con la riflessione.
        Method tipoImmagine = GetPicturesControl.class.getDeclaredMethod("tipoImmagine", byte[].class);
        tipoImmagine.setAccessible(true);

        AssertionError violazione = violazioneJml(() -> tipoImmagine.invoke(null, (Object) null));
        assertTrue(violazione.getMessage().contains("JML precondition is false"),
                "Messaggio di RAC: " + violazione.getMessage());
    }

    // Test 80f
    @Test
    @DisplayName("80f - isAreaAdmin senza servletPath viola la precondizione di AuthFilter (security checks)")
    void areaAdminSenzaPercorso_violazionePrecondizione() throws ReflectiveOperationException {
        Method isAreaAdmin = AuthFilter.class.getDeclaredMethod("isAreaAdmin", HttpServletRequest.class);
        isAreaAdmin.setAccessible(true);
        HttpServletRequest richiesta = mock(HttpServletRequest.class);
        when(richiesta.getServletPath()).thenReturn(null);

        AssertionError violazione = violazioneJml(() -> isAreaAdmin.invoke(null, richiesta));
        assertTrue(violazione.getMessage().contains("JML precondition is false"),
                "Messaggio di RAC: " + violazione.getMessage());
    }

    /** La violazione di RAC lanciata dal metodo chiamato con la riflessione, che la avvolge. */
    private static AssertionError violazioneJml(ChiamataRiflessa chiamata) {
        InvocationTargetException errore = assertThrows(InvocationTargetException.class, chiamata::esegui);
        assertTrue(errore.getCause() instanceof AssertionError, "Attesa una violazione JML: " + errore.getCause());
        return (AssertionError) errore.getCause();
    }

    @FunctionalInterface
    private interface ChiamataRiflessa {
        void esegui() throws ReflectiveOperationException;
    }
}
