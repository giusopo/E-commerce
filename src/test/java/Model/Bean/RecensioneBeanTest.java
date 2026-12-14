package Model.Bean;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Date;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Test 10e, 10f e 10h-10l di pianoTest.md: contratto equals/hashCode e isEmpty di RecensioneBean, che
 * prima ridefiniva equals senza hashCode e senza confrontare l'autore.
 *
 * Come in ProductBeanTest, per ogni campo confrontato c'è un caso in cui solo quel campo è diverso:
 * così ogni condizione di equals e di isEmpty diventa falsa almeno una volta.
 */
@DisplayName("RecensioneBean - contratto equals/hashCode e isEmpty")
class RecensioneBeanTest {

    private static RecensioneBean recensione(int autore) {
        RecensioneBean r = new RecensioneBean();
        r.setID(7);
        r.setDataInserimento(Date.valueOf("2026-10-15"));
        r.setVotazione(4);
        r.setCommento("Ottima tenuta");
        r.setPRODOTTO_ID(12);
        r.setUserID(autore);
        return r;
    }

    /**
     * Modifica di un solo campo, con un valore diverso sia da quello di recensione(30)
     * sia da quello di un bean appena creato. L'autore si prova a parte nel test 10f.
     */
    static Stream<Arguments> unSoloCampoCambiato() {
        return Stream.of(
                campo("ID", r -> r.setID(8)),
                campo("data di inserimento", r -> r.setDataInserimento(Date.valueOf("2026-10-16"))),
                campo("votazione", r -> r.setVotazione(5)),
                campo("commento", r -> r.setCommento("Si secca subito")),
                campo("prodotto", r -> r.setPRODOTTO_ID(13)));
    }

    /** Per isEmpty conta anche l'autore: un bean nuovo ha userID -1. */
    static Stream<Arguments> unSoloCampoValorizzato() {
        return Stream.concat(unSoloCampoCambiato(), Stream.of(campo("autore", r -> r.setUserID(30))));
    }

    private static Arguments campo(String nome, Consumer<RecensioneBean> modifica) {
        return Arguments.of(Named.of(nome, modifica));
    }

    // Test 10e
    @Test
    @DisplayName("10e - recensioni uguali hanno lo stesso hashCode")
    void recensioniUguali_stessoHashCode() {
        RecensioneBean a = recensione(30);
        RecensioneBean b = recensione(30);
        Set<RecensioneBean> insieme = new HashSet<>(Set.of(a));

        // Guardia: se a e b non sono uguali, confrontare gli hashCode non ha senso.
        assertEquals(a, b, "Precondizione: le due recensioni sono uguali per equals()");
        assertAll(
                () -> assertEquals(a.hashCode(), b.hashCode(),
                        "Oggetti uguali per equals() devono avere lo stesso hashCode()"),
                () -> assertTrue(insieme.contains(b), "Un HashSet che contiene a dovrebbe trovare anche b"));
    }

    // Test 10f
    @Test
    @DisplayName("10f - recensioni che differiscono solo per l'autore non sono uguali")
    void autoreDiverso_recensioniDiverse() {
        assertNotEquals(recensione(30), recensione(31), "L'autore fa parte della recensione");
    }

    // Test 10h
    @ParameterizedTest(name = "[{index}] {0} diverso")
    @MethodSource("unSoloCampoCambiato")
    @DisplayName("10h - equals: recensioni che differiscono in un solo campo non sono uguali")
    void equals_unSoloCampoDiverso_recensioniDiverse(Consumer<RecensioneBean> modifica) {
        RecensioneBean diversa = recensione(30);
        modifica.accept(diversa);

        assertNotEquals(recensione(30), diversa, "Un campo diverso dovrebbe rendere le recensioni diverse per equals()");
    }

    // Test 10i
    // assertNotEquals(recensione, altro) chiama recensione.equals(altro): è il metodo da provare.
    @ParameterizedTest(name = "[{index}] {0}")
    @NullSource
    @ValueSource(strings = "Ottima tenuta")
    @DisplayName("10i - equals: una recensione è diversa da null e da un oggetto di un'altra classe")
    void equals_nullOAltraClasse_false(Object altro) {
        assertNotEquals(recensione(30), altro, "equals() dovrebbe restituire false con " + altro);
    }

    // Test 10j
    @Test
    @DisplayName("10j - equals: una recensione è uguale a sé stessa")
    void equals_stessoOggetto_true() {
        RecensioneBean recensione = recensione(30);
        // Lo stesso oggetto, con un secondo riferimento: assertEquals chiama recensione.equals(stessa).
        RecensioneBean stessa = recensione;

        assertEquals(recensione, stessa, "equals() dovrebbe essere riflessivo");
    }

    // Test 10k
    @ParameterizedTest(name = "[{index}] {0} valorizzato")
    @MethodSource("unSoloCampoValorizzato")
    @DisplayName("10k - isEmpty: una recensione nuova è vuota, con un solo campo valorizzato non lo è più")
    void isEmpty_unSoloCampoValorizzato_false(Consumer<RecensioneBean> modifica) {
        RecensioneBean bean = new RecensioneBean();
        // Guardia: il bean appena creato deve essere vuoto, altrimenti il controllo successivo non dice nulla.
        assertTrue(bean.isEmpty(), "Una RecensioneBean appena creata dovrebbe essere vuota");

        modifica.accept(bean);

        assertFalse(bean.isEmpty(), "Con un campo valorizzato la recensione non dovrebbe risultare vuota");
    }

    // Test 10l
    @Test
    @DisplayName("10l - isEmpty: un commento null conta come vuoto, come il commento \"\" del costruttore")
    void isEmpty_commentoNull_true() {
        RecensioneBean bean = new RecensioneBean();
        bean.setCommento(null);

        assertTrue(bean.isEmpty(), "Senza commento e con gli altri campi di default la recensione è vuota");
    }
}
