package com.sybaseconnect.cli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CliInput {
    public static final class OptionOccurrence {
        private final String name;
        private final String value;

        public OptionOccurrence(String name, String value) {
            this.name = name;
            this.value = value;
        }

        public String getName() {
            return name;
        }

        public String getValue() {
            return value;
        }
    }

    private final String command;
    private final List<String> positionals;
    private final Map<String, List<String>> options;
    private final List<OptionOccurrence> occurrences;

    public CliInput(String command, List<String> positionals, Map<String, List<String>> options,
                    List<OptionOccurrence> occurrences) {
        this.command = command;
        this.positionals = Collections.unmodifiableList(new ArrayList<String>(positionals));
        Map<String, List<String>> copy = new LinkedHashMap<String, List<String>>();
        for (Map.Entry<String, List<String>> entry : options.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<String>(entry.getValue())));
        }
        this.options = Collections.unmodifiableMap(copy);
        this.occurrences = Collections.unmodifiableList(new ArrayList<OptionOccurrence>(occurrences));
    }

    public static CliInput empty() {
        return new CliInput(null, Collections.<String>emptyList(),
                new HashMap<String, List<String>>(), Collections.<OptionOccurrence>emptyList());
    }

    public boolean isEmpty() {
        return command == null;
    }

    public String getCommand() {
        return command;
    }

    public List<String> getPositionals() {
        return positionals;
    }

    public boolean hasFlag(String name) {
        return options.containsKey(name);
    }

    public String getOption(String name) {
        List<String> values = options.get(name);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(values.size() - 1);
    }

    public List<String> getOptionValues(String name) {
        List<String> values = options.get(name);
        if (values == null) {
            return Collections.emptyList();
        }
        return values;
    }

    public List<OptionOccurrence> getOccurrences() {
        return occurrences;
    }
}

