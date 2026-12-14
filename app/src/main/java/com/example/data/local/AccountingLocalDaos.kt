package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceAccountDao {
    @Query("SELECT * FROM finance_accounts ORDER BY isDefault DESC, createdAtMillis ASC")
    fun observeAll(): Flow<List<FinanceAccountEntity>>

    @Query("SELECT COUNT(*) FROM finance_accounts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FinanceAccountEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<FinanceAccountEntity>)

    @Query("DELETE FROM finance_accounts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface FinanceCategoryDao {
    @Query("SELECT * FROM finance_categories ORDER BY kind ASC, sortOrder ASC, nameFa ASC")
    fun observeAll(): Flow<List<FinanceCategoryEntity>>

    @Query("SELECT COUNT(*) FROM finance_categories")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FinanceCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<FinanceCategoryEntity>)

    @Query("DELETE FROM finance_categories WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: String)
}

@Dao
interface ManualVoucherDao {
    @Query("SELECT * FROM manual_vouchers ORDER BY dateMillis DESC, id DESC")
    fun observeAll(): Flow<List<ManualVoucherEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ManualVoucherEntity): Long

    @Query("DELETE FROM manual_vouchers WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SmsTxMetadataDao {
    @Query("SELECT * FROM sms_tx_metadata")
    fun observeAll(): Flow<List<SmsTxMetadataEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SmsTxMetadataEntity)

    @Query("DELETE FROM sms_tx_metadata WHERE messageId = :messageId")
    suspend fun deleteByMessageId(messageId: Long)
}

@Dao
interface MonthlyBudgetDao {
    @Query("SELECT * FROM monthly_budgets ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<MonthlyBudgetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MonthlyBudgetEntity)

    @Query("DELETE FROM monthly_budgets WHERE categoryId = :categoryId")
    suspend fun deleteByCategoryId(categoryId: String)
}

@Dao
interface DebtRecordDao {
    @Query("SELECT * FROM debt_records ORDER BY isSettled ASC, dueDateMillis ASC")
    fun observeAll(): Flow<List<DebtRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DebtRecordEntity): Long

    @Query("UPDATE debt_records SET isSettled = :settled, settledAtMillis = :settledAt WHERE id = :id")
    suspend fun updateSettled(id: Long, settled: Boolean, settledAt: Long?)

    @Query("DELETE FROM debt_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CustomBankRuleDao {
    @Query("SELECT * FROM custom_bank_rules ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<CustomBankRuleEntity>>

    @Query("SELECT * FROM custom_bank_rules WHERE isEnabled = 1 ORDER BY createdAtMillis DESC")
    suspend fun getEnabledSync(): List<CustomBankRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomBankRuleEntity)

    @Query("UPDATE custom_bank_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM custom_bank_rules WHERE id = :id")
    suspend fun deleteById(id: String)
}
