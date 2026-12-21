// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.reminder

import dev.photocleaner.testing.FakeReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderViewModelTest {

    private val settings = FakeReminderSettings()
    private val scheduled = mutableListOf<Boolean>()
    private var allowed = true

    private fun viewModel() = ReminderViewModel(settings, schedule = { scheduled += it }, notificationsAllowed = { allowed })

    @Test
    fun `it starts on, with the first-run question due`() {
        val state = viewModel().state.value

        assertTrue(state.enabled)
        assertTrue(state.promptDue)
        assertFalse(state.blocked)
    }

    @Test
    fun `accepting the question turns the reminder on, starts the check and does not ask again`() {
        val vm = viewModel()

        vm.answerPrompt(accept = true)

        assertTrue(settings.enabled)
        assertTrue(settings.promptAnswered)
        assertEquals(listOf(true), scheduled)
        assertFalse(vm.state.value.promptDue)
    }

    @Test
    fun `declining the question turns it off and stops the check`() {
        val vm = viewModel()

        vm.answerPrompt(accept = false)

        assertFalse(settings.enabled)
        assertTrue(settings.promptAnswered)
        assertEquals(listOf(false), scheduled)
        assertFalse(vm.state.value.enabled)
    }

    @Test
    fun `the switch saves the choice and follows it with the schedule`() {
        val vm = viewModel()

        vm.setEnabled(false)
        vm.setEnabled(true)

        assertEquals(listOf(false, true), scheduled)
        assertTrue(settings.enabled)
    }

    @Test
    fun `on but not allowed by Android is blocked, and refreshing sees the permission once granted`() {
        allowed = false
        val vm = viewModel()
        assertTrue(vm.state.value.blocked)

        allowed = true
        vm.refresh()

        assertFalse(vm.state.value.blocked)
    }

    @Test
    fun `off is never blocked`() {
        allowed = false
        val vm = viewModel()

        vm.setEnabled(false)

        assertFalse(vm.state.value.blocked)
    }
}
