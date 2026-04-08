package com.sybaseconnect.sybase;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

public final class SqlFileParser {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private SqlFileParser() {
    }

    public static List<String> parse(File file) throws IOException {
        if (!file.exists()) {
            throw new IllegalArgumentException("SQL file does not exist: " + file.getAbsolutePath());
        }
        if (!file.isFile()) {
            throw new IllegalArgumentException("Path is not a regular file: " + file.getAbsolutePath());
        }
        if (!file.canRead()) {
            throw new IllegalArgumentException("SQL file is not readable: " + file.getAbsolutePath());
        }

        List<String> batches = new ArrayList<String>();
        StringBuilder current = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), UTF8));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().equalsIgnoreCase("go")) {
                    String batch = current.toString().trim();
                    if (!batch.isEmpty()) {
                        batches.add(batch);
                    }
                    current.setLength(0);
                } else {
                    if (current.length() > 0) {
                        current.append('\n');
                    }
                    current.append(line);
                }
            }
        } finally {
            reader.close();
        }

        String trailing = current.toString().trim();
        if (!trailing.isEmpty()) {
            batches.add(trailing);
        }

        if (batches.isEmpty()) {
            throw new IllegalArgumentException("SQL file contains no executable statements: " + file.getAbsolutePath());
        }
        return batches;
    }
}
