package com.flakbat.messenger.backend;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Minimal Supabase REST/Auth client replacing tgnet calls feature-by-feature. */
public final class SupabaseClient {
    private volatile String accessToken;
    public void setAccessToken(String t) { accessToken = t; }

    public String rest(String method, String pathAndQuery, String jsonBody)
            throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(
                FlakbatConfig.SUPABASE_URL + "/rest/v1/" + pathAndQuery)
                .openConnection();
        c.setConnectTimeout(15000);c.setReadTimeout(20000);
        c.setRequestMethod(method);
        c.setRequestProperty("apikey", FlakbatConfig.SUPABASE_ANON_KEY);
        c.setRequestProperty("Authorization", "Bearer " +
                (accessToken != null ? accessToken
                                     : FlakbatConfig.SUPABASE_ANON_KEY));
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Prefer", "return=representation");
        if (jsonBody != null) {
            c.setDoOutput(true);
            try (OutputStream o = c.getOutputStream()) {
                o.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
        }
        InputStream in = c.getResponseCode() < 400
                ? c.getInputStream() : c.getErrorStream();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder(); String line;
            while ((line = r.readLine()) != null) sb.append(line);
            if (c.getResponseCode() >= 400)
                throw new IOException("Supabase " + c.getResponseCode()
                        + ": " + sb);
            return sb.toString();
        }
    }

    public String auth(String endpoint,String json)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(FlakbatConfig.SUPABASE_URL+"/auth/v1/"+endpoint).openConnection();
        c.setConnectTimeout(15000);c.setReadTimeout(20000);
        c.setRequestMethod("POST");c.setRequestProperty("apikey",FlakbatConfig.SUPABASE_ANON_KEY);
        c.setRequestProperty("Content-Type","application/json");c.setDoOutput(true);
        try(OutputStream o=c.getOutputStream()){o.write(json.getBytes(StandardCharsets.UTF_8));}
        InputStream in=c.getResponseCode()<400?c.getInputStream():c.getErrorStream();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
            StringBuilder sb=new StringBuilder();String l;while((l=r.readLine())!=null)sb.append(l);
            if(c.getResponseCode()>=400)throw new IOException("Auth "+c.getResponseCode()+": "+sb);
            return sb.toString();}}
    public String realtimeUrl() {
        return FlakbatConfig.SUPABASE_URL.replace("https://", "wss://")
                + "/realtime/v1/websocket?apikey="
                + FlakbatConfig.SUPABASE_ANON_KEY + "&vsn=1.0.0";
    }
}
