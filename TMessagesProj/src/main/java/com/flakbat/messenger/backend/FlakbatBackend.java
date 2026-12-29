package com.flakbat.messenger.backend;
import java.io.IOException; import java.net.URLEncoder; import java.nio.charset.StandardCharsets;
/** FLAKBAT feature batches on Supabase hoka-chat, replacing tgnet calls. */
public final class FlakbatBackend {
 private final SupabaseClient c=new SupabaseClient();
 public SupabaseClient client(){return c;}
 private static String q(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8);}
 private static String esc(String s){return s.replace("\\","\\\\").replace("\"","\\\"");}
 // Batch: auth email OTP
 public String sendEmailOtp(String email)throws IOException{return c.auth("otp?redirect_to="+q("flakbat://auth-callback"),"{\"email\":\""+esc(email)+"\",\"create_user\":true}");}
 public String verifyEmailOtp(String email,String code)throws IOException{return c.auth("verify","{\"email\":\""+esc(email)+"\",\"token\":\""+esc(code)+"\",\"type\":\"email\"}");}
 // Phone OTP + Google OAuth (Supabase Auth, provider enabled in hoka-chat)
 public String sendPhoneOtp(String phone)throws IOException{return c.auth("otp","{\"phone\":\""+esc(phone)+"\",\"create_user\":true}");}
 public String verifyPhoneOtp(String phone,String code)throws IOException{return c.auth("verify","{\"phone\":\""+esc(phone)+"\",\"token\":\""+esc(code)+"\",\"type\":\"sms\"}");}
 public static String googleOAuthUrl(){return FlakbatConfig.SUPABASE_URL+"/auth/v1/authorize?provider=google&redirect_to="+q("flakbat://auth-callback");}
 // Batch: profiles / unique numeric id / username check
 public String profileByUsername(String u)throws IOException{return c.rest("GET","profiles?username=eq."+q(u)+"&select=*",null);}
 public String updateProfile(String id,String json)throws IOException{return c.rest("PATCH","profiles?id=eq."+q(id),json);}
 // Batch: messages
 public String dialogs(String uid)throws IOException{return c.rest("GET","direct_messages?or=(sender_id.eq."+q(uid)+",receiver_id.eq."+q(uid)+")&order=created_at.desc&limit=100",null);}
 public String sendDirect(String from,String to,String text)throws IOException{return c.rest("POST","direct_messages","{\"sender_id\":\""+esc(from)+"\",\"receiver_id\":\""+esc(to)+"\",\"body\":\""+esc(text)+"\"}");}
 public String sendChannel(String channel,String from,String text)throws IOException{return c.rest("POST","channel_messages","{\"channel_id\":\""+esc(channel)+"\",\"sender_id\":\""+esc(from)+"\",\"body\":\""+esc(text)+"\"}");}
 // Batch: servers/channels/groups
 public String servers()throws IOException{return c.rest("GET","servers?select=*&order=created_at.desc",null);}
 public String channels(String server)throws IOException{return c.rest("GET","server_channels?server_id=eq."+q(server)+"&select=*",null);}
 public String groups()throws IOException{return c.rest("GET","groups?select=*&order=created_at.desc",null);}
 // Batch: premium/stars/reactions
 public String premium(String uid)throws IOException{return c.rest("GET","profiles?id=eq."+q(uid)+"&select=premium_until,is_admin",null);}
 public String react(String msg,String uid,String emoji)throws IOException{return c.rest("POST","reactions","{\"message_id\":\""+esc(msg)+"\",\"user_id\":\""+esc(uid)+"\",\"emoji\":\""+esc(emoji)+"\"}");}
}
