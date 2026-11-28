package com.ershak.qa.utils;

/** Settings come from -D flags (see pom.xml). Defaults point at the local app started with run.bat. */
public final class Config {
    private Config() {}

    public static String baseUrl() { return System.getProperty("baseUrl", "http://localhost:7070"); }
    public static boolean headless() { return Boolean.parseBoolean(System.getProperty("headless", "false")); }
    public static String dbPath() { return System.getProperty("db", "../ershak.db"); }

    /** Local passwords (published demo values). On the live site use auto.customer / auto.officer with the team password. */
    public static String customerPassword() { return System.getProperty("customerPassword", "Ershak@2026"); }
    public static String officerPassword() { return System.getProperty("officerPassword", "Admin@2026"); }

    public static boolean isLive() { return !baseUrl().contains("localhost") && !baseUrl().contains("127.0.0.1"); }
}
