package com.sybaseconnect.domain;

public final class ProcedureParameterDetails {
    private final String name;
    private final short columnType;
    private final int dataType;
    private final String typeName;
    private final int precision;
    private final int scale;
    private final boolean nullable;

    public ProcedureParameterDetails(String name, short columnType, int dataType, String typeName, int precision, int scale, boolean nullable) {
        this.name = name;
        this.columnType = columnType;
        this.dataType = dataType;
        this.typeName = typeName;
        this.precision = precision;
        this.scale = scale;
        this.nullable = nullable;
    }

    public String getName() {
        return name;
    }

    public short getColumnType() {
        return columnType;
    }

    public int getDataType() {
        return dataType;
    }

    public String getTypeName() {
        return typeName;
    }

    public int getPrecision() {
        return precision;
    }

    public int getScale() {
        return scale;
    }

    public boolean isNullable() {
        return nullable;
    }
}
