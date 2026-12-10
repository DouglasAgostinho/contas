package br.com.ares.contas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test fun createsExpenseAndRecordsPartialPayment() {
        val expenseName = "Teste pagamento ${System.currentTimeMillis()}"
        val startedOnBills = composeRule.onAllNodesWithText("Nova despesa avulsa").fetchSemanticsNodes().isNotEmpty()
        if (startedOnBills) composeRule.onNodeWithText("Nova despesa avulsa").performClick()
        else composeRule.onNodeWithText("Nova despesa", substring = true).performClick()
        composeRule.onNodeWithText("Nova despesa avulsa").assertIsDisplayed()
        composeRule.onNodeWithText("Descrição").performTextInput(expenseName)
        composeRule.onNodeWithText("Valor (R$)").performTextInput("50,00")
        composeRule.onNodeWithText("Categoria").performClick()
        composeRule.onNodeWithText("Moradia").performClick()
        composeRule.onNodeWithText("Salvar").performClick()
        composeRule.waitForIdle()
        if (!startedOnBills) composeRule.onAllNodesWithText("Contas").get(0).performClick()
        composeRule.onNodeWithText("Informe a descrição.").assertDoesNotExist()
        composeRule.onNodeWithText("Informe um valor maior que zero.").assertDoesNotExist()
        composeRule.onNodeWithText("Selecione uma categoria ativa.").assertDoesNotExist()
        composeRule.onNodeWithText(expenseName).performClick()
        composeRule.onNodeWithText("Saldo restante: R$ 50,00").assertIsDisplayed()
        composeRule.onNodeWithText("Registrar").performClick()
        composeRule.onNodeWithText("Valor (R$)").performTextInput("20,00")
        composeRule.onNodeWithText("Salvar").performClick()
        composeRule.onNodeWithText("Informe um pagamento maior que zero.").assertDoesNotExist()
        composeRule.onNodeWithText("Informe uma data válida para o pagamento.").assertDoesNotExist()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Parcialmente paga", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Parcialmente paga", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Saldo restante: R$ 30,00").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Voltar").performClick()
        composeRule.onNodeWithText(expenseName).performTouchInput { swipeLeft() }
        composeRule.onNodeWithContentDescription("Marcar $expenseName como paga").performClick()
        composeRule.onNodeWithText("Confirmar pagamento").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Paga", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Categorias").performClick()
        composeRule.onNodeWithText("Energia elétrica").assertIsDisplayed()
        composeRule.onNodeWithText("Adicionar categoria").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Voltar").performClick()
        composeRule.onNodeWithText("Calendário").performClick()
        composeRule.onNodeWithText("Calendário mensal").assertIsDisplayed()
        composeRule.onNodeWithText("Relatórios").performClick()
        composeRule.onNodeWithText("Despesas previstas").assertIsDisplayed()
        composeRule.onNodeWithText("Histórico de pagamentos").assertIsDisplayed()
        composeRule.onNodeWithText("Início").performClick()
        composeRule.onNodeWithContentDescription("Configurações").performClick()
        composeRule.onNodeWithText("Exportar backup JSON").assertIsDisplayed()
        composeRule.onNodeWithText("Restaurar backup JSON").assertIsDisplayed()
        composeRule.onNodeWithText("Exportar relatório CSV").assertIsDisplayed()
        composeRule.onNodeWithText("Abrir ao iniciar").performClick()
        composeRule.onNodeWithText("Relatórios").performClick()
        composeRule.onNodeWithText("Tela inicial definida: Relatórios.").assertIsDisplayed()
        composeRule.onNodeWithText("Abrir ao iniciar").performClick()
        composeRule.onNodeWithText("Contas").performClick()
        composeRule.onNodeWithText("Tela inicial definida: Contas.").assertIsDisplayed()
    }

    @Test fun editingOneOffExpenseCanEnableInstallments() {
        val expenseName = "Teste parcelas ${System.currentTimeMillis()}"
        composeRule.onNodeWithText("Nova despesa", substring = true).performClick()
        composeRule.onNodeWithText("Descrição").performTextInput(expenseName)
        composeRule.onNodeWithText("Valor (R$)").performTextInput("120,00")
        composeRule.onNodeWithText("Categoria").performClick()
        composeRule.onNodeWithText("Moradia").performClick()
        composeRule.onNodeWithText("Salvar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(expenseName).performClick()
        composeRule.onNodeWithText("Editar conta").performClick()
        composeRule.onNodeWithContentDescription("Repetir esta conta").performClick()
        composeRule.onNodeWithText("Dividir em parcelas").performClick()
        composeRule.onNodeWithText("Valor total a dividir (R$)").assertIsDisplayed()
        composeRule.onNodeWithText("Quantidade de parcelas").assertIsDisplayed()
    }
}
