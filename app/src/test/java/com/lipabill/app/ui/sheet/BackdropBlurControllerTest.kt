package com.lipabill.app.ui.sheet

import org.junit.Assert.assertEquals
import org.junit.Test

class BackdropBlurControllerTest {

    @Test
    fun same_sheet_twice_counts_once() {
        val blur = BackdropBlurController()
        val sheet = Any()
        blur.acquire(sheet)
        blur.acquire(sheet)
        assertEquals(1, blur.requests)
        blur.release(sheet)
        assertEquals(0, blur.requests)
    }

    @Test
    fun releasing_an_unknown_sheet_never_goes_negative() {
        val blur = BackdropBlurController()
        blur.release(Any())
        assertEquals(0, blur.requests)
    }

    @Test
    fun prune_drops_sheets_that_are_no_longer_showing() {
        val blur = BackdropBlurController()
        var showing = true
        val dialog = Any()
        val composeSheet = Any()
        blur.acquire(dialog) { showing }
        blur.acquire(composeSheet)
        assertEquals(2, blur.requests)

        showing = false
        blur.prune()
        assertEquals(1, blur.requests)

        blur.release(composeSheet)
        assertEquals(0, blur.requests)
    }
}
