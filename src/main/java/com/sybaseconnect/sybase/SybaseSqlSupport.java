package com.sybaseconnect.sybase;

import com.sybaseconnect.cli.CliInput;
import com.sybaseconnect.db.ProcedureCall;
import com.sybaseconnect.db.ProcedureParam;
import com.sybaseconnect.util.SqlTypeNames;

import java.util.ArrayList;
import java.util.List;

public final class SybaseSqlSupport {
    private SybaseSqlSupport() {
    }

    public static String buildViewSql(String viewName, String limitValue) {
        if (viewName == null || viewName.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing --name for view command");
        }
        String trimmed = viewName.trim();
        if (!trimmed.matches("[A-Za-z0-9_.$#]+")) {
            throw new IllegalArgumentException("Unsupported view name: " + viewName);
        }
        Integer limit = null;
        if (limitValue != null && !limitValue.trim().isEmpty()) {
            try {
                limit = Integer.valueOf(limitValue.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid --limit value: " + limitValue);
            }
            if (limit.intValue() <= 0) {
                throw new IllegalArgumentException("--limit must be greater than 0");
            }
        }
        if (limit == null) {
            return "select * from " + trimmed;
        }
        return "select top " + limit + " * from " + trimmed;
    }

    public static ProcedureCall buildProcedureCall(CliInput input) {
        String name = requireOption(input, "name");
        List<ProcedureParam> parameters = new ArrayList<ProcedureParam>();
        for (CliInput.OptionOccurrence occurrence : input.getOccurrences()) {
            if ("in".equals(occurrence.getName())) {
                parameters.add(ProcedureParam.in(parseNameValue(occurrence.getValue(), "IN parameter")));
            } else if ("out".equals(occurrence.getName())) {
                String[] pair = parseNameValue(occurrence.getValue(), "OUT parameter");
                parameters.add(ProcedureParam.out(pair[0], SqlTypeNames.toSqlType(pair[1])));
            }
        }
        return new ProcedureCall(name, parameters);
    }

    private static String[] parseNameValue(String value, String label) {
        int equalsIndex = value.indexOf('=');
        if (equalsIndex <= 0 || equalsIndex == value.length() - 1) {
            throw new IllegalArgumentException(label + " must use name=value syntax");
        }
        return new String[]{value.substring(0, equalsIndex).trim(), value.substring(equalsIndex + 1).trim()};
    }

    private static String requireOption(CliInput input, String name) {
        String value = input.getOption(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required option --" + name);
        }
        return value;
    }
}
