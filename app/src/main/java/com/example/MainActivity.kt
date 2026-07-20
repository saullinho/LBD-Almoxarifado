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
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(text = "Hello $name!", modifier = modifier)
}
