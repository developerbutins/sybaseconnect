package com.sybaseconnect;

public final class Usage {
    private Usage() {
    }

    public static String helpText() {
        return ""
                + "Usage:\n"
                + "  sybase.sh [global-options] <command> [command-options]\n"
                + "\n"
                + "Global options:\n"
                + "  --config <path>     Path to app.properties\n"
                + "  --secrets <path>    Path to secrets.properties\n"
                + "  --conn <alias>      Connection alias\n"
                + "  --password <value>  Override password for the selected alias\n"
                + "  --help              Show this message\n"
                + "\n"
                + "Commands:\n"
                + "  connections\n"
                + "  test\n"
                + "  query  --sql <select>\n"
                + "  view   --name <view-name> [--limit <n>]\n"
                + "  exec   --sql <statement>\n"
                + "  export --sql <select> --file <path> --format <csv|json>\n"
                + "  proc   --name <proc-name> [--in k=v] [--out k=TYPE] [--file <path>] [--format <csv|json>]\n"
                + "  shell\n";
    }
}

