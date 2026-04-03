package com.sybaseconnect.util;

import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class SqlTypeNames {
    private static final Map<String, Integer> TYPES = new LinkedHashMap<String, Integer>();

    static {
        TYPES.put("INTEGER", Integer.valueOf(Types.INTEGER));
        TYPES.put("INT", Integer.valueOf(Types.INTEGER));
        TYPES.put("BIGINT", Integer.valueOf(Types.BIGINT));
        TYPES.put("SMALLINT", Integer.valueOf(Types.SMALLINT));
        TYPES.put("TINYINT", Integer.valueOf(Types.TINYINT));
        TYPES.put("DECIMAL", Integer.valueOf(Types.DECIMAL));
        TYPES.put("NUMERIC", Integer.valueOf(Types.NUMERIC));
        TYPES.put("FLOAT", Integer.valueOf(Types.FLOAT));
        TYPES.put("DOUBLE", Integer.valueOf(Types.DOUBLE));
        TYPES.put("REAL", Integer.valueOf(Types.REAL));
        TYPES.put("BIT", Integer.valueOf(Types.BIT));
        TYPES.put("BOOLEAN", Integer.valueOf(Types.BOOLEAN));
        TYPES.put("CHAR", Integer.valueOf(Types.CHAR));
        TYPES.put("VARCHAR", Integer.valueOf(Types.VARCHAR));
        TYPES.put("LONGVARCHAR", Integer.valueOf(Types.LONGVARCHAR));
        TYPES.put("DATE", Integer.valueOf(Types.DATE));
        TYPES.put("TIME", Integer.valueOf(Types.TIME));
        TYPES.put("TIMESTAMP", Integer.valueOf(Types.TIMESTAMP));
        TYPES.put("BINARY", Integer.valueOf(Types.BINARY));
        TYPES.put("VARBINARY", Integer.valueOf(Types.VARBINARY));
        TYPES.put("LONGVARBINARY", Integer.valueOf(Types.LONGVARBINARY));
    }

    private SqlTypeNames() {
    }

    public static int toSqlType(String name) {
        if (name == null) {
            throw new IllegalArgumentException("SQL type is required");
        }
        Integer sqlType = TYPES.get(name.trim().toUpperCase(Locale.ENGLISH));
        if (sqlType == null) {
            throw new IllegalArgumentException("Unsupported SQL type: " + name);
        }
        return sqlType.intValue();
    }
}

