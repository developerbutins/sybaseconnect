package com.sybaseconnect.db;

public final class ProcedureParam {
    public enum Mode {
        IN,
        OUT
    }

    private final Mode mode;
    private final String name;
    private final String value;
    private final int sqlType;

    private ProcedureParam(Mode mode, String name, String value, int sqlType) {
        this.mode = mode;
        this.name = name;
        this.value = value;
        this.sqlType = sqlType;
    }

    public static ProcedureParam in(String[] nameValue) {
        return new ProcedureParam(Mode.IN, nameValue[0], nameValue[1], Integer.MIN_VALUE);
    }

    public static ProcedureParam out(String name, int sqlType) {
        return new ProcedureParam(Mode.OUT, name, null, sqlType);
    }

    public Mode getMode() {
        return mode;
    }

    public String getName() {
        return name;
    }

    public String getValue() {
        return value;
    }

    public int getSqlType() {
        return sqlType;
    }
}

