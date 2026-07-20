package com.example.data.repository

import android.content.Context
import com.example.data.model.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.UUID

class AppRepository {

    private val firestore = FirebaseFirestore.getInstance()

    private fun <T : Any> Query.asFlow(clazz: Class<T>): Flow<List<T>> = callbackFlow {
        val subscription = addSnapshotListener { snapshot, error ->
            if (error != null) {
                error.printStackTrace()
                return@addSnapshotListener
            }
            if (snapshot != null) {
                try {
                    val list = snapshot.toObjects(clazz)
                    trySend(list)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        awaitClose { subscription.remove() }
    }

    val allEventos: Flow<List<Evento>> = firestore.collection("eventos")
        .orderBy("criadoEm", Query.Direction.DESCENDING)
        .asFlow(Evento::class.java)

    val allCaixas: Flow<List<Caixa>> = firestore.collection("caixas")
        .orderBy("codigo", Query.Direction.ASCENDING)
        .asFlow(Caixa::class.java)

    val allHistorico: Flow<List<HistoricoAlteracao>> = firestore.collection("historico_alteracoes")
        .orderBy("dataHora", Query.Direction.DESCENDING)
        .asFlow(HistoricoAlteracao::class.java)

    val allConferencias: Flow<List<Conferencia>> = firestore.collection("conferencias")
        .orderBy("dataHora", Query.Direction.DESCENDING)
        .asFlow(Conferencia::class.java)

    suspend fun getCaixaByCodigo(codigo: String): Caixa? {
        val snapshot = firestore.collection("caixas")
            .whereEqualTo("codigo", codigo)
            .get()
            .await()
        return snapshot.toObjects(Caixa::class.java).firstOrNull()
    }

    suspend fun getCaixaById(id: String): Caixa? {
        val snapshot = firestore.collection("caixas")
            .document(id)
            .get()
            .await()
        return snapshot.toObject(Caixa::class.java)
    }

    fun getItensByCaixa(caixaId: String): Flow<List<Item>> = firestore.collection("caixas")
        .document(caixaId)
        .collection("itens")
        .asFlow(Item::class.java)

    suspend fun getItensByCaixaSync(caixaId: String): List<Item> {
        val snapshot = firestore.collection("caixas")
            .document(caixaId)
            .collection("itens")
            .get()
            .await()
        return snapshot.toObjects(Item::class.java)
    }

    fun getSubItens(parentId: String): Flow<List<Item>> = firestore.collectionGroup("itens")
        .whereEqualTo("parentItemId", parentId)
        .asFlow(Item::class.java)

    suspend fun getSubItensSync(caixaId: String, parentId: String): List<Item> {
        val snapshot = firestore.collection("caixas")
            .document(caixaId)
            .collection("itens")
            .whereEqualTo("parentItemId", parentId)
            .get()
            .await()
        return snapshot.toObjects(Item::class.java)
    }

    fun getConferenciasByCaixa(caixaId: String): Flow<List<Conferencia>> = firestore.collection("conferencias")
        .whereEqualTo("caixaId", caixaId)
        .orderBy("dataHora", Query.Direction.DESCENDING)
        .asFlow(Conferencia::class.java)

    fun getConferenciaItens(conferenciaId: String): Flow<List<ConferenciaItem>> = firestore.collection("conferencia_itens")
        .whereEqualTo("conferenciaId", conferenciaId)
        .asFlow(ConferenciaItem::class.java)

    suspend fun getConferenciaItensSync(conferenciaId: String): List<ConferenciaItem> {
        val snapshot = firestore.collection("conferencia_itens")
            .whereEqualTo("conferenciaId", conferenciaId)
            .get()
            .await()
        return snapshot.toObjects(ConferenciaItem::class.java)
    }

    suspend fun insertEvento(evento: Evento) {
        firestore.collection("eventos")
            .document(evento.id)
            .set(evento)
            .await()
    }

    suspend fun insertCaixa(caixa: Caixa) {
        firestore.collection("caixas")
            .document(caixa.id)
            .set(caixa)
            .await()
    }

    suspend fun updateCaixa(caixa: Caixa) {
        firestore.collection("caixas")
            .document(caixa.id)
            .set(caixa)
            .await()
    }

    suspend fun insertItem(item: Item) {
        firestore.collection("caixas")
            .document(item.caixaId)
            .collection("itens")
            .document(item.id)
            .set(item)
            .await()
    }

    suspend fun updateItem(item: Item) {
        firestore.collection("caixas")
            .document(item.caixaId)
            .collection("itens")
            .document(item.id)
            .set(item)
            .await()
    }

    suspend fun updateItemsAtomic(items: List<Item>) {
        val batch = firestore.batch()
        for (item in items) {
            val docRef = firestore.collection("caixas")
                .document(item.caixaId)
                .collection("itens")
                .document(item.id)
            batch.set(docRef, item)
        }
        batch.commit().await()
    }

    suspend fun saveConferencia(
        conferencia: Conferencia,
        itensConferidos: List<ConferenciaItem>,
        usuario: String
    ) {
        val batch = firestore.batch()

        // 1. Save conference
        val confRef = firestore.collection("conferencias").document(conferencia.id)
        batch.set(confRef, conferencia)

        // 2. Save conference items
        for (ci in itensConferidos) {
            val ciRef = firestore.collection("conferencia_itens").document(ci.id)
            batch.set(ciRef, ci)
        }

        // 3. Update box status and write history
        val caixaRef = firestore.collection("caixas").document(conferencia.caixaId)
        val cxSnapshot = caixaRef.get().await()
        val cx = cxSnapshot.toObject(Caixa::class.java)
        if (cx != null) {
            val statusAnterior = cx.status
            val statusNovo = if (conferencia.statusFinal == "ENVIADA_REVISAO") "REVISADA" else "EM_CONFERENCIA"
            if (statusAnterior != statusNovo) {
                batch.set(caixaRef, cx.copy(status = statusNovo))

                val histId = UUID.randomUUID().toString()
                val histRef = firestore.collection("historico_alteracoes").document(histId)
                batch.set(histRef, HistoricoAlteracao(
                    id = histId,
                    entidade = "CAIXA",
                    entidadeId = cx.id,
                    campoAlterado = "status",
                    valorAnterior = statusAnterior,
                    valorNovo = statusNovo,
                    usuario = usuario
                ))
            }
        }

        // 4. Log general check action
        val histId2 = UUID.randomUUID().toString()
        val histRef2 = firestore.collection("historico_alteracoes").document(histId2)
        batch.set(histRef2, HistoricoAlteracao(
            id = histId2,
            entidade = "CONFERENCIA",
            entidadeId = conferencia.id,
            campoAlterado = "statusFinal",
            valorAnterior = "NENHUM",
            valorNovo = conferencia.statusFinal,
            usuario = usuario
        ))

        batch.commit().await()
    }

    suspend fun updateCaixaStatusAdmin(caixaId: String, novoStatus: String, usuario: String) {
        val caixaRef = firestore.collection("caixas").document(caixaId)
        val cxSnapshot = caixaRef.get().await()
        val cx = cxSnapshot.toObject(Caixa::class.java) ?: return
        val statusAnterior = cx.status
        if (statusAnterior != novoStatus) {
            val batch = firestore.batch()
            batch.set(caixaRef, cx.copy(status = novoStatus))

            val histId = UUID.randomUUID().toString()
            val histRef = firestore.collection("historico_alteracoes").document(histId)
            batch.set(histRef, HistoricoAlteracao(
                id = histId,
                entidade = "CAIXA",
                entidadeId = caixaId,
                campoAlterado = "status",
                valorAnterior = statusAnterior,
                valorNovo = novoStatus,
                usuario = usuario
            ))
            batch.commit().await()
        }
    }

    suspend fun insertHistorico(historico: HistoricoAlteracao) {
        firestore.collection("historico_alteracoes")
            .document(historico.id)
            .set(historico)
            .await()
    }

    suspend fun importInventarioInicial(context: Context): Pair<Int, Int> {
        val jsonString = context.assets.open("inventario_dados.json").bufferedReader().use { it.readText() }
        val rootObj = JSONObject(jsonString)
        
        var totalItensImportados = 0
        var totalCaixasImportadas = 0
        var totalItensNoArquivo = 0
        val falhas = mutableListOf<String>()

        // 1. Calculate total items in the source JSON
        val keysTemp = rootObj.keys()
        while (keysTemp.hasNext()) {
            val k = keysTemp.next()
            val cxJson = rootObj.getJSONObject(k)
            val arr = cxJson.optJSONArray("itens")
            if (arr != null) {
                totalItensNoArquivo += arr.length()
            }
        }

        val keys = rootObj.keys()
        val batch = firestore.batch()

        while (keys.hasNext()) {
            val caixaId = keys.next()
            val caixaJson = rootObj.getJSONObject(caixaId)
            
            val itensSubcollectionRef = firestore.collection("caixas")
                .document(caixaId)
                .collection("itens")

            val itensArray = caixaJson.optJSONArray("itens") ?: continue
            for (i in 0 until itensArray.length()) {
                try {
                    val iObj = itensArray.getJSONObject(i)
                    val itemId = iObj.getString("id").sanitizeUnicode()
                    val item = Item(
                        id = itemId,
                        caixaId = caixaId.sanitizeUnicode(),
                        parentItemId = null,
                        descricao = iObj.getString("descricao").sanitizeUnicode(),
                        fabricante = iObj.optString("fabricante", "").sanitizeUnicode(),
                        quantidade = iObj.getInt("quantidade"),
                        etiqueta = iObj.optString("etiqueta", "").sanitizeUnicode(),
                        sn = if (iObj.isNull("sn")) null else iObj.getString("sn").sanitizeUnicode(),
                        imagemReferenciaUrl = null,
                        qrCodeUrl = null,
                        isKit = false
                    )
                    val itemDocRef = itensSubcollectionRef.document(item.id)
                    batch.set(itemDocRef, item)
                    totalItensImportados++
                } catch (e: Exception) {
                    val label = try { itensArray.getJSONObject(i).optString("etiqueta", "desconhecido") } catch(ex: Exception) { "desconhecido" }
                    val desc = try { itensArray.getJSONObject(i).optString("descricao", "desconhecido") } catch(ex: Exception) { "desconhecido" }
                    falhas.add("Item Etiqueta: $label, Descricao: $desc - Erro: ${e.message}")
                }
            }
            totalCaixasImportadas++
        }

        if (totalItensImportados > 0) {
            batch.commit().await()
        }

        // Apply reconciliation check
        if (totalItensImportados != totalItensNoArquivo || falhas.isNotEmpty()) {
            val errorMsg = StringBuilder()
            errorMsg.append("Erro de Reconciliacao: Esperado $totalItensNoArquivo itens, importado $totalItensImportados.")
            if (falhas.isNotEmpty()) {
                errorMsg.append("\nFalhas detalhadas:\n").append(falhas.joinToString("\n"))
            }
            throw Exception(errorMsg.toString())
        }

        return Pair(totalItensImportados, totalCaixasImportadas)
    }

    suspend fun resetAllConferencias(usuario: String) {
        val caixasSnapshot = firestore.collection("caixas").get().await()
        val conferenciasSnapshot = firestore.collection("conferencias").get().await()
        val confItensSnapshot = firestore.collection("conferencia_itens").get().await()

        var batch = firestore.batch()
        var count = 0

        // 1. Reset all caixas status to "PENDENTE" and reset their inner items
        for (doc in caixasSnapshot.documents) {
            val cx = doc.toObject(Caixa::class.java)
            if (cx != null) {
                if (cx.status != "PENDENTE") {
                    batch.set(doc.reference, cx.copy(status = "PENDENTE"))
                    count++
                    if (count >= 400) {
                        batch.commit().await()
                        batch = firestore.batch()
                        count = 0
                    }
                }

                // Fetch and reset items inside this caixa
                val itemsSnapshot = doc.reference.collection("itens").get().await()
                for (itemDoc in itemsSnapshot.documents) {
                    val item = itemDoc.toObject(Item::class.java)
                    if (item != null) {
                        val resetItem = item.copy(
                            recebido = false,
                            envio = false,
                            ausente = false,
                            observacao = "",
                            statusObservacao = "ok",
                            fotos = emptyList()
                        )
                        batch.set(itemDoc.reference, resetItem)
                        count++
                        if (count >= 400) {
                            batch.commit().await()
                            batch = firestore.batch()
                            count = 0
                        }
                    }
                }
            }
        }

        // 2. Delete all conferencias
        for (doc in conferenciasSnapshot.documents) {
            batch.delete(doc.reference)
            count++
            if (count >= 400) {
                batch.commit().await()
                batch = firestore.batch()
                count = 0
            }
        }

        // 3. Delete all conferencia_itens
        for (doc in confItensSnapshot.documents) {
            batch.delete(doc.reference)
            count++
            if (count >= 400) {
                batch.commit().await()
                batch = firestore.batch()
                count = 0
            }
        }

        // 4. Log the reset action
        val histId = java.util.UUID.randomUUID().toString()
        val histRef = firestore.collection("historico_alteracoes").document(histId)
        batch.set(histRef, HistoricoAlteracao(
            id = histId,
            entidade = "SISTEMA",
            entidadeId = "GERAL",
            campoAlterado = "reset_conferencias",
            valorAnterior = "CONFERENCIAS",
            valorNovo = "RESETADO",
            usuario = usuario
        ))
        count++

        if (count > 0) {
            batch.commit().await()
        }
    }

    suspend fun prepopulateIfEmpty(context: Context) {
        val prefs = context.getSharedPreferences("app_prefs_firestore", Context.MODE_PRIVATE)
        val loadedNewJson = prefs.getBoolean("loaded_new_json_v5", false)

        if (!loadedNewJson) {
            val eventsSnapshot = try {
                firestore.collection("eventos").get().await()
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
            if (eventsSnapshot != null && !eventsSnapshot.isEmpty) {
                prefs.edit().putBoolean("loaded_new_json_v5", true).apply()
                return
            }
        } else {
            return
        }

        try {
            // Read lbd_data.json from assets
            val jsonString = context.assets.open("lbd_data.json").bufferedReader().use { it.readText() }
            val rootObj = JSONObject(jsonString)

            // 1. Insert Event
            val eventObj = rootObj.getJSONObject("evento")
            val eventId = "evt_mossoro_001"
            val event = Evento(
                id = eventId,
                localRecebimento = eventObj.getString("local_recebimento"),
                codigoLocal = eventObj.getString("codigo_local"),
                dataInicio = eventObj.getString("data_inicio"),
                dataFim = eventObj.getString("data_fim")
            )
            firestore.collection("eventos").document(event.id).set(event).await()

            // 2. Insert Cases/Boxes
            val caixasArray = rootObj.getJSONArray("caixas")
            for (i in 0 until caixasArray.length()) {
                val cObj = caixasArray.getJSONObject(i)
                val cx = Caixa(
                    id = cObj.getString("id").sanitizeUnicode(),
                    eventoId = eventId,
                    codigo = cObj.getString("codigo").sanitizeUnicode(),
                    nome = cObj.getString("nome").sanitizeUnicode(),
                    fabricante = cObj.getString("fabricante").sanitizeUnicode(),
                    pesoKg = cObj.optDouble("peso_kg", 0.0),
                    comprimentoCm = cObj.optDouble("comprimento_cm", 0.0),
                    larguraCm = cObj.optDouble("largura_cm", 0.0),
                    alturaCm = cObj.optDouble("altura_cm", 0.0),
                    equipamentoPai = cObj.getString("equipamento_pai").sanitizeUnicode(),
                    status = "PENDENTE"
                )
                firestore.collection("caixas").document(cx.id).set(cx).await()
            }

            // 3. Insert Items
            val itensArray = rootObj.getJSONArray("itens")
            for (i in 0 until itensArray.length()) {
                val iObj = itensArray.getJSONObject(i)
                val parentId = if (iObj.isNull("parent_item_id")) null else iObj.getString("parent_item_id").sanitizeUnicode()
                val imageFile = if (iObj.isNull("imagem_arquivo")) null else iObj.getString("imagem_arquivo").sanitizeUnicode()
                val item = Item(
                    id = iObj.getString("id").sanitizeUnicode(),
                    caixaId = iObj.getString("caixa_id").sanitizeUnicode(),
                    parentItemId = parentId,
                    descricao = iObj.getString("descricao").sanitizeUnicode(),
                    fabricante = iObj.getString("fabricante").sanitizeUnicode(),
                    quantidade = iObj.getInt("quantidade"),
                    etiqueta = iObj.getString("etiqueta").sanitizeUnicode(),
                    imagemReferenciaUrl = imageFile,
                    isKit = iObj.optBoolean("is_kit", false)
                )
                firestore.collection("caixas")
                    .document(item.caixaId)
                    .collection("itens")
                    .document(item.id)
                    .set(item)
                    .await()
            }

            // 4. Create initial history log
            val histId = UUID.randomUUID().toString()
            val hist = HistoricoAlteracao(
                id = histId,
                entidade = "EVENTO",
                entidadeId = eventId,
                campoAlterado = "criacao",
                valorAnterior = "",
                valorNovo = "Evento e carga importados via JSON",
                usuario = "Sistema"
            )
            firestore.collection("historico_alteracoes").document(hist.id).set(hist).await()

            // Mark as successfully loaded/repopulated
            prefs.edit().putBoolean("loaded_new_json_v5", true).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

fun String.sanitizeUnicode(): String {
    val normalized = java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFC)
    return normalized
        .replace("“", "\"")
        .replace("”", "\"")
        .replace("„", "\"")
        .replace("×", "x")
        .replace("–", "-")
        .replace("—", "-")
}
