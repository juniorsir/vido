package io.github.juniorsir.vido.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.juniorsir.vido.data.repository.DownloadRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BootRecoveryReceiver : BroadcastReceiver() {

    @Inject lateinit var repository: DownloadRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    repository.pauseInterruptedTasks()
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
