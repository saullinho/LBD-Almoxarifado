package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCrudScreen(
    viewModel: AppViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val caixas by viewModel.filteredCaixas.collectAsState()

    var isAddingCase by remember { mutableStateOf(true) } // Toggle true = Caixa, false = Item

    // Case Fields
    var caseCodigo by remember { mutableStateOf("") }
    var caseNome by remember { mutableStateOf("") }
    var caseFabricante by remember { mutableStateOf("") }
    var casePeso by remember { mutableStateOf("") }
    var caseComp by remember { mutableStateOf("") }
    var caseLarg by remember { mutableStateOf("") }
    var caseAlt by remember { mutableStateOf("") }
    var caseEquipPai by remember { mutableStateOf("") }

    // Item Fields
    var itemDescricao by remember { mutableStateOf("") }
    var itemFabricante by remember { mutableStateOf("") }
    var itemQuantidade by remember { mutableStateOf("1") }
    var itemEtiqueta by remember { mutableStateOf("") }
    var itemSelectedCaixaId by remember { mutableStateOf("") }
    var itemIsKit by remember { mutableStateOf(false) }
    var itemParentId by remember { mutableStateOf("") } // nullable - for nested sub-items

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cadastro de Baús & Itens", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Toggle form mode
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Button(
                    onClick = { isAddingCase = true },
                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAddingCase) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isAddingCase) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Cadastrar Case", fontSize = 13.sp)
                }

                Button(
                    onClick = { isAddingCase = false },
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!isAddingCase) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (!isAddingCase) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Adicionar Item", fontSize = 13.sp)
                }
            }

            if (isAddingCase) {
                // CASE FORM
                Text("CADASTRAR NOVO CASE (BAÚ)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = caseCodigo,
                    onValueChange = { caseCodigo = it },
                    label = { Text("Código (ex: ESL6A, LED15H)") },
                    modifier = Modifier.fillMaxWidth().testTag("case_code_field"),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = caseNome,
                    onValueChange = { caseNome = it },
                    label = { Text("Nome Descritivo do Case") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = caseEquipPai,
                    onValueChange = { caseEquipPai = it },
                    label = { Text("Referência Equipamento Pai (Kit Principal)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = caseFabricante,
                    onValueChange = { caseFabricante = it },
                    label = { Text("Fabricante") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = casePeso,
                        onValueChange = { casePeso = it },
                        label = { Text("Peso (kg)") },
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = caseComp,
                        onValueChange = { caseComp = it },
                        label = { Text("Comp (cm)") },
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = caseLarg,
                        onValueChange = { caseLarg = it },
                        label = { Text("Largura (cm)") },
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = caseAlt,
                        onValueChange = { caseAlt = it },
                        label = { Text("Altura (cm)") },
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        if (caseCodigo.isBlank() || caseNome.isBlank()) {
                            ScaffoldMessenger.showToast(context, "Código e Nome são obrigatórios!")
                        } else {
                            viewModel.createCaixa(
                                codigo = caseCodigo,
                                nome = caseNome,
                                fabricante = caseFabricante.ifBlank { "Genérico" },
                                peso = casePeso.toDoubleOrNull() ?: 0.0,
                                comp = caseComp.toDoubleOrNull() ?: 0.0,
                                larg = caseLarg.toDoubleOrNull() ?: 0.0,
                                alt = caseAlt.toDoubleOrNull() ?: 0.0,
                                equipPai = caseEquipPai.ifBlank { "Estrutura Principal" }
                            )
                            ScaffoldMessenger.showToast(context, "Case '$caseCodigo' cadastrado com sucesso!")
                            onNavigateBack()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_case_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Salvar Case", fontWeight = FontWeight.Bold)
                }
            } else {
                // ITEM FORM
                Text("ADICIONAR ITEM A UM CASE", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(14.dp))

                // Select target Case dropdown simulation
                Text("Selecione o Case de Destino:", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(6.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    items(caixas) { c ->
                        val isSelected = itemSelectedCaixaId == c.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { itemSelectedCaixaId = c.id },
                            label = { Text(c.codigo) }
                        )
                    }
                }

                OutlinedTextField(
                    value = itemDescricao,
                    onValueChange = { itemDescricao = it },
                    label = { Text("Descrição do Item") },
                    modifier = Modifier.fillMaxWidth().testTag("item_desc_field"),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = itemFabricante,
                    onValueChange = { itemFabricante = it },
                    label = { Text("Fabricante do Item") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = itemQuantidade,
                        onValueChange = { itemQuantidade = it },
                        label = { Text("Quantidade") },
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = itemEtiqueta,
                        onValueChange = { itemEtiqueta = it },
                        label = { Text("Etiqueta (ex: ESL6A, ESL6AA)") },
                        modifier = Modifier.weight(1.5f).padding(start = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Kit settings
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = itemIsKit, onCheckedChange = { itemIsKit = it })
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Este item é um Kit (Aninha sub-itens nível 3)?", fontSize = 13.sp)
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = itemParentId,
                    onValueChange = { itemParentId = it },
                    label = { Text("ID do Item Kit Pai (Se for sub-item nível 3)") },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Deixe vazio se for item nível 2") },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        if (itemSelectedCaixaId.isBlank() || itemDescricao.isBlank() || itemEtiqueta.isBlank()) {
                            ScaffoldMessenger.showToast(context, "Selecione o Case e preencha Descrição e Etiqueta!")
                        } else {
                            viewModel.addItemToCaixa(
                                caixaId = itemSelectedCaixaId,
                                descricao = itemDescricao,
                                fabricante = itemFabricante.ifBlank { "Genérico" },
                                quantidade = itemQuantidade.toIntOrNull() ?: 1,
                                etiqueta = itemEtiqueta,
                                parentItemId = itemParentId.ifBlank { null },
                                isKit = itemIsKit
                            )
                            ScaffoldMessenger.showToast(context, "Item adicionado com sucesso!")
                            onNavigateBack()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_item_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Adicionar Item ao Case", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
