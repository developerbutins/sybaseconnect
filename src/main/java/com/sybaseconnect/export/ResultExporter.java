package com.sybaseconnect.export;

import com.sybaseconnect.db.ProcedureResult;
import com.sybaseconnect.db.QueryResult;
import com.sybaseconnect.util.ValueFormatter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.List;

public final class ResultExporter {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    public void export(QueryResult result, ExportFormat format, File file) {
        ensureParentExists(file);
        if (format == ExportFormat.JSON) {
            writeJson(result, file);
        } else {
            writeCsv(result, file);
        }
    }

    public void exportProcedureResultSets(ProcedureResult result, ExportFormat format, File baseFile) {
        List<QueryResult> resultSets = result.getResultSets();
        if (resultSets.isEmpty()) {
            return;
        }
        if (resultSets.size() == 1) {
            export(resultSets.get(0), format, baseFile);
            return;
        }
        String name = baseFile.getName();
        int dot = name.lastIndexOf('.');
        String prefix = dot >= 0 ? name.substring(0, dot) : name;
        File parent = baseFile.getParentFile();
        for (int i = 0; i < resultSets.size(); i++) {
            String fileName = prefix + "_" + (i + 1) + "." + format.extension();
            File target = parent == null ? new File(fileName) : new File(parent, fileName);
            export(resultSets.get(i), format, target);
        }
    }

    private void writeCsv(QueryResult result, File file) {
        Writer writer = null;
        try {
            writer = new OutputStreamWriter(new FileOutputStream(file), UTF8);
            writeCsvRow(writer, result.getColumns());
            for (List<Object> row : result.getRows()) {
                writer.write('\n');
                for (int i = 0; i < row.size(); i++) {
                    if (i > 0) {
                        writer.write(',');
                    }
                    writer.write(escapeCsv(ValueFormatter.forCsv(row.get(i))));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to export CSV to " + file.getPath() + ": " + e.getMessage(), e);
        } finally {
            closeQuietly(writer);
        }
    }

    private void writeJson(QueryResult result, File file) {
        Writer writer = null;
        try {
            writer = new OutputStreamWriter(new FileOutputStream(file), UTF8);
            writer.write('[');
            for (int rowIndex = 0; rowIndex < result.getRows().size(); rowIndex++) {
                if (rowIndex > 0) {
                    writer.write(',');
                }
                writer.write('\n');
                writer.write("  {");
                List<Object> row = result.getRows().get(rowIndex);
                for (int columnIndex = 0; columnIndex < result.getColumns().size(); columnIndex++) {
                    if (columnIndex > 0) {
                        writer.write(',');
                    }
                    writer.write('\n');
                    writer.write("    ");
                    writer.write(quoteJson(result.getColumns().get(columnIndex)));
                    writer.write(": ");
                    writer.write(ValueFormatter.forJson(row.get(columnIndex)));
                }
                writer.write('\n');
                writer.write("  }");
            }
            if (!result.getRows().isEmpty()) {
                writer.write('\n');
            }
            writer.write(']');
        } catch (IOException e) {
            throw new IllegalStateException("Failed to export JSON to " + file.getPath() + ": " + e.getMessage(), e);
        } finally {
            closeQuietly(writer);
        }
    }

    private void writeCsvRow(Writer writer, List<String> values) throws IOException {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(escapeCsv(values.get(i)));
        }
    }

    private String escapeCsv(String value) {
        String safe = value == null ? "" : value;
        if (safe.indexOf(',') >= 0 || safe.indexOf('"') >= 0 || safe.indexOf('\n') >= 0 || safe.indexOf('\r') >= 0) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }

    private String quoteJson(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private void ensureParentExists(File file) {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
            throw new IllegalStateException("Unable to create directory: " + parent.getPath());
        }
    }

    private void closeQuietly(Writer writer) {
        if (writer == null) {
            return;
        }
        try {
            writer.close();
        } catch (IOException ignore) {
        }
    }
}

