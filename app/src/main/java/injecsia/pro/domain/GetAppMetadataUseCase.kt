package injecsia.pro.domain

import injecsia.pro.core.model.AppMetadata
import injecsia.pro.data.AppMetadataRepository

class GetAppMetadataUseCase(
    private val repository: AppMetadataRepository = AppMetadataRepository(),
) {
    operator fun invoke(): AppMetadata = repository.getAppMetadata()
}
