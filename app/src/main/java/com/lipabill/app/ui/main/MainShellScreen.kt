package com.lipabill.app.ui.main

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lipabill.app.data.sms.ReceiptOpenRequest
import com.lipabill.app.ui.list.TransactionListScreen
import com.lipabill.app.viewmodel.TransactionListViewModel

@Composable
fun MainShellScreen(
    listVm: TransactionListViewModel,
    openReceipt: ReceiptOpenRequest? = null,
    onReceiptOpened: () -> Unit = {},
    onRepeatTransaction: (Long) -> Unit = {},
    onOpenSend: () -> Unit = {},
    onOpenPay: () -> Unit = {},
    onOpenScanPay: () -> Unit = {},
    onOpenMetrics: () -> Unit = {},
    onOpenTickets: () -> Unit = {},
    onOpenTicket: (Long) -> Unit = {},
    onRequestSms: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenHabits: () -> Unit = {},
    onOpenCheckIn: () -> Unit = {},
    bankVm: com.lipabill.app.viewmodel.BankViewModel? = null,
    onLinkBank: () -> Unit = {},
    onBankSend: () -> Unit = {}
) {
    TransactionListScreen(
        viewModel = listVm,
        openReceipt = openReceipt,
        onReceiptOpened = onReceiptOpened,
        onRepeatTransaction = onRepeatTransaction,
        modifier = Modifier.fillMaxSize(),
        onSend = onOpenSend,
        onReceive = onOpenPay,
        onScanPay = onOpenScanPay,
        onExchange = onOpenMetrics,
        onTickets = onOpenTickets,
        onOpenTicket = onOpenTicket,
        onRequestSms = onRequestSms,
        onRescan = { listVm.rescanInbox() },
        onOpenSettings = onOpenSettings,
        onOpenProfile = onOpenProfile,
        onOpenHabits = onOpenHabits,
        onOpenCheckIn = onOpenCheckIn,
        bankViewModel = bankVm,
        onLinkBank = onLinkBank,
        onBankSend = onBankSend
    )
}
