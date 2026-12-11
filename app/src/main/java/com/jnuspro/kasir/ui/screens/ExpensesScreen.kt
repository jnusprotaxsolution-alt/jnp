package com.jnuspro.kasir.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.CashAccountEntity
import com.jnuspro.kasir.data.repo.FinanceRepository
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.DropdownField
import com.jnuspro.kasir.ui.components.KeyValue
import com.jnuspro.kasir.ui.components.PrimaryButton
import com.jnuspro.kasir.ui.components.SectionCard
import com.jnuspro.kasir.ui.components.TextInput
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.util.DateRange
import com.jnuspro.kasir.util.formatDateTime
import com.jnuspro.kasir.util.parseNumber
import com.jnuspro.kasir.util.rupiah
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExpensesViewModel(private val c: AppContainer) : ViewModel() {
    val accounts = c.finance.accounts.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val balances = c.finance.balances.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val expenses = DateRange.thisMonth().let { c.finance.expenses(it.first, it.second) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun add(accountId: Long, cat: String, amount: Long, note: String) = viewModelScope.launch { c.finance.addExpense(accountId, cat, amount, note) }
}

@Composable
fun ExpensesScreen() {
    val vm = appViewModel { ExpensesViewModel(it) }
    val accounts by vm.accounts.collectAsState()
    val balances by vm.balances.collectAsState()
    val expenses by vm.expenses.collectAsState()
    var account by remember { mutableStateOf<CashAccountEntity?>(null) }
    var cat by remember { mutableStateOf(FinanceRepository.EXPENSE_CATEGORIES.first()) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val acc = account ?: accounts.firstOrNull()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard("Saldo kas & bank") {
            accounts.forEach { a -> KeyValue(a.name, rupiah(a.openingBalance + (balances.firstOrNull { it.accountId == a.id }?.amount ?: 0))) }
            Text("Saldo bertambah otomatis dari penjualan dan berkurang dari pembelian bahan & pengeluaran.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        SectionCard("Catat pengeluaran operasional") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownField("Kategori", FinanceRepository.EXPENSE_CATEGORIES, cat, { it }, { cat = it })
                TextInput(amount, { amount = it }, "Jumlah", number = true, prefix = "Rp")
                DropdownField("Dibayar dari", accounts, acc, { it.name }, { account = it })
                TextInput(note, { note = it }, "Keterangan (opsional)")
                PrimaryButton("Simpan pengeluaran", enabled = (parseNumber(amount) ?: 0.0) > 0 && acc != null, onClick = {
                    vm.add(acc!!.id, cat, parseNumber(amount)!!.toLong(), note.trim()); amount = ""; note = ""
                })
            }
        }
        SectionCard("Pengeluaran bulan ini · ${rupiah(expenses.sumOf { it.amount })}") {
            if (expenses.isEmpty()) Text("Belum ada.", color = Muted)
            expenses.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(e.category.removePrefix("BIAYA:") + if (e.note.isNotBlank()) " · ${e.note}" else "")
                        Text(formatDateTime(e.createdAt), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(rupiah(e.amount), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
