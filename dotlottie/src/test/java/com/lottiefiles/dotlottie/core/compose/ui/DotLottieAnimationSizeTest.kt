package com.lottiefiles.dotlottie.core.compose.ui

import androidx.compose.ui.geometry.Size
import com.lottiefiles.dotlottie.core.compose.runtime.DotLottieController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DotLottieAnimationSizeTest {

    @Test
    fun rejectsSizesWithAZeroDimension() {
        assertFalse(hasDrawableSize(0u, 0u))
        assertFalse(hasDrawableSize(100u, 0u))
        assertFalse(hasDrawableSize(0u, 100u))
    }

    @Test
    fun acceptsSizesWithBothDimensionsPositive() {
        assertTrue(hasDrawableSize(1u, 1u))
        assertTrue(hasDrawableSize(100u, 200u))
    }

    @Test
    fun controllerDimensionsMapsWidthAndHeightWithoutSwapping() {
        val controller = DotLottieController()
        val (widthFlow, heightFlow) = controllerDimensions(controller)

        assertEquals(0u, widthFlow.value)
        assertEquals(0u, heightFlow.value)

        controller.resize(width = 400u, height = 200u)

        assertEquals(400u, widthFlow.value)
        assertEquals(200u, heightFlow.value)
    }

    @Test
    fun syncControllerSizePreservesWidthAndHeightOrder() {
        val controller = DotLottieController()

        syncControllerSize(controller, Size(width = 400f, height = 200f))
        assertEquals(400u, controller.width.value)
        assertEquals(200u, controller.height.value)

        syncControllerSize(controller, Size(width = 0f, height = 0f))
        assertEquals(0u, controller.width.value)
        assertEquals(0u, controller.height.value)
    }
}
