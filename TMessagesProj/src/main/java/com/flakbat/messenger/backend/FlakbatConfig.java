package com.flakbat.messenger.backend;

/** FLAKBAT backend config. Anon key is public client key; inject at build. */
public final class FlakbatConfig {
    public static final boolean FLAKBAT_BACKEND = true;
    public static final String APP_NAME = "FLAKBAT";
    public static final String SUPABASE_URL =
            "https://lqdnnfghdqouuflfaovx.supabase.co";
    // TODO(build): inject from existing FLAKBAT app config; never service_role.
    public static final String SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImxxZG5uZmdoZHFvdXVmbGZhb3Z4Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTgzOTY2NzUsImV4cCI6MjExMzk3MjY3NX0.2RYGiLYRohYsthnbVmxvTs7g1fO2yp3YSaLUhYqjdXk";
    public static final String INTERNAL_VERSION = "1.8.0";
    public static final String OWNER_TELEGRAM = "@Mostafa_Desha1";
    private FlakbatConfig() {}
}
