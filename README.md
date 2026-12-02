# Monitor Hondash

App Android (Kotlin + Jetpack Compose) de telemetria para carros Honda.

## Fontes de dados
- **HonDash (Wi-Fi):** WebSocket do backend HonDash em `ws://<ip-do-raspberry>:5678`, mensagens `{"data": {...}}` a cada 100 ms (K-Pro v2/v3/v4, S300 v3).
- **OBD-II ELM327 (Bluetooth clássico/SPP):** PIDs de modo 01, códigos de falha (03/07) e limpeza (04).
- **Simulador:** dados realistas sem carro.

## Funções
Painel ao vivo (conta-giros, luz de troca, VTEC/MIL), gráficos em tempo real, alertas com som/vibração,
mín/máx ao vivo, gravação de sessões, relatórios PDF/CSV, leitura e limpeza de DTCs, unidades configuráveis.

## Build
Requer JDK 17+ e Android SDK (platform 35, build-tools 35).
```
./gradlew testDebugUnitTest      # testes
./gradlew recordPaparazziDebug   # renderiza as telas em app/src/test/snapshots/images
./gradlew assembleDebug          # APK de teste
./gradlew assembleRelease        # APK final (assinatura via keystore.properties; sem ele usa a chave debug)
```
`keystore.properties` (na raiz, fora do git): `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.
