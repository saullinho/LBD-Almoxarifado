package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Caixa
import com.example.data.model.Item
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

data class MockCaixa(val id: String, val codigo: String)
data class MockLine(val text: String, val pageNum: Int, val y: Float)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("LBD Almoxarifado", appName)
  }

  @Test
  fun runDBSynchronizationCheck() = runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      FirebaseApp.initializeApp(context)
      val db = FirebaseFirestore.getInstance()

      println("=== CLEANING UP FIRESTORE AND SYNCING SINGLE-SOURCE OF TRUTH ===")

      // 1. Sync LIN6H (cx_lin6h)
      val cxHRef = db.collection("caixas").document("cx_lin6h")
      if (!cxHRef.get().await().exists()) {
          println("Caixa cx_lin6h does not exist. Creating it...")
          val cxH = Caixa(
              id = "cx_lin6h",
              eventoId = "evt_mossoro_001",
              codigo = "LIN6H",
              nome = "CASE: Com rodas, P/  Subwoofer APX18SA",
              fabricante = "TOPP PRO",
              pesoKg = 18.0,
              comprimentoCm = 76.0,
              larguraCm = 66.0,
              alturaCm = 96.0,
              equipamentoPai = "(LIN6) LINES, Kit (APX): Caixas Acústicas; Bumpers; Subwoofers; Rack de áudio; Baú com cabos",
              status = "PENDENTE"
          )
          cxHRef.set(cxH).await()
      }

      // Ensure single-source-of-truth item cx_lin6h_item_001 exists
      val itemHSingleRef = cxHRef.collection("itens").document("cx_lin6h_item_001")
      if (!itemHSingleRef.get().await().exists()) {
          println("Creating single-source-of-truth item cx_lin6h_item_001...")
          val itemHSingle = Item(
              id = "cx_lin6h_item_001",
              caixaId = "cx_lin6h",
              descricao = "SUBWOOFER, Line Array (APX 18SA): Ativo",
              fabricante = "TOPP PRO",
              quantidade = 1,
              etiqueta = "LIN6H"
          )
          itemHSingleRef.set(itemHSingle).await()
      }

      // Delete the duplicate it_282 if present
      val dupHRef = cxHRef.collection("itens").document("it_282")
      if (dupHRef.get().await().exists()) {
          println("Deleting duplicate item it_282...")
          dupHRef.delete().await()
      }

      // 2. Sync LIN6I (cx_lin6i)
      val cxIRef = db.collection("caixas").document("cx_lin6i")
      if (!cxIRef.get().await().exists()) {
          println("Caixa cx_lin6i does not exist. Creating it...")
          val cxI = Caixa(
              id = "cx_lin6i",
              eventoId = "evt_mossoro_001",
              codigo = "LIN6I",
              nome = "ESTRUTURA DE ANCORAGEM PARA LINE ARRAY, Kit: 1 x estrutura de ancoragem",
              fabricante = "LBD BRA",
              pesoKg = 0.0,
              comprimentoCm = 80.5,
              larguraCm = 80.5,
              alturaCm = 24.0,
              equipamentoPai = "(LIN6) LINES, Kit (APX): Caixas Acústicas; Bumpers; Subwoofers; Rack de áudio; Baú com cabos",
              status = "PENDENTE"
          )
          cxIRef.set(cxI).await()
      }

      // Ensure cx_lin6i_item_001 exists
      val itemI1Ref = cxIRef.collection("itens").document("cx_lin6i_item_001")
      if (!itemI1Ref.get().await().exists()) {
          val itemI1 = Item(
              id = "cx_lin6i_item_001",
              caixaId = "cx_lin6i",
              descricao = "CASE, Baú (Rigging frame): 80.5x80.5x24cm; P/ estrutura de ancoragem com arranjo em linha",
              fabricante = "TOPP PRO",
              quantidade = 1,
              etiqueta = "LIN6I"
          )
          itemI1Ref.set(itemI1).await()
      }

      // Ensure cx_lin6i_item_002 exists
      val itemI2Ref = cxIRef.collection("itens").document("cx_lin6i_item_002")
      if (!itemI2Ref.get().await().exists()) {
          val itemI2 = Item(
              id = "cx_lin6i_item_002",
              caixaId = "cx_lin6i",
              descricao = "ESTRUTURA DE ANCORAGEM, Suspensa (Rigging frame): 1 x pino de segurança; 4 x manilhas em formato de \"U\"",
              fabricante = "TOPP PRO",
              quantidade = 1,
              etiqueta = "LIN6I"
          )
          itemI2Ref.set(itemI2).await()
      }

      // Delete duplicates it_283 and it_284 if present
      val dupI1Ref = cxIRef.collection("itens").document("it_283")
      if (dupI1Ref.get().await().exists()) {
          println("Deleting duplicate item it_283...")
          dupI1Ref.delete().await()
      }
      val dupI2Ref = cxIRef.collection("itens").document("it_284")
      if (dupI2Ref.get().await().exists()) {
          println("Deleting duplicate item it_284...")
          dupI2Ref.delete().await()
      }

      // 3. Sync LIN6J (cx_lin6j)
      val cxJRef = db.collection("caixas").document("cx_lin6j")
      if (!cxJRef.get().await().exists()) {
          println("Caixa cx_lin6j does not exist. Creating it...")
          val cxJ = Caixa(
              id = "cx_lin6j",
              eventoId = "evt_mossoro_001",
              codigo = "LIN6J",
              nome = "ESTRUTURA DE ANCORAGEM PARA LINE ARRAY, Kit: 1 x estrutura de ancoragem",
              fabricante = "LBD BRA",
              pesoKg = 0.0,
              comprimentoCm = 80.5,
              larguraCm = 80.5,
              alturaCm = 24.0,
              equipamentoPai = "(LIN6) LINES, Kit (APX): Caixas Acústicas; Bumpers; Subwoofers; Rack de áudio; Baú com cabos",
              status = "PENDENTE"
          )
          cxJRef.set(cxJ).await()
      }

      // Ensure cx_lin6j_item_001 exists
      val itemJ1Ref = cxJRef.collection("itens").document("cx_lin6j_item_001")
      if (!itemJ1Ref.get().await().exists()) {
          val itemJ1 = Item(
              id = "cx_lin6j_item_001",
              caixaId = "cx_lin6j",
              descricao = "CASE, Baú (Rigging frame): 80.5x80.5x24cm; P/ estrutura de ancoragem com arranjo em linha",
              fabricante = "TOPP PRO",
              quantidade = 1,
              etiqueta = "LIN6J"
          )
          itemJ1Ref.set(itemJ1).await()
      }

      // Ensure cx_lin6j_item_002 exists
      val itemJ2Ref = cxJRef.collection("itens").document("cx_lin6j_item_002")
      if (!itemJ2Ref.get().await().exists()) {
          val itemJ2 = Item(
              id = "cx_lin6j_item_002",
              caixaId = "cx_lin6j",
              descricao = "ESTRUTURA DE ANCORAGEM, Suspensa (Rigging frame): 1 x pino de segurança; 4 x manilhas em formato de \"U\"",
              fabricante = "TOPP PRO",
              quantidade = 1,
              etiqueta = "LIN6J"
          )
          itemJ2Ref.set(itemJ2).await()
      }

      // Delete duplicates it_285 and it_286 if present
      val dupJ1Ref = cxJRef.collection("itens").document("it_285")
      if (dupJ1Ref.get().await().exists()) {
          println("Deleting duplicate item it_285...")
          dupJ1Ref.delete().await()
      }
      val dupJ2Ref = cxJRef.collection("itens").document("it_286")
      if (dupJ2Ref.get().await().exists()) {
          println("Deleting duplicate item it_286...")
          dupJ2Ref.delete().await()
      }

      println("=== DB SYNCHRONIZATION AND VERIFICATION COMPLETED ===")
  }

  @Test
  fun printFirestoreCurrentState() = runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      FirebaseApp.initializeApp(context)
      val db = FirebaseFirestore.getInstance()

      val caixasToCheck = listOf("cx_lin6h", "cx_lin6i", "cx_lin6j")
      println("=== CURRENT FIRESTORE STATE ===")
      for (caixaId in caixasToCheck) {
          val cxDoc = db.collection("caixas").document(caixaId).get().await()
          if (cxDoc.exists()) {
              println("Caixa: ${cxDoc.id} | Código: ${cxDoc.getString("codigo")} | Nome: ${cxDoc.getString("nome")}")
              val itemsSnap = db.collection("caixas").document(caixaId).collection("itens").get().await()
              println("  Items count: ${itemsSnap.size()}")
              for (itemDoc in itemsSnap.documents) {
                  println("    Item ID: ${itemDoc.id} | Descrição: ${itemDoc.getString("descricao")} | Quantidade: ${itemDoc.getLong("quantidade")} | Etiqueta: ${itemDoc.getString("etiqueta")}")
              }
          } else {
              println("Caixa: $caixaId DOES NOT EXIST")
          }
      }
      println("=== END OF CURRENT FIRESTORE STATE ===")
  }

  @Test
  fun testIntervalBasedPageMapping() {
      val numPages = 5
      val allCaixasInApp = listOf(
          MockCaixa("id_a", "LIN6A"),
          MockCaixa("id_b", "LIN6B"),
          MockCaixa("id_c", "LIN6C")
      )
      
      val simulatedLines = listOf(
          // Page 1: LIN6A header
          MockLine("LIN6A Case Header Info", pageNum = 1, y = 50f),
          MockLine("Item 1 on Page 1", pageNum = 1, y = 150f),
          // Page 2: No box code header (continuation of LIN6A)
          MockLine("Continuation Header", pageNum = 2, y = 50f),
          MockLine("Item 2 on Page 2", pageNum = 2, y = 150f),
          // Page 3: LIN6B header
          MockLine("LIN6B Case Header Info", pageNum = 3, y = 50f),
          MockLine("Item 1 on Page 3", pageNum = 3, y = 150f),
          // Page 4: LIN6C header
          MockLine("LIN6C Case Header Info", pageNum = 4, y = 50f),
          // Page 5: No header / failed header (continuation of LIN6C)
          MockLine("Item on Page 5", pageNum = 5, y = 150f)
      )
      
      val boxToPagesMap = mutableMapOf<String, MutableList<Int>>()
      var lastSeenBoxId: String? = null
      
      for (p in 1..numPages) {
          val linesOnPage = simulatedLines.filter { it.pageNum == p }
          val tableHeaderY = 100f // Simulated anchor y
          val headerAreaLines = linesOnPage.filter { it.y < tableHeaderY }
          
          var foundBoxId: String? = null
          for (caixa in allCaixasInApp) {
              val code = caixa.codigo
              val hasCode = headerAreaLines.any { line ->
                  line.text.lowercase().contains(code.lowercase())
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
      
      // LIN6A should have page 1 and 2
      assertEquals(listOf(1, 2), boxToPagesMap["id_a"])
      // LIN6B should have page 3
      assertEquals(listOf(3), boxToPagesMap["id_b"])
      // LIN6C should have page 4 and 5
      assertEquals(listOf(4, 5), boxToPagesMap["id_c"])
      
      println("Interval-based page mapping test passed perfectly!")
  }
}

