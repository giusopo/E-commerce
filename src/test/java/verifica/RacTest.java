package verifica;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import Model.Bean.CartBean;
import Model.Bean.ProductBean;

/**
 * Test 80 di pianoTest.md: dimostrano che i controlli JML sono davvero attivi nelle classi compilate da
 * OpenJML con --rac. Senza questi casi, 383 test superati non distinguerebbero "nessun contratto violato"
 * da "nessun contratto controllato".
 *
 * Hanno il tag "rac": nell'esecuzione normale sono esclusi, perché senza RAC le violazioni non vengono
 * segnalate; li esegue solo il profilo Maven openjml-rac (scripts/Invoke-OpenJml.ps1).
 */
@Tag("rac")
@DisplayName("RAC - controlli JML attivi (solo profilo openjml-rac)")
class RacTest {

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

    @Test
    @DisplayName("80b - setProducts(null) viola la precondizione di CartBean")
    void setProductsNull_violazionePrecondizione() {
        CartBean carrello = new CartBean();

        AssertionError violazione = assertThrows(AssertionError.class, () -> carrello.setProducts(null));
        assertTrue(violazione.getMessage().contains("JML precondition is false"),
                "Messaggio di RAC: " + violazione.getMessage());
    }

    @Test
    @DisplayName("80c - uno sconto di 101 viola la precondizione che protegge l'invariante di ProductBean")
    void scontoFuoriIntervallo_violazionePrecondizione() {
        ProductBean prodotto = new ProductBean();

        AssertionError violazione = assertThrows(AssertionError.class, () -> prodotto.setPercentualeSconto(101));
        assertTrue(violazione.getMessage().contains("JML precondition is false"),
                "Messaggio di RAC: " + violazione.getMessage());
    }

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
}
