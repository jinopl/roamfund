package opsjp.roamfund.data.db

import androidx.room.TypeConverter
import java.math.BigDecimal
import java.time.LocalDate

class Converters {
    @TypeConverter fun dateToEpochDay(date: LocalDate?): Long? = date?.toEpochDay()
    @TypeConverter fun epochDayToDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)

    // Stored as text so rates keep every digit.
    @TypeConverter fun decimalToText(value: BigDecimal?): String? = value?.toPlainString()
    @TypeConverter fun textToDecimal(text: String?): BigDecimal? = text?.let(::BigDecimal)
}
