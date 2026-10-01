package de.jeanlucmakiola.clockula.ui.settings

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.selfcheck.SelfCheckId
import de.jeanlucmakiola.clockula.testing.FakeDeviceStateReader
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension

class SelfCheckViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    @Test
    fun `loads results from the device-state reader on construction`() = runTest(main.dispatcher) {
        val reader = FakeDeviceStateReader()
        val viewModel = SelfCheckViewModel(reader)
        backgroundScope.launch { viewModel.state.collect {} }

        val loaded = viewModel.state.value as SelfCheckUiState.Loaded
        assertThat(loaded.results).isNotEmpty()
        assertThat(reader.reads).isEqualTo(1)
    }

    @Test
    fun `refresh re-reads device state`() = runTest(main.dispatcher) {
        val reader = FakeDeviceStateReader()
        val viewModel = SelfCheckViewModel(reader)
        backgroundScope.launch { viewModel.state.collect {} }

        viewModel.refresh()

        assertThat(reader.reads).isEqualTo(2)
    }

    @Test
    fun `a device with something wrong is reflected in the loaded results`() = runTest(main.dispatcher) {
        val reader = FakeDeviceStateReader(
            state = FakeDeviceStateReader().state.copy(notificationsEnabled = false),
        )
        val viewModel = SelfCheckViewModel(reader)
        backgroundScope.launch { viewModel.state.collect {} }

        val loaded = viewModel.state.value as SelfCheckUiState.Loaded
        assertThat(loaded.results.any { it.id == SelfCheckId.NOTIFICATIONS }).isTrue()
    }
}
