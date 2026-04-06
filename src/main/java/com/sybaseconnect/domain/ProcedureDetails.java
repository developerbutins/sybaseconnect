package com.sybaseconnect.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ProcedureDetails {
    private final String catalog;
    private final String schema;
    private final String name;
    private final String remarks;
    private final List<ProcedureParameterDetails> parameters;

    public ProcedureDetails(String catalog, String schema, String name, String remarks) {
        this(catalog, schema, name, remarks, Collections.<ProcedureParameterDetails>emptyList());
    }

    public ProcedureDetails(String catalog, String schema, String name, String remarks, List<ProcedureParameterDetails> parameters) {
        this.catalog = catalog;
        this.schema = schema;
        this.name = name;
        this.remarks = remarks;
        this.parameters = Collections.unmodifiableList(new ArrayList<ProcedureParameterDetails>(parameters));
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

    public String getRemarks() {
        return remarks;
    }

    public List<ProcedureParameterDetails> getParameters() {
        return parameters;
    }
}
