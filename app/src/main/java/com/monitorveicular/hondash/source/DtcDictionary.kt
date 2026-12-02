package com.monitorveicular.hondash.source

/** Descrições em português dos códigos de falha mais comuns (com foco em Honda). */
object DtcDictionary {
    private val map = mapOf(
        "P0010" to "Atuador do comando variável (VTC) - circuito",
        "P0011" to "Comando variável (VTC) - posição adiantada demais",
        "P0101" to "Sensor de fluxo de ar (MAF) - faixa/desempenho",
        "P0102" to "Sensor MAF - sinal baixo",
        "P0105" to "Sensor de pressão do coletor (MAP) - circuito",
        "P0106" to "Sensor MAP - faixa/desempenho",
        "P0107" to "Sensor MAP - sinal baixo",
        "P0108" to "Sensor MAP - sinal alto",
        "P0110" to "Sensor de temperatura do ar (IAT) - circuito",
        "P0112" to "Sensor IAT - sinal baixo",
        "P0113" to "Sensor IAT - sinal alto",
        "P0115" to "Sensor de temperatura do motor (ECT) - circuito",
        "P0117" to "Sensor ECT - sinal baixo",
        "P0118" to "Sensor ECT - sinal alto",
        "P0121" to "Sensor de posição do acelerador (TPS) - faixa/desempenho",
        "P0122" to "Sensor TPS - sinal baixo",
        "P0123" to "Sensor TPS - sinal alto",
        "P0125" to "Temperatura do motor insuficiente para malha fechada",
        "P0128" to "Termostato - temperatura abaixo do esperado",
        "P0130" to "Sonda lambda (B1S1) - circuito",
        "P0131" to "Sonda lambda (B1S1) - tensão baixa",
        "P0132" to "Sonda lambda (B1S1) - tensão alta",
        "P0133" to "Sonda lambda (B1S1) - resposta lenta",
        "P0134" to "Sonda lambda (B1S1) - sem atividade",
        "P0135" to "Aquecedor da sonda lambda (B1S1) - circuito",
        "P0137" to "Sonda lambda (B1S2) - tensão baixa",
        "P0138" to "Sonda lambda (B1S2) - tensão alta",
        "P0141" to "Aquecedor da sonda lambda (B1S2) - circuito",
        "P0171" to "Mistura pobre (banco 1)",
        "P0172" to "Mistura rica (banco 1)",
        "P0300" to "Falha de combustão aleatória/múltiplos cilindros",
        "P0301" to "Falha de combustão - cilindro 1",
        "P0302" to "Falha de combustão - cilindro 2",
        "P0303" to "Falha de combustão - cilindro 3",
        "P0304" to "Falha de combustão - cilindro 4",
        "P0325" to "Sensor de detonação - circuito",
        "P0335" to "Sensor de rotação (CKP) - circuito",
        "P0340" to "Sensor de fase (CMP) - circuito",
        "P0401" to "Recirculação de gases (EGR) - fluxo insuficiente",
        "P0420" to "Eficiência do catalisador abaixo do limite",
        "P0441" to "Sistema EVAP - fluxo de purga incorreto",
        "P0442" to "Sistema EVAP - vazamento pequeno",
        "P0455" to "Sistema EVAP - vazamento grande",
        "P0456" to "Sistema EVAP - vazamento muito pequeno",
        "P0500" to "Sensor de velocidade (VSS) - circuito",
        "P0505" to "Controle de marcha lenta (IACV) - falha",
        "P0506" to "Marcha lenta abaixo do esperado",
        "P0507" to "Marcha lenta acima do esperado",
        "P0562" to "Tensão do sistema baixa",
        "P0563" to "Tensão do sistema alta",
        "P0700" to "Falha no sistema de câmbio automático",
        "P1009" to "Honda: avanço do VTC - mau funcionamento",
        "P1259" to "Honda: sistema VTEC - mau funcionamento",
        "P1456" to "Honda: EVAP - vazamento no lado do tanque",
        "P1457" to "Honda: EVAP - vazamento no canister",
        "P2646" to "Honda: pressostato do VTEC - desempenho/travado desligado",
        "P2647" to "Honda: pressostato do VTEC - travado ligado",
        "P2648" to "Honda: solenoide do VTEC - sinal baixo",
        "P2649" to "Honda: solenoide do VTEC - sinal alto",
    )

    fun describe(code: String): String = map[code.uppercase()] ?: when (code.firstOrNull()) {
        'P' -> "Trem de força - consulte o manual do fabricante"
        'C' -> "Chassi - consulte o manual do fabricante"
        'B' -> "Carroceria - consulte o manual do fabricante"
        'U' -> "Rede de comunicação - consulte o manual do fabricante"
        else -> "Código desconhecido"
    }
}
