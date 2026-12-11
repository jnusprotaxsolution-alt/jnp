package com.jnuspro.kasir.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.data.repo.AppSettings
import com.jnuspro.kasir.license.LicenseState
import com.jnuspro.kasir.print.PairedPrinter
import com.jnuspro.kasir.ui.theme.Muted
import com.jnuspro.kasir.util.Branding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Membuat byte struk sesuai pengaturan (lebar kertas, logo). */
typealias PrintJob = suspend (AppContainer, AppSettings) -> ByteArray

class PrintController internal constructor(
    private val c: AppContainer,
    private val scope: CoroutineScope,
    private val askPermission: () -> Unit,
    internal val pending: MutableState<PrintJob?>,
    internal val choosing: MutableState<Boolean>,
    val status: MutableState<String?>,
) {
    /** Cetak; bila izin belum ada atau printer belum dipilih, pengguna dipandu dulu lalu cetak dilanjutkan. */
    fun print(job: PrintJob) {
        pending.value = job
        when {
            !c.printer.bluetoothAvailable() -> { status.value = "HP ini tidak punya Bluetooth."; pending.value = null }
            !c.printer.hasPermission() -> askPermission()
            else -> proceed()
        }
    }

    internal fun proceed() = scope.launch {
        val s = c.settings.current()
        if (!c.printer.bluetoothOn()) { status.value = "Bluetooth HP masih mati. Nyalakan Bluetooth lalu coba lagi."; return@launch }
        if (s.printerAddress.isBlank()) { choosing.value = true; return@launch }
        val job = pending.value ?: return@launch
        pending.value = null
        status.value = "Mencetak ke ${s.printerName.ifBlank { "printer" }}…"
        val err = c.printer.send(s.printerAddress, job(c, s))
        status.value = err ?: "Struk terkirim ke printer."
    }

    internal fun choose(p: PairedPrinter) = scope.launch {
        c.settings.save(c.settings.current().copy(printerAddress = p.address, printerName = p.name))
        choosing.value = false
        proceed()
    }

    fun paired() = c.printer.paired()
}

@Composable
fun rememberPrintController(): PrintController {
    val c = container()
    val scope = rememberCoroutineScope()
    val pending = remember { mutableStateOf<PrintJob?>(null) }
    val choosing = remember { mutableStateOf(false) }
    val status = remember { mutableStateOf<String?>(null) }
    var ctrl: PrintController? = null
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) ctrl?.proceed() else { status.value = "Izin \"Perangkat sekitar\" (Bluetooth) diperlukan untuk mencetak."; pending.value = null }
    }
    ctrl = remember { PrintController(c, scope, { c.printer.permission?.let { launcher.launch(it) } }, pending, choosing, status) }
    val controller = ctrl
    if (choosing.value) PrinterPickerDialog(controller.paired(), onDismiss = { choosing.value = false; pending.value = null }) { controller.choose(it) }
    return controller
}

@Composable
fun PrinterPickerDialog(list: List<PairedPrinter>, onDismiss: () -> Unit, onPick: (PairedPrinter) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih printer Bluetooth") },
        text = {
            Column {
                if (list.isEmpty()) Text("Belum ada perangkat Bluetooth yang dipasangkan. Nyalakan printer, buka Pengaturan Bluetooth HP, " +
                    "lalu pasangkan (pair) printer — PIN biasanya 0000 atau 1234. Setelah itu kembali ke sini.", color = Muted)
                list.forEach { p ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 10.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleSmall)
                        Text(p.address, style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}

/** Logo toko untuk struk (null bila tidak ada). */
fun AppContainer.receiptLogo() = branding.load(Branding.Kind.LOGO, 400)

fun AppContainer.licensedName(): String? = (license.state.value as? LicenseState.Active)?.payload?.businessName
