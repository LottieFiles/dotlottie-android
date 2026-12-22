package com.lottiefiles.dotlottie.core.compose.ui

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
}
