package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.ui.OpdsErrorAction
import com.jdluu.leafline.opds.ui.opdsErrorAction
import org.junit.Assert.assertEquals
import org.junit.Test

class OpdsErrorActionTest {

    @Test
    fun aRefusedSignInOpensTheCatalogsEditForm() {
        assertEquals(OpdsErrorAction.EDIT_SIGN_IN, opdsErrorAction("HTTP 401", false, true, true))
        assertEquals(OpdsErrorAction.EDIT_SIGN_IN, opdsErrorAction("HTTP 403", false, false, true))
        assertEquals(OpdsErrorAction.EDIT_SIGN_IN, opdsErrorAction("HTTP 401", true, true, true))
    }

    @Test
    fun aFailedSearchLeadsBackToBrowsing() {
        assertEquals(OpdsErrorAction.LEAVE_SEARCH, opdsErrorAction("HTTP 404", true, true, true))
        assertEquals(OpdsErrorAction.LEAVE_SEARCH, opdsErrorAction(null, true, true, true))
    }

    @Test
    fun aMissingRootAddressOffersToEditIt() {
        assertEquals(OpdsErrorAction.EDIT_ADDRESS, opdsErrorAction("HTTP 404", false, true, true))
    }

    @Test
    fun aMissingShelfInsideAWorkingCatalogDoesNot() {
        assertEquals(OpdsErrorAction.ADD_CATALOG, opdsErrorAction("HTTP 404", false, false, true))
    }

    @Test
    fun otherFailuresAndNoSavedCatalogOfferToAddOne() {
        assertEquals(OpdsErrorAction.ADD_CATALOG, opdsErrorAction(null, false, true, true))
        assertEquals(OpdsErrorAction.ADD_CATALOG, opdsErrorAction("HTTP 503", false, true, true))
        assertEquals(OpdsErrorAction.ADD_CATALOG, opdsErrorAction("HTTP 401", false, true, false))
    }
}
