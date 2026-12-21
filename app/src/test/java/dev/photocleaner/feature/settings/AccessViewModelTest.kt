// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.settings

import dev.photocleaner.testing.FakeMediaAccessSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessViewModelTest {

    private var granted = false
    private val settings = FakeMediaAccessSettings()

    private fun viewModel(available: Boolean = true) = AccessViewModel(settings, available) { granted }

    @Test
    fun `the explanation is due when the access is available, not granted and not answered yet`() {
        assertTrue(viewModel().state.value.showPrompt)
    }

    @Test
    fun `answering the explanation, either way, stops it from coming back`() {
        val vm = viewModel()

        vm.promptAnswered()

        assertFalse(vm.state.value.showPrompt)
        assertTrue(settings.promptAnswered)
        assertFalse(viewModel().state.value.showPrompt) // a new screen, a new ViewModel: still answered
    }

    @Test
    fun `no explanation once the access is granted`() {
        granted = true

        val state = viewModel().state.value

        assertTrue(state.granted)
        assertFalse(state.showPrompt)
    }

    @Test
    fun `the grant happens outside the app, so it is read again on refresh`() {
        val vm = viewModel()
        assertFalse(vm.state.value.granted)

        granted = true
        vm.refresh()

        assertTrue(vm.state.value.granted)
        assertFalse(vm.state.value.showPrompt)
    }

    @Test
    fun `on a phone without the access nothing is asked and nothing is granted`() {
        granted = true // whatever the system says, the access does not exist there

        val state = viewModel(available = false).state.value

        assertFalse(state.granted)
        assertFalse(state.available)
        assertFalse(state.showPrompt)
    }

    @Test
    fun `the access can be read at the moment of an action, without waiting for a refresh`() {
        val vm = viewModel()

        granted = true

        assertTrue(vm.grantedNow())
        assertFalse(vm.state.value.granted) // the state is only as fresh as the last refresh
    }
}
