package injecsia.pro.data

import injecsia.pro.BuildConfig
import injecsia.pro.core.model.AppMetadata

class AppMetadataRepository {
    fun getAppMetadata(): AppMetadata {
        return AppMetadata(
            appName = APP_DISPLAY_NAME,
            packageName = BuildConfig.APPLICATION_ID,
            versionName = BuildConfig.VERSION_NAME,
            author = AUTHOR_NAME,
        )
    }

    companion object {
        const val APP_DISPLAY_NAME = "INJECSIA PRO"
        const val AUTHOR_NAME = "INFECSIA"
    }
}
