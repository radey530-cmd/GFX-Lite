package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class EditorRoute(val packageName: String)

@Serializable
data object PermissionsRoute

@Serializable
data object CapabilityReportRoute

@Serializable
data object AboutRoute

@Serializable
data object ShizukuDiagnosticsRoute
