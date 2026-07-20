package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.Caixa
import com.example.data.model.Item
import com.example.ui.theme.CaseGreen
import com.example.ui.theme.CaseYellow
import com.example.ui.theme.CaseBlue
import com.example.ui.viewmodel.AppViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConferenteChecklistScreen(
    viewModel: AppViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val caixa by viewModel.selectedCaixa.collectAsState()
    val itemsList by viewModel.selectedCaixaItens.collectAsState()
    val draftMap by viewModel.draftChecks.collectAsState()
    val checkerNameState by viewModel.checkerName.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()

    var showPhotoPreviewUrl by remember { mutableStateOf<String?>(null) }
    var expandedNotesItemId by remember { mutableStateOf<String?>(null) }

    var currentItemForPhoto by remember { mutableStateOf<String?>(null) }
    var showPhotoSourceDialog by remember { mutableStateOf<String?>(null) } // holds itemId if showing source dialog

    // Novas variáveis de estado para visualização de confirmação da foto antes de salvar
    var photoPendingConfirmation by remember { mutableStateOf<Bitmap?>(null) }
    var itemPendingPhotoConfirmationId by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            val itemId = currentItemForPhoto
            if (itemId != null) {
                photoPendingConfirmation = bitmap
                itemPendingPhotoConfirmationId = itemId
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val itemId = currentItemForPhoto
        if (itemId != null && uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    val bitmap = BitmapFactory.decodeStream(inputStream)
                    if (bitmap != null) {
                        photoPendingConfirmation = bitmap
                        itemPendingPhotoConfirmationId = itemId
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                android.widget.Toast.makeText(context, "Erro ao carregar imagem da galeria: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            try {
                cameraLauncher.launch(null)
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, "Erro ao abrir câmera: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
            }
        } else {
            android.widget.Toast.makeText(context, "Permissão de câmera negada. É necessária permissão para tirar foto.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun launchCamera(itemId: String) {
        currentItemForPhoto = itemId
        val hasPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            try {
                cameraLauncher.launch(null)
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, "Erro ao abrir câmera: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
            }
        } else {
            cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA)
        }
    }

    fun launchGallery(itemId: String) {
        currentItemForPhoto = itemId
        try {
            galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Erro ao abrir galeria: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(caixa) {
        if (caixa == null) {
            onNavigateBack()
        }
    }

    if (caixa == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Checklist: ${caixa!!.codigo}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "Inspeção e Conferência",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    // Online / Offline Toggle next to the test button
                    IconButton(
                        onClick = { viewModel.toggleConnection() },
                        modifier = Modifier.testTag("checklist_connection_toggle")
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Default.CloudQueue else Icons.Default.CloudOff,
                            contentDescription = "Status de Conexão",
                            tint = if (isOnline) CaseGreen else MaterialTheme.colorScheme.error
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Dynamic Progress calculation for the Sleek Case Summary Card
            val totalItemsCount = itemsList.size
            val itemsCheckedCount = itemsList.count { item ->
                val draft = draftMap[item.id]
                draft?.recebido == true || draft?.envio == true || draft?.ausente == true
            }
            val currentProgressPercent = if (totalItemsCount > 0) {
                ((itemsCheckedCount.toFloat() / totalItemsCount.toFloat()) * 100).toInt()
            } else 0

            // Box/Case Information Banner (Sleek Summary Card Style)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                shape = RoundedCornerShape(28.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    // Title/Header (Case name and father reference)
                    Text(
                        text = "CASE: ${caixa!!.codigo}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = caixa!!.nome,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Pai: ${caixa!!.equipamentoPai} • Fab: ${caixa!!.fabricante}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "STATUS DA CONFERÊNCIA",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                            Text(
                                text = "$currentProgressPercent%",
                                fontWeight = FontWeight.Light,
                                fontSize = 36.sp,
                                style = androidx.compose.ui.text.TextStyle(
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "PESO TOTAL",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                            Text(
                                text = "${caixa!!.pesoKg} kg",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                style = androidx.compose.ui.text.TextStyle(
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = currentProgressPercent.toFloat() / 100f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.3f)
                    )
                }
            }

            // Checker Identity Info Form
            OutlinedTextField(
                value = checkerNameState,
                onValueChange = { viewModel.checkerName.value = it },
                label = { Text("Nome do Conferente") },
                placeholder = { Text("Insira seu nome completo") },
                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("checker_name_input"),
                shape = RoundedCornerShape(16.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CONTEÚDO DO BAÚ",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "QTD",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(36.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text(
                    text = "CÓDIGO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(80.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start
                )
                Text(
                    text = "FOTO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(58.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }

            // Checklist List Rows
            val rootItems = itemsList.filter { it.parentItemId == null }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(rootItems, key = { it.id }) { item ->
                    Column {
                        // Parent Item (Level 2)
                        ItemRowCard(
                            item = item,
                            draftMap = draftMap,
                            viewModel = viewModel,
                            isSubItem = false,
                            isNotesExpanded = expandedNotesItemId == item.id,
                            onToggleNotes = {
                                expandedNotesItemId = if (expandedNotesItemId == item.id) null else item.id
                            },
                            onPreviewPhoto = { showPhotoPreviewUrl = it },
                            onAttachPhoto = { showPhotoSourceDialog = it }
                        )

                        // Sub items (Level 3) if any
                        if (item.isKit) {
                            val subItems = itemsList.filter { it.parentItemId == item.id }
                            subItems.forEach { subItem ->
                                key(subItem.id) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    ItemRowCard(
                                        item = subItem,
                                        draftMap = draftMap,
                                        viewModel = viewModel,
                                        isSubItem = true,
                                        isNotesExpanded = expandedNotesItemId == subItem.id,
                                        onToggleNotes = {
                                            expandedNotesItemId = if (expandedNotesItemId == subItem.id) null else subItem.id
                                        },
                                        onPreviewPhoto = { showPhotoPreviewUrl = it },
                                        onAttachPhoto = { showPhotoSourceDialog = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Draft save
                OutlinedButton(
                    onClick = { viewModel.saveCheckingSession(sendToReview = false) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("save_draft_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salvar Rascunho", fontSize = 13.sp)
                }

                // Complete submit
                Button(
                    onClick = {
                        if (checkerNameState.trim().isEmpty()) {
                            ScaffoldMessenger.showToast(context, "Por favor, preencha o Nome do Conferente!")
                        } else {
                            viewModel.saveCheckingSession(sendToReview = true)
                        }
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("submit_review_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CaseGreen)
                ) {
                    Icon(Icons.Default.Send, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Enviar p/ Revisão", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Decodifica a imagem Base64 para exibição na prévia do item existente
    val previewBitmap = remember(showPhotoPreviewUrl) {
        try {
            showPhotoPreviewUrl?.let { base64 ->
                val decodedBytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
                BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
            }
        } catch (e: Exception) {
            null
        }
    }

    // Photo Preview Overlay Dialog
    if (showPhotoPreviewUrl != null) {
        AlertDialog(
            onDismissRequest = { showPhotoPreviewUrl = null },
            title = { Text("Evidência de Conferência") },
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
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Foto da Evidência",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                "Imagem indisponível",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPhotoPreviewUrl = null }) {
                    Text("Fechar")
                }
            }
        )
    }

    // Dialog para Confirmação de Foto recém capturada/selecionada antes de salvar
    if (photoPendingConfirmation != null && itemPendingPhotoConfirmationId != null) {
        val bitmap = photoPendingConfirmation!!
        val itemId = itemPendingPhotoConfirmationId!!
        AlertDialog(
            onDismissRequest = {
                photoPendingConfirmation = null
                itemPendingPhotoConfirmationId = null
            },
            title = { Text("Confirmar Foto de Evidência") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Deseja salvar esta imagem como evidência para este item?",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Prévia da foto",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.processAndSetPhotoForItem(itemId, bitmap)
                        photoPendingConfirmation = null
                        itemPendingPhotoConfirmationId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CaseGreen)
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        bitmap.recycle()
                        photoPendingConfirmation = null
                        itemPendingPhotoConfirmationId = null
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Dialog for selecting camera vs gallery
    if (showPhotoSourceDialog != null) {
        val itemId = showPhotoSourceDialog!!
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = null },
            title = { Text("Anexar Evidência de Foto") },
            text = { Text("Escolha se deseja tirar uma foto usando a câmera do dispositivo ou selecionar uma imagem salva da galeria.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPhotoSourceDialog = null
                        launchCamera(itemId)
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Câmera")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPhotoSourceDialog = null
                        launchGallery(itemId)
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Galeria")
                    }
                }
            }
        )
    }
}

@Composable
fun ItemRowCard(
    item: Item,
    draftMap: Map<String, com.example.data.model.ConferenciaItem>,
    viewModel: AppViewModel,
    isSubItem: Boolean,
    isNotesExpanded: Boolean,
    onToggleNotes: () -> Unit,
    onPreviewPhoto: (String) -> Unit,
    onAttachPhoto: (String) -> Unit
) {
    val itemDraft = draftMap[item.id]
    val isRecebido = itemDraft?.recebido ?: false
    val isEnvio = itemDraft?.envio ?: false
    val isAusente = itemDraft?.ausente ?: false
    val obsText = itemDraft?.observacao ?: ""
    val photosList = itemDraft?.fotos ?: emptyList()

    val cardBackground = if (item.isKit) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)
    } else if (isNotesExpanded) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    val cardOutline = if (isSubItem) {
        Modifier.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
            shape = RoundedCornerShape(4.dp)
        )
    } else {
        Modifier.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(4.dp)
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(cardOutline)
            .padding(if (isSubItem) 2.dp else 0.dp)
            .testTag("item_row_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = cardBackground),
        shape = RoundedCornerShape(4.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column {
            // Header Row: The compact horizontal table row, clickable to expand/collapse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleNotes() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSubItem) {
                    Icon(
                        imageVector = Icons.Default.SubdirectoryArrowRight,
                        contentDescription = "Kit Subitem",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 4.dp)
                    )
                }

                // Left Section: Item Name/Description (bold) and Manufacturer (smaller, light gray)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = item.descricao,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (item.isKit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.fabricante.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.fabricante,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Middle Section 1: Quantity (just the number)
                Text(
                    text = "${item.quantidade}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(36.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                // Middle Section 2: Code / Etiqueta with an optional blinking green/red dot when conferido (recebido/ausente)
                Row(
                    modifier = Modifier.width(80.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    Text(
                        text = item.etiqueta,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        color = if (isAusente) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isRecebido) {
                        Spacer(modifier = Modifier.width(4.dp))
                        BlinkingGreenDot()
                    } else if (isAusente) {
                        Spacer(modifier = Modifier.width(4.dp))
                        BlinkingRedDot()
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))
            }

            // Expanded/Detail Section: Shown only when row is tapped
            AnimatedVisibility(
                visible = isNotesExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp)
                ) {
                    Divider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    // Row with Checklist checkboxes (Recebido and Envio) + Camera action button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Recebido Checkbox
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable {
                                    viewModel.toggleCheckRecebido(item.id, !isRecebido)
                                }
                            ) {
                                Checkbox(
                                    checked = isRecebido,
                                    onCheckedChange = { viewModel.toggleCheckRecebido(item.id, it) },
                                    colors = CheckboxDefaults.colors(checkedColor = CaseGreen),
                                    modifier = Modifier.testTag("check_recebido_${item.id}")
                                )
                                Text(
                                    "Recebido",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isRecebido) CaseGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Envio Checkbox
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable {
                                    viewModel.toggleCheckEnvio(item.id, !isEnvio)
                                }
                            ) {
                                Checkbox(
                                    checked = isEnvio,
                                    onCheckedChange = { viewModel.toggleCheckEnvio(item.id, it) },
                                    colors = CheckboxDefaults.colors(checkedColor = CaseBlue),
                                    modifier = Modifier.testTag("check_envio_${item.id}")
                                )
                                Text(
                                    "Envio",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isEnvio) CaseBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Ausente Checkbox
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable {
                                    viewModel.toggleCheckAusente(item.id, !isAusente)
                                }
                            ) {
                                Checkbox(
                                    checked = isAusente,
                                    onCheckedChange = { viewModel.toggleCheckAusente(item.id, it) },
                                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.testTag("check_ausente_${item.id}")
                                )
                                Text(
                                    "Ausente",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isAusente) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Photo camera button
                        IconButton(
                            onClick = { onAttachPhoto(item.id) },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("attach_photo_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Anexar Foto",
                                tint = if (itemDraft?.fotoBase64 != null) CaseGreen else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    if (!item.imagemReferenciaUrl.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "FOTO DO ITEM (REFERÊNCIA):",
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

                    Spacer(modifier = Modifier.height(8.dp))

                    // Observations note input
                    OutlinedTextField(
                        value = obsText,
                        onValueChange = { viewModel.updateItemObservacao(item.id, it) },
                        placeholder = { Text("Adicionar observação técnica sobre o item...", fontSize = 12.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 90.dp)
                            .testTag("item_note_input_${item.id}"),
                        textStyle = MaterialTheme.typography.bodySmall,
                        shape = RoundedCornerShape(12.dp),
                        singleLine = false,
                        maxLines = 5
                    )

                    if (obsText.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val currentStatus = itemDraft?.statusObservacao ?: "ok"
                        
                        Text(
                            text = "STATUS DA OBSERVAÇÃO:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // "OK" Option
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (currentStatus == "ok") CaseGreen.copy(alpha = 0.15f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (currentStatus == "ok") CaseGreen else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { viewModel.updateItemStatusObservacao(item.id, "ok") }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "OK",
                                    tint = if (currentStatus == "ok") CaseGreen else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "OK",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (currentStatus == "ok") CaseGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // "Atenção" Option
                            Row(
                                modifier = Modifier
                                    .weight(1.1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (currentStatus == "atencao") CaseYellow.copy(alpha = 0.15f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (currentStatus == "atencao") CaseYellow else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { viewModel.updateItemStatusObservacao(item.id, "atencao") }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Atenção",
                                    tint = if (currentStatus == "atencao") CaseYellow else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Atenção",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (currentStatus == "atencao") CaseYellow else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // "Grave" Option
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (currentStatus == "grave" || currentStatus == "problema") Color(220, 38, 38).copy(alpha = 0.15f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (currentStatus == "grave" || currentStatus == "problema") Color(220, 38, 38) else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { viewModel.updateItemStatusObservacao(item.id, "grave") }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Error,
                                    contentDescription = "Grave",
                                    tint = if (currentStatus == "grave" || currentStatus == "problema") Color(220, 38, 38) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Grave",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (currentStatus == "grave" || currentStatus == "problema") Color(220, 38, 38) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val rawPhotos = itemDraft?.fotos ?: emptyList()
                    val photosList = if (rawPhotos.isEmpty() && !itemDraft?.fotoBase64.isNullOrEmpty()) {
                        listOf(itemDraft.fotoBase64)
                    } else {
                        rawPhotos
                    }

                    val decodedBitmaps = remember(photosList) {
                        photosList.mapNotNull { base64 ->
                            try {
                                if (base64.isNullOrEmpty()) return@mapNotNull null
                                val decodedBytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                            } catch (e: Exception) {
                                null
                            }
                        }
                    }

                    // Photos evidence list
                    if (decodedBitmaps.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "FOTOS ANEXADAS (${decodedBitmaps.size}) - Toque para visualizar, use o X vermelho para remover:",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            itemsIndexed(decodedBitmaps) { index, bitmap ->
                                Box(
                                    modifier = Modifier
                                        .size(120.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(8.dp)
                                        )
                                ) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "Miniatura ${index + 1}",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable { photosList.getOrNull(index)?.let { onPreviewPhoto(it) } },
                                        contentScale = ContentScale.Crop
                                    )
                                    
                                    // Remove button on top-right
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.Red.copy(alpha = 0.8f))
                                            .clickable { viewModel.removePhotoFromItem(item.id, index) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remover",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BlinkingGreenDot() {
    val infiniteTransition = rememberInfiniteTransition(label = "BlinkingDot")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "BlinkingAlpha"
    )

    Box(
        modifier = Modifier
            .size(7.dp)
            .graphicsLayer(alpha = alpha)
            .background(color = Color(0xFF2E7D32), shape = CircleShape)
    )
}

@Composable
fun BlinkingRedDot() {
    val infiniteTransition = rememberInfiniteTransition(label = "BlinkingDotRed")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "BlinkingAlphaRed"
    )

    Box(
        modifier = Modifier
            .size(7.dp)
            .graphicsLayer(alpha = alpha)
            .background(color = MaterialTheme.colorScheme.error, shape = CircleShape)
    )
}

// ScaffoldMessenger helper singleton
object ScaffoldMessenger {
    fun showToast(context: android.content.Context, message: String) {
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
    }
}
