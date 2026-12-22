package com.ipomanager.app.data.local

import androidx.room.TypeConverter
import com.ipomanager.app.domain.money.Money
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Money is stored as canonical plain decimal TEXT at scale 2. Dates are stored
 * as ISO-8601 `YYYY-MM-DD` TEXT. Never REAL/INTEGER paise.
 */
class Converters {
    @TypeConverter
    fun fromMoney(value: BigDecimal?): String? = value?.let { Money.round2(it).toPlainString() }

    @TypeConverter
    fun toMoney(value: String?): BigDecimal? = value?.let { Money.of(it) }

    @TypeConverter
    fun fromDate(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun toDate(value: String?): LocalDate? = value?.let { LocalDate.parse(it) }
}
