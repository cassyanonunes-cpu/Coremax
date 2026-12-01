package com.coremax.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Linha do journal de alterações.
 * Enums são gravados como texto (nome da constante) para que o banco continue
 * legível mesmo que a ordem das constantes mude no código.
 */
@Entity(
    tableName = "change_journal",
    indices = [Index("sessionId"), Index("status")],
)
data class ChangeRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val optimizationId: String,
    val profile: String?,
    val target: String,
    val originalValue: String?,
    val originalExisted: Boolean,
    val desiredValue: String?,
    val observedValue: String?,
    val status: String,
    val reversibility: String,
    val errorMessage: String?,
    val createdAt: Long,
    val updatedAt: Long,
)
