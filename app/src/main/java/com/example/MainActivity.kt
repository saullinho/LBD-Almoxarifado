package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminCrudScreen
import com.example.ui.screens.AdminLoginScreen
import com.example.ui.screens.ConferenteChecklistScreen
import com.example.ui.screens.ConferenteDashboardScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        enableEdgeToEdge()
        
        // Auto-copy demo PDF files to the emulated phone's Downloads folder
        copyPdfAssetsToDownloads(applicationContext)

        setContent {
            MyApplicationTheme {
                val navController = rememberNavController()
                val appViewModel: AppViewModel = viewModel()

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = "conferente_dashboard",
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable("conferente_dashboard") {
                            ConferenteDashboardScreen(
                                viewModel = appViewModel,
                                onNavigateToChecklist = { navController.navigate("conferente_checklist") },
                                onNavigateToAdminLogin = { navController.navigate("admin_login") }
                            )
                        }
                        composable("conferente_checklist") {
                            ConferenteChecklistScreen(
                                viewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable("admin_login") {
                            AdminLoginScreen(
                                viewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToDashboard = {
                                    navController.navigate("admin_dashboard") {
                                        popUpTo("conferente_dashboard")
                                    }
                                }
                            )
                        }
                        composable("admin_dashboard") {
                            AdminDashboardScreen(
                                viewModel = appViewModel,
                                onNavigateBack = {
                                    navController.navigate("conferente_dashboard") {
                                        popUpTo("conferente_dashboard") { inclusive = true }
                                    }
                                },
                                onNavigateToCrud = { navController.navigate("admin_crud") }
                            )
                        }
                        composable("admin_crud") {
                            AdminCrudScreen(
                                viewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun copyPdfAssetsToDownloads(context: android.content.Context) {
        Thread {
            val assetsToCopy = listOf(
                "Relatorio_Conferencia_Unificado.pdf",
                "Relatorio_Grid_Fotos_Organizado.pdf"
            )
            var copiedAny = false
            for (assetName in assetsToCopy) {
                try {
                    context.assets.open(assetName).use { inputStream ->
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            val projection = arrayOf(android.provider.MediaStore.MediaColumns._ID)
                            val selection = "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${android.provider.MediaStore.MediaColumns.RELATIVE_PATH} = ?"
                            val selectionArgs = arrayOf(assetName, "${android.os.Environment.DIRECTORY_DOWNLOADS}/")
                            val cursor = context.contentResolver.query(
                                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                projection,
                                selection,
                                selectionArgs,
                                null
                            )
                            val exists = cursor?.use { it.count > 0 } ?: false
                            if (exists) {
                                return@use
                            }

                            val contentValues = android.content.ContentValues().apply {
                                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, assetName)
                                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                            }
                            val resolver = context.contentResolver
                            val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                            if (uri != null) {
                                resolver.openOutputStream(uri).use { out ->
                                    if (out != null) {
                                        inputStream.copyTo(out)
                                        copiedAny = true
                                    }
                                }
                            }
                        } else {
                            val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                            if (!downloadsDir.exists()) {
                                downloadsDir.mkdirs()
                            }
                            val destFile = java.io.File(downloadsDir, assetName)
                            if (!destFile.exists()) {
                                destFile.outputStream().use { output ->
                                    inputStream.copyTo(output)
                                }
                                copiedAny = true
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            if (copiedAny) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    android.widget.Toast.makeText(
                        context,
                        "PDFs de teste copiados para a pasta Downloads!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(text = "Hello $name!", modifier = modifier)
}
