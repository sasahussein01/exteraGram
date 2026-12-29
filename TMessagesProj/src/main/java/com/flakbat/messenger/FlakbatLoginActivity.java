package com.flakbat.messenger;
import android.app.Activity;import android.content.Intent;import android.graphics.*;
import android.graphics.drawable.GradientDrawable;import android.net.Uri;import android.os.Bundle;
import android.text.InputType;import android.view.*;import android.widget.*;
import com.flakbat.messenger.backend.*;import java.util.concurrent.Executors;
/** FLAKBAT professional start/login: Google first, Gmail OTP, phone OTP. */
public class FlakbatLoginActivity extends Activity{
 private EditText phone,email,code;private TextView status;private ProgressBar bar;
 protected void onCreate(Bundle b){super.onCreate(b);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(Color.WHITE);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(56,72,56,56);scroll.addView(root);
  TextView logo=new TextView(this);logo.setText("✈");logo.setTextSize(64);logo.setBackground(circle());
  logo.setTypeface(Typeface.DEFAULT_BOLD);logo.setTextColor(Color.WHITE);logo.setPadding(0,36,0,36);logo.setGravity(Gravity.CENTER);root.addView(logo);
  TextView sub=new TextView(this);sub.setText(FlakbatRemoteConfig.getString(this,"login_subtitle","FLAKBAT\nمجتمعك، قنواتك، وأصحابك في مكان واحد"));
  sub.setTextColor(Color.parseColor("#707579"));sub.setTextSize(16);sub.setGravity(Gravity.CENTER);sub.setPadding(0,12,0,36);root.addView(sub);
  LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(40,40,40,40);
  GradientDrawable bg=new GradientDrawable();bg.setColor(Color.WHITE);bg.setCornerRadius(0);card.setBackground(bg);root.addView(card);
  Button g=btn("تسجيل بحساب جوجل",Color.parseColor("#3390EC"),Color.WHITE,
    v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(FlakbatBackend.googleOAuthUrl()))));card.addView(g);
  card.addView(label("أو بالبريد الإلكتروني"));
  email=field("Gmail / البريد الإلكتروني",InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);card.addView(email);
  card.addView(btn("إرسال كود Gmail",Color.parseColor("#3390EC"),Color.WHITE,
    v->run(()->new FlakbatBackend().sendEmailOtp(email.getText().toString().trim()),false)));
  card.addView(label("أو برقم الهاتف"));
  phone=field("رقم الهاتف 01xxxxxxxxx",InputType.TYPE_CLASS_PHONE);card.addView(phone);
  card.addView(btn("إرسال كود للهاتف",Color.parseColor("#3390EC"),Color.WHITE,
    v->run(()->new FlakbatBackend().sendPhoneOtp(normalize(phone.getText().toString())),false)));
  card.addView(label("كود التحقق"));
  code=field("الكود المكوّن من 6 أرقام",InputType.TYPE_CLASS_NUMBER);card.addView(code);
  card.addView(btn("تحقق ودخول",Color.parseColor("#23A55A"),Color.WHITE,v->run(()->{
    String e=email.getText().toString().trim(),c=code.getText().toString().trim();
    return e.contains("@")?new FlakbatBackend().verifyEmailOtp(e,c)
      :new FlakbatBackend().verifyPhoneOtp(normalize(phone.getText().toString()),c);},true)));
  bar=new ProgressBar(this);bar.setVisibility(View.GONE);card.addView(bar);
  status=new TextView(this);status.setTextColor(Color.parseColor("#707579"));
  status.setGravity(Gravity.CENTER);status.setPadding(0,20,0,0);card.addView(status);
  TextView owner=new TextView(this);owner.setText("Desha  •  @Mostafa_Desha1");
  owner.setTextColor(Color.parseColor("#80848E"));owner.setGravity(Gravity.CENTER);owner.setPadding(0,28,0,0);root.addView(owner);
  setContentView(scroll);handleCallback(getIntent());FlakbatUpdateManager.checkOnLaunch(this);}
 protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleCallback(i);}
 private GradientDrawable circle(){GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(Color.parseColor("#3390EC"));return d;}
 private void handleCallback(Intent i){if(i==null||i.getData()==null)return;String u=i.getData().toString();if(u.contains("access_token")||u.contains("code=")){getSharedPreferences("flakbat",0).edit().putBoolean("logged_in",true).apply();if(status!=null)status.setText("تم الدخول بحساب جوجل بنجاح");}}
 protected void onResume(){super.onResume();FlakbatUpdateManager.checkOnLaunch(this);}
 
 private String normalize(String p){p=p.replaceAll("[^0-9+]","");if(p.startsWith("01"))p="+20"+p.substring(1);
  else if(p.startsWith("20"))p="+"+p;return p;}
 private TextView label(String t){TextView x=new TextView(this);x.setText(t);
  x.setTextColor(Color.parseColor("#3390EC"));x.setPadding(0,28,0,10);return x;}
 private EditText field(String h,int type){EditText e=new EditText(this);e.setHint(h);e.setInputType(type);
  e.setTextColor(Color.BLACK);e.setHintTextColor(Color.parseColor("#A0A0A0"));e.setPadding(32,28,32,28);
  GradientDrawable d=new GradientDrawable();d.setColor(Color.WHITE);d.setCornerRadius(12);d.setStroke(2,Color.parseColor("#D9D9D9"));e.setBackground(d);return e;}
 private Button btn(String t,int bg,int fg,View.OnClickListener l){Button b=new Button(this);b.setText(t);
  b.setTextSize(16);b.setTypeface(Typeface.DEFAULT_BOLD);b.setTextColor(fg);b.setOnClickListener(l);
  GradientDrawable d=new GradientDrawable();d.setColor(bg);d.setCornerRadius(28);b.setBackground(d);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,120);lp.topMargin=14;b.setLayoutParams(lp);return b;}
 private interface Job{String run()throws Exception;}
 private void run(Job j,boolean login){status.setText("جارٍ الاتصال بالسيرفر...");bar.setVisibility(View.VISIBLE);
  Executors.newSingleThreadExecutor().execute(()->{try{String r=j.run();
   runOnUiThread(()->{bar.setVisibility(View.GONE);
     if(login){getSharedPreferences("flakbat",0).edit().putBoolean("logged_in",true).apply();
       status.setText("تم الدخول بنجاح");}
     else status.setText("تم إرسال الكود، اكتبه واضغط تحقق ودخول");});}
   catch(Exception e){runOnUiThread(()->{bar.setVisibility(View.GONE);
     status.setText("تعذر الاتصال: "+e.getMessage()+" — جرّب Gmail أو جوجل");});}});}}
