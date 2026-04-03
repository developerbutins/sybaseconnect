package com.sybaseconnect.shell;

import com.sybaseconnect.ToolSupport;
import com.sybaseconnect.Usage;
import com.sybaseconnect.cli.CliInput;
import com.sybaseconnect.cli.CliParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.sql.Connection;
import java.util.HashMap;
import java.util.Map;

public final class InteractiveShell {
    private final ToolSupport support;
    private final BufferedReader reader;
    private final PrintStream out;
    private final PrintStream err;

    public InteractiveShell(ToolSupport support, InputStream inputStream, PrintStream out, PrintStream err) {
        this.support = support;
        this.reader = new BufferedReader(new InputStreamReader(inputStream));
        this.out = out;
        this.err = err;
    }

    public void run(String initialAlias, String initialPassword) throws Exception {
        String currentAlias = initialAlias == null ? support.getDefaultAlias() : initialAlias;
        if (!support.isKnownAlias(currentAlias)) {
            throw new IllegalArgumentException("Unknown alias: " + currentAlias);
        }
        Map<String, String> sessionPasswords = new HashMap<String, String>();
        if (initialPassword != null && currentAlias != null) {
            sessionPasswords.put(currentAlias, initialPassword);
        }

        Connection transactionConnection = null;
        String transactionAlias = null;

        out.println("Interactive shell started. Type 'help' for usage.");
        while (true) {
            out.print(prompt(currentAlias, transactionConnection != null));
            out.flush();
            String line = readLine();
            if (line == null) {
                break;
            }
            if (line.trim().isEmpty()) {
                continue;
            }

            CliInput input = CliParser.parseLine(line);
            if (input.isEmpty()) {
                continue;
            }

            String command = input.getCommand();
            if ("exit".equals(command) || "quit".equals(command)) {
                if (transactionConnection != null) {
                    transactionConnection.rollback();
                    transactionConnection.close();
                }
                out.println("Bye.");
                return;
            }
            if ("help".equals(command)) {
                out.print(Usage.helpText());
                out.println("Shell-only commands: use <alias>, current, begin, commit, rollback, exit");
                continue;
            }
            if ("current".equals(command)) {
                out.println("Current alias: " + currentAlias + (transactionConnection != null ? " (transaction open)" : ""));
                continue;
            }
            if ("use".equals(command)) {
                if (input.getPositionals().isEmpty()) {
                    err.println("use requires an alias");
                    continue;
                }
                String requestedAlias = input.getPositionals().get(0);
                if (!support.isKnownAlias(requestedAlias)) {
                    err.println("Unknown alias: " + requestedAlias);
                    continue;
                }
                if (transactionConnection != null && !requestedAlias.equals(transactionAlias)) {
                    err.println("Cannot switch alias while a transaction is open");
                    continue;
                }
                currentAlias = requestedAlias;
                out.println("Using alias: " + currentAlias);
                continue;
            }
            if ("begin".equals(command)) {
                if (transactionConnection != null) {
                    err.println("Transaction already open");
                    continue;
                }
                String alias = input.getOption("conn") != null ? input.getOption("conn") : currentAlias;
                String password = rememberPassword(input, alias, sessionPasswords);
                transactionConnection = support.openManagedConnection(alias, password);
                transactionConnection.setAutoCommit(false);
                transactionAlias = alias;
                currentAlias = alias;
                out.println("Transaction started for alias: " + alias);
                continue;
            }
            if ("commit".equals(command)) {
                if (transactionConnection == null) {
                    err.println("No open transaction");
                    continue;
                }
                transactionConnection.commit();
                transactionConnection.close();
                transactionConnection = null;
                transactionAlias = null;
                out.println("Transaction committed");
                continue;
            }
            if ("rollback".equals(command)) {
                if (transactionConnection == null) {
                    err.println("No open transaction");
                    continue;
                }
                transactionConnection.rollback();
                transactionConnection.close();
                transactionConnection = null;
                transactionAlias = null;
                out.println("Transaction rolled back");
                continue;
            }

            String alias = input.getOption("conn") != null ? input.getOption("conn") : currentAlias;
            String password = rememberPassword(input, alias, sessionPasswords);
            try {
                if (transactionConnection != null && !alias.equals(transactionAlias)) {
                    err.println("Current transaction is bound to alias " + transactionAlias);
                    continue;
                }
                support.runDataCommand(input, currentAlias, password, transactionConnection, out, err);
            } catch (Exception e) {
                err.println("Command failed: " + e.getMessage());
            }
        }

        if (transactionConnection != null) {
            transactionConnection.rollback();
            transactionConnection.close();
        }
    }

    private String prompt(String currentAlias, boolean transactionOpen) {
        return "[" + currentAlias + (transactionOpen ? "*" : "") + "]> ";
    }

    private String readLine() throws IOException {
        return reader.readLine();
    }

    private String rememberPassword(CliInput input, String alias, Map<String, String> sessionPasswords) {
        String password = input.getOption("password");
        if (password != null && alias != null) {
            sessionPasswords.put(alias, password);
            return password;
        }
        return sessionPasswords.get(alias);
    }
}
