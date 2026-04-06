package com.sybaseconnect.domain;

public final class TableColumn {
    private final String name;
    private final String typeName;
    private final int jdbcType;
    private final int size;
    private final int decimalDigits;
    private final boolean nullable;
    private final String defaultValue;

    public TableColumn(String name, String typeName, int jdbcType, int size, int decimalDigits, boolean nullable, String defaultValue) {
        this.name = name;
        this.typeName = typeName;
        this.jdbcType = jdbcType;
        this.size = size;
        this.decimalDigits = decimalDigits;
        this.nullable = nullable;
        this.defaultValue = defaultValue;
    }

    public String getName() {
        return name;
    }

    public String getTypeName() {
        return typeName;
    }

    public int getJdbcType() {
        return jdbcType;
    }

    public int getSize() {
        return size;
    }

    public int getDecimalDigits() {
        return decimalDigits;
    }

    public boolean isNullable() {
        return nullable;
    }

    public String getDefaultValue() {
        return defaultValue;
    }
}
