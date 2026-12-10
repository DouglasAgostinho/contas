package br.com.ares.contas

import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun foundationDefaultsToZeroAccounts() {
        assertEquals(0, MainUiState().expenseCount)
    }
}
