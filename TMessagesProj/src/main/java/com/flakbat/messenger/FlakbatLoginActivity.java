package com.flakbat.messenger;
import android.app.Activity;import android.content.Intent;import android.graphics.Color;import android.net.Uri;import android.os.Bundle;import android.view.Gravity;import android.widget.*;
import com.flakbat.messenger.backend.*;
import java.util.concurrent.Executors;
/** FLAKBAT start/login page: phone, Gmail OTP, Google sign-in (Supabase OAuth).
 *  Replaces Telegram phone-code login; all other Wickedgram UI/features kept. */
public class FlakbatLoginActivity extends Activity{
 private EditText phone,email,code;private TextView status;
 protected void onCreate(Bundle b){super.onCreate(b);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setGravity(Gravity.CENTER);root.setPadding(64,64,64,64);root.setBackgroundColor(Color.parseColor("#313338"));
  TextView title=new TextView(this);title.setText("FLAKBAT");title.setTextSize(36);title.setTextColor(Color.WHITE);title.setGravity(Gravity.CENTER);root.addView(title);
  TextView sub=new TextView(this);sub.setText("سجل برقمك أو Gmail أو حساب جوجل");sub.setTextColor(Color.parseColor("#B5BAC1"));sub.setGravity(Gravity.CENTER);root.addView(sub);
  phone=field("رقم الهاتف +20...");email=field("Gmail / البريد الإلكتروني");code=field("كود التحقق");
  root.addView(phone);root.addView(email);root.addView(code);
  root.addView(btn("إرسال كود للهاتف",v->run(()->new FlakbatBackend().sendPhoneOtp(phone.getText().toString().trim()))));
  root.addView(btn("إرسال كود Gmail",v->run(()->new FlakbatBackend().sendEmailOtp(email.getText().toString().trim()))));
  root.addView(btn("تحقق ودخول",v->run(()->{
    String e=email.getText().toString().trim(),p=phone.getText().toString().trim(),c=code.getText().toString().trim();
    return e.contains("@")?new FlakbatBackend().verifyEmailOtp(e,c):new FlakbatBackend().verifyPhoneOtp(p,c);})));
  Button g=btn("تسجيل بحساب جوجل",v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(FlakbatBackend.googleOAuthUrl()))));
  g.setBackgroundColor(Color.WHITE);g.setTextColor(Color.BLACK);root.addView(g);
  status=new TextView(this);status.setTextColor(Color.parseColor("#B5BAC1"));root.addView(status);
  setContentView(root);FlakbatUpdateManager.checkOnLaunch(this);}
 protected void onResume(){super.onResume();FlakbatUpdateManager.checkOnLaunch(this);}
 private EditText field(String h){EditText e=new EditText(this);e.setHint(h);e.setTextColor(Color.WHITE);e.setHintTextColor(Color.parseColor("#B5BAC1"));return e;}
 private Button btn(String t,android.view.View.OnClickListener l){Button b=new Button(this);b.setText(t);b.setOnClickListener(l);b.setBackgroundColor(Color.parseColor("#5865F2"));b.setTextColor(Color.WHITE);return b;}
 private interface Job{String run()throws Exception;}
 private void run(Job j){status.setText("جارٍ...");
  Executors.newSingleThreadExecutor().execute(()->{try{String r=j.run();
   runOnUiThread(()->status.setText("تم: "+r.substring(0,Math.min(160,r.length()))));}
   catch(Exception e){runOnUiThread(()->status.setText("خطأ: "+e.getMessage()));}});}}
