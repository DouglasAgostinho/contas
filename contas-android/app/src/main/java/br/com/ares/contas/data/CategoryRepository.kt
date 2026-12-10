package br.com.ares.contas.data

import br.com.ares.contas.data.local.CategoryEntity
import br.com.ares.contas.data.local.ContasDao
import br.com.ares.contas.domain.validateCategoryName
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

interface CategoryRepository {
    fun observeCategories(): Flow<List<CategoryEntity>>
    suspend fun ensureDefaults()
    suspend fun saveCategory(id: String?, name: String)
    suspend fun setArchived(id: String, archived: Boolean)
}

class DuplicateCategoryNameException : IllegalArgumentException("Já existe uma categoria com esse nome.")

@Singleton
class RoomCategoryRepository @Inject constructor(
    private val dao: ContasDao,
) : CategoryRepository {
    override fun observeCategories(): Flow<List<CategoryEntity>> = dao.observeCategories()

    override suspend fun ensureDefaults() {
        val createdAt = System.currentTimeMillis()
        dao.insertCategoriesIfMissing(
            DEFAULT_CATEGORY_NAMES.mapIndexed { index, name ->
                CategoryEntity(
                    id = "default-category-${index + 1}",
                    name = name,
                    colorHex = DEFAULT_CATEGORY_COLOR,
                    createdAtEpochMillis = createdAt,
                )
            },
        )
    }

    override suspend fun saveCategory(id: String?, name: String) {
        val normalizedName = name.trim()
        require(normalizedName.isNotEmpty()) { "Informe o nome da categoria." }
        require(normalizedName.length <= MAX_CATEGORY_NAME_LENGTH) { "Use até $MAX_CATEGORY_NAME_LENGTH caracteres." }
        val categories = dao.observeCategories().first()
        val existingNames = categories.filter { it.id != id }.map { it.name }
        val validation = validateCategoryName(normalizedName, existingNames)
        validation.nameError?.let {
            if (it.contains("existe")) throw DuplicateCategoryNameException()
            throw IllegalArgumentException(it)
        }

        if (id == null) {
            dao.insertCategory(
                CategoryEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    name = normalizedName,
                    colorHex = DEFAULT_CATEGORY_COLOR,
                    createdAtEpochMillis = System.currentTimeMillis(),
                ),
            )
        } else {
            val current = checkNotNull(dao.getCategory(id)) { "Categoria não encontrada." }
            dao.updateCategory(current.copy(name = normalizedName))
        }
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        val category = checkNotNull(dao.getCategory(id)) { "Categoria não encontrada." }
        dao.updateCategory(category.copy(archived = archived))
    }

    private companion object {
        const val DEFAULT_CATEGORY_COLOR = "#3E85DC"
        const val MAX_CATEGORY_NAME_LENGTH = 40
        val DEFAULT_CATEGORY_NAMES = listOf(
            "Moradia",
            "Energia elétrica",
            "Água",
            "Internet/Comunicação",
            "Saúde",
            "Educação",
            "Transporte",
            "Alimentação",
            "Assinaturas",
            "Outros",
        )
    }
}
