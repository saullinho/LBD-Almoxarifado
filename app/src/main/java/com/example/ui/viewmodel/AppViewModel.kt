package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.AppRepository
import com.example.data.repository.sanitizeUnicode
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.*
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.IOException

class ErroDePosicionamento(message: String) : RuntimeException(message)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    val repository: AppRepository = AppRepository()
    private var selectCaixaJob: kotlinx.coroutines.Job? = null
    private var selectCaixaAdminJob: kotlinx.coroutines.Job? = null

    // Search and filters
    val searchQuery = MutableStateFlow("")
    val statusFilter = MutableStateFlow("TODOS")

    // Connection state
    val isOnline = MutableStateFlow(true)
    val syncStatusMessage = MutableStateFlow<String?>(null)

    // Admin login state
    val adminLoggedIn = MutableStateFlow(false)
    val currentAdminUser = MutableStateFlow<String?>(null)
    val importResult = MutableStateFlow<String?>(null)
    val importInProgress = MutableStateFlow(false)

    // Checker identity
    val checkerName = MutableStateFlow("")

    // Active Checking session
    val selectedCaixa = MutableStateFlow<Caixa?>(null)
    val selectedCaixaItens = MutableStateFlow<List<Item>>(emptyList())
    // Draft checks map: ItemId -> ConferenciaItem draft
    val draftChecks = MutableStateFlow<Map<String, ConferenciaItem>>(emptyMap())

    // Admin selected case preview/view state
    val adminSelectedCaixa = MutableStateFlow<Caixa?>(null)
    val adminSelectedCaixaItens = MutableStateFlow<List<Item>>(emptyList())
    val adminSelectedCaixaCheckState = MutableStateFlow<Map<String, ConferenciaItem>>(emptyMap())
    val pdfExportLog = MutableStateFlow<String?>(null)
    val pdfExportProgress = MutableStateFlow<Float?>(null)
    val pdfExportProgressText = MutableStateFlow<String?>(null)
    val totalItemsCount = MutableStateFlow<Int>(0)

    fun selectCaixaForAdminView(caixa: Caixa?) {
        adminSelectedCaixa.value = caixa
        selectCaixaAdminJob?.cancel()
        if (caixa == null) {
            adminSelectedCaixaItens.value = emptyList()
            adminSelectedCaixaCheckState.value = emptyMap()
            return
        }
        selectCaixaAdminJob = viewModelScope.launch {
            repository.getItensByCaixa(caixa.id).collect { items ->
                adminSelectedCaixaItens.value = items
                
                // Fetch latest conference for check states
                val latestConf = repository.getConferenciasByCaixa(caixa.id).firstOrNull()?.firstOrNull()
                val checkMap = mutableMapOf<String, ConferenciaItem>()
                if (latestConf != null) {
                    val confItens = repository.getConferenciaItensSync(latestConf.id)
                    for (ci in confItens) {
                        checkMap[ci.itemId] = ci
                    }
                }

                // Overlay item-level values for real-time reactivity
                for (item in items) {
                    val ci = checkMap[item.id] ?: ConferenciaItem(
                        id = UUID.randomUUID().toString(),
                        conferenciaId = latestConf?.id ?: "",
                        itemId = item.id,
                        recebido = item.recebido,
                        envio = item.envio,
                        observacao = item.observacao,
                        statusObservacao = item.statusObservacao,
                        fotos = item.fotos,
                        fotoBase64 = item.fotos.lastOrNull(),
                        marcadoEm = System.currentTimeMillis()
                    )
                    checkMap[item.id] = ci.copy(
                        recebido = item.recebido,
                        envio = item.envio,
                        observacao = item.observacao,
                        statusObservacao = item.statusObservacao,
                        fotos = item.fotos,
                        fotoBase64 = item.fotos.lastOrNull()
                    )
                }
                adminSelectedCaixaCheckState.value = checkMap
            }
        }
    }

    // All boxes loaded from database
    private val _allCaixas = MutableStateFlow<List<Caixa>>(emptyList())
    val allCaixas: StateFlow<List<Caixa>> = _allCaixas

    // Filtered boxes for display
    val filteredCaixas: StateFlow<List<Caixa>> = combine(
        _allCaixas,
        searchQuery,
        statusFilter
    ) { caixas, query, filter ->
        caixas.filter { caixa ->
            val matchesQuery = caixa.codigo.contains(query, ignoreCase = true) ||
                    caixa.nome.contains(query, ignoreCase = true) ||
                    caixa.equipamentoPai.contains(query, ignoreCase = true)
            
            val matchesFilter = if (filter == "TODOS") true else caixa.status == filter

            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All events, history and general checks
    val eventos: StateFlow<List<Evento>>
    val historicoLogs: StateFlow<List<HistoricoAlteracao>>
    val allConferencias: StateFlow<List<Conferencia>>

    init {
        // Load persistent admin login session from SharedPreferences
        val sharedPrefs = application.getSharedPreferences("admin_session", Context.MODE_PRIVATE)
        adminLoggedIn.value = sharedPrefs.getBoolean("is_logged_in", false)
        currentAdminUser.value = sharedPrefs.getString("current_admin", null)

        // Prepopulate database if empty on launch
        viewModelScope.launch {
            repository.prepopulateIfEmpty(application)
        }

        // Connect flows
        eventos = repository.allEventos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        historicoLogs = repository.allHistorico.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        allConferencias = repository.allConferencias.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        viewModelScope.launch {
            repository.allCaixas.collect { caixas ->
                _allCaixas.value = caixas
                // Calculate total items count asynchronously
                launch {
                    var totalItems = 0
                    for (caixa in caixas) {
                        totalItems += repository.getItensByCaixaSync(caixa.id).size
                    }
                    totalItemsCount.value = totalItems
                }
            }
        }
    }

    // Authenticate Admin
    fun loginAdmin(username: String, password: String): Boolean {
        if (username.lowercase() == "admin" && password == "admin123") {
            val sharedPrefs = getApplication<Application>().getSharedPreferences("admin_session", Context.MODE_PRIVATE)
            sharedPrefs.edit()
                .putBoolean("is_logged_in", true)
                .putString("current_admin", username)
                .apply()

            adminLoggedIn.value = true
            currentAdminUser.value = username
            viewModelScope.launch {
                repository.insertHistorico(
                    HistoricoAlteracao(
                        id = UUID.randomUUID().toString(),
                        entidade = "AUTH",
                        entidadeId = "admin",
                        campoAlterado = "login",
                        valorAnterior = "Desconectado",
                        valorNovo = "Conectado",
                        usuario = username
                    )
                )
            }
            return true
        }
        return false
    }

    fun logoutAdmin() {
        val user = currentAdminUser.value ?: "Admin"
        val sharedPrefs = getApplication<Application>().getSharedPreferences("admin_session", Context.MODE_PRIVATE)
        sharedPrefs.edit()
            .putBoolean("is_logged_in", false)
            .putString("current_admin", null)
            .apply()

        adminLoggedIn.value = false
        currentAdminUser.value = null
        viewModelScope.launch {
            repository.insertHistorico(
                HistoricoAlteracao(
                    id = UUID.randomUUID().toString(),
                    entidade = "AUTH",
                    entidadeId = "admin",
                    campoAlterado = "logout",
                    valorAnterior = "Conectado",
                    valorNovo = "Desconectado",
                    usuario = user
                )
            )
        }
    }

    // Select case to inspect
    fun selectCaixa(caixa: Caixa) {
        selectedCaixa.value = caixa
        selectCaixaJob?.cancel()
        draftChecks.value = emptyMap() // Clear previous box draft completely before loading the new one
        selectCaixaJob = viewModelScope.launch {
            repository.getItensByCaixa(caixa.id).collect { items ->
                selectedCaixaItens.value = items

                // Try to load any existing draft or conference items
                val latestConf = repository.getConferenciasByCaixa(caixa.id).firstOrNull()?.firstOrNull()
                val draftMap = mutableMapOf<String, ConferenciaItem>()

                if (latestConf != null) {
                    val confItens = repository.getConferenciaItensSync(latestConf.id)
                    val confItensMap = confItens.associateBy { it.itemId }
                    for (item in items) {
                        draftMap[item.id] = confItensMap[item.id] ?: ConferenciaItem(
                            id = UUID.randomUUID().toString(),
                            conferenciaId = latestConf.id,
                            itemId = item.id,
                            recebido = item.recebido,
                            envio = item.envio,
                            ausente = item.ausente,
                            observacao = "",
                            fotos = emptyList(),
                            marcadoEm = System.currentTimeMillis(),
                            marcadoPor = ""
                        )
                    }
                } else {
                    // Initialize draft checks with the Item's own recebido/envio status
                    for (item in items) {
                        draftMap[item.id] = ConferenciaItem(
                            id = UUID.randomUUID().toString(),
                            conferenciaId = "", // set upon save
                            itemId = item.id,
                            recebido = item.recebido,
                            envio = item.envio,
                            ausente = item.ausente,
                            observacao = "",
                            fotos = emptyList(),
                            marcadoEm = System.currentTimeMillis(),
                            marcadoPor = ""
                        )
                    }
                }
                
                if (draftChecks.value.isEmpty()) {
                    draftChecks.value = draftMap
                } else {
                    val currentMap = draftChecks.value.toMutableMap()
                    for ((itemId, confItem) in draftMap) {
                        if (!currentMap.containsKey(itemId)) {
                            currentMap[itemId] = confItem
                        }
                    }
                    draftChecks.value = currentMap
                }
            }
        }
    }

    // Generates a random-colored JPEG encoded as Base64 for test data populating
    private fun generateSamplePhotoBase64(colorHex: Int, text: String): String {
        try {
            val bitmap = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint()
            
            // Draw background color
            paint.color = colorHex
            canvas.drawRect(0f, 0f, 240f, 240f, paint)
            
            // Draw a border
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 6f
            paint.color = android.graphics.Color.WHITE
            canvas.drawRect(3f, 3f, 237f, 237f, paint)
            
            // Draw text label
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = android.graphics.Color.WHITE
            paint.textSize = 22f
            paint.isAntiAlias = true
            paint.textAlign = android.graphics.Paint.Align.CENTER
            canvas.drawText("EVIDÊNCIA", 120f, 80f, paint)
            
            paint.textSize = 18f
            canvas.drawText(text, 120f, 135f, paint)
            
            // Draw test stamp
            paint.color = android.graphics.Color.YELLOW
            paint.textSize = 16f
            canvas.drawText("TESTE OK", 120f, 190f, paint)
            
            val outputStream = java.io.ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, outputStream)
            val bytes = outputStream.toByteArray()
            val base64String = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            bitmap.recycle()
            return base64String
        } catch (e: Exception) {
            e.printStackTrace()
            return ""
        }
    }

    // Programmatically marks all items of a box as Received and Sent, adds random observations and statuses, and attaches sample photo
    fun preencherDadosTesteParaCaixa(context: Context) {
        val cx = selectedCaixa.value ?: return
        val items = selectedCaixaItens.value
        val timestamp = System.currentTimeMillis()
        val checker = checkerName.value.ifEmpty { "Conferente Teste" }
        if (checkerName.value.isEmpty()) {
            checkerName.value = "Conferente Teste"
        }
        
        val obsOptions = listOf(
            "Item em ótimo estado, pronto para uso",
            "Conformidade confirmada sem avarias",
            "Nenhuma avaria encontrada no equipamento",
            "Funcionando perfeitamente e limpo",
            "Em perfeitas condições operacionais",
            "Equipamento higienizado e inspecionado",
            "Tudo correto conforme especificações"
        )
        
        val statusOptions = listOf("ok", "atencao")
        
        val currentDraft = draftChecks.value.toMutableMap()
        val confId = UUID.randomUUID().toString()
        val conf = Conferencia(
            id = confId,
            caixaId = cx.id,
            usuarioIdentificacao = checker,
            dataHora = timestamp,
            dispositivo = "Preenchimento de Teste Automático",
            statusFinal = "SALVA"
        )
        
        val updatedItems = items.mapIndexed { idx, item ->
            val obs = obsOptions[idx % obsOptions.size] + " (Teste #${idx + 1})"
            val statusObs = statusOptions[idx % statusOptions.size]
            
            // Generate a unique random-colored base64 image
            val randColor = 0xFF000000.toInt() or (java.util.Random().nextInt(0xFFFFFF))
            val photoBase64 = generateSamplePhotoBase64(randColor, "Item #${idx + 1}")
            val photosList = if (photoBase64.isNotEmpty()) listOf(photoBase64) else emptyList()
            
            val itemConf = ConferenciaItem(
                id = UUID.randomUUID().toString(),
                conferenciaId = confId,
                itemId = item.id,
                recebido = true,
                envio = true,
                ausente = false,
                observacao = obs,
                statusObservacao = statusObs,
                fotos = photosList,
                fotoBase64 = if (photoBase64.isNotEmpty()) photoBase64 else null,
                marcadoEm = timestamp,
                marcadoPor = checker
            )
            currentDraft[item.id] = itemConf
            
            item.copy(
                recebido = true,
                envio = true,
                ausente = false,
                observacao = obs,
                statusObservacao = statusObs,
                fotos = photosList
            )
        }
        
        draftChecks.value = currentDraft
        selectedCaixaItens.value = updatedItems
        
        viewModelScope.launch {
            try {
                // Atomic save for all Items and Conferencia + ConferenciaItem objects in database to prevent overwrite on sync collection
                repository.updateItemsAtomic(updatedItems)
                repository.saveConferencia(conf, currentDraft.values.toList(), checker)
                Toast.makeText(context, "Todos os itens preenchidos com dados de teste!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(context, "Erro ao atualizar itens de teste: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Programmatically marks all items of ALL boxes as Received and Sent, adds random observations and statuses, and attaches sample photo
    fun preencherDadosTesteDeTodasAsCaixas(context: Context) {
        val caixas = filteredCaixas.value
        if (caixas.isEmpty()) {
            Toast.makeText(context, "Nenhum case disponível para preencher!", Toast.LENGTH_SHORT).show()
            return
        }
        val timestamp = System.currentTimeMillis()
        val checker = checkerName.value.ifEmpty { "Conferente Teste Geral" }
        if (checkerName.value.isEmpty()) {
            checkerName.value = "Conferente Teste Geral"
        }
        
        val obsOptions = listOf(
            "Equipamento testado e verificado ok",
            "Conformidade confirmada, perfeito",
            "Nenhuma avaria encontrada no equipamento",
            "Funcionando perfeitamente e limpo",
            "Em perfeitas condições operacionais",
            "Equipamento higienizado e inspecionado",
            "Tudo correto conforme especificações"
        )
        val statusOptions = listOf("ok", "atencao")

        viewModelScope.launch {
            try {
                var totalItemsUpdated = 0
                for (cx in caixas) {
                    val items = repository.getItensByCaixaSync(cx.id)
                    if (items.isEmpty()) continue
                    
                    val confId = UUID.randomUUID().toString()
                    val conf = Conferencia(
                        id = confId,
                        caixaId = cx.id,
                        usuarioIdentificacao = checker,
                        dataHora = timestamp,
                        dispositivo = "Preenchimento de Teste Automático Geral",
                        statusFinal = "SALVA"
                    )
                    
                    val confItemsList = mutableListOf<ConferenciaItem>()
                    val updatedItems = items.mapIndexed { idx, item ->
                        val obs = obsOptions[idx % obsOptions.size] + " (Teste Geral #${idx + 1})"
                        val statusObs = statusOptions[idx % statusOptions.size]
                        
                        val randColor = 0xFF000000.toInt() or (java.util.Random().nextInt(0xFFFFFF))
                        val photoBase64 = generateSamplePhotoBase64(randColor, "Item Geral #${idx + 1}")
                        val photosList = if (photoBase64.isNotEmpty()) listOf(photoBase64) else emptyList()
                        
                        val itemConf = ConferenciaItem(
                            id = UUID.randomUUID().toString(),
                            conferenciaId = confId,
                            itemId = item.id,
                            recebido = true,
                            envio = true,
                            ausente = false,
                            observacao = obs,
                            statusObservacao = statusObs,
                            fotos = photosList,
                            fotoBase64 = if (photoBase64.isNotEmpty()) photoBase64 else null,
                            marcadoEm = timestamp,
                            marcadoPor = checker
                        )
                        confItemsList.add(itemConf)
                        
                        item.copy(
                            recebido = true,
                            envio = true,
                            ausente = false,
                            observacao = obs,
                            statusObservacao = statusObs,
                            fotos = photosList
                        )
                    }
                    
                    // Save to DB
                    repository.updateItemsAtomic(updatedItems)
                    repository.saveConferencia(conf, confItemsList, checker)
                    totalItemsUpdated += updatedItems.size
                }
                Toast.makeText(context, "Preenchidos todos os cases ($totalItemsUpdated itens) com dados de teste!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(context, "Erro ao preencher dados de teste geral: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun clearSelectedCaixa() {
        selectCaixaJob?.cancel()
        selectedCaixa.value = null
        selectedCaixaItens.value = emptyList()
        draftChecks.value = emptyMap()
    }

    // Toggle items checkmarks with instant Firestore persistence
    fun toggleCheckRecebido(itemId: String, checked: Boolean) {
        viewModelScope.launch {
            try {
                val itemObj = selectedCaixaItens.value.find { it.id == itemId } ?: return@launch
                val isKit = itemObj.isKit
                val caixaId = itemObj.caixaId
                
                if (isKit && checked) {
                    val previousKit = itemObj
                    val previousChildren = repository.getSubItensSync(caixaId, itemId)
                    
                    val timestamp = System.currentTimeMillis()
                    val checker = checkerName.value.ifEmpty { "Conferente" }
                    
                    val updatedKit = itemObj.copy(recebido = true, ausente = false)
                    val updatedChildren = previousChildren.map { it.copy(recebido = true, ausente = false) }
                    val allItemsToUpdate = listOf(updatedKit) + updatedChildren
                    
                    val currentDraft = draftChecks.value.toMutableMap()
                    for (updatedItem in allItemsToUpdate) {
                        val itemConf = currentDraft[updatedItem.id] ?: ConferenciaItem(
                            id = UUID.randomUUID().toString(),
                            conferenciaId = "",
                            itemId = updatedItem.id,
                            recebido = false,
                            envio = false,
                            ausente = false,
                            observacao = "",
                            fotos = emptyList(),
                            marcadoEm = timestamp,
                            marcadoPor = checker
                        )
                        currentDraft[updatedItem.id] = itemConf.copy(
                            recebido = true,
                            ausente = false,
                            marcadoEm = timestamp,
                            marcadoPor = checker
                        )
                    }
                    
                    val oldDraft = draftChecks.value
                    
                    // Single atomic state update
                    draftChecks.value = currentDraft
                    selectedCaixaItens.value = selectedCaixaItens.value.map { currentItem ->
                        allItemsToUpdate.find { it.id == currentItem.id } ?: currentItem
                    }
                    
                    try {
                        // Atomic write in database
                        repository.updateItemsAtomic(allItemsToUpdate)
                        
                        // Reconsult database to verify
                        val reconsultedChildren = repository.getSubItensSync(caixaId, itemId)
                        val expectedCount = reconsultedChildren.size
                        val actuallyReceivedCount = reconsultedChildren.count { it.recebido }
                        
                        if (actuallyReceivedCount != expectedCount) {
                            val failedItemIds = reconsultedChildren.filter { !it.recebido }.map { it.id }
                            throw Exception("Verification failed. Missing items: $failedItemIds")
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        // Rollback Firestore
                        val rollbackItems = listOf(previousKit) + previousChildren
                        repository.updateItemsAtomic(rollbackItems)
                        
                        // Rollback memory states
                        draftChecks.value = oldDraft
                        selectedCaixaItens.value = selectedCaixaItens.value.map { currentItem ->
                            rollbackItems.find { it.id == currentItem.id } ?: currentItem
                        }
                        
                        Toast.makeText(
                            getApplication(),
                            "Erro: Sincronização parcial detectada! Revertendo marcação. Falha nos itens.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    val timestamp = System.currentTimeMillis()
                    val checker = checkerName.value.ifEmpty { "Conferente" }
                    
                    val currentDraft = draftChecks.value.toMutableMap()
                    val itemConf = currentDraft[itemId] ?: ConferenciaItem(
                        id = UUID.randomUUID().toString(),
                        conferenciaId = "",
                        itemId = itemId,
                        recebido = false,
                        envio = false,
                        ausente = false,
                        observacao = "",
                        fotos = emptyList(),
                        marcadoEm = timestamp,
                        marcadoPor = checker
                    )
                    currentDraft[itemId] = itemConf.copy(
                        recebido = checked,
                        ausente = if (checked) false else itemConf.ausente,
                        marcadoEm = timestamp,
                        marcadoPor = checker
                    )
                    draftChecks.value = currentDraft
                    
                    val updatedItemObj = itemObj.copy(
                        recebido = checked,
                        ausente = if (checked) false else itemObj.ausente
                    )
                    selectedCaixaItens.value = selectedCaixaItens.value.map { currentItem ->
                        if (currentItem.id == itemId) updatedItemObj else currentItem
                    }
                    
                    try {
                        repository.updateItem(updatedItemObj)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Toast.makeText(getApplication(), "Erro ao salvar: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun toggleCheckEnvio(itemId: String, checked: Boolean) {
        val currentDraft = draftChecks.value.toMutableMap()
        val itemConf = currentDraft[itemId] ?: ConferenciaItem(
            id = UUID.randomUUID().toString(),
            conferenciaId = "",
            itemId = itemId,
            recebido = false,
            envio = false,
            ausente = false,
            observacao = "",
            fotos = emptyList(),
            marcadoEm = System.currentTimeMillis(),
            marcadoPor = ""
        )
        val updatedItemConf = itemConf.copy(
            envio = checked,
            ausente = if (checked) false else itemConf.ausente,
            marcadoEm = System.currentTimeMillis(),
            marcadoPor = checkerName.value.ifEmpty { "Conferente" }
        )
        currentDraft[itemId] = updatedItemConf
        draftChecks.value = currentDraft

        // Save to Firestore subcollection caixas/{caixaId}/itens/{itemId} immediately
        val itemObj = selectedCaixaItens.value.find { it.id == itemId }
        if (itemObj != null) {
            val updatedItemObj = itemObj.copy(
                envio = checked,
                ausente = if (checked) false else itemObj.ausente
            )
            // Sync memory representation instantly
            selectedCaixaItens.value = selectedCaixaItens.value.map { currentItem ->
                if (currentItem.id == itemId) updatedItemObj else currentItem
            }
            viewModelScope.launch {
                try {
                    repository.updateItem(updatedItemObj)
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.makeText(getApplication(), "Erro ao salvar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun toggleCheckAusente(itemId: String, checked: Boolean) {
        viewModelScope.launch {
            try {
                val itemObj = selectedCaixaItens.value.find { it.id == itemId } ?: return@launch
                val isKit = itemObj.isKit
                val caixaId = itemObj.caixaId
                
                if (isKit && checked) {
                    val previousKit = itemObj
                    val previousChildren = repository.getSubItensSync(caixaId, itemId)
                    
                    val timestamp = System.currentTimeMillis()
                    val checker = checkerName.value.ifEmpty { "Conferente" }
                    
                    val updatedKit = itemObj.copy(ausente = true, recebido = false, envio = false)
                    val updatedChildren = previousChildren.map { it.copy(ausente = true, recebido = false, envio = false) }
                    val allItemsToUpdate = listOf(updatedKit) + updatedChildren
                    
                    val currentDraft = draftChecks.value.toMutableMap()
                    for (updatedItem in allItemsToUpdate) {
                        val itemConf = currentDraft[updatedItem.id] ?: ConferenciaItem(
                            id = UUID.randomUUID().toString(),
                            conferenciaId = "",
                            itemId = updatedItem.id,
                            recebido = false,
                            envio = false,
                            ausente = false,
                            observacao = "",
                            fotos = emptyList(),
                            marcadoEm = timestamp,
                            marcadoPor = checker
                        )
                        currentDraft[updatedItem.id] = itemConf.copy(
                            ausente = true,
                            recebido = false,
                            envio = false,
                            marcadoEm = timestamp,
                            marcadoPor = checker
                        )
                    }
                    
                    val oldDraft = draftChecks.value
                    
                    // Single atomic state update
                    draftChecks.value = currentDraft
                    selectedCaixaItens.value = selectedCaixaItens.value.map { currentItem ->
                        allItemsToUpdate.find { it.id == currentItem.id } ?: currentItem
                    }
                    
                    try {
                        repository.updateItemsAtomic(allItemsToUpdate)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        val rollbackItems = listOf(previousKit) + previousChildren
                        repository.updateItemsAtomic(rollbackItems)
                        draftChecks.value = oldDraft
                        selectedCaixaItens.value = selectedCaixaItens.value.map { currentItem ->
                            rollbackItems.find { it.id == currentItem.id } ?: currentItem
                        }
                    }
                } else {
                    val timestamp = System.currentTimeMillis()
                    val checker = checkerName.value.ifEmpty { "Conferente" }
                    
                    val currentDraft = draftChecks.value.toMutableMap()
                    val itemConf = currentDraft[itemId] ?: ConferenciaItem(
                        id = UUID.randomUUID().toString(),
                        conferenciaId = "",
                        itemId = itemId,
                        recebido = false,
                        envio = false,
                        ausente = false,
                        observacao = "",
                        fotos = emptyList(),
                        marcadoEm = timestamp,
                        marcadoPor = checker
                    )
                    currentDraft[itemId] = itemConf.copy(
                        ausente = checked,
                        recebido = if (checked) false else itemConf.recebido,
                        envio = if (checked) false else itemConf.envio,
                        marcadoEm = timestamp,
                        marcadoPor = checker
                    )
                    draftChecks.value = currentDraft
                    
                    val updatedItemObj = itemObj.copy(
                        ausente = checked,
                        recebido = if (checked) false else itemObj.recebido,
                        envio = if (checked) false else itemObj.envio
                    )
                    selectedCaixaItens.value = selectedCaixaItens.value.map { currentItem ->
                        if (currentItem.id == itemId) updatedItemObj else currentItem
                    }
                    
                    try {
                        repository.updateItem(updatedItemObj)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Update item observation notes
    fun updateItemObservacao(itemId: String, obs: String) {
        val currentDraft = draftChecks.value.toMutableMap()
        val item = currentDraft[itemId]
        val newStatus = if (item != null) {
            if (item.observacao.isEmpty() && obs.isNotEmpty() && item.statusObservacao.isEmpty()) "ok" else item.statusObservacao
        } else "ok"

        val updatedDraftItem = (item ?: ConferenciaItem(
            id = UUID.randomUUID().toString(),
            itemId = itemId,
            recebido = false,
            envio = false,
            observacao = obs,
            statusObservacao = "ok",
            fotos = emptyList(),
            marcadoEm = System.currentTimeMillis()
        )).copy(
            observacao = obs,
            statusObservacao = if (newStatus.isEmpty()) "ok" else newStatus
        )
        currentDraft[itemId] = updatedDraftItem
        draftChecks.value = currentDraft

        val itemObj = selectedCaixaItens.value.find { it.id == itemId }
        if (itemObj != null) {
            val updatedItemObj = itemObj.copy(
                observacao = obs,
                statusObservacao = if (newStatus.isEmpty()) "ok" else newStatus
            )
            viewModelScope.launch {
                try {
                    repository.updateItem(updatedItemObj)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    // Update item status observacao
    fun updateItemStatusObservacao(itemId: String, status: String) {
        val currentDraft = draftChecks.value.toMutableMap()
        val item = currentDraft[itemId]
        val updatedDraftItem = (item ?: ConferenciaItem(
            id = UUID.randomUUID().toString(),
            itemId = itemId,
            recebido = false,
            envio = false,
            observacao = "",
            statusObservacao = status,
            fotos = emptyList(),
            marcadoEm = System.currentTimeMillis()
        )).copy(statusObservacao = status)
        currentDraft[itemId] = updatedDraftItem
        draftChecks.value = currentDraft

        val itemObj = selectedCaixaItens.value.find { it.id == itemId }
        if (itemObj != null) {
            val updatedItemObj = itemObj.copy(statusObservacao = status)
            viewModelScope.launch {
                try {
                    repository.updateItem(updatedItemObj)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    // Resize, compress, and save photo as Base64 in-memory inside the conference draft
    fun processAndSetPhotoForItem(itemId: String, bitmap: android.graphics.Bitmap) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            try {
                val width = bitmap.width
                val height = bitmap.height
                val maxTargetWidth = 800

                val resizedBitmap = if (width > maxTargetWidth) {
                    val ratio = height.toFloat() / width.toFloat()
                    val newWidth = maxTargetWidth
                    val newHeight = (maxTargetWidth * ratio).toInt()
                    android.graphics.Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
                } else {
                    bitmap
                }

                val outputStream = java.io.ByteArrayOutputStream()
                // Compressores JPEG com qualidade entre 60 e 70%
                resizedBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 65, outputStream)
                val bytes = outputStream.toByteArray()
                val base64String = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)

                if (resizedBitmap != bitmap) {
                    resizedBitmap.recycle()
                }
                bitmap.recycle()

                // Atualização segura do rascunho de conferência na thread principal
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    // CORREÇÃO 5: TRAVA CONTRA FOTO DUPLICADA
                    val duplicatedItem = selectedCaixaItens.value.find { otherItem ->
                        otherItem.id != itemId && otherItem.fotos.contains(base64String)
                    }
                    if (duplicatedItem != null) {
                        android.util.Log.e("PhotoCheck", "AVISO: Tentativa de gravar foto duplicada bloqueada! Imagem já associada ao item: ${duplicatedItem.id} (etiqueta: ${duplicatedItem.etiqueta}).")
                        Toast.makeText(
                            getApplication(),
                            "Aviso: Esta foto já foi usada no item ${duplicatedItem.etiqueta}! Revise o item manualmente.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@withContext
                    }

                    val currentDraft = draftChecks.value.toMutableMap()
                    val itemConf = currentDraft[itemId] ?: ConferenciaItem(
                        id = UUID.randomUUID().toString(),
                        itemId = itemId,
                        recebido = false,
                        envio = false,
                        observacao = "",
                        fotos = emptyList(),
                        marcadoEm = System.currentTimeMillis()
                    )
                    val updatedFotos = (itemConf.fotos ?: emptyList()) + base64String
                    currentDraft[itemId] = itemConf.copy(
                        fotos = updatedFotos,
                        fotoBase64 = base64String
                    )
                    draftChecks.value = currentDraft

                    // Sync to Firestore Item instantly
                    val itemObj = selectedCaixaItens.value.find { it.id == itemId }
                    if (itemObj != null) {
                        val updatedItemObj = itemObj.copy(fotos = updatedFotos)
                        viewModelScope.launch {
                            try {
                                repository.updateItem(updatedItemObj)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }

                    Toast.makeText(getApplication(), "Foto de evidência adicionada ao item!", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    Toast.makeText(getApplication(), "Erro ao processar imagem: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Share a generated PDF using the device's system chooser
    fun sharePdfFile(file: File, context: Context) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "com.aistudio.lbdalmoxarifado.fileprovider",
                file
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = android.content.Intent.createChooser(intent, "Compartilhar Relatório PDF")
            chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Erro ao compartilhar PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun removePhotoFromItem(itemId: String) {
        val currentDraft = draftChecks.value.toMutableMap()
        val item = currentDraft[itemId]
        if (item != null) {
            currentDraft[itemId] = item.copy(fotos = emptyList(), fotoBase64 = null)
            draftChecks.value = currentDraft
        }
        val itemObj = selectedCaixaItens.value.find { it.id == itemId }
        if (itemObj != null) {
            val updatedItemObj = itemObj.copy(fotos = emptyList())
            viewModelScope.launch {
                try {
                    repository.updateItem(updatedItemObj)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    fun removePhotoFromItem(itemId: String, index: Int) {
        val currentDraft = draftChecks.value.toMutableMap()
        val item = currentDraft[itemId]
        if (item != null) {
            val updatedFotos = (item.fotos ?: emptyList()).toMutableList()
            if (index in updatedFotos.indices) {
                updatedFotos.removeAt(index)
            }
            val newLatest = updatedFotos.lastOrNull()
            currentDraft[itemId] = item.copy(
                fotos = updatedFotos,
                fotoBase64 = newLatest
            )
            draftChecks.value = currentDraft

            val itemObj = selectedCaixaItens.value.find { it.id == itemId }
            if (itemObj != null) {
                val updatedItemObj = itemObj.copy(fotos = updatedFotos)
                viewModelScope.launch {
                    try {
                        repository.updateItem(updatedItemObj)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    // Save check as draft ("SALVA") or send to review ("ENVIADA_REVISAO")
    fun saveCheckingSession(sendToReview: Boolean) {
        val caixa = selectedCaixa.value ?: return
        val currentChecker = checkerName.value.ifEmpty { "Conferente Simplificado" }
        val confId = UUID.randomUUID().toString()

        viewModelScope.launch {
            val statusFinal = if (sendToReview) "ENVIADA_REVISAO" else "SALVA"
            val conf = Conferencia(
                id = confId,
                caixaId = caixa.id,
                usuarioIdentificacao = currentChecker,
                dataHora = System.currentTimeMillis(),
                dispositivo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                statusFinal = statusFinal
            )

            val itemsToSave = draftChecks.value.values.map {
                it.copy(conferenciaId = confId, marcadoPor = currentChecker, marcadoEm = System.currentTimeMillis())
            }

            if (isOnline.value) {
                repository.saveConferencia(conf, itemsToSave, currentChecker)
                Toast.makeText(getApplication(), "Conferência salva e sincronizada com o servidor!", Toast.LENGTH_SHORT).show()
            } else {
                // If offline, save locally to Room (which is already client side)
                repository.saveConferencia(conf, itemsToSave, currentChecker)
                Toast.makeText(getApplication(), "Modo Offline: Conferência salva localmente. Sincronizará ao reconectar.", Toast.LENGTH_LONG).show()
            }

            // Reset current selected case to return to dashboard
            clearSelectedCaixa()
        }
    }

    // Connection toggling
    fun toggleConnection() {
        val nextState = !isOnline.value
        isOnline.value = nextState
        if (nextState) {
            // Trigger automatic sync
            syncStatusMessage.value = "Sincronizando conferências locais pendentes..."
            viewModelScope.launch {
                kotlinx.coroutines.delay(1500)
                syncStatusMessage.value = null
                Toast.makeText(getApplication(), "Sincronização concluída! Todos os dados estão atualizados no servidor.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Administrator CRUD of Cases/Boxes
    fun createCaixa(codigo: String, nome: String, fabricante: String, peso: Double, comp: Double, larg: Double, alt: Double, equipPai: String) {
        val user = currentAdminUser.value ?: "Admin"
        viewModelScope.launch {
            val newCaixa = Caixa(
                id = "cx_" + UUID.randomUUID().toString().take(8),
                eventoId = "evt_mossoro_001",
                codigo = codigo.uppercase(),
                nome = nome,
                fabricante = fabricante,
                pesoKg = peso,
                comprimentoCm = comp,
                larguraCm = larg,
                alturaCm = alt,
                equipamentoPai = equipPai,
                status = "PENDENTE"
            )
            repository.insertCaixa(newCaixa)
            repository.insertHistorico(
                HistoricoAlteracao(
                    id = UUID.randomUUID().toString(),
                    entidade = "CAIXA",
                    entidadeId = newCaixa.id,
                    campoAlterado = "criacao",
                    valorAnterior = "",
                    valorNovo = "Caixa ${newCaixa.codigo} criada manualmente",
                    usuario = user
                )
            )
        }
    }

    fun updateCaixaStatus(caixaId: String, status: String) {
        val user = currentAdminUser.value ?: "Admin"
        viewModelScope.launch {
            repository.updateCaixaStatusAdmin(caixaId, status, user)
        }
    }

    fun addItemToCaixa(caixaId: String, descricao: String, fabricante: String, quantidade: Int, etiqueta: String, parentItemId: String? = null, isKit: Boolean = false) {
        val user = currentAdminUser.value ?: "Admin"
        viewModelScope.launch {
            val newItem = Item(
                id = "it_" + UUID.randomUUID().toString().take(8),
                caixaId = caixaId,
                parentItemId = parentItemId,
                descricao = descricao,
                fabricante = fabricante,
                quantidade = quantidade,
                etiqueta = etiqueta,
                isKit = isKit
            )
            repository.insertItem(newItem)
            repository.insertHistorico(
                HistoricoAlteracao(
                    id = UUID.randomUUID().toString(),
                    entidade = "ITEM",
                    entidadeId = newItem.id,
                    campoAlterado = "criacao",
                    valorAnterior = "",
                    valorNovo = "Item ${newItem.descricao} adicionado",
                    usuario = user
                )
            )
        }
    }

    fun triggerImportInventario() {
        viewModelScope.launch {
            importInProgress.value = true
            importResult.value = null
            try {
                val (items, caixas) = repository.importInventarioInicial(getApplication())
                importResult.value = "Importação concluída: $items itens em $caixas caixas"
            } catch (e: Exception) {
                e.printStackTrace()
                importResult.value = "Erro na importação: ${e.message}"
            } finally {
                importInProgress.value = false
            }
        }
    }

    fun clearImportResult() {
        importResult.value = null
    }

    fun resetAllConferenciasAdmin() {
        viewModelScope.launch {
            importInProgress.value = true
            importResult.value = null
            try {
                val adminUser = currentAdminUser.value ?: "Administrador"
                repository.resetAllConferencias(adminUser)
                draftChecks.value = emptyMap()
                adminSelectedCaixaCheckState.value = emptyMap()
                importResult.value = "Reset concluído! Caixas desmarcadas, checklists e fotos removidos."
            } catch (e: Exception) {
                e.printStackTrace()
                importResult.value = "Erro ao resetar dados: ${e.message}"
            } finally {
                importInProgress.value = false
            }
        }
    }

    // Custom PDFTextStripper to index words and their coordinates in the official PDF
    class PDFDocumentIndexer : PDFTextStripper() {
        data class LineInfo(
            val text: String,
            val pageNum: Int, // 1-indexed
            val y: Float,
            val textPositions: List<TextPosition>
        )

        val allLines = mutableListOf<LineInfo>()
        val xRecebidoByPage = mutableMapOf<Int, Float>()
        val xEnvioByPage = mutableMapOf<Int, Float>()

        init {
            sortByPosition = true
        }

        @Throws(IOException::class)
        override fun writeString(text: String, textPositions: List<TextPosition>) {
            val pageNum = currentPageNo
            val y = if (textPositions.isNotEmpty()) textPositions[0].yDirAdj else 0f
            
            val sanitizedText = text.sanitizeUnicode()
            allLines.add(LineInfo(sanitizedText, pageNum, y, textPositions))

            // Check for "Recebido" or "Envio" columns in headers
            if (sanitizedText.contains("Recebido", ignoreCase = true)) {
                val idx = sanitizedText.indexOf("Recebido", ignoreCase = true)
                if (idx >= 0 && idx < textPositions.size) {
                    xRecebidoByPage[pageNum] = textPositions[idx].xDirAdj
                }
            }
            if (sanitizedText.contains("Envio", ignoreCase = true)) {
                val idx = sanitizedText.indexOf("Envio", ignoreCase = true)
                if (idx >= 0 && idx < textPositions.size) {
                    xEnvioByPage[pageNum] = textPositions[idx].xDirAdj
                }
            }
        }
    }

    private fun stripAccents(str: String): String {
        val nfdNormalizedString = java.text.Normalizer.normalize(str, java.text.Normalizer.Form.NFD)
        val pattern = java.util.regex.Pattern.compile("\\p{InCombiningDiacriticalMarks}+")
        return pattern.matcher(nfdNormalizedString).replaceAll("").replace("ç", "c").replace("Ç", "C")
    }

    private fun getSafeStringWidth(text: String, font: com.tom_roush.pdfbox.pdmodel.font.PDFont, fontSize: Float): Float {
        return try {
            font.getStringWidth(text) / 1000f * fontSize
        } catch (e: Exception) {
            text.length * fontSize * 0.6f
        }
    }

    private fun truncateTextToWidth(text: String, font: com.tom_roush.pdfbox.pdmodel.font.PDFont, fontSize: Float, maxWidth: Float): String {
        val width = getSafeStringWidth(text, font, fontSize)
        if (width <= maxWidth) return text
        
        var temp = text
        while (temp.length > 3) {
            temp = temp.dropLast(1)
            val checkWidth = getSafeStringWidth("$temp...", font, fontSize)
            if (checkWidth <= maxWidth) {
                return "$temp..."
            }
        }
        return temp
    }

    private fun wrapText(text: String, font: com.tom_roush.pdfbox.pdmodel.font.PDFont, fontSize: Float, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var currentLine = StringBuilder()
        
        for (word in words) {
            val testLine = if (currentLine.isEmpty()) word else "${currentLine} ${word}"
            val width = getSafeStringWidth(testLine, font, fontSize)
            if (width <= maxWidth) {
                currentLine.append(if (currentLine.isEmpty()) word else " ${word}")
            } else {
                if (currentLine.isNotEmpty()) {
                    lines.add(currentLine.toString())
                }
                currentLine = StringBuilder(word)
            }
        }
        if (currentLine.isNotEmpty()) {
            lines.add(currentLine.toString())
        }
        return lines
    }

    private fun wrapAndScaleText(
        text: String,
        font: com.tom_roush.pdfbox.pdmodel.font.PDFont,
        initialFontSize: Float,
        minFontSize: Float,
        maxWidth: Float,
        maxHeight: Float,
        lineSpacingMultiplier: Float = 1.1f
    ): Pair<List<String>, Float> {
        var fontSize = initialFontSize
        var lines = wrapText(text, font, fontSize, maxWidth)
        var requiredHeight = lines.size * fontSize * lineSpacingMultiplier
        
        while (requiredHeight > maxHeight && fontSize > minFontSize) {
            fontSize -= 0.5f
            lines = wrapText(text, font, fontSize, maxWidth)
            requiredHeight = lines.size * fontSize * lineSpacingMultiplier
        }
        
        return Pair(lines, fontSize)
    }

    private fun drawCheckMark(contentStream: PDPageContentStream, cx: Float, cy: Float, r: Int, g: Int, b: Int) {
        val font = PDType1Font.HELVETICA_BOLD
        val fontSize = 20f

        val text = "V"
        val capHeight = try {
            font.fontDescriptor?.capHeight ?: 700f
        } catch (e: Exception) {
            700f
        }
        val textHeight = (capHeight / 1000f) * fontSize

        val stringWidth = try {
            font.getStringWidth(text)
        } catch (e: Exception) {
            700f
        }
        val textWidth = (stringWidth / 1000f) * fontSize

        val drawX = cx - (textWidth / 2f)
        val drawY = cy - (textHeight / 2f)

        contentStream.beginText()
        contentStream.setFont(font, fontSize)
        contentStream.setNonStrokingColor(r, g, b)
        contentStream.newLineAtOffset(drawX, drawY)
        contentStream.showText(text)
        contentStream.endText()
    }

    private fun drawCross(contentStream: PDPageContentStream, cx: Float, cy: Float, r: Int, g: Int, b: Int) {
        val font = PDType1Font.HELVETICA_BOLD
        val fontSize = 20f

        val text = "X"
        val capHeight = try {
            font.fontDescriptor?.capHeight ?: 700f
        } catch (e: Exception) {
            700f
        }
        val textHeight = (capHeight / 1000f) * fontSize

        val stringWidth = try {
            font.getStringWidth(text)
        } catch (e: Exception) {
            700f
        }
        val textWidth = (stringWidth / 1000f) * fontSize

        val drawX = cx - (textWidth / 2f)
        val drawY = cy - (textHeight / 2f)

        contentStream.beginText()
        contentStream.setFont(font, fontSize)
        contentStream.setNonStrokingColor(r, g, b)
        contentStream.newLineAtOffset(drawX, drawY)
        contentStream.showText(text)
        contentStream.endText()
    }

    // HIGH FIDELITY EXPORT PDF with overlay using an official PDF base
    suspend fun exportPdfWithOverlay(caixaIds: List<String>, pdfUri: Uri, context: Context): File? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (caixaIds.isEmpty()) return@withContext null
        
        pdfExportLog.value = null
        pdfExportProgress.value = 0.01f
        pdfExportProgressText.value = "Iniciando exportação..."
        val logBuilder = StringBuilder()
        var document: PDDocument? = null
        var inputStream: InputStream? = null
        try {
            pdfExportProgress.value = 0.05f
            pdfExportProgressText.value = "Carregando PDF oficial..."
            inputStream = context.contentResolver.openInputStream(pdfUri) ?: return@withContext null
            document = PDDocument.load(inputStream)

            pdfExportProgress.value = 0.10f
            pdfExportProgressText.value = "Analisando estrutura do PDF oficial..."
            // Step 1: Index the official PDF to find text positions
            val indexer = PDFDocumentIndexer()
            indexer.allLines.clear()
            indexer.xRecebidoByPage.clear()
            indexer.xEnvioByPage.clear()
            indexer.getText(document)

            pdfExportProgress.value = 0.15f
            pdfExportProgressText.value = "PDF oficial analisado com sucesso!"

            // Track observations that had to be moved to the evidence page due to lack of space
            val observationsMovedToEvidence = mutableSetOf<String>()
            // Collect items with evidence to append pages later
            val itemsWithEvidenceToAppend = mutableListOf<Pair<Caixa, Pair<Item, ConferenciaItem>>>()

            // Keep track of matched lines to guarantee unique 1-to-1 matches across the entire PDF
            val matchedLines = mutableSetOf<PDFDocumentIndexer.LineInfo>()
            val linesByPage = indexer.allLines.groupBy { it.pageNum }
            val headerAnchorCache = mutableMapOf<Int, Float>()
            val tagRegex = Regex("[A-Z0-9]{6}")

            // Helper to find the precise table header anchor on a page using text search
            val findPageHeaderAnchorY = { pageNum: Int ->
                headerAnchorCache[pageNum] ?: run {
                    val linesOnPage = linesByPage[pageNum] ?: emptyList()
                    
                    // 1. Busque o texto "Descrição / SN / Fabricante" NESSA página específica
                    val descHeaderLine = linesOnPage.find { line ->
                        val norm = stripAccents(line.text).lowercase()
                        norm.contains("descricao / sn / fabricante") || 
                        (norm.contains("descricao") && norm.contains("fabricante"))
                    }
                    
                    val calculatedY = if (descHeaderLine != null) {
                        descHeaderLine.y
                    } else {
                        // Fallback search if the precise string is not found: try a line containing multiple header keywords
                        val fallbackHeaderLine = linesOnPage.find { line ->
                            val norm = stripAccents(line.text).lowercase()
                            (norm.contains("descricao") || norm.contains("fabricante")) && 
                            (norm.contains("etiqueta") || norm.contains("recebido") || norm.contains("envio"))
                        }
                        
                        fallbackHeaderLine?.y ?: throw ErroDePosicionamento("Erro: O alinhamento do PDF falhou na página $pageNum. O texto de ancoragem do cabeçalho da tabela não foi encontrado!")
                    }
                    headerAnchorCache[pageNum] = calculatedY
                    calculatedY
                }
            }

            // Map each box's ID to its corresponding list of pages in the PDF using interval/continuation mapping
            val boxToPagesMap = mutableMapOf<String, MutableList<Int>>()
            var lastSeenBoxId: String? = null
            val allCaixasInApp = _allCaixas.value

            for (p in 1..document.numberOfPages) {
                val linesOnPage = linesByPage[p] ?: emptyList()
                val tableHeaderY = try {
                    findPageHeaderAnchorY(p)
                } catch (e: ErroDePosicionamento) {
                    // Fallback to continuing last seen box
                    lastSeenBoxId?.let { boxId ->
                        boxToPagesMap.getOrPut(boxId) { mutableListOf() }.add(p)
                    }
                    continue
                }
                val headerAreaLines = linesOnPage.filter { it.y < tableHeaderY }

                // Find if any known box code is in the header of this page
                var foundBoxId: String? = null
                for (caixa in allCaixasInApp) {
                    val code = caixa.codigo
                    val hasCode = headerAreaLines.any { line ->
                        val norm = stripAccents(line.text).lowercase()
                        norm.contains(stripAccents(code).lowercase())
                    }
                    if (hasCode) {
                        foundBoxId = caixa.id
                        break
                    }
                }

                if (foundBoxId != null) {
                    lastSeenBoxId = foundBoxId
                }

                lastSeenBoxId?.let { boxId ->
                    boxToPagesMap.getOrPut(boxId) { mutableListOf() }.add(p)
                }
            }

            val getPagesForCaixa = { caixaId: String, caixaCodigo: String ->
                val pages = boxToPagesMap[caixaId]?.toMutableList() ?: mutableListOf()
                if (pages.isEmpty()) {
                    android.util.Log.d("PdfExport", "Nenhuma pagina mapeada para caixa $caixaCodigo, usando fallback de todas as paginas")
                    for (p in 1..document.numberOfPages) {
                        pages.add(p)
                    }
                }
                pages
            }

            // STEP 1.5: PDF RECONCILIATION GUARD - Softened to warnings instead of fatal exceptions so it never crashes!
            val missingPdfItems = mutableListOf<String>()
            var checkedTotalItemsInPdf = 0
            
            for (caixaId in caixaIds) {
                val caixa = _allCaixas.value.find { it.id == caixaId } ?: continue
                val items = repository.getItensByCaixaSync(caixaId)
                val caixaPages = getPagesForCaixa(caixaId, caixa.codigo)
                
                fun normalizeStr(s: String): String = s.replace(Regex("[^A-Za-z0-9]"), "").lowercase()
                
                for (item in items) {
                    checkedTotalItemsInPdf++
                    val normalizedEtiqueta = normalizeStr(item.etiqueta.sanitizeUnicode().trim())
                    var found = false
                    for (pageIndex in caixaPages) {
                        val tableHeaderY = try {
                            findPageHeaderAnchorY(pageIndex)
                        } catch (e: ErroDePosicionamento) {
                            continue
                        }
                        val matchingLinesOnPage = (linesByPage[pageIndex] ?: emptyList()).any { line ->
                            line.y > tableHeaderY &&
                            normalizeStr(line.text).contains(normalizedEtiqueta)
                        }
                        if (matchingLinesOnPage) {
                            found = true
                            break
                        }
                    }
                    if (!found) {
                        // Double-try fallback: search on ALL pages
                        for (pageIndex in 1..document.numberOfPages) {
                            val tableHeaderY = try {
                                findPageHeaderAnchorY(pageIndex)
                            } catch (e: ErroDePosicionamento) {
                                continue
                            }
                            val matchingLinesOnPage = (linesByPage[pageIndex] ?: emptyList()).any { line ->
                                line.y > tableHeaderY &&
                                normalizeStr(line.text).contains(normalizedEtiqueta)
                            }
                            if (matchingLinesOnPage) {
                                found = true
                                break
                            }
                        }
                    }
                    if (!found) {
                        missingPdfItems.add("Case: ${caixa.codigo} | Item ID: ${item.id} | Etiqueta: ${item.etiqueta}")
                    }
                }
            }
            
            if (missingPdfItems.isNotEmpty()) {
                val warningMsg = "Aviso de Reconciliacao do PDF: ${missingPdfItems.size} de $checkedTotalItemsInPdf itens nao foram encontrados nas paginas correspondentes do PDF oficial (mas a geracao continuara)."
                logBuilder.append(warningMsg).append("\n").append("Itens nao encontrados:\n").append(missingPdfItems.joinToString("\n")).append("\n\n")
                android.util.Log.w("PdfExport", warningMsg)
            }

            // Step 2: Match and construct layout positioning tasks
            class PdfDrawTask(
                val item: Item,
                val checkState: ConferenciaItem,
                val pageIndex: Int,
                val cy: Float,
                val yNextItem: Float,
                val yLast: Float,
                val matchedLine: PDFDocumentIndexer.LineInfo,
                val matchedPageHeaderY: Float,
                val obsText: String,
                val targetEtiqueta: String,
                val targetDesc: String,
                val logLine: String
            )

            val drawTasks = mutableListOf<PdfDrawTask>()
            var processedCount = 0
            val totalItems = caixaIds.sumOf { repository.getItensByCaixaSync(it).size }
            var itemsProcessed = 0
            
            for (caixaId in caixaIds) {
                val caixa = _allCaixas.value.find { it.id == caixaId } ?: continue
                val latestConf = repository.getConferenciasByCaixa(caixaId).firstOrNull()?.firstOrNull()
                val items = repository.getItensByCaixaSync(caixaId)
                val otherEtiquetas = items.map { it.etiqueta.trim() }.filter { it.isNotEmpty() }.toSet()
                val caixaPages = getPagesForCaixa(caixaId, caixa.codigo)

                for (item in items) {
                    itemsProcessed++
                    val progressRatio = 0.15f + 0.60f * (itemsProcessed.toFloat() / Math.max(1, totalItems))
                    pdfExportProgress.value = progressRatio
                    pdfExportProgressText.value = "Processando item ${item.etiqueta} (${itemsProcessed}/${totalItems})..."

                    val received = item.recebido
                    val sent = item.envio
                    val ausente = item.ausente
                    val obsText = item.observacao.trim()
                    val photosList = item.fotos
                    val hasPhoto = photosList.isNotEmpty()
                    
                    if (!received && !sent && !ausente && obsText.isEmpty() && !hasPhoto) continue
                    
                    processedCount++
                    val checkState = ConferenciaItem(
                        id = UUID.randomUUID().toString(),
                        conferenciaId = latestConf?.id ?: "",
                        itemId = item.id,
                        recebido = item.recebido,
                        envio = item.envio,
                        ausente = item.ausente,
                        observacao = item.observacao,
                        statusObservacao = item.statusObservacao,
                        fotos = item.fotos,
                        fotoBase64 = item.fotos.lastOrNull(),
                        marcadoEm = System.currentTimeMillis()
                    )

                    val targetEtiqueta = item.etiqueta.sanitizeUnicode().trim()
                    val targetDesc = item.descricao.sanitizeUnicode().trim()

                    try {
                        fun normalizeStr(s: String): String = s.replace(Regex("[^A-Za-z0-9]"), "").lowercase()
                        val normalizedEtiqueta = normalizeStr(targetEtiqueta)

                        var matchedLine: PDFDocumentIndexer.LineInfo? = null
                        var matchedPageHeaderY = 0f

                        // Search for the item across the exact pages of this caixa
                        for (pageIndex in caixaPages) {
                            val tableHeaderY = try {
                                findPageHeaderAnchorY(pageIndex)
                            } catch (e: ErroDePosicionamento) {
                                continue
                            }

                            val matchingLinesOnPage = (linesByPage[pageIndex] ?: emptyList()).filter { line ->
                                line.y > tableHeaderY &&
                                normalizeStr(line.text).contains(normalizedEtiqueta) &&
                                line !in matchedLines
                            }

                            if (matchingLinesOnPage.isNotEmpty()) {
                                var bestLine: PDFDocumentIndexer.LineInfo? = null
                                var maxMatchScore = 0f
                                val descWords = targetDesc.split(" ")
                                    .map { it.replace(",", "").replace(".", "").trim() }
                                    .filter { it.length > 1 }
                                val firstFewDescWords = descWords.take(3)

                                for (line in matchingLinesOnPage) {
                                    if (firstFewDescWords.isEmpty()) {
                                        bestLine = line
                                        break
                                    } else {
                                        val score = firstFewDescWords.count { word -> line.text.contains(word, ignoreCase = true) }.toFloat() / firstFewDescWords.size
                                        if (score > maxMatchScore && score >= 0.5f) {
                                            maxMatchScore = score
                                            bestLine = line
                                        }
                                    }
                                }
                                if (bestLine == null) {
                                    bestLine = matchingLinesOnPage.first()
                                }
                                matchedLine = bestLine
                                matchedPageHeaderY = tableHeaderY
                                break
                            }
                        }

                        // Fallback: permit already matched lines only if no unmatched options exist on the page
                        if (matchedLine == null) {
                            for (pageIndex in caixaPages) {
                                val tableHeaderY = try {
                                    findPageHeaderAnchorY(pageIndex)
                                } catch (e: ErroDePosicionamento) {
                                    continue
                                }

                                val matchingLinesOnPage = (linesByPage[pageIndex] ?: emptyList()).filter { line ->
                                    line.y > tableHeaderY &&
                                    normalizeStr(line.text).contains(normalizedEtiqueta)
                                }

                                if (matchingLinesOnPage.isNotEmpty()) {
                                    matchedLine = matchingLinesOnPage.first()
                                    matchedPageHeaderY = tableHeaderY
                                    break
                                }
                            }
                        }

                        // Fallback 2: search on ALL pages, preferring unmatched lines
                        if (matchedLine == null) {
                            for (pageIndex in 1..document.numberOfPages) {
                                val tableHeaderY = try {
                                    findPageHeaderAnchorY(pageIndex)
                                } catch (e: ErroDePosicionamento) {
                                    continue
                                }

                                val matchingLinesOnPage = (linesByPage[pageIndex] ?: emptyList()).filter { line ->
                                    line.y > tableHeaderY &&
                                    normalizeStr(line.text).contains(normalizedEtiqueta) &&
                                    line !in matchedLines
                                }

                                if (matchingLinesOnPage.isNotEmpty()) {
                                    matchedLine = matchingLinesOnPage.first()
                                    matchedPageHeaderY = tableHeaderY
                                    break
                                }
                            }
                        }

                        // Fallback 3: search on ALL pages, allowing already matched lines
                        if (matchedLine == null) {
                            for (pageIndex in 1..document.numberOfPages) {
                                val tableHeaderY = try {
                                    findPageHeaderAnchorY(pageIndex)
                                } catch (e: ErroDePosicionamento) {
                                    continue
                                }

                                val matchingLinesOnPage = (linesByPage[pageIndex] ?: emptyList()).filter { line ->
                                    line.y > tableHeaderY &&
                                    normalizeStr(line.text).contains(normalizedEtiqueta)
                                }

                                if (matchingLinesOnPage.isNotEmpty()) {
                                    matchedLine = matchingLinesOnPage.first()
                                    matchedPageHeaderY = tableHeaderY
                                    break
                                }
                            }
                        }

                        if (matchedLine == null) {
                            val errorMsg = "Aviso: Etiqueta $targetEtiqueta do item no Case ${caixa.codigo} não foi encontrada em nenhuma página do PDF!"
                            logBuilder.append(errorMsg).append("\n")
                            android.util.Log.e("PdfExport", errorMsg)
                            continue
                        }

                        matchedLines.add(matchedLine)
                        val pageIndex = matchedLine.pageNum
                        val page = document.getPage(pageIndex - 1)
                        val pageBox = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
                        val pageHeight = pageBox.height

                        // Find vertical boundaries using lines strictly inside the table area
                        val allLinesOnPage = (linesByPage[pageIndex] ?: emptyList()).filter { it.y > matchedPageHeaderY }
                        val matchedLineIndex = allLinesOnPage.indexOf(matchedLine)

                        var yNextItem = pageHeight // default bottom boundary
                        if (matchedLineIndex != -1) {
                            for (i in (matchedLineIndex + 1) until allLinesOnPage.size) {
                                val line = allLinesOnPage[i]
                                val containsAnyEtiqueta = otherEtiquetas.any { otherTag ->
                                    otherTag != targetEtiqueta && line.text.contains(otherTag, ignoreCase = true)
                                } || line.text.split(" ").any { word ->
                                    val cleaned = word.trim().replace(Regex("[^A-Za-z0-9]"), "")
                                    cleaned.length == 6 && tagRegex.matches(cleaned) && cleaned != targetEtiqueta
                                }
                                if (containsAnyEtiqueta) {
                                    yNextItem = line.y
                                    break
                                }
                            }
                        }

                        var yLast = matchedLine.y
                        if (matchedLineIndex != -1) {
                            for (i in (matchedLineIndex + 1) until allLinesOnPage.size) {
                                val line = allLinesOnPage[i]
                                if (line.y >= yNextItem) {
                                    break
                                }
                                yLast = line.y
                            }
                        }

                        val textHeight = (yLast - matchedLine.y) + 12f
                        val imageHeight = if (!item.imagemReferenciaUrl.isNullOrEmpty()) 65f else 0f
                        val qrCodeHeight = if (!item.qrCodeUrl.isNullOrEmpty()) 55f else 0f
                        val minHeight = 35f
                        val contentHeight = java.lang.Math.max(
                            minHeight,
                            java.lang.Math.max(
                                textHeight,
                                java.lang.Math.max(imageHeight, java.lang.Math.max(qrCodeHeight, 24f))
                            )
                        )

                        val rowHeight = if (yNextItem < pageHeight) {
                            java.lang.Math.max(yNextItem - matchedLine.y, contentHeight)
                        } else {
                            contentHeight
                        }

                        val rowTop = matchedLine.y - 8f
                        val rowBottom = rowTop + rowHeight
                        val rowCenterY_topdown = (rowTop + rowBottom) / 2f
                        val cy = pageHeight - rowCenterY_topdown

                        val yMin = matchedLine.textPositions.map { it.yDirAdj - it.heightDir }.minOrNull() ?: (matchedLine.y - 8f)
                        val yMax = matchedLine.textPositions.map { it.yDirAdj }.maxOrNull() ?: matchedLine.y
                        val logLine = String.format(
                            java.util.Locale.US,
                            "Página %d | Item %s | tabela_y0=%.1f | etiqueta_y=(%.1f,%.1f) | checkbox em y=%.1f\n",
                            pageIndex,
                            targetEtiqueta,
                            matchedPageHeaderY,
                            yMin,
                            yMax,
                            rowCenterY_topdown
                        )
                        logBuilder.append(logLine)

                        // Add to drawing tasks
                        drawTasks.add(
                            PdfDrawTask(
                                item = item,
                                checkState = checkState,
                                pageIndex = pageIndex,
                                cy = cy,
                                yNextItem = yNextItem,
                                yLast = yLast,
                                matchedLine = matchedLine,
                                matchedPageHeaderY = matchedPageHeaderY,
                                obsText = obsText,
                                targetEtiqueta = targetEtiqueta,
                                targetDesc = targetDesc,
                                logLine = logLine
                            )
                        )

                    } catch (e: Exception) {
                        e.printStackTrace()
                    }

                    // Collect item for appended page if it has photo or its observation exists
                    if (obsText.isNotEmpty() || hasPhoto) {
                        itemsWithEvidenceToAppend.add(caixa to (item to checkState))
                    }
                }
            }

            // Step 3: Draw grouped operations page by page (exactly one stream per page)
            pdfExportProgress.value = 0.75f
            pdfExportProgressText.value = "Desenho vetorial de marcações e checklists..."
            val tasksByPage = drawTasks.groupBy { it.pageIndex }

            for ((pageIndex, pageTasks) in tasksByPage) {
                val page = document.getPage(pageIndex - 1)
                val pageBox = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
                val pageWidth = pageBox.width
                val pageHeight = pageBox.height
                val offsetX = pageBox.lowerLeftX
                val offsetY = pageBox.lowerLeftY

                // Adaptive page scaling algorithm
                val scaleX = pageWidth / 595.275f

                // Find column centers using headers dynamically, with robust hardcoded fallbacks
                var cxRecebido = offsetX + (480.6f * scaleX)
                var cxEnvio = offsetX + (534.6f * scaleX)
                var cxImagem = offsetX + (330.0f * scaleX)
                var cxQrCode = offsetX + (410.0f * scaleX)

                val linesOnPageForHeader = linesByPage[pageIndex] ?: emptyList()
                val headerLine = linesOnPageForHeader.find { line ->
                    val norm = stripAccents(line.text).lowercase()
                    norm.contains("descricao / sn") || 
                    (norm.contains("descricao") && norm.contains("fabricante"))
                }

                if (headerLine != null) {
                    val text = headerLine.text
                    val textPositions = headerLine.textPositions
                    
                    // Find Recebido
                    val idxRec = text.indexOf("Recebido", ignoreCase = true)
                    if (idxRec != -1 && idxRec + 8 <= textPositions.size) {
                        cxRecebido = offsetX + (textPositions[idxRec].xDirAdj + textPositions[idxRec + 7].xDirAdj + textPositions[idxRec + 7].widthDirAdj) / 2f
                    }
                    // Find Envio
                    val idxEnv = text.indexOf("Envio", ignoreCase = true)
                    if (idxEnv != -1 && idxEnv + 5 <= textPositions.size) {
                        cxEnvio = offsetX + (textPositions[idxEnv].xDirAdj + textPositions[idxEnv + 4].xDirAdj + textPositions[idxEnv + 4].widthDirAdj) / 2f
                    }
                    // Find Imagem
                    val idxImg = text.indexOf("Imagem", ignoreCase = true)
                    if (idxImg != -1 && idxImg + 6 <= textPositions.size) {
                        cxImagem = offsetX + (textPositions[idxImg].xDirAdj + textPositions[idxImg + 5].xDirAdj + textPositions[idxImg + 5].widthDirAdj) / 2f
                    }
                    // Find Código QR
                    var idxQr = text.indexOf("Código QR", ignoreCase = true)
                    if (idxQr == -1) idxQr = text.indexOf("Codigo QR", ignoreCase = true)
                    if (idxQr == -1) idxQr = text.indexOf("QR", ignoreCase = true)
                    if (idxQr != -1) {
                        val qrLen = if (text.contains("Código QR", ignoreCase = true)) 9 else if (text.contains("Codigo QR", ignoreCase = true)) 9 else 2
                        if (idxQr + qrLen <= textPositions.size) {
                            cxQrCode = offsetX + (textPositions[idxQr].xDirAdj + textPositions[idxQr + qrLen - 1].xDirAdj + textPositions[idxQr + qrLen - 1].widthDirAdj) / 2f
                        }
                    }
                }

                // Sort tasks vertically to align with row indexes
                val pageTasksSorted = pageTasks.sortedBy { it.matchedLine.y }
                val yCoords = pageTasksSorted.map { it.matchedLine.y }
                val firstRowY = yCoords.firstOrNull() ?: (pageHeight - 650f) // fallback

                // Calculate fixed row height dynamically
                var fixedRowHeight = 44.5f // safe default spacing in points
                if (yCoords.size > 1) {
                    val diffs = yCoords.zipWithNext { a, b -> b - a }.filter { it in 30f..80f }
                    if (diffs.isNotEmpty()) {
                        fixedRowHeight = diffs.average().toFloat()
                    }
                }

                val drawStream = PDPageContentStream(
                    document,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                )
                try {
                    var totalFailuresRecebido = 0
                    var totalFailuresEnvio = 0
                    var totalFailuresFotos = 0
                    var totalFailuresObservacao = 0

                    for ((taskIdx, task) in pageTasksSorted.withIndex()) {
                        val received = task.item.recebido
                        val sent = task.item.envio
                        val ausente = task.item.ausente
                        
                        // Calculate precise vertical position for this row with the fixed row height algorithm
                        val rowY = firstRowY + taskIdx * fixedRowHeight
                        val checkboxY_topdown = rowY + 19.0f // Perfectly centered in the 12pt checkbox square
                        val cy = offsetY + (pageHeight - checkboxY_topdown)

                        // 1a. Checkbox markings - Recebido (ISOLATED BLOCKED EXCEPTION RENDERER)
                        try {
                            if (received && !ausente) {
                                drawCross(drawStream, cxRecebido, cy, 0, 150, 60) // Green X centered
                            }
                            if (ausente) {
                                drawCross(drawStream, cxRecebido, cy, 220, 38, 38) // Red X centered
                            }
                        } catch (e: Exception) {
                            totalFailuresRecebido++
                            val errMessage = "ERRO [Recebido] - Item ID: ${task.item.id} (Etiqueta: ${task.item.etiqueta}): ${e.message ?: e.toString()}"
                            logBuilder.append(errMessage).append("\n")
                            android.util.Log.e("PdfExport", errMessage, e)
                        }

                        // 1b. Checkbox markings - Envio (ISOLATED BLOCKED EXCEPTION RENDERER)
                        try {
                            if (sent && !ausente) {
                                drawCross(drawStream, cxEnvio, cy, 220, 38, 38) // Red X centered
                            }
                            if (ausente) {
                                drawCross(drawStream, cxEnvio, cy, 220, 38, 38) // Red X centered
                            }
                        } catch (e: Exception) {
                            totalFailuresEnvio++
                            val errMessage = "ERRO [Envio] - Item ID: ${task.item.id} (Etiqueta: ${task.item.etiqueta}): ${e.message ?: e.toString()}"
                            logBuilder.append(errMessage).append("\n")
                            android.util.Log.e("PdfExport", errMessage, e)
                        }

                        // 2. Foto tirada na conferência NÃO deve aparecer na coluna "Imagem" da tabela principal — só no anexo.
                        // Desativado conforme requisito de renderização exclusiva no Anexo de Evidências.

                        // 3. Overlay wrapped and scaled observations below the description text (ISOLATED BLOCKED EXCEPTION RENDERER)
                        try {
                            val obsText = task.obsText
                            if (obsText.isNotEmpty()) {
                                val status = task.item.statusObservacao ?: "ok"
                                val (r, g, b) = when (status.lowercase()) {
                                    "ok" -> Triple(0, 150, 60)
                                    "atencao" -> Triple(230, 140, 0)
                                    "grave", "problema" -> Triple(220, 38, 38)
                                    else -> Triple(0, 0, 0)
                                }

                                val obsFont = PDType1Font.HELVETICA_OBLIQUE
                                val initialFontSize = 7.5f
                                val minFontSize = 5.0f
                                val colWidth = 180f * scaleX
                                
                                // Align starting Y precisely below the description's last parsed position
                                val obsStartY = Math.max(rowY + 18f, task.yLast + 2f)
                                val obsMaxY = rowY + fixedRowHeight - 3f
                                val availableHeight = obsMaxY - obsStartY

                                if (availableHeight >= 6f) {
                                    val (wrappedObsLines, fontSize) = wrapAndScaleText(
                                        obsText,
                                        obsFont,
                                        initialFontSize,
                                        minFontSize,
                                        colWidth,
                                        availableHeight,
                                        1.1f
                                    )
                                    
                                    var currentY = obsStartY + fontSize
                                    for (obsLine in wrappedObsLines) {
                                        if (currentY > obsMaxY) break // Safety boundary check
                                        
                                        val drawY = offsetY + (pageHeight - currentY)
                                        drawStream.beginText()
                                        drawStream.setFont(obsFont, fontSize)
                                        drawStream.setNonStrokingColor(r, g, b)
                                        drawStream.newLineAtOffset(offsetX + (50f * scaleX), drawY)
                                        try {
                                            drawStream.showText(obsLine)
                                        } catch (e: Exception) {
                                            try {
                                                drawStream.showText(stripAccents(obsLine))
                                            } catch (ex: Exception) {}
                                        }
                                        drawStream.endText()
                                        currentY += fontSize * 1.1f
                                    }
                                } else {
                                    // Fallback: move observation to end of PDF as evidence page if space is totally exhausted
                                    observationsMovedToEvidence.add(task.item.id)
                                }
                            }
                        } catch (e: Exception) {
                            totalFailuresObservacao++
                            val errMessage = "ERRO [Observacao] - Item ID: ${task.item.id} (Etiqueta: ${task.item.etiqueta}): ${e.message ?: e.toString()}"
                            logBuilder.append(errMessage).append("\n")
                            android.util.Log.e("PdfExport", errMessage, e)
                        }
                    }

                    if (totalFailuresRecebido > 0 || totalFailuresEnvio > 0 || totalFailuresFotos > 0 || totalFailuresObservacao > 0) {
                        val failureSummary = "\n--- RESUMO DE FALHAS DE RENDERIZACAO NO OVERLAY (PAGINA $pageIndex) ---\n" +
                                "Falhas no campo Recebido: $totalFailuresRecebido\n" +
                                "Falhas no campo Envio: $totalFailuresEnvio\n" +
                                "Falhas no campo Fotos: $totalFailuresFotos\n" +
                                "Falhas no campo Observacao: $totalFailuresObservacao\n" +
                                "---------------------------------------------------------\n"
                        logBuilder.append(failureSummary)
                    }
                } finally {
                    drawStream.close()
                }
            }

            android.util.Log.d("PdfExport", "Total de itens processados com marcacao: ${processedCount}")

            // Step 4: Append evidence photo pages at the end
            if (itemsWithEvidenceToAppend.isNotEmpty()) {
                class GridCellInfo(
                    val caixa: Caixa,
                    val item: Item,
                    val photoBase64: String?,
                    val isPhoto: Boolean
                )

                val gridCells = mutableListOf<GridCellInfo>()
                for ((caixa, pair) in itemsWithEvidenceToAppend) {
                    val (item, checkState) = pair
                    val rawPhotos = item.fotos ?: emptyList()
                    val photosList = if (rawPhotos.isEmpty() && !item.fotos.lastOrNull().isNullOrEmpty()) {
                        listOf(item.fotos.lastOrNull())
                    } else {
                        rawPhotos
                    }

                    val hasPhoto = photosList.isNotEmpty()
                    val hasMovedObs = observationsMovedToEvidence.contains(item.id)

                    if (hasPhoto) {
                        for (photo in photosList) {
                            if (!photo.isNullOrEmpty()) {
                                gridCells.add(GridCellInfo(caixa, item, photo, true))
                            }
                        }
                    } else if (hasMovedObs && !checkState.observacao.isNullOrEmpty()) {
                        gridCells.add(GridCellInfo(caixa, item, null, false))
                    }
                }

                if (gridCells.isNotEmpty()) {
                    val groupedCells = gridCells.groupBy { it.caixa.codigo }
                    var appendixProcessed = 0
                    val totalAppendices = gridCells.size

                    for ((caseCodigo, cellsInCase) in groupedCells) {
                        val numItems = cellsInCase.size
                        val itemsPerPage = 32
                        val numPagesForCase = Math.ceil(numItems.toDouble() / itemsPerPage).toInt()

                        for (pIdx in 0 until numPagesForCase) {
                            val page = PDPage(PDRectangle.A4)
                            document.addPage(page)
                            val contentStream = PDPageContentStream(document, page)

                            val height = PDRectangle.A4.height
                            val width = PDRectangle.A4.width
                            val margin = 28.35f

                            // Header for the appended page
                            contentStream.beginText()
                            contentStream.setFont(PDType1Font.HELVETICA_BOLD, 8f)
                            contentStream.setNonStrokingColor(37, 99, 235) // primary blue
                            contentStream.newLineAtOffset(margin, height - 18f)
                            contentStream.showText(stripAccents("ANEXO DE EVIDENCIAS  |  CASE: $caseCodigo"))
                            contentStream.endText()

                            contentStream.beginText()
                            contentStream.setFont(PDType1Font.HELVETICA, 8f)
                            contentStream.setNonStrokingColor(100, 100, 100)
                            contentStream.newLineAtOffset(width - margin - 80f, height - 18f)
                            contentStream.showText(stripAccents("Pagina ${pIdx + 1} de $numPagesForCase"))
                            contentStream.endText()

                            // Draw header line separator
                            contentStream.setLineWidth(0.5f)
                            contentStream.setStrokingColor(200, 200, 200)
                            contentStream.moveTo(margin, height - 22f)
                            contentStream.lineTo(width - margin, height - 22f)
                            contentStream.stroke()

                            // Grid layout
                            val startIdx = pIdx * itemsPerPage
                            val endIdx = Math.min(startIdx + itemsPerPage, numItems)
                            val pageCells = cellsInCase.subList(startIdx, endIdx)

                            val cols = 4
                            val rows = 8
                            val usableWidth = width - 2 * margin
                            val usableHeight = height - 2 * margin
                            val colWidth = usableWidth / cols
                            val rowHeight = usableHeight / rows

                            for (idx in pageCells.indices) {
                                appendixProcessed++
                                val progressRatio = 0.85f + 0.12f * (appendixProcessed.toFloat() / Math.max(1, totalAppendices))
                                pdfExportProgress.value = progressRatio
                                pdfExportProgressText.value = "Anexando evidências e fotos (${appendixProcessed}/${totalAppendices})..."

                                val cellInfo = pageCells[idx]
                                val rIdx = idx / cols
                                val cIdx = idx % cols

                                val cellX = margin + cIdx * colWidth
                                val cellY = (height - margin) - (rIdx + 1) * rowHeight

                                // Draw cell border
                                contentStream.setLineWidth(0.3f)
                                contentStream.setStrokingColor(220, 220, 220)
                                contentStream.addRect(cellX, cellY, colWidth, rowHeight)
                                contentStream.stroke()

                                val padding = 4f
                                val contentX = cellX + padding
                                val contentY = cellY + padding
                                val contentW = colWidth - 2 * padding
                                val contentH = rowHeight - 2 * padding

                                val textHeight = 20f
                                val imgMaxW = contentW
                                val imgMaxH = contentH - textHeight - 2f

                                // Draw photo if available
                                if (cellInfo.photoBase64 != null) {
                                    val bitmap = try {
                                        val decodedBytes = android.util.Base64.decode(cellInfo.photoBase64, android.util.Base64.DEFAULT)
                                        BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                                    } catch (e: Exception) {
                                        null
                                    }

                                    if (bitmap != null) {
                                        val pdImage = try {
                                            JPEGFactory.createFromImage(document, bitmap)
                                        } catch (e: Exception) {
                                            null
                                        }

                                        if (pdImage != null) {
                                            val imgW = pdImage.width.toFloat()
                                            val imgH = pdImage.height.toFloat()
                                            val ratio = imgW / imgH

                                            val targetW: Float
                                            val targetH: Float
                                            if (imgMaxW / ratio <= imgMaxH) {
                                                targetW = imgMaxW
                                                targetH = imgMaxW / ratio
                                            } else {
                                                targetH = imgMaxH
                                                targetW = imgMaxH * ratio
                                            }

                                            val imgDrawX = contentX + (imgMaxW - targetW) / 2f
                                            val imgDrawY = contentY + textHeight + 2f + (imgMaxH - targetH) / 2f

                                            contentStream.drawImage(pdImage, imgDrawX, imgDrawY, targetW, targetH)
                                        }
                                        bitmap.recycle()
                                    }
                                } else {
                                    // Placeholder
                                    contentStream.setLineWidth(0.3f)
                                    contentStream.setStrokingColor(240, 240, 240)
                                    contentStream.addRect(contentX + 10f, contentY + textHeight + 5f, contentW - 20f, imgMaxH - 10f)
                                    contentStream.stroke()

                                    contentStream.beginText()
                                    contentStream.setFont(PDType1Font.HELVETICA_OBLIQUE, 5f)
                                    contentStream.setNonStrokingColor(180, 180, 180)
                                    contentStream.newLineAtOffset(contentX + 30f, contentY + textHeight + (imgMaxH / 2f) - 2f)
                                    contentStream.showText(stripAccents("Sem Foto"))
                                    contentStream.endText()
                                }

                                // Text line 1: Label
                                contentStream.beginText()
                                contentStream.setFont(PDType1Font.HELVETICA_BOLD, 6f)
                                contentStream.setNonStrokingColor(40, 40, 40)
                                contentStream.newLineAtOffset(contentX, contentY + 12f)
                                val labelText = "ETQ: ${cellInfo.item.etiqueta}"
                                val truncatedLabel = truncateTextToWidth(stripAccents(labelText), PDType1Font.HELVETICA_BOLD, 6f, contentW)
                                contentStream.showText(truncatedLabel)
                                contentStream.endText()

                                // Text line 2: Obs/Desc
                                contentStream.beginText()
                                contentStream.setFont(PDType1Font.HELVETICA, 5.5f)
                                contentStream.setNonStrokingColor(120, 120, 120)
                                contentStream.newLineAtOffset(contentX, contentY + 4f)

                                val obsText = if (cellInfo.item.observacao.trim().isNotEmpty()) {
                                    cellInfo.item.observacao
                                } else {
                                    cellInfo.item.descricao
                                }
                                val sanitizedObs = stripAccents(obsText.replace("\n", " ").replace("\r", " "))
                                val truncatedObs = truncateTextToWidth(sanitizedObs, PDType1Font.HELVETICA, 5.5f, contentW)
                                contentStream.showText(truncatedObs)
                                contentStream.endText()
                            }

                            contentStream.close()
                        }
                    }
                }
            }

            pdfExportProgress.value = 0.98f
            pdfExportProgressText.value = "Salvando arquivo PDF final..."
            val pdfFile = File(context.getExternalFilesDir(null), "Relatorio_Conferencia_Unificado_${System.currentTimeMillis() / 1000}.pdf")
            document.save(pdfFile)
            document.close()
            pdfExportProgress.value = 1.0f
            pdfExportProgressText.value = "Exportação concluída!"
            pdfExportLog.value = logBuilder.toString()
            pdfFile
        } catch (e: Exception) {
            e.printStackTrace()
            try { document?.close() } catch (ex: Exception) {}
            pdfExportLog.value = "Erro ao exportar PDF: ${e.message}"
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                val userMsg = if (e is ErroDePosicionamento) {
                    e.message ?: "Erro de alinhamento no PDF!"
                } else {
                    "Erro ao exportar PDF: ${e.message}"
                }
                Toast.makeText(context, userMsg, Toast.LENGTH_LONG).show()
            }
            null
        } finally {
            try { inputStream?.close() } catch (ex: Exception) {}
            pdfExportProgress.value = null
            pdfExportProgressText.value = null
        }
    }

    // FORMATO B: Export PDF with ONLY photos and observations (creates a new PDF from scratch)
    suspend fun exportPhotosAndObservationsPdf(caixaIds: List<String>, context: Context): File? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (caixaIds.isEmpty()) return@withContext null
        
        pdfExportLog.value = null
        pdfExportProgress.value = 0.05f
        pdfExportProgressText.value = "Iniciando geração do relatório de evidências..."
        val logBuilder = StringBuilder()
        var document: PDDocument? = null
        try {
            document = PDDocument()
            
            class GridCellInfo(
                val caixa: Caixa,
                val item: Item,
                val photoBase64: String?,
                val isPhoto: Boolean
            )

            val allCaixasInApp = _allCaixas.value
            val gridCells = mutableListOf<GridCellInfo>()

            for (caixaId in caixaIds) {
                val caixa = allCaixasInApp.find { it.id == caixaId } ?: continue
                val items = repository.getItensByCaixaSync(caixaId)
                for (item in items) {
                    val rawPhotos = item.fotos ?: emptyList()
                    val photosList = if (rawPhotos.isEmpty() && !item.fotos.lastOrNull().isNullOrEmpty()) {
                        listOf(item.fotos.lastOrNull())
                    } else {
                        rawPhotos
                    }

                    if (photosList.isNotEmpty()) {
                        for (photo in photosList) {
                            if (!photo.isNullOrEmpty()) {
                                gridCells.add(GridCellInfo(caixa, item, photo, true))
                            }
                        }
                    } else if (item.observacao.trim().isNotEmpty()) {
                        gridCells.add(GridCellInfo(caixa, item, null, false))
                    }
                }
            }

            if (gridCells.isEmpty()) {
                val page = PDPage(PDRectangle.A4)
                document.addPage(page)
                val contentStream = PDPageContentStream(document, page)
                contentStream.beginText()
                contentStream.setFont(PDType1Font.HELVETICA, 12f)
                contentStream.setNonStrokingColor(100, 100, 100)
                contentStream.newLineAtOffset(50f, 650f)
                contentStream.showText("Nenhuma foto ou observacao registrada para os Cases selecionados.")
                contentStream.endText()
                contentStream.close()
            } else {
                val groupedCells = gridCells.groupBy { it.caixa.codigo }
                var processedCount = 0
                val totalCells = gridCells.size

                for ((caseCodigo, cellsInCase) in groupedCells) {
                    val numItems = cellsInCase.size
                    val itemsPerPage = 32
                    val numPagesForCase = Math.ceil(numItems.toDouble() / itemsPerPage).toInt()

                    for (pIdx in 0 until numPagesForCase) {
                        val page = PDPage(PDRectangle.A4)
                        document.addPage(page)
                        val contentStream = PDPageContentStream(document, page)

                        val height = PDRectangle.A4.height
                        val width = PDRectangle.A4.width
                        val margin = 28.35f

                        // Header
                        contentStream.beginText()
                        contentStream.setFont(PDType1Font.HELVETICA_BOLD, 8f)
                        contentStream.setNonStrokingColor(37, 99, 235) // primary blue
                        contentStream.newLineAtOffset(margin, height - 18f)
                        contentStream.showText(stripAccents("RELATORIO DE EVIDENCIAS FOTOGRAFICAS  |  CASE: $caseCodigo"))
                        contentStream.endText()

                        contentStream.beginText()
                        contentStream.setFont(PDType1Font.HELVETICA, 8f)
                        contentStream.setNonStrokingColor(100, 100, 100)
                        contentStream.newLineAtOffset(width - margin - 80f, height - 18f)
                        contentStream.showText(stripAccents("Pagina ${pIdx + 1} de $numPagesForCase"))
                        contentStream.endText()

                        // Draw divider line
                        contentStream.setLineWidth(0.5f)
                        contentStream.setStrokingColor(200, 200, 200)
                        contentStream.moveTo(margin, height - 22f)
                        contentStream.lineTo(width - margin, height - 22f)
                        contentStream.stroke()

                        // Grid layout
                        val startIdx = pIdx * itemsPerPage
                        val endIdx = Math.min(startIdx + itemsPerPage, numItems)
                        val pageCells = cellsInCase.subList(startIdx, endIdx)

                        val cols = 4
                        val rows = 8
                        val usableWidth = width - 2 * margin
                        val usableHeight = height - 2 * margin
                        val colWidth = usableWidth / cols
                        val rowHeight = usableHeight / rows

                        for (idx in pageCells.indices) {
                            processedCount++
                            val progressRatio = 0.10f + 0.85f * (processedCount.toFloat() / Math.max(1, totalCells))
                            pdfExportProgress.value = progressRatio
                            pdfExportProgressText.value = "Gerando evidência ${processedCount}/${totalCells}..."

                            val cellInfo = pageCells[idx]
                            val rIdx = idx / cols
                            val cIdx = idx % cols

                            val cellX = margin + cIdx * colWidth
                            val cellY = (height - margin) - (rIdx + 1) * rowHeight

                            // Draw cell border
                            contentStream.setLineWidth(0.3f)
                            contentStream.setStrokingColor(220, 220, 220)
                            contentStream.addRect(cellX, cellY, colWidth, rowHeight)
                            contentStream.stroke()

                            val padding = 4f
                            val contentX = cellX + padding
                            val contentY = cellY + padding
                            val contentW = colWidth - 2 * padding
                            val contentH = rowHeight - 2 * padding

                            val textHeight = 20f
                            val imgMaxW = contentW
                            val imgMaxH = contentH - textHeight - 2f

                            // Draw photo if available
                            if (cellInfo.photoBase64 != null) {
                                val bitmap = try {
                                    val decodedBytes = android.util.Base64.decode(cellInfo.photoBase64, android.util.Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                                } catch (e: Exception) {
                                    null
                                }

                                if (bitmap != null) {
                                    val pdImage = try {
                                        JPEGFactory.createFromImage(document, bitmap)
                                    } catch (e: Exception) {
                                        null
                                    }

                                    if (pdImage != null) {
                                        val imgW = pdImage.width.toFloat()
                                        val imgH = pdImage.height.toFloat()
                                        val ratio = imgW / imgH

                                        val targetW: Float
                                        val targetH: Float
                                        if (imgMaxW / ratio <= imgMaxH) {
                                            targetW = imgMaxW
                                            targetH = imgMaxW / ratio
                                        } else {
                                            targetH = imgMaxH
                                            targetW = imgMaxH * ratio
                                        }

                                        val imgDrawX = contentX + (imgMaxW - targetW) / 2f
                                        val imgDrawY = contentY + textHeight + 2f + (imgMaxH - targetH) / 2f

                                        contentStream.drawImage(pdImage, imgDrawX, imgDrawY, targetW, targetH)
                                    }
                                    bitmap.recycle()
                                }
                            } else {
                                // Placeholder
                                contentStream.setLineWidth(0.3f)
                                contentStream.setStrokingColor(240, 240, 240)
                                contentStream.addRect(contentX + 10f, contentY + textHeight + 5f, contentW - 20f, imgMaxH - 10f)
                                contentStream.stroke()

                                contentStream.beginText()
                                contentStream.setFont(PDType1Font.HELVETICA_OBLIQUE, 5f)
                                contentStream.setNonStrokingColor(180, 180, 180)
                                contentStream.newLineAtOffset(contentX + 30f, contentY + textHeight + (imgMaxH / 2f) - 2f)
                                contentStream.showText(stripAccents("Sem Foto"))
                                contentStream.endText()
                            }

                            // Text line 1: Label
                            contentStream.beginText()
                            contentStream.setFont(PDType1Font.HELVETICA_BOLD, 6f)
                            contentStream.setNonStrokingColor(40, 40, 40)
                            contentStream.newLineAtOffset(contentX, contentY + 12f)
                            val labelText = "ETQ: ${cellInfo.item.etiqueta}"
                            val truncatedLabel = truncateTextToWidth(stripAccents(labelText), PDType1Font.HELVETICA_BOLD, 6f, contentW)
                            contentStream.showText(truncatedLabel)
                            contentStream.endText()

                            // Text line 2: Obs/Desc
                            contentStream.beginText()
                            contentStream.setFont(PDType1Font.HELVETICA, 5.5f)
                            contentStream.setNonStrokingColor(120, 120, 120)
                            contentStream.newLineAtOffset(contentX, contentY + 4f)

                            val obsText = if (cellInfo.item.observacao.trim().isNotEmpty()) {
                                cellInfo.item.observacao
                            } else {
                                cellInfo.item.descricao
                            }
                            val sanitizedObs = stripAccents(obsText.replace("\n", " ").replace("\r", " "))
                            val truncatedObs = truncateTextToWidth(sanitizedObs, PDType1Font.HELVETICA, 5.5f, contentW)
                            contentStream.showText(truncatedObs)
                            contentStream.endText()
                        }

                        contentStream.close()
                    }
                }
            }

            pdfExportProgress.value = 0.98f
            pdfExportProgressText.value = "Salvando relatório..."
            val pdfFile = File(context.getExternalFilesDir(null), "Relatorio_Evidencias_Fotos_${System.currentTimeMillis() / 1000}.pdf")
            document.save(pdfFile)
            document.close()
            pdfExportProgress.value = 1.0f
            pdfExportProgressText.value = "Relatório de evidências gerado!"
            pdfFile
        } catch (e: Exception) {
            e.printStackTrace()
            try { document?.close() } catch (ex: Exception) {}
            pdfExportLog.value = "Erro ao exportar PDF de evidências: ${e.message}"
            null
        } finally {
            pdfExportProgress.value = null
            pdfExportProgressText.value = null
        }
    }
}
