package com.sybaseconnect.db;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class QueryResult {
    private final List<String> columns;
    private final List<List<Object>> rows;

    public QueryResult(List<String> columns, List<List<Object>> rows) {
        this.columns = Collections.unmodifiableList(new ArrayList<String>(columns));
        this.rows = Collections.unmodifiableList(new ArrayList<List<Object>>(rows));
    }

    public List<String> getColumns() {
        return columns;
    }

    public List<List<Object>> getRows() {
        return rows;
    }
}

