package com.sybaseconnect.domain;

public final class SelectToFileResult {
    private final String outputPath;
    private final String format;
    private final int rowCount;

    public SelectToFileResult(String outputPath, String format, int rowCount) {
        this.outputPath = outputPath;
        this.format = format;
        this.rowCount = rowCount;
    }

    public String getOutputPath() {
        return outputPath;
    }

    public String getFormat() {
        return format;
    }

    public int getRowCount() {
        return rowCount;
    }
}
