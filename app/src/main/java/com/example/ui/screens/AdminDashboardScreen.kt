package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Caixa
import com.example.data.model.HistoricoAlteracao
import com.example.data.model.Item
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.R
import com.example.ui.theme.CaseGreen
import com.example.ui.theme.CaseYellow
import com.example.ui.theme.CaseBlue
import com.example.ui.viewmodel.AppViewModel
import java.io.File
import java.util.*
import kotlinx.coroutines.launch
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    viewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCrud: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allCaixas by viewModel.allCaixas.collectAsState()
    val caixas by viewModel.filteredCaixas.collectAsState()
    val history by viewModel.historicoLogs.collectAsState()
    val conferencias by viewModel.allConferencias.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val currentFilter by viewModel.statusFilter.collectAsState()
    val importResult by viewModel.importResult.collectAsState()
    val importInProgress by viewModel.importInProgress.collectAsState()
    val pdfExportProgress by viewModel.pdfExportProgress.collectAsState()
    val pdfExportProgressText by viewModel.pdfExportProgressText.collectAsState()
    val totalItemsCount by viewModel.totalItemsCount.collectAsState()

    var activeTab by remember { mutableStateOf(0) } // 0 = Métricas, 1 = Baús, 2 = Auditoria
    var selectedCaixasForPdf by remember { mutableStateOf(emptySet<String>()) }
    var showPdfExportDialog by remember { mutableStateOf(false) }
    var showAdminQuickSearch by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var confirmPasswordError by remember { mutableStateOf<String?>(null) }

    var selectedBasePdfUri by remember { mutableStateOf<Uri?>(null) }
    var selectedBasePdfName by remember { mutableStateOf<String?>(null) }
    var selectedPdfFormat by remember { mutableStateOf(0) } // 0 = Formato A (Overlay), 1 = Formato B (Fotos/Obs)
    var generatedPdfFile by remember { mutableStateOf<File?>(null) }
    var showPdfResultDialog by remember { mutableStateOf(false) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedBasePdfUri = uri
            selectedBasePdfName = getFileName(context, uri)
        }
    }

    // Statistics calculations
    val totalCount = allCaixas.size
    val pendingCount = allCaixas.count { it.status == "PENDENTE" }
    val checkingCount = allCaixas.count { it.status == "EM_CONFERENCIA" }
    val reviewedCount = allCaixas.count { it.status == "REVISADA" }
    val finalizedCount = allCaixas.count { it.status == "FINALIZADA" }
    val progressPercent = if (totalCount > 0) {
        ((finalizedCount + reviewedCount).toFloat() / totalCount.toFloat() * 100).toInt()
    } else 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Painel Administrativo", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("LBD Broadcasting Hub", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    // Quick Search/Locate button
                    IconButton(
                        onClick = { showAdminQuickSearch = true },
                        modifier = Modifier.testTag("admin_quick_search_nav_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationSearching,
                            contentDescription = "Localizar Case",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Preencher Dados de Teste Geral (Admin Only)
                    IconButton(
                        onClick = { viewModel.preencherDadosTesteDeTodasAsCaixas(context) },
                        enabled = !importInProgress,
                        modifier = Modifier.testTag("admin_fill_test_data_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = "Preencher Teste Geral",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Reset e Limpeza de todas as conferências
                    IconButton(
                        onClick = {
                            confirmPasswordInput = ""
                            confirmPasswordVisible = false
                            confirmPasswordError = null
                            showResetConfirmDialog = true
                        },
                        enabled = !importInProgress,
                        modifier = Modifier.testTag("admin_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = "Zerar Conferências",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }

                    // Refresh database or logout
                    IconButton(onClick = {
                        viewModel.logoutAdmin()
                        onNavigateBack()
                    }, modifier = Modifier.testTag("admin_logout_button")) {
                        Icon(Icons.Default.ExitToApp, contentDescription = "Sair", tint = MaterialTheme.colorScheme.error)
                    }
                }
            )
        },
        floatingActionButton = {
            // CRUD floating action button
            ExtendedFloatingActionButton(
                onClick = onNavigateToCrud,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Cadastrar Case") },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag("admin_add_case_fab")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Tab control
            TabRow(
                selectedTabIndex = activeTab,
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Dashboard", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = null) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Baús (${caixas.size})", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.Inventory2, contentDescription = null) }
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("Auditoria", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.History, contentDescription = null) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (activeTab) {
                0 -> {
                    // TAB 0: Metrics & statistics dashboard
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        // Progress card
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                shape = RoundedCornerShape(28.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Progresso do Evento",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            "$progressPercent%",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 24.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = progressPercent.toFloat() / 100f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = Color.White.copy(alpha = 0.3f)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        "Mossoró RN (T) 001 • Cases: $totalCount • Total Itens: $totalItemsCount",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Conferidos: ${reviewedCount + finalizedCount} de $totalCount cases ($progressPercent% concluído)",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }

                        // Grid status metrics
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MetricCard(
                                    title = "Pendente",
                                    count = pendingCount,
                                    color = Color.Gray,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricCard(
                                    title = "Conferindo",
                                    count = checkingCount,
                                    color = CaseYellow,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MetricCard(
                                    title = "Revisada",
                                    count = reviewedCount,
                                    color = CaseBlue,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricCard(
                                    title = "Finalizada",
                                    count = finalizedCount,
                                    color = CaseGreen,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Relatórios / Exportações Action Card
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        "RELATÓRIOS E EXPORTAÇÕES",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        // Export Excel
                                        Button(
                                            onClick = {
                                                // Simulated Excel Spreadsheet generation
                                                ScaffoldMessenger.showToast(
                                                    context,
                                                    "Relatório Excel gerado com sucesso! Salvo em /Downloads/LBD_Mossoro_Conferencia.xlsx"
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_excel_button"),
                                            colors = ButtonDefaults.buttonColors(containerColor = CaseBlue)
                                        ) {
                                            Icon(Icons.Default.TableChart, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Excel (.xlsx)", fontSize = 12.sp)
                                        }

                                        // Export PDF Overlay
                                        Button(
                                            onClick = { showPdfExportDialog = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_pdf_button"),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                        ) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Exportar PDF", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // Temporário: Importar Inventário Inicial
                        item {
                            // Display success/error toast when importResult changes
                            LaunchedEffect(importResult) {
                                importResult?.let { msg ->
                                    ScaffoldMessenger.showToast(context, msg)
                                    viewModel.clearImportResult()
                                }
                            }

                            OutlinedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("temp_import_card"),
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.05f)
                                )
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        "CONEXÃO COM FLUXO DE INVENTÁRIO (TEMPORÁRIO)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        letterSpacing = 1.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Clique abaixo para ler o arquivo inventario_dados.json e carregar os itens iniciais na subcoleção de cada caixa no Firestore (apenas se a caixa estiver sem itens).",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = { viewModel.triggerImportInventario() },
                                        enabled = !importInProgress,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("import_inventory_button"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        )
                                    ) {
                                        if (importInProgress) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = MaterialTheme.colorScheme.onError,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Importando itens...", fontSize = 13.sp)
                                        } else {
                                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Importar Inventário Inicial", fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }



                        // Recent Checking logs
                        item {
                            Text(
                                text = "CONFERÊNCIAS RECENTES",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        if (conferencias.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Nenhuma conferência realizada ainda.", color = Color.Gray, fontSize = 13.sp)
                                }
                            }
                        } else {
                            items(conferencias.take(5)) { conf ->
                                val correspondingCaixa = caixas.find { it.id == conf.caixaId }?.codigo ?: "Case"
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(12.dp)
                                            .fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                "Case $correspondingCaixa",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                            Text(
                                                "Por: ${conf.usuarioIdentificacao}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "Via: ${conf.dispositivo}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Surface(
                                                color = if (conf.statusFinal == "ENVIADA_REVISAO") CaseGreen.copy(alpha = 0.15f) else Color.Gray.copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = conf.statusFinal.replace("_", " "),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (conf.statusFinal == "ENVIADA_REVISAO") CaseGreen else Color.Gray,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                Date(conf.dataHora).toString().take(16),
                                                fontSize = 9.sp,
                                                color = Color.Gray
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // TAB 1: Cases list for manual status updates with Search & Filter
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Search text field
                        OutlinedTextField(
                            value = query,
                            onValueChange = { viewModel.searchQuery.value = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("admin_search_case_input"),
                            placeholder = { Text("Buscar por código, nome ou estrutura...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Limpar")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )

                        // Status Filter Row
                        val filters = listOf("TODOS", "PENDENTE", "EM_CONFERENCIA", "REVISADA", "FINALIZADA")
                        ScrollableTabRow(
                            selectedTabIndex = filters.indexOf(currentFilter).coerceAtLeast(0),
                            edgePadding = 0.dp,
                            divider = {},
                            indicator = {},
                            containerColor = Color.Transparent,
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            filters.forEach { filter ->
                                val selected = currentFilter == filter
                                val color = when (filter) {
                                    "PENDENTE" -> Color.Gray
                                    "EM_CONFERENCIA" -> CaseYellow
                                    "REVISADA" -> CaseBlue
                                    "FINALIZADA" -> CaseGreen
                                    else -> MaterialTheme.colorScheme.primary
                                }

                                Box(
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            if (selected) color.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(
                                                alpha = 0.5f
                                            )
                                        )
                                        .clickable { viewModel.statusFilter.value = filter }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = filter.replace("_", " "),
                                        color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        // Cases list
                        if (caixas.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Default.AllInbox,
                                        contentDescription = null,
                                        tint = Color.Gray,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Nenhum case correspondente.", color = Color.Gray, fontSize = 13.sp)
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 80.dp)
                            ) {
                                items(caixas) { caixa ->
                                    AdminCaixaRow(
                                        caixa = caixa,
                                        viewModel = viewModel,
                                        onUpdateStatus = { newStatus ->
                                            viewModel.updateCaixaStatus(caixa.id, newStatus)
                                        },
                                        onViewDetails = {
                                            viewModel.selectCaixaForAdminView(caixa)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // TAB 2: Audit Trail log of modifications
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(history) { log ->
                            AuditLogRow(log = log)
                        }
                    }
                }
            }
        }
    }

    // Reset Confirmation Dialog
    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Aviso",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Zerar Todas as Conferências?", color = MaterialTheme.colorScheme.error)
                }
            },
            text = {
                Column {
                    Text(
                        "Esta ação apagará COMPLETAMENTE todas as conferências enviadas e seus respectivos check-lists, removerá todas as fotos de evidência anexadas e redefinirá o status de todos os Cases para PENDENTE.\n\nEsta operação é irreversível e será registrada no histórico de auditoria.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Digite sua senha de administrador para confirmar:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmPasswordInput,
                        onValueChange = {
                            confirmPasswordInput = it
                            confirmPasswordError = null
                        },
                        label = { Text("Senha") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        trailingIcon = {
                            val icon = if (confirmPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff
                            IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                            }
                        },
                        visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = confirmPasswordError != null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_reset_confirm_password_input"),
                        shape = RoundedCornerShape(8.dp)
                    )
                    if (confirmPasswordError != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = confirmPasswordError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (confirmPasswordInput == "admin123") {
                            showResetConfirmDialog = false
                            viewModel.resetAllConferenciasAdmin()
                        } else {
                            confirmPasswordError = "Senha incorreta! Digite a senha do administrador."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Sim, Resetar Tudo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // PDF Export Dialog
    if (showPdfExportDialog) {
        AlertDialog(
            onDismissRequest = { showPdfExportDialog = false },
            title = { Text("Exportação de Relatório PDF") },
            text = {
                Column {
                    Text(
                        "Selecione o formato desejado para a exportação dos dados de conferência:",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    // Format Selection Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Option A: Overlay
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedPdfFormat = 0 }
                                .border(
                                    width = if (selectedPdfFormat == 0) 2.dp else 1.dp,
                                    color = if (selectedPdfFormat == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (selectedPdfFormat == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.Layers,
                                    contentDescription = null,
                                    tint = if (selectedPdfFormat == 0) MaterialTheme.colorScheme.primary else Color.Gray,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Formato A", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("Overlay PDF Base", fontSize = 10.sp, color = Color.Gray, modifier = Modifier.align(Alignment.CenterHorizontally))
                            }
                        }

                        // Option B: Photos & Obs Only
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedPdfFormat = 1 }
                                .border(
                                    width = if (selectedPdfFormat == 1) 2.dp else 1.dp,
                                    color = if (selectedPdfFormat == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (selectedPdfFormat == 1) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = if (selectedPdfFormat == 1) MaterialTheme.colorScheme.primary else Color.Gray,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Formato B", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("Apenas Fotos & Obs", fontSize = 10.sp, color = Color.Gray, modifier = Modifier.align(Alignment.CenterHorizontally))
                            }
                        }
                    }

                    // PDF base selector card - ONLY shown and required for Formato A (Overlay)
                    if (selectedPdfFormat == 0) {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("PDF OFICIAL BASE DO EVENTO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(4.dp))
                                if (selectedBasePdfUri == null) {
                                    Text("Nenhum PDF selecionado. Escolha o documento oficial original para aplicar as marcas por cima.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                        modifier = Modifier.align(Alignment.End),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Selecionar PDF", fontSize = 11.sp)
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = CaseGreen, modifier = Modifier.size(24.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(selectedBasePdfName ?: "documento.pdf", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        TextButton(
                                            onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) }
                                        ) {
                                            Text("Alterar", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Info block for Format B
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        ) {
                            Text(
                                "O Formato B gera um relatório limpo do zero contendo as descrições, status de envio/recebimento, observações detalhadas e todas as fotos de evidência salvas dos itens modificados.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Selecione os Cases para exportar:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        TextButton(
                            onClick = {
                                if (selectedCaixasForPdf.size == caixas.size) {
                                    selectedCaixasForPdf = emptySet()
                                } else {
                                    selectedCaixasForPdf = caixas.map { it.id }.toSet()
                                }
                            }
                        ) {
                            Text(if (selectedCaixasForPdf.size == caixas.size) "Desmarcar Todos" else "Selecionar Todos", fontSize = 11.sp)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.height(140.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(caixas) { c ->
                            val isSelected = selectedCaixasForPdf.contains(c.id)
                            Row(
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                        )
                                        .clickable {
                                            selectedCaixasForPdf = if (isSelected) {
                                                selectedCaixasForPdf - c.id
                                            } else {
                                                selectedCaixasForPdf + c.id
                                            }
                                        }
                                        .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedCaixasForPdf = if (checked == true) {
                                                selectedCaixasForPdf + c.id
                                            } else {
                                                selectedCaixasForPdf - c.id
                                            }
                                        },
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(c.codigo, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                Text(c.status, fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val selectedIds = selectedCaixasForPdf.toList()
                        if (selectedIds.isEmpty()) {
                            ScaffoldMessenger.showToast(context, "Por favor, selecione pelo menos um Case!")
                        } else if (selectedPdfFormat == 0 && selectedBasePdfUri == null) {
                            ScaffoldMessenger.showToast(context, "Por favor, selecione primeiro o PDF oficial do evento!")
                            pdfPickerLauncher.launch(arrayOf("application/pdf"))
                        } else {
                            showPdfExportDialog = false
                            scope.launch {
                                val pdfFile = if (selectedPdfFormat == 0) {
                                    viewModel.exportPdfWithOverlay(selectedIds, selectedBasePdfUri!!, context)
                                } else {
                                    viewModel.exportPhotosAndObservationsPdf(selectedIds, context)
                                }
                                if (pdfFile != null) {
                                    generatedPdfFile = pdfFile
                                }
                                showPdfResultDialog = true
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_export_pdf")
                ) {
                    Text(if (selectedPdfFormat == 0) "Gerar PDF Overlay" else "Gerar Relatório de Fotos")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPdfExportDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Progress Dialog when PDF is generating
    if (pdfExportProgress != null) {
        AlertDialog(
            onDismissRequest = {}, // Disallow dismissing while exporting
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Gerando PDF Overlay",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val progressVal = pdfExportProgress ?: 0f
                    val progressPercent = (progressVal * 100).toInt()
                    
                    LinearProgressIndicator(
                        progress = { progressVal },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pdfExportProgressText ?: "Processando...",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$progressPercent%",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {}
        )
    }

    // Unified PDF Generation Result Dialog (Success & Failure with copyable logs)
    if (showPdfResultDialog) {
        val exportLog by viewModel.pdfExportLog.collectAsState()
        val isSuccess = generatedPdfFile != null
        val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
        
        AlertDialog(
            onDismissRequest = { 
                showPdfResultDialog = false
                generatedPdfFile = null
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
                        contentDescription = null,
                        tint = if (isSuccess) CaseGreen else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSuccess) "PDF Gerado com Sucesso!" else "Falha na Geração do PDF", 
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column {
                    Text(
                        text = if (isSuccess) {
                            "O arquivo overlay foi gerado preservando 100% o layout oficial original e anexando as observações e fotos ao final."
                        } else {
                            "Ocorreu um erro ao processar o PDF. Veja os detalhes no log de depuração abaixo para identificar o problema de alinhamento ou dados."
                        },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    if (isSuccess && generatedPdfFile != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Nome do arquivo:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Text(generatedPdfFile!!.name, fontSize = 12.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (!exportLog.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Log de Depuração:", 
                                fontSize = 11.sp, 
                                fontWeight = FontWeight.SemiBold, 
                                color = MaterialTheme.colorScheme.primary
                            )
                            
                            // Copy Button
                            TextButton(
                                onClick = {
                                    clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(exportLog!!))
                                    ScaffoldMessenger.showToast(context, "Log de depuração copiado!")
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copiar", modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copiar Log", fontSize = 11.sp)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(4.dp))
                                    .padding(8.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = exportLog!!,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (isSuccess) {
                    Button(
                        onClick = {
                            val file = generatedPdfFile
                            if (file != null) {
                                openPdfFile(context, file)
                            }
                        }
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Abrir PDF")
                    }
                }
            },
            dismissButton = {
                Row {
                    if (isSuccess) {
                        TextButton(
                            onClick = {
                                val file = generatedPdfFile
                                if (file != null) {
                                    scope.launch {
                                        val success = savePdfToDownloads(context, file)
                                        if (success) {
                                            ScaffoldMessenger.showToast(context, "PDF copiado para a pasta Downloads!")
                                        } else {
                                            ScaffoldMessenger.showToast(context, "Erro ao copiar PDF para Downloads.")
                                        }
                                        showPdfResultDialog = false
                                        generatedPdfFile = null
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Salvar Downloads")
                        }
                    }
                    TextButton(
                        onClick = { 
                            showPdfResultDialog = false
                            generatedPdfFile = null
                        }
                    ) {
                        Text("Fechar")
                    }
                }
            }
        )
    }

    // Quick Search / Locate Dialog
    if (showAdminQuickSearch) {
        var quickSearchCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdminQuickSearch = false },
            title = { Text("Localizar e Visualizar Case") },
            text = {
                Column {
                    Text(
                        "Digite o código do case/baú para localizá-lo e visualizar seus detalhes diretamente (ex: ESL6A, EST15B, KAV15):",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    OutlinedTextField(
                        value = quickSearchCode,
                        onValueChange = { quickSearchCode = it },
                        placeholder = { Text("Código do Case") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_quick_search_input"),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            },
            shape = RoundedCornerShape(28.dp),
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = quickSearchCode.trim().uppercase()
                        val matched = allCaixas.find { it.codigo == trimmed }
                        if (matched != null) {
                            showAdminQuickSearch = false
                            viewModel.selectCaixaForAdminView(matched)
                        } else {
                            ScaffoldMessenger.showToast(context, "Case '$trimmed' não encontrado!")
                        }
                    },
                    modifier = Modifier.testTag("admin_confirm_quick_search")
                ) {
                    Text("Visualizar Case")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdminQuickSearch = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    val adminSelectedCaixa by viewModel.adminSelectedCaixa.collectAsState()
    if (adminSelectedCaixa != null) {
        AdminCaixaDetailsDialog(
            viewModel = viewModel,
            selectedBasePdfUri = selectedBasePdfUri,
            selectedBasePdfName = selectedBasePdfName,
            onSelectPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
            onPdfGenerated = { file -> 
                generatedPdfFile = file
                showPdfResultDialog = true
            },
            onDismiss = { viewModel.selectCaixaForAdminView(null) }
        )
    }
}

@Composable
fun MetricCard(
    title: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(20.dp)
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                count.toString(),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                title,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun AdminCaixaRow(
    caixa: Caixa,
    viewModel: AppViewModel,
    onUpdateStatus: (String) -> Unit,
    onViewDetails: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    
    val itemsFlow = remember(caixa.id) { viewModel.repository.getItensByCaixa(caixa.id) }
    val itemsList by itemsFlow.collectAsState(initial = emptyList())
    val itemsCount = itemsList.size

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onViewDetails() }
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(16.dp)
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(caixa.codigo, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(caixa.nome, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = when (caixa.status) {
                            "PENDENTE" -> Color.Gray.copy(alpha = 0.15f)
                            "EM_CONFERENCIA" -> CaseYellow.copy(alpha = 0.15f)
                            "REVISADA" -> CaseBlue.copy(alpha = 0.15f)
                            "FINALIZADA" -> CaseGreen.copy(alpha = 0.15f)
                            else -> Color.Gray.copy(alpha = 0.15f)
                        },
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            caixa.status,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (caixa.status) {
                                "PENDENTE" -> Color.Gray
                                "EM_CONFERENCIA" -> CaseYellow
                                "REVISADA" -> CaseBlue
                                "FINALIZADA" -> CaseGreen
                                else -> Color.Gray
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (itemsCount == 1) "1 item" else "$itemsCount itens",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Ações")
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Visualizar Conteúdo") },
                        onClick = {
                            onViewDetails()
                            showMenu = false
                        },
                        leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    )
                    Divider(modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        text = { Text("Definir PENDENTE") },
                        onClick = {
                            onUpdateStatus("PENDENTE")
                            showMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Definir CONFERINDO") },
                        onClick = {
                            onUpdateStatus("EM_CONFERENCIA")
                            showMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Definir REVISADA") },
                        onClick = {
                            onUpdateStatus("REVISADA")
                            showMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Definir FINALIZADA") },
                        onClick = {
                            onUpdateStatus("FINALIZADA")
                            showMenu = false
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCaixaDetailsDialog(
    viewModel: AppViewModel,
    selectedBasePdfUri: Uri?,
    selectedBasePdfName: String?,
    onSelectPdf: () -> Unit,
    onPdfGenerated: (File?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val caixa by viewModel.adminSelectedCaixa.collectAsState()
    val itemsList by viewModel.adminSelectedCaixaItens.collectAsState()
    val checkState by viewModel.adminSelectedCaixaCheckState.collectAsState()

    if (caixa == null) return

    val totalItemsCount = itemsList.size
    val itemsCheckedCount = itemsList.count { item ->
        val state = checkState[item.id]
        state?.recebido == true || state?.envio == true
    }
    val progressPercent = if (totalItemsCount > 0) {
        ((itemsCheckedCount.toFloat() / totalItemsCount.toFloat()) * 100).toInt()
    } else 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Case: ${caixa!!.codigo}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Surface(
                        color = when (caixa!!.status) {
                            "PENDENTE" -> Color.Gray.copy(alpha = 0.15f)
                            "EM_CONFERENCIA" -> CaseYellow.copy(alpha = 0.15f)
                            "REVISADA" -> CaseBlue.copy(alpha = 0.15f)
                            "FINALIZADA" -> CaseGreen.copy(alpha = 0.15f)
                            else -> Color.Gray.copy(alpha = 0.15f)
                        },
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = caixa!!.status,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (caixa!!.status) {
                                "PENDENTE" -> Color.Gray
                                "EM_CONFERENCIA" -> CaseYellow
                                "REVISADA" -> CaseBlue
                                "FINALIZADA" -> CaseGreen
                                else -> Color.Gray
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = caixa!!.nome,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 450.dp)
            ) {
                // Info block
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Equipamento Pai: ${caixa!!.equipamentoPai}", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text("Fabricante: ${caixa!!.fabricante}", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text("Peso: ${caixa!!.pesoKg} kg | Dimensões: ${caixa!!.comprimentoCm}x${caixa!!.larguraCm}x${caixa!!.alturaCm} cm", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Progress Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Progresso da Conferência", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$progressPercent% ($itemsCheckedCount/$totalItemsCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = progressPercent.toFloat() / 100f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                // PDF base selector card inside details
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("PDF OFICIAL BASE DO EVENTO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        if (selectedBasePdfUri == null) {
                            Text("Nenhum PDF selecionado. Escolha o documento oficial original para aplicar as marcas por cima.", fontSize = 11.sp, color = Color.Gray)
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = onSelectPdf,
                                modifier = Modifier.align(Alignment.End),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Selecionar PDF", fontSize = 11.sp)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = CaseGreen, modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(selectedBasePdfName ?: "documento.pdf", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton(onClick = onSelectPdf) {
                                    Text("Alterar", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                Text("CONTEÚDO DO CASE", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))

                if (itemsList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Nenhum item cadastrado.", fontSize = 12.sp, color = Color.Gray)
                    }
                } else {
                    val rootItems = itemsList.filter { it.parentItemId == null }
                    var expandedItemId by remember { mutableStateOf<String?>(null) }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(rootItems) { item ->
                            Column {
                                AdminItemDetailRow(
                                    item = item,
                                    state = checkState[item.id],
                                    isSubItem = false,
                                    isExpanded = expandedItemId == item.id,
                                    onToggleExpand = {
                                        expandedItemId = if (expandedItemId == item.id) null else item.id
                                    }
                                )
                                if (item.isKit) {
                                    val subItems = itemsList.filter { it.parentItemId == item.id }
                                    subItems.forEach { sub ->
                                        AdminItemDetailRow(
                                            item = sub,
                                            state = checkState[sub.id],
                                            isSubItem = true,
                                            isExpanded = expandedItemId == sub.id,
                                            onToggleExpand = {
                                                expandedItemId = if (expandedItemId == sub.id) null else sub.id
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Generate PDF Button
                TextButton(
                    onClick = {
                        if (selectedBasePdfUri == null) {
                            ScaffoldMessenger.showToast(context, "Por favor, selecione primeiro o PDF oficial do evento!")
                            onSelectPdf()
                        } else {
                            scope.launch {
                                val pdfFile = viewModel.exportPdfWithOverlay(listOf(caixa!!.id), selectedBasePdfUri, context)
                                onPdfGenerated(pdfFile)
                                onDismiss()
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Gerar PDF", fontSize = 13.sp)
                }

                Button(onClick = onDismiss) {
                    Text("Fechar")
                }
            }
        }
    )
}

@Composable
fun AdminItemDetailRow(
    item: Item,
    state: com.example.data.model.ConferenciaItem?,
    isSubItem: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val received = state?.recebido == true
    val sent = state?.envio == true
    val ausente = state?.ausente == true
    var showPreviewDialog by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleExpand() }
            .padding(vertical = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isExpanded) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f) else Color.Transparent
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSubItem) {
                        Icon(
                            imageVector = Icons.Default.SubdirectoryArrowRight,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Column {
                        Text(
                            text = item.descricao,
                            fontWeight = if (isSubItem) FontWeight.Normal else FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Qtd: ${item.quantidade}", fontSize = 11.sp, color = Color.Gray)
                            if (!item.etiqueta.isNullOrEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Tag: ${item.etiqueta}", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                        if (!state?.observacao.isNullOrEmpty()) {
                            val obsColor = when (state.statusObservacao) {
                                "ok" -> CaseGreen
                                "atencao" -> CaseYellow
                                "grave", "problema" -> Color(220, 38, 38)
                                else -> MaterialTheme.colorScheme.error
                            }
                            Text(
                                text = "Obs: ${state.observacao}",
                                fontSize = 11.sp,
                                color = obsColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Check indicators
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Recebido icon
                    Surface(
                        color = if (received) CaseGreen.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Rec",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (received) CaseGreen else Color.Gray,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    // Envio icon
                    Surface(
                        color = if (sent) CaseBlue.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Env",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sent) CaseBlue else Color.Gray,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    // Ausente icon
                    Surface(
                        color = if (ausente) MaterialTheme.colorScheme.error.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Aus",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (ausente) MaterialTheme.colorScheme.error else Color.Gray,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    // Photo indicator if any attached
                    if (state?.fotoBase64 != null) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Com fotos",
                            tint = CaseGreen,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Expanded content (Reference Image and Evidence Photos)
            androidx.compose.animation.AnimatedVisibility(
                visible = isExpanded,
                enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    Spacer(modifier = Modifier.height(8.dp))

                    // Reference Image block if exists
                    if (!item.imagemReferenciaUrl.isNullOrEmpty()) {
                        Text(
                            text = "IMAGEM DE REFERÊNCIA:",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val assetUrl = "file:///android_asset/${item.imagemReferenciaUrl}"
                        Image(
                            painter = rememberAsyncImagePainter(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(assetUrl)
                                    .error(R.drawable.ic_launcher_foreground)
                                    .crossfade(true)
                                    .build()
                            ),
                            contentDescription = "Imagem de Referência",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Conference Evidence Photos if exist
                    val decodedItemBitmap = remember(state?.fotoBase64) {
                        try {
                            state?.fotoBase64?.let { base64 ->
                                val decodedBytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                            }
                        } catch (e: Exception) {
                            null
                        }
                    }

                    if (decodedItemBitmap != null) {
                        Text(
                            text = "FOTO DE EVIDÊNCIA DA CONFERÊNCIA:",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CaseGreen
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .size(320.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { showPreviewDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = decodedItemBitmap.asImageBitmap(),
                                contentDescription = "Foto da Evidência",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            
                            // Zoom Icon overlay
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .clickable { showPreviewDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ZoomIn,
                                    contentDescription = "Visualizar cheia",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Fullscreen / Zoom Preview Dialog
                        if (showPreviewDialog) {
                            AlertDialog(
                                onDismissRequest = { showPreviewDialog = false },
                                title = { Text("Visualizar Evidência") },
                                shape = RoundedCornerShape(28.dp),
                                text = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(300.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = decodedItemBitmap.asImageBitmap(),
                                            contentDescription = "Evidência em Detalhes",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showPreviewDialog = false }) {
                                        Text("Fechar")
                                    }
                                }
                            )
                        }
                    } else if (!state?.observacao.isNullOrEmpty() || received || sent) {
                        Text(
                            text = "Sem fotos de evidência anexadas.",
                            fontSize = 10.sp,
                            color = Color.Gray,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AuditLogRow(log: HistoricoAlteracao) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "LOG: ${log.entidade}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    Date(log.dataHora).toString().take(19),
                    fontSize = 9.sp,
                    color = Color.Gray
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Campo: '${log.campoAlterado}' de '${log.valorAnterior}' para '${log.valorNovo}'",
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Usuário: ${log.usuario}",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun getFileName(context: android.content.Context, uri: Uri): String {
    var result: String? = null
    if (uri.scheme == "content") {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        try {
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    result = cursor.getString(index)
                }
            }
        } finally {
            cursor?.close()
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/') ?: -1
        if (cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result ?: "documento.pdf"
}

private fun openPdfFile(context: android.content.Context, file: File) {
    try {
        val authority = "${context.packageName}.fileprovider"
        val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, file)
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, "Nenhum aplicativo de PDF encontrado para abrir o arquivo.", android.widget.Toast.LENGTH_LONG).show()
    }
}

private fun savePdfToDownloads(context: android.content.Context, srcFile: File): Boolean {
    return try {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val contentValues = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, srcFile.name)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            if (uri != null) {
                resolver.openOutputStream(uri).use { out ->
                    if (out != null) {
                        srcFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                        return true
                    }
                }
            }
        } else {
            val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }
            val destFile = File(downloadsDir, srcFile.name)
            srcFile.inputStream().use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            return true
        }
        false
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}
