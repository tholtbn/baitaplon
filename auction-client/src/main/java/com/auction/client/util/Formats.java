package com.auction.client.util;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Formats {
    private static final DateTimeFormatter DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter TIME_ONLY_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private Formats() {}

    public static String money(BigDecimal amount) {
        if (amount == null) {
            return "0 đ";
        }
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        DecimalFormat df = new DecimalFormat("#,##0.##", symbols);
        return df.format(amount) + " đ";
    }

    public static String dateTime(Instant instant) {
        return instant == null ? "--:--" : DATE_TIME_FMT.format(instant);
    }

    public static String timeOnly(Instant instant) {
        return instant == null ? "--:--:--" : TIME_ONLY_FMT.format(instant);
    }

    public static String countdown(Instant endTime, Instant serverNow) {
        if (endTime == null || serverNow == null) {
            return "--:--:--";
        }
        Duration remaining = Duration.between(serverNow, endTime);
        if (remaining.isNegative() || remaining.isZero()) {
            return "00:00:00 (Đã kết thúc)";
        }
        long totalSec = remaining.getSeconds();
        long hours = totalSec / 3600;
        long minutes = (totalSec % 3600) / 60;
        long seconds = totalSec % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }
}