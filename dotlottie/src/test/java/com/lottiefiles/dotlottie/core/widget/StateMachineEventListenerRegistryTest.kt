package com.lottiefiles.dotlottie.core.widget

import com.lottiefiles.dotlottie.core.util.StateMachineEventListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StateMachineEventListenerRegistryTest {

    @Test
    fun retainsListenersRegisteredBeforeDrawableExists() {
        val registry = StateMachineEventListenerRegistry()
        val listener = object : StateMachineEventListener {}

        // Registered before any drawable exists (onAttach is null / drawable not yet created)
        registry.add(listener)

        val snapshot = registry.snapshot()
        assertEquals(listOf(listener), snapshot)
    }

    @Test
    fun forwardsImmediatelyWhenDrawableExistsAndAvoidsDuplicates() {
        val registry = StateMachineEventListenerRegistry()
        val listener = object : StateMachineEventListener {}
        val attached = mutableListOf<StateMachineEventListener>()

        registry.add(listener) { attached.add(it) }
        registry.add(listener) { attached.add(it) }

        assertEquals(listOf(listener), attached)
        assertEquals(listOf(listener), registry.snapshot())
    }

    @Test
    fun removesListenerBeforeAndAfterDrawableExists() {
        val registry = StateMachineEventListenerRegistry()
        val listener = object : StateMachineEventListener {}
        val detached = mutableListOf<StateMachineEventListener>()

        registry.add(listener)
        registry.remove(listener) { detached.add(it) }

        assertEquals(listOf(listener), detached)
        assertTrue(registry.snapshot().isEmpty())
    }
}
