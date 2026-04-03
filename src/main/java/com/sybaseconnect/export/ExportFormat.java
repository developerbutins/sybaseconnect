package com.sybaseconnect.export;

public enum ExportFormat {
    CSV("csv"),
    JSON("json");

    private final String value;

    ExportFormat(String value) {
        this.value = value;
    }

    public String extension() {
        return value;
    }

    public static ExportFormat fromValue(String value) {
        if (value == null || value.trim().isEmpty()) {
            return CSV;
        }
        for (ExportFormat format : values()) {
            if (format.value.equalsIgnoreCase(value)) {
                return format;
            }
        }
        throw new IllegalArgumentException("Unsupported format: " + value);
    }
}

