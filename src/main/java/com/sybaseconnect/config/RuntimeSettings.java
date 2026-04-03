package com.sybaseconnect.config;

public final class RuntimeSettings {
    private final String javaHome;
    private final String jconnectJar;
    private final String jtdsJar;

    public RuntimeSettings(String javaHome, String jconnectJar, String jtdsJar) {
        this.javaHome = javaHome;
        this.jconnectJar = jconnectJar;
        this.jtdsJar = jtdsJar;
    }

    public String getJavaHome() {
        return javaHome;
    }

    public String getJconnectJar() {
        return jconnectJar;
    }

    public String getJtdsJar() {
        return jtdsJar;
    }
}

