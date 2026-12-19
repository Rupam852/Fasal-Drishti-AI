package com.fasaldrishti.app.ui.navigation

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Onboarding : Screen("onboarding")
    object Login : Screen("login")
    object Home : Screen("home")
    object Scan : Screen("scan")
    object Analyzing : Screen("analyzing/{imagePath}") {
        fun createRoute(imagePath: String) = "analyzing/${java.net.URLEncoder.encode(imagePath, "UTF-8").replace("+", "%20")}"
    }
    object Result : Screen("result/{scanId}") {
        fun createRoute(scanId: String) = "result/$scanId"
    }
    object History : Screen("history")
    object Chat : Screen("chat?context={context}") {
        fun createRoute(context: String? = null) = if (context != null) "chat?context=${java.net.URLEncoder.encode(context, "UTF-8").replace("+", "%20")}" else "chat"
    }
    object Profile : Screen("profile")
    object ManageChatHistory : Screen("manage_chat_history")
    object Settings : Screen("settings")
    object About : Screen("about")
    object Workflows : Screen("workflows")
    object Updater : Screen("updater")
    object CropLibrary : Screen("crop_library")
    object MandiBhav : Screen("mandi_bhav")
    object FertilizerCalculator : Screen("fertilizer_calculator")
    object GovtSchemes : Screen("govt_schemes")
    object SoilHealth : Screen("soil_health")
    object MedicineScanner : Screen("medicine_scanner")
    object AiConfig : Screen("ai_config")
    object ScanSettings : Screen("scan_settings")
    object CloudBackupSettings : Screen("cloud_backup_settings")
    object LanguageSettings : Screen("language_settings")
    object OfflineModelInfo : Screen("offline_model_info")
    object Reminders : Screen("reminders")
}
