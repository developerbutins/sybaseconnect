package com.sybaseconnect.domain;

public final class SqlFileResult {
    private final String filePath;
    private final int statementCount;
    private final int totalAffectedRows;

    public SqlFileResult(String filePath, int statementCount, int totalAffectedRows) {
        this.filePath = filePath;
        this.statementCount = statementCount;
        this.totalAffectedRows = totalAffectedRows;
    }

    public String getFilePath() {
        return filePath;
    }

    public int getStatementCount() {
        return statementCount;
    }

    public int getTotalAffectedRows() {
        return totalAffectedRows;
    }
}
