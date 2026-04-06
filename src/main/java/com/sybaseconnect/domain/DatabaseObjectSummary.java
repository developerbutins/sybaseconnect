package com.sybaseconnect.domain;

public final class DatabaseObjectSummary {
    private final String catalog;
    private final String schema;
    private final String name;
    private final String type;
    private final String remarks;

    public DatabaseObjectSummary(String catalog, String schema, String name, String type, String remarks) {
        this.catalog = catalog;
        this.schema = schema;
        this.name = name;
        this.type = type;
        this.remarks = remarks;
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

    public String getType() {
        return type;
    }

    public String getRemarks() {
        return remarks;
    }
}
