package com.sybaseconnect.util;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.Base64;

public final class ValueFormatter {
    private ValueFormatter() {
    }

    public static String forDisplay(Object value) {
        if (value == null) {
            return "NULL";
        }
        if (value instanceof byte[]) {
            return Base64.getEncoder().encodeToString((byte[]) value);
        }
        return String.valueOf(value);
    }

    public static String forCsv(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof byte[]) {
            return Base64.getEncoder().encodeToString((byte[]) value);
        }
        return String.valueOf(value);
    }

    public static String forJson(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof BigDecimal) {
            return String.valueOf(value);
        }
        if (value instanceof byte[]) {
            return quote(Base64.getEncoder().encodeToString((byte[]) value));
        }
        if (value instanceof Date || value instanceof Time || value instanceof Timestamp) {
            return quote(String.valueOf(value));
        }
        return quote(String.valueOf(value));
    }

    private static String quote(String value) {
        return "\""
                + value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t")
                + "\"";
    }
}
