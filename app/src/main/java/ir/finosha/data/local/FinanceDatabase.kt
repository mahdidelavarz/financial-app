package ir.finosha.data.local

import android.content.Context
import androidx.room.*
import ir.finosha.domain.*
import java.time.Instant

@Entity(tableName = "accounts")
data class AccountRow(
    @PrimaryKey val id: String,
    val name: String,
    val bank: String,
    val openingRials: Long,
    val openedAt: Instant,
    val cardLastFour: String? = null,
    val accountSuffix: String? = null,
    val color: String? = null,
    val description: String? = null,
) {
    fun opening() = Opening(Rial(openingRials), openedAt)
}

@Entity(
    tableName = "entries",
    primaryKeys = ["accountId", "id"],
    foreignKeys = [ForeignKey(
        entity = AccountRow::class, parentColumns = ["id"], childColumns = ["accountId"]
    )],
)
data class EntryRow(
    val accountId: String,
    val id: String,
    val type: EntryType,
    val changeRials: Long,
    val occurredAt: Instant,
    val title: String?,
    val description: String?,
    val deletedAt: Instant?,
) {
    fun toEntry() = Entry(id, type, Rial(changeRials), occurredAt, title, description, deletedAt)
}

fun Entry.toRow(accountId: String) =
    EntryRow(accountId, id, type, change.value, occurredAt, title, description, deletedAt)

enum class Operation { CREATE_ACCOUNT, CORRECT_OPENING, ADD, EDIT, DELETE, RESTORE }

@Entity(
    tableName = "audit_log",
    indices = [Index("accountId", "entryId")],
    foreignKeys = [
        ForeignKey(entity = AccountRow::class, parentColumns = ["id"], childColumns = ["accountId"]),
        ForeignKey(
            entity = EntryRow::class,
            parentColumns = ["accountId", "id"],
            childColumns = ["accountId", "entryId"],
        ),
    ],
)
data class AuditLog(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val accountId: String,
    val entryId: String?,
    val operation: Operation,
    val recordedAt: Instant,
    val beforeJson: String?,
    val afterJson: String,
)

// ISO instants preserve nanoseconds at the opening boundary. Compare them in the domain.
class InstantConverters {
    @TypeConverter fun encode(value: Instant?): String? = value?.toString()
    @TypeConverter fun decode(value: String?): Instant? = value?.let(Instant::parse)
}

@Entity(
    tableName = "transfer_sms",
    indices = [Index(value = ["accountId", "entryId"], unique = true)],
    foreignKeys = [ForeignKey(entity = EntryRow::class, parentColumns = ["accountId", "id"],
        childColumns = ["accountId", "entryId"])],
)
data class TransferSms(@PrimaryKey val sourceId: String, val accountId: String, val entryId: String)

@Database(
    entities = [AccountRow::class, EntryRow::class, AuditLog::class, TransferSms::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(InstantConverters::class)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        fun open(context: Context): FinanceDatabase =
            Room.databaseBuilder(context.applicationContext, FinanceDatabase::class.java, "finosha.db").build()
    }
}
