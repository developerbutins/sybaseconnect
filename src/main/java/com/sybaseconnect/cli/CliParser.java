package com.sybaseconnect.cli;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CliParser {
    private CliParser() {
    }

    public static CliInput parse(String[] args) {
        if (args == null || args.length == 0) {
            return CliInput.empty();
        }

        String command = null;
        List<String> positionals = new ArrayList<String>();
        Map<String, List<String>> options = new LinkedHashMap<String, List<String>>();
        List<CliInput.OptionOccurrence> occurrences = new ArrayList<CliInput.OptionOccurrence>();

        for (int i = 0; i < args.length; i++) {
            String token = args[i];
            if (token.startsWith("--")) {
                String name;
                String value;
                int equalsIndex = token.indexOf('=');
                if (equalsIndex > 0) {
                    name = token.substring(2, equalsIndex);
                    value = token.substring(equalsIndex + 1);
                } else {
                    name = token.substring(2);
                    if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        value = args[++i];
                    } else {
                        value = "true";
                    }
                }
                addOption(options, name, value);
                occurrences.add(new CliInput.OptionOccurrence(name, value));
            } else if (command == null) {
                command = token;
            } else {
                positionals.add(token);
            }
        }

        return new CliInput(command, positionals, options, occurrences);
    }

    public static CliInput parseLine(String line) {
        return parse(com.sybaseconnect.util.TextTokenizer.tokenize(line));
    }

    private static void addOption(Map<String, List<String>> options, String name, String value) {
        List<String> values = options.get(name);
        if (values == null) {
            values = new ArrayList<String>();
            options.put(name, values);
        }
        values.add(value);
    }
}

