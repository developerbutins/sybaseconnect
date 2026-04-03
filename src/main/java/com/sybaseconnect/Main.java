package com.sybaseconnect;

import com.sybaseconnect.cli.CliInput;
import com.sybaseconnect.cli.CliParser;
import com.sybaseconnect.config.AppConfig;
import com.sybaseconnect.config.ConfigException;
import com.sybaseconnect.config.ConfigLoader;
import com.sybaseconnect.db.ConnectionResolver;
import com.sybaseconnect.db.DatabaseClient;
import com.sybaseconnect.db.DynamicDriverRegistry;
import com.sybaseconnect.shell.InteractiveShell;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        int exitCode = run(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    public static int run(String[] args) {
        try {
            CliInput input = CliParser.parse(args);
            if (input.isEmpty() || input.hasFlag("help")) {
                System.out.print(Usage.helpText());
                return 0;
            }

            ConfigLoader loader = new ConfigLoader();
            AppConfig config = loader.load(input.getOption("config"), input.getOption("secrets"));
            ToolSupport support = new ToolSupport(
                    config,
                    new ConnectionResolver(config),
                    new DatabaseClient(new DynamicDriverRegistry(), config.getRuntimeSettings())
            );

            String command = input.getCommand();
            if ("shell".equals(command)) {
                InteractiveShell shell = new InteractiveShell(support, System.in, System.out, System.err);
                shell.run(input.getOption("conn"), input.getOption("password"));
                return 0;
            }

            return support.runCommand(input, System.out, System.err);
        } catch (ConfigException e) {
            System.err.println("Configuration error: " + e.getMessage());
            return 2;
        } catch (IllegalArgumentException e) {
            System.err.println("Argument error: " + e.getMessage());
            System.err.println();
            System.err.print(Usage.helpText());
            return 2;
        } catch (Exception e) {
            System.err.println("Execution failed: " + e.getMessage());
            return 1;
        }
    }
}

