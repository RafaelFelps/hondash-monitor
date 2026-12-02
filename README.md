<div align="center">

# 🏁 Monitor Hondash

**Telemetria em tempo real da ECU do seu Honda, direto no celular.**

Conecte o scanner, ligue o carro e veja rotação, temperatura, mistura, VTEC e códigos de falha ao vivo,
com gráficos, alertas e relatórios de cada trajeto.

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Versão](https://img.shields.io/badge/vers%C3%A3o-1.0.5-E84040)
![ECUs](https://img.shields.io/badge/ECU-Honda%20OBD1%20%2F%20OBD2A%2092--01-1f2937)

<img src="docs/screenshots/banner.png" alt="Telas do Monitor Hondash" width="100%">

[**⬇️ Baixar o APK**](../../releases/latest) · [Funcionalidades](#-funcionalidades) · [Telas](#-telas) · [Como compilar](#%EF%B8%8F-como-compilar)

</div>

---

## ✨ Funcionalidades

| | |
|---|---|
| 🎛️ **Painel ao vivo** | Velocímetro e conta-giros com luz de troca de marcha, indicadores de VTEC, injeção (MIL), freio e A/C, e cartões com temperatura do motor e do ar, acelerador, pressão do coletor, mistura (AFR), sonda O2, bateria e avanço de ignição. |
| 📈 **Gráficos em tempo real** | Escolha os canais e a janela de tempo (30 s, 1 min, 2 min…) e acompanhe a curva de cada sensor com mínimo e máximo. |
| 🔬 **Análises automáticas** | Correções de combustível (curta e longa), oscilação da sonda lambda, mapa de carga rotação × MAP e outras leituras que ajudam a entender a saúde do motor. |
| 🎥 **Gravação de sessões** | Grave cada trajeto e veja duração, distância, velocidade e rotação máximas, 0–100 km/h e tempo em VTEC. Pode gravar sozinho quando o carro liga. |
| 🚨 **Alertas inteligentes** | Avisos com som, vibração e notificação para superaquecimento, rotação alta, mistura pobre, bateria baixa e luz de injeção. Cada alerta fica registrado na sessão com horário, pior valor e duração. |
| 🩺 **Diagnóstico** | Leia e apague códigos de falha (DTC) com descrição em português, veja mín/máx ao vivo de todos os canais e o log de comunicação com o scanner. |
| 📄 **Relatórios PDF e CSV** | Exporte um relatório bonito em PDF ou os dados brutos em CSV e compartilhe pelo WhatsApp, e-mail ou Drive. |
| 🔋 **Segundo plano** | Conecta sozinho quando você liga o carro e continua monitorando com o app fechado. |
| ⚙️ **Personalizável** | Unidades (°C/°F, km/h/mph), rotação da luz de troca, limites de cada alerta e tipo de ECU. |

## 🔌 Fontes de dados

| Fonte | Conexão | O que oferece |
|---|---|---|
| **Scanner Hondash** ([hondash.net](https://hondash.net)) | Bluetooth (SPP) no conector DLC de 3 pinos | Protocolo nativo Honda PGM-FI para ECUs OBD1/OBD2A de 1992 a 2001. Leitura e limpeza de códigos de falha. |
| **HonDash em Raspberry Pi** | Wi-Fi (WebSocket `ws://<ip>:5678`) | Dados de Hondata K-Pro (v2/v3/v4) e S300 v3 a cada 100 ms. |
| **OBD-II ELM327** | Bluetooth (SPP) | PIDs do modo 01, leitura (03/07) e limpeza (04) de códigos de falha em carros OBD-II. |
| **Simulador** | Nenhuma | Dados realistas gerados no celular para testar o app sem carro. |

## 📱 Telas

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/painel.png" width="220"><br><b>Painel</b></td>
    <td align="center"><img src="docs/screenshots/graficos.png" width="220"><br><b>Gráficos ao vivo</b></td>
    <td align="center"><img src="docs/screenshots/analises.png" width="220"><br><b>Análises</b></td>
    <td align="center"><img src="docs/screenshots/sessoes.png" width="220"><br><b>Sessões</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/sessaoDetalhe.png" width="220"><br><b>Detalhe da sessão</b></td>
    <td align="center"><img src="docs/screenshots/diagnostico.png" width="220"><br><b>Diagnóstico</b></td>
    <td align="center"><img src="docs/screenshots/ajustes.png" width="220"><br><b>Ajustes</b></td>
    <td></td>
  </tr>
</table>

### Modo paisagem

O app se adapta ao celular deitado, ideal para usar no suporte do painel.

<p align="center">
  <img src="docs/screenshots/painel-paisagem.png" width="49%">
  <img src="docs/screenshots/graficos-paisagem.png" width="49%">
</p>
<p align="center">
  <img src="docs/screenshots/sessaoDetalhe-paisagem.png" width="49%">
  <img src="docs/screenshots/diagnostico-paisagem.png" width="49%">
</p>

## 🚗 Como usar

1. Baixe e instale o APK da [última versão](../../releases/latest).
2. Pareie o scanner nas configurações de Bluetooth do Android (o Hondash aparece como **"OBD"**, PIN **1234**).
3. Abra o app, vá em **Ajustes**, escolha a fonte de dados e toque em **Conectar**.
4. Ligue o carro e acompanhe tudo pelo **Painel**. Para guardar o trajeto, toque em **Iniciar gravação** em **Sessões**.

> Sem carro por perto? Escolha a fonte **Simulador** e explore todas as telas.

## 🛠️ Como compilar

Requer JDK 17+ e Android SDK (platform 35, build-tools 35).

```bash
./gradlew testDebugUnitTest      # testes
./gradlew recordPaparazziDebug   # renderiza as telas em app/src/test/snapshots/images
./gradlew assembleDebug          # APK de teste
./gradlew assembleRelease        # APK final (assinatura via keystore.properties; sem ele usa a chave debug)
```

Para assinar o release, crie `keystore.properties` na raiz (fora do git) com `storeFile`, `storePassword`, `keyAlias` e `keyPassword`.

## 🧱 Tecnologias

- **Kotlin** e **Jetpack Compose** com Material 3, tema escuro
- Gráficos e medidores desenhados em Canvas, sem bibliotecas externas
- Serviço em primeiro plano para monitorar com o app fechado
- **kotlinx.serialization** para sessões e configurações
- **Paparazzi** para renderizar e testar as telas
- Protocolos Honda DLC (linha K, 9600 baud) e ELM327 implementados do zero; WebSocket do HonDash via **OkHttp**

```
app/src/main/java/com/monitorveicular/hondash/
├── source/    # Hondash DLC, HonDash Wi-Fi, ELM327, simulador e dicionário de DTCs
├── data/      # repositório de telemetria, sessões e ajustes
├── domain/    # alertas, estatísticas e sessões
├── export/    # relatórios PDF e CSV
└── ui/        # telas, gráficos e medidores em Compose
```
