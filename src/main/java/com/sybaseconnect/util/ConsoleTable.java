package com.sybaseconnect.util;

import com.sybaseconnect.db.QueryResult;

import java.util.ArrayList;
import java.util.List;

public final class ConsoleTable {
    private static final int MAX_WIDTH = 40;

    private ConsoleTable() {
    }

    public static String render(QueryResult result) {
        List<List<String>> rows = new ArrayList<List<String>>();
        for (List<Object> row : result.getRows()) {
            List<String> rendered = new ArrayList<String>();
            for (Object value : row) {
                rendered.add(ValueFormatter.forDisplay(value));
            }
            rows.add(rendered);
        }
        return render(result.getColumns(), rows);
    }

    public static String render(List<String> headers, List<List<String>> rows) {
        List<Integer> widths = computeWidths(headers, rows);
        StringBuilder builder = new StringBuilder();
        appendBorder(builder, widths);
        appendRow(builder, widths, headers);
        appendBorder(builder, widths);
        for (List<String> row : rows) {
            appendRow(builder, widths, row);
        }
        appendBorder(builder, widths);
        return builder.toString();
    }

    private static List<Integer> computeWidths(List<String> headers, List<List<String>> rows) {
        List<Integer> widths = new ArrayList<Integer>();
        for (int i = 0; i < headers.size(); i++) {
            int width = truncate(headers.get(i)).length();
            for (List<String> row : rows) {
                if (i < row.size()) {
                    width = Math.max(width, truncate(row.get(i)).length());
                }
            }
            widths.add(Integer.valueOf(width));
        }
        return widths;
    }

    private static void appendBorder(StringBuilder builder, List<Integer> widths) {
        for (int widthIndex = 0; widthIndex < widths.size(); widthIndex++) {
            builder.append('+');
            for (int i = 0; i < widths.get(widthIndex).intValue() + 2; i++) {
                builder.append('-');
            }
        }
        builder.append("+\n");
    }

    private static void appendRow(StringBuilder builder, List<Integer> widths, List<String> values) {
        for (int i = 0; i < widths.size(); i++) {
            String value = i < values.size() ? truncate(values.get(i)) : "";
            builder.append("| ").append(pad(value, widths.get(i).intValue())).append(' ');
        }
        builder.append("|\n");
    }

    private static String truncate(String value) {
        String safe = value == null ? "" : value;
        if (safe.length() <= MAX_WIDTH) {
            return safe;
        }
        return safe.substring(0, MAX_WIDTH - 3) + "...";
    }

    private static String pad(String value, int width) {
        StringBuilder builder = new StringBuilder(value);
        while (builder.length() < width) {
            builder.append(' ');
        }
        return builder.toString();
    }
}

