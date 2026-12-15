package com.lipabill.app.ui.locale

import com.lipabill.app.data.model.AppRegion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageTest {
    @Test
    fun languageChoiceStaysSeparateFromThePhone() {
        val ethiopia = AppRegion.ETHIOPIA
        assertTrue(AppLanguage.usesAmharic(AppLanguage.AMHARIC, "en", ethiopia))
        assertFalse(AppLanguage.usesAmharic(AppLanguage.ENGLISH, "am", ethiopia))
        assertTrue(AppLanguage.usesAmharic(AppLanguage.SYSTEM, "am", ethiopia))
        assertFalse(AppLanguage.usesAmharic(AppLanguage.SYSTEM, "en", ethiopia))
        assertFalse(AppLanguage.usesAmharic(AppLanguage.SYSTEM, "sw", ethiopia))
    }

    @Test
    fun amharicAppliesOnlyInEthiopia() {
        assertFalse(AppLanguage.usesAmharic(AppLanguage.AMHARIC, "en", AppRegion.KENYA))
        assertFalse(AppLanguage.usesAmharic(AppLanguage.SYSTEM, "am", AppRegion.KENYA))
        assertFalse(AppLanguage.usesAmharic(AppLanguage.AMHARIC, "am", AppRegion.UGANDA))
    }
}
