# libs

`jmh-core-1.37-all.jar` è AMBER, l'estensione di JMH 1.37 con il warm-up dinamico (`@DynamicHalt`) usata
nel Lab 6 (vedi [benchmarking.md](../benchmarking.md)). Non è pubblicato su Maven Central, quindi è qui e si
installa nel repository Maven locale con:

```powershell
./mvnw install:install-file -Dfile=libs/jmh-core-1.37-all.jar -DgroupId=org.openjdk.jmh -DartifactId=jmh-core -Dversion=1.37-extended -Dpackaging=jar
```

- Origine: <https://github.com/AntonioTrovato/AMBER>, commit `dcc5c654be1e87bf78079830b27c6a67eb8b8d25`.
- SHA-256: `b13f082d9aa3956c158fe66f870123131a2206e4702e21be867af3685cb88d0d`.
- Licenza: GPL v2 con Classpath Exception, come JMH; i sorgenti sono nella cartella `jmh-1.37` del repository
  di AMBER.
