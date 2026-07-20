package com.example.data.model

data class Evento(
    val id: String = "",
    val localRecebimento: String = "",
    val codigoLocal: String = "",
    val dataInicio: String = "",
    val dataFim: String = "",
    val criadoEm: Long = System.currentTimeMillis()
)

data class Caixa(
    val id: String = "",
    val eventoId: String = "",
    val codigo: String = "", // ex: "ESL6A"
    val nome: String = "",   // ex: "CASE, Baú: Com rodas; 190x70x100cm"
    val fabricante: String = "",
    val pesoKg: Double = 0.0,
    val comprimentoCm: Double = 0.0,
    val larguraCm: Double = 0.0,
    val alturaCm: Double = 0.0,
    val equipamentoPai: String = "",
    val status: String = "PENDENTE", // "PENDENTE", "EM_CONFERENCIA", "REVISADA", "FINALIZADA"
    val imagemCapaUrl: String? = null,
    val qrCodeUrl: String? = null
)

data class Item(
    val id: String = "",
    val caixaId: String = "",
    val parentItemId: String? = null, // nullable - for nested sub-items of kits
    val descricao: String = "",
    val fabricante: String = "",
    val quantidade: Int = 0,
    val etiqueta: String = "",
    val sn: String? = null,
    val imagemReferenciaUrl: String? = null,
    val qrCodeUrl: String? = null,
    val isKit: Boolean = false,
    val recebido: Boolean = false,
    val envio: Boolean = false,
    val ausente: Boolean = false,
    val observacao: String = "",
    val statusObservacao: String = "ok",
    val fotos: List<String> = emptyList()
)

data class Conferencia(
    val id: String = "",
    val caixaId: String = "",
    val usuarioIdentificacao: String = "",
    val dataHora: Long = 0L,
    val dispositivo: String = "",
    val statusFinal: String = "" // "SALVA", "ENVIADA_REVISAO", "REVISADA"
)

data class ConferenciaItem(
    val id: String = "",
    val conferenciaId: String = "",
    val itemId: String = "",
    val recebido: Boolean = false,
    val envio: Boolean = false,
    val ausente: Boolean = false,
    val observacao: String = "",
    val statusObservacao: String = "ok",
    val fotos: List<String> = emptyList(),
    val marcadoEm: Long = 0L,
    val marcadoPor: String = "",
    val fotoBase64: String? = null
)

data class HistoricoAlteracao(
    val id: String = "",
    val entidade: String = "", // "CAIXA", "ITEM", "CONFERENCIA"
    val entidadeId: String = "",
    val campoAlterado: String = "",
    val valorAnterior: String = "",
    val valorNovo: String = "",
    val usuario: String = "",
    val dataHora: Long = System.currentTimeMillis()
)
