package com.freshstock

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val barcode: String = "", val category: String = "",
    val minStock: Int = 0, val supplier: String = "", val location: String = "", val notes: String = ""
)

@Entity(
    foreignKeys = [ForeignKey(entity = Product::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId")]
)
data class Batch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long = 0, val batchNo: String = "", val qty: Int,
    val price: Double, val produced: Long? = null, val expiry: Long
)

@Entity data class Move(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long, val batchId: Long, val type: String, val qty: Int, val time: Long, val note: String = ""
)

@Entity(indices = [Index("uniq", unique = true)])
data class Notif(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uniq: String, val productId: Long, val text: String, val time: Long, val seen: Boolean = false
)

@Dao interface D {
    @Query("SELECT * FROM Product ORDER BY name") fun products(): Flow<List<Product>>
    @Query("SELECT * FROM Batch") fun batches(): Flow<List<Batch>>
    @Query("SELECT * FROM Notif ORDER BY time DESC") fun notifs(): Flow<List<Notif>>
    @Query("SELECT * FROM Move ORDER BY time DESC") fun moves(): Flow<List<Move>>
    @Query("SELECT * FROM Product") suspend fun productsNow(): List<Product>
    @Query("SELECT * FROM Batch WHERE qty>0") suspend fun liveBatches(): List<Batch>
    @Query("SELECT * FROM Batch WHERE productId=:pid AND qty>0 ORDER BY expiry") suspend fun fefo(pid: Long): List<Batch>
    @Insert suspend fun addP(p: Product): Long
    @Insert suspend fun addB(b: Batch): Long
    @Insert suspend fun addM(m: Move)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addN(n: Notif): Long
    @Update suspend fun upB(b: Batch)
    @Update suspend fun upP(p: Product)
    @Query("SELECT * FROM Batch") suspend fun batchesNow(): List<Batch>
    @Query("SELECT * FROM Move") suspend fun movesNow(): List<Move>
    @Query("DELETE FROM Product") suspend fun clearP()
    @Query("DELETE FROM Move") suspend fun clearM()
    @Insert suspend fun addMv(m: Move)
    @Delete suspend fun delP(p: Product)
    @Query("UPDATE Notif SET seen=1") suspend fun readAll()
    @Query("UPDATE Notif SET seen=1 WHERE id=:id") suspend fun read(id: Long)
    @Query("DELETE FROM Notif") suspend fun clearN()
    @Query("DELETE FROM Notif WHERE id=:id") suspend fun delN(id: Long)
}

@Database(entities = [Product::class, Batch::class, Move::class, Notif::class], version = 1, exportSchema = false)
abstract class DB : RoomDatabase() {
    abstract fun dao(): D
    companion object {
        @Volatile private var i: DB? = null
        fun get(c: Context): DB = i ?: synchronized(this) {
            i ?: Room.databaseBuilder(c.applicationContext, DB::class.java, "fs.db").build().also { i = it }
        }
    }
}
