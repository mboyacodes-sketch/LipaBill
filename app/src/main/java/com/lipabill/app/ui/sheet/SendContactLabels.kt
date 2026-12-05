package com.lipabill.app.ui.sheet

import com.lipabill.app.data.repository.SendContact

fun SendContact.sheetName(): String = name ?: normalizedPhone
