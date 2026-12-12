# Lab 5 · Verifica JML
Utilizziamo OpenJML 21.0.29 per Windows, con JDK 21 e prover Z3 5.1.0 inclusi, siccome sono le versioni utilizzate da noi in locale.
[`scripts/Invoke-OpenJml.ps1`](scripts/Invoke-OpenJml.ps1) compila con Maven e lancia **ESC** sui 121 metodi
(elencati sotto), con timeout di 10 s, e **RAC** sulle stesse classi tranne
`ProductModel`, eseguendo i test di unità con il profilo Maven `openjml-rac`. Opzioni: `-encoding UTF-8` e
`--nullable-by-default`, perché in alcuni casi il codice ammette `null`.

**In CI** la verifica è nel workflow manuale [*OpenJML Verification*](.github/workflows/openjml.yml).
OpenJML viene scaricato
dalla release ufficiale e confrontato con il suo SHA-256.

- **Fallisce** se le specifiche JML non compilano o se un test RAC fallisce.
- **Non fallisce** per i metodi che ESC non riesce a dimostrare per motivi legati alle librerie utilizzate
  ([ESC Results](#esc-results)). Sul runner, più lento, qualche metodo in più può superare il limite di 10 s.
- **Risultati**: il report è nella pagina della run, log e report nell'artefatto `openjml-results`.

**Componenti**, divisi secondo le categorie dello step 7.1:

| Categoria | Verificati con JML | Esclusi |
|---|---|---|
| Service classes | nessuno: il progetto non ha uno strato di servizi | DAO, dove stanno le regole: integrazione con il database (JDBC) |
| Data validation | vincoli dei bean; controlli dei form di `AdminControl`, `ProductControl`, `CartControl` e `UserControl`; `tipoImmagine`; `Html.escape` | — |
| State management | `CartBean`, il carrello tenuto in sessione | — |
| Security checks | `AuthFilter.isAreaAdmin`, `UserControl.hashPassword`, `ProductModel.ordinaPerId` | `doFilter` e il controllo del ruolo in `AdminControl` (test 59-68b) |

Restano esclusi anche la gestione delle richieste nelle servlet (controller) e le JSP (presentazione).

## Specifications Added

Pre e postcondizioni sono nel codice, come annotazioni JML; i contratti dei bean sono spiegati in
[design.md §7.2](docs/design.md#72-bean), che è un documento non richiesto ma costruito da noi siccome il sistema era completamente privo di documentazione. Classi e metodi annotati:

| Classe | Metodi |
|---|---|
| [`CartBean`](src/main/java/Model/Bean/CartBean.java), [`ProductBean`](src/main/java/Model/Bean/ProductBean.java), [`RecensioneBean`](src/main/java/Model/Bean/RecensioneBean.java), [`OrdineBean`](src/main/java/Model/Bean/OrdineBean.java), [`UserBean`](src/main/java/Model/Bean/UserBean.java) | tutti (101) |
| [`AdminControl`](src/main/java/admin/AdminControl.java) | `scontoValido`, `prodottoDalForm` |
| [`ProductControl`](src/main/java/control/ProductControl.java) | `punteggioValido`, `interoPositivo` |
| [`CartControl`](src/main/java/control/CartControl.java) | `sottoGiacenza` |
| [`UserControl`](src/main/java/control/UserControl.java) | `datiRegistrazioneValidi`, `vuoto`, `passwordIsValid`, `isAllLetter`, `isAlphanumeric`, `emailIsValid`, `phoneNumberIsValid`, `birthDateIsValid`, `hashPassword` |
| [`GetPicturesControl`](src/main/java/GestioneIMG/GetPicturesControl.java) | `tipoImmagine` |
| [`Html`](src/main/java/control/Html.java) | `escape`, `primoDaSostituire`, costruttore privato |
| [`AuthFilter`](src/main/java/control/AuthFilter.java) | `isAreaAdmin` |
| [`ProductModel`](src/main/java/Model/ProductModel.java) | `ordinaPerId` |

Invarianti: `CartBean` (lista non null, dimensione ≥ 0), `ProductBean` (sconto 0–100, giacenza e quantità
≥ 0), `RecensioneBean` (data non null, voto −1 o 1–5). Getter, ricerche e controlli sono `spec_pure`; tutti
i metodi sono `normal_behavior`, tranne `ordinaPerId`, che ha anche un caso `exceptional_behavior`.

## ESC Results

ESC dimostra **97 metodi su 121**. Gli altri 24 non indicano errori nel codice: ESC non analizza il JDK ma
ne usa i modelli JML, e la prova resta aperta quando un modello dice troppo poco o si superano i 10 s.

Problemi trovati → soluzione adottata:
- Il ciclo di `indicePerId` non si dimostrava: il modello di `ArrayList` non garantisce `size() ≥ 0` →
  aggiunto all'invariante di `CartBean`.
- L'invariante "nessun null nella lista" faceva fallire 5 prove di `CartBean` → diventato precondizione dei
  metodi che lo usano.
- Modelli delle librerie nei bean (11 metodi): `List.remove` può lanciare eccezioni (rimozioni dal
  carrello) e `List.get` restituire `null` con `--nullable-by-default` (`indicePerId`); `Date` (costruttori
  di `RecensioneBean` e `UserBean`, `isEmpty` di `RecensioneBean`); `Objects.hash` (`hashCode`);
  `Object.toString` (`toString`, `StartoJSON`) → nessuna modifica: li controlla RAC, tranne `toString` e
  `StartoJSON`, che nessun test esegue.
- Modelli delle librerie nei controlli (11 metodi): espressioni regolari (`Pattern`) dei controlli di
  `UserControl`; `LocalDate` (`birthDateIsValid`); `trim` (`vuoto`); `indexOf` (`primoDaSostituire`);
  `MessageDigest` e `String.format` (`hashPassword`); `toLowerCase(Locale)` (`isAreaAdmin`);
  `Integer.parseInt`, che nel modello vieta `null` (`interoPositivo`, che gestisce l'errore) → nessuna
  modifica: li controlla tutti RAC.
- `Html.escape` e `prodottoDalForm` superano i 10 s → lasciati a RAC (test 79, 69f, 69g).

## RAC Results

RAC esegue i test di unità (JUnit e Mockito) sulle classi elencate sopra, compilate da OpenJML con i
controlli: **469 test superati**, i 463 della suite e i 6 di `verifica.RacTest`. Controlla solo i casi che
i test eseguono; nei test di DAO, servlet e filtro i dati vengono da Mockito.

Problemi trovati → soluzione adottata:
- Superare i test non provava che i controlli fossero attivi → `verifica.RacTest` si aspetta le violazioni
  di precondizioni (`setProducts(null)`, sconto 101, `tipoImmagine(null)`, `isAreaAdmin` senza percorso) e
  dell'invariante (sconto 150 scritto con la riflessione).
- `\old` leggeva la quantità di un prodotto assente → ora la legge solo se il prodotto esiste.
- In `ProductControl`, `"recensione".equalsIgnoreCase(action)` con `action` null (test 71m): Java dà `false`,
  ma il modello JML di `String` non accetta `null` → l'azione mancante si controlla prima del confronto.
- `prodottoDalForm` creava un prodotto con sconto 101 prima di scartarlo, violando l'invariante → ora
  controlla i valori prima di creare il prodotto.
- Con i controlli, `eseguiAzione` di `UserControl` e `CartControl` e `gestisciCarrello` superavano i 64 KB
  di bytecode per metodo → `//@ skiprac` su questi tre; i metodi che li chiamano restano controllati.
- RAC riscrive i try-with-resources e perde le eccezioni soppresse: fallivano i test con query e chiusura
  entrambe fallite (17f, 17h) → `ProductModel` resta fuori da RAC; il suo contratto, `ordinaPerId`, è
  dimostrato da ESC.

## Verification Success

| Categoria | Dimostrati da ESC | Solo con RAC | Non verificati |
|---|---|---|---|
| State management | 7: creazione, aggiunta, ricerca e incremento del carrello | 3: rimozioni dal carrello, `indicePerId` | — |
| Data validation: vincoli dei bean | 83: tutta `OrdineBean`; costruttore, `isEmpty` ed `equals` di `ProductBean`; `equals` di `RecensioneBean`; getter e setter | 5: `hashCode`, costruttori di `RecensioneBean` e `UserBean`, `isEmpty` di `RecensioneBean` | 3: i due `toString` e `StartoJSON` |
| Data validation: controlli | 6: `scontoValido`, `punteggioValido`, `sottoGiacenza`, `datiRegistrazioneValidi`, `tipoImmagine`, costruttore di `Html` | 11: `escape`, `primoDaSostituire`, `prodottoDalForm`, `interoPositivo`, gli altri 7 controlli di `UserControl` | — |
| Security checks | 1: `ordinaPerId` | 2: `isAreaAdmin`, `hashPassword` | — |
| **Totale** | **97** | **21** | **3** |

## Lessons Learned

- **Non ogni invariante aiuta.** "Nessun null nel carrello" impediva al prover di dimostrare cinque metodi;
  scritto come precondizione dice la stessa cosa senza bloccarlo.
- **Un invariante vincola anche chi usa la classe.** Quando `ProductBean` ha ricevuto l'invariante (0 <= sconto <= 100), `prodottoDalForm` di `AdminControl` non poteva più creare prima un prodotto con lo sconto ricevuto dal
form e poi scartarlo dopo il controllo se il valore non rispettava la condizione (comportamento originale ed erroneo del codice). Ciò ci ha portato ad invertire l'ordine delle operazioni (prima si controllano i valori,
poi si crea il prodotto), evitando di istanziare ogni volta un oggetto per poi eliminarlo subito dopo se errato.
- **I contratti fanno leggere il codice con attenzione.** Sono emersi la lista null di `OrdineBean` e il
  `MyClass{` del `toString` di `ProductBean`.
- **RAC vale quanto i test.** Controlla i contratti di ogni bean che i test attraversano, ma non i metodi che
  nessun test esegue, per quello si usa ESC.
- **ESC dimostra il codice che non dipende dalle librerie.** Confronti tra interi, byte e chiamate a
  metodi già specificati si dimostrano in pochi secondi; regex, date, hash e stringhe dipendono dai modelli
  di OpenJML e restano a RAC. Dove la regola completa è una regex o dipende dalla data di oggi
  (`emailIsValid`, `phoneNumberIsValid`, `birthDateIsValid`) il contratto è parziale.