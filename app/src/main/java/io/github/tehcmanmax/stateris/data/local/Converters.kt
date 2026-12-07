package io.github.tehcmanmax.stateris.data.local

import androidx.room.TypeConverter
import io.github.tehcmanmax.stateris.domain.model.AlertCondition
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import io.github.tehcmanmax.stateris.domain.model.TransactionWay

class Converters {
    @TypeConverter
    fun fromAssetType(value: AssetType): String = value.name

    @TypeConverter
    fun toAssetType(value: String): AssetType = AssetType.parse(value)

    @TypeConverter
    fun fromTransactionWay(value: TransactionWay): String = value.name

    @TypeConverter
    fun toTransactionWay(value: String): TransactionWay = TransactionWay.parse(value)

    @TypeConverter
    fun fromBlockchain(value: Blockchain?): String? = value?.name

    @TypeConverter
    fun toBlockchain(value: String?): Blockchain? =
        value?.let { raw -> Blockchain.entries.firstOrNull { it.name == raw } }

    @TypeConverter
    fun fromAlertCondition(value: AlertCondition): String = value.name

    @TypeConverter
    fun toAlertCondition(value: String): AlertCondition =
        AlertCondition.entries.firstOrNull { it.name == value } ?: AlertCondition.ABOVE

    @TypeConverter
    fun fromDoubleList(list: List<Double>): String =
        if (list.isEmpty()) "" else list.joinToString(",") { it.toString() }

    @TypeConverter
    fun toDoubleList(raw: String): List<Double> {
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.toDoubleOrNull() }
    }
}
