package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.ChemicalEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChemicalDao {
    @Query("SELECT * FROM chemical_inventory ORDER BY category ASC, name ASC")
    fun getAllChemicals(): Flow<List<ChemicalEntity>>

    @Query("SELECT * FROM chemical_inventory WHERE id = :id LIMIT 1")
    suspend fun getChemicalById(id: String): ChemicalEntity?

    @Query("SELECT * FROM chemical_inventory")
    suspend fun getAllChemicalsList(): List<ChemicalEntity>

    @Query("SELECT * FROM chemical_inventory WHERE tenantId = :tenantId ORDER BY category ASC, name ASC")
    fun getAllChemicalsForTenant(tenantId: String): Flow<List<ChemicalEntity>>

    @Query("SELECT * FROM chemical_inventory WHERE tenantId = :tenantId")
    suspend fun getAllChemicalsListForTenant(tenantId: String): List<ChemicalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChemicals(chemicals: List<ChemicalEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChemical(chemical: ChemicalEntity)

    @Update
    suspend fun updateChemical(chemical: ChemicalEntity)

    @Delete
    suspend fun deleteChemical(chemical: ChemicalEntity)
}
