package com.jnuspro.kasir.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.db.CashAccountEntity
import com.jnuspro.kasir.data.db.CashAccountType
import com.jnuspro.kasir.data.repo.FinanceRepository
import com.jnuspro.kasir.ui.appViewModel
import com.jnuspro.kasir.ui.components.DropdownField
import com.jnuspro.kasir.ui.components.FormDialog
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
    val categories = c.finance.categories.stateIn(viewModelScope, SharingStarted.Eagerly, FinanceRepository.EXPENSE_CATEGORIES)
    fun addCategory(n: String) = viewModelScope.launch { c.finance.addCategory(n) }
    fun removeCategory(n: String) = viewModelScope.launch { c.finance.removeCategory(n) }
    fun addAccount(n: String, t: CashAccountType, opening: Long) = viewModelScope.launch { c.finance.addAccount(n, t, opening) }
    fun add(accountId: Long, cat: String, amount: Long, note: String) = viewModelScope.launch { c.finance.addExpense(accountId, cat, amount, note) }
}

@Composable
fun ExpensesScreen() {
    val vm = appViewModel { ExpensesViewModel(it) }
    val accounts by vm.accounts.collectAsState()
    val balances by vm.balances.collectAsState()
    val expenses by vm.expenses.collectAsState()
    var account by remember { mutableStateOf<CashAccountEntity?>(null) }
    val categories by vm.categories.collectAsState()
    var catSel by remember { mutableStateOf<String?>(null) }
    val cat = catSel?.takeIf { it in categories } ?: categories.first()
    var manageCats by remember { mutableStateOf(false) }
    var addingAccount by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val acc = account ?: accounts.firstOrNull()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard("Saldo kas & bank") {
            accounts.forEach { a -> KeyValue(a.name, rupiah(a.openingBalance + (balances.firstOrNull { it.accountId == a.id }?.amount ?: 0))) }
            Text("Saldo bertambah otomatis dari penjualan dan berkurang dari pembelian bahan & pengeluaran.", color = Muted, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { addingAccount = true }) { Icon(Icons.Default.Add, null); Text(" Tambah akun kas / bank / e-wallet") }
        }
        SectionCard("Catat pengeluaran operasional") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DropdownField("Kategori", categories, cat, { it }, { catSel = it }, Modifier.weight(1f))
                    TextButton(onClick = { manageCats = true }) { Text("Atur kategori") }
                }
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

    if (manageCats) {
        var newCat by remember { mutableStateOf("") }
        FormDialog("Kategori pengeluaran", onDismiss = { manageCats = false }, onSave = null) {
            Text("Tambahkan akun biaya sendiri, mis. \"Internet\", \"Ongkir\", \"Kemasan\".", color = Muted, style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextInput(newCat, { newCat = it }, "Nama kategori baru", modifier = Modifier.weight(1f))
                TextButton(enabled = newCat.isNotBlank(), onClick = { vm.addCategory(newCat); catSel = newCat.trim(); newCat = "" }) { Text("Tambah") }
            }
            categories.forEach { k ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(k, Modifier.weight(1f))
                    if (categories.size > 1) IconButton(onClick = { vm.removeCategory(k) }) { Icon(Icons.Default.Close, "Hapus $k", tint = Muted) }
                }
            }
            Text("Menghapus kategori tidak mengubah catatan lama.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (addingAccount) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(CashAccountType.BANK) }
        var opening by remember { mutableStateOf("") }
        FormDialog("Tambah akun", onDismiss = { addingAccount = false }, onSave = if (name.isBlank()) null else ({
            vm.addAccount(name, type, parseNumber(opening)?.toLong() ?: 0L); addingAccount = false
        })) {
            TextInput(name, { name = it }, "Nama akun (mis. Bank BRI, DANA)")
            DropdownField("Jenis", CashAccountType.entries.toList(), type, { accountTypeLabel(it) }, { type = it })
            TextInput(opening, { opening = it }, "Saldo awal", number = true, prefix = "Rp")
        }
    }
}

fun accountTypeLabel(t: CashAccountType) = when (t) {
    CashAccountType.LACI -> "Kas laci / tunai"; CashAccountType.BANK -> "Rekening bank"
    CashAccountType.QRIS -> "QRIS"; CashAccountType.EWALLET -> "E-wallet"
}
