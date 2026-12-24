package com.eren.muzik.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.ui.library.LibraryViewModel

/** İndirme ekranı Aşama 5'te; şimdilik deneme araçları burada durur. */
@Composable
fun DownloadsScreen(viewModel: LibraryViewModel, onOpenEngineTest: () -> Unit) {
    val benchmark by viewModel.benchmark.collectAsStateWithLifecycle()
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.tab_downloads), style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(R.string.downloads_empty))
        OutlinedButton(onClick = onOpenEngineTest) { Text(stringResource(R.string.engine_test_title)) }
        OutlinedButton(onClick = viewModel::runBenchmark, enabled = !benchmark.running) {
            Text(stringResource(if (benchmark.running) R.string.benchmark_running else R.string.benchmark_run))
        }
        benchmark.result?.let { Text(stringResource(R.string.benchmark_result, it.medianMs, it.slowestMs)) }
    }
}
