package com.myair.manager

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object LoginRoute : NavKey

@Serializable
data object MainShellRoute : NavKey

@Serializable
data object WifiManagementRoute : NavKey
