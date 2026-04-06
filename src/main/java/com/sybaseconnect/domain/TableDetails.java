package com.sybaseconnect.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class TableDetails {
    private final String catalog;
    private final String schema;
    private final String name;
    private final List<TableColumn> columns;
    private final List<String> primaryKeyColumns;

    public TableDetails(String catalog, String schema, String name, List<TableColumn> columns, List<String> primaryKeyColumns) {
        this.catalog = catalog;
        this.schema = schema;
        this.name = name;
        this.columns = Collections.unmodifiableList(new ArrayList<TableColumn>(columns));
        this.primaryKeyColumns = Collections.unmodifiableList(new ArrayList<String>(primaryKeyColumns));
    }

    public String getCatalog() {
        return catalog;
    }

    public String getSchema() {
        return schema;
    }

    public String getName() {
        return name;
    }

    public List<TableColumn> getColumns() {
        return columns;
    }

    public List<String> getPrimaryKeyColumns() {
        return primaryKeyColumns;
    }
}
