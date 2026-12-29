package com.flakbat.messenger.backend;

/**
 * Kill-switch for Telegram MTProto transport.
 * Wire into ConnectionsManager init / native connect entry points:
 * if (!TelegramTransportGate.allowTelegramTransport()) route to Supabase.
 * Prevents the modified app silently talking to Telegram servers.
 */
public final class TelegramTransportGate {
    public static boolean allowTelegramTransport() {
        return !FlakbatConfig.FLAKBAT_BACKEND;
    }
    private TelegramTransportGate() {}
}
