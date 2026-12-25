package com.zeus.openchat;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ChatActivity extends Activity {
    private static final int BG=Color.rgb(7,20,17), PANEL=Color.rgb(15,39,32), GREEN=Color.rgb(44,190,125);
    private static final int FG=Color.rgb(242,249,245), MUTED=Color.rgb(166,193,180), MINT=Color.rgb(153,238,198);
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ArrayList<JSONObject> history=new ArrayList<>();
    private LinearLayout messages;
    private ScrollView scroll;
    private EditText composer;
    private Button send;
    private SharedPreferences prefs;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private Button button(String value,Runnable action){Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextColor(Color.rgb(4,28,19));b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setBackground(shape(GREEN,12));b.setOnClickListener(v->action.run());return b;}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("sailor_online",MODE_PRIVATE);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(20),dp(16),dp(12));root.setBackgroundColor(BG);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=text("SAILOR ONE  /  AI ASSISTANT",18,FG,true);top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        Button settings=button("SETUP",()->settings());top.addView(settings,new LinearLayout.LayoutParams(dp(90),dp(44)));root.addView(top);
        TextView intro=text("Tell me what happened. I'll help update your cruise-job plan.",13,MUTED,false);intro.setPadding(0,dp(8),0,dp(12));root.addView(intro);
        scroll=new ScrollView(this);scroll.setFillViewport(false);messages=new LinearLayout(this);messages.setOrientation(1);scroll.addView(messages);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(0,dp(8),0,0);
        composer=new EditText(this);composer.setHint("E.g. I applied to MSC today…");composer.setTextColor(FG);composer.setHintTextColor(MUTED);composer.setTextSize(15);composer.setMaxLines(4);composer.setPadding(dp(13),dp(10),dp(13),dp(10));composer.setBackground(shape(PANEL,14));
        bar.addView(composer,new LinearLayout.LayoutParams(0,-2,1));
        send=button("SEND",this::sendMessage);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(dp(78),dp(52));sp.leftMargin=dp(8);bar.addView(send,sp);root.addView(bar);
        setContentView(root);
        bubble("Sailor One","Hi! I'm ready to help with your Hotel Department and onboard retail search. Tell me about an application, recruiter message, vacancy or next step. I won't mark anything as submitted unless you confirm it.",false);
        if(prefs.getString("endpoint","").isEmpty()) new AlertDialog.Builder(this).setTitle("Connect your assistant").setMessage("The chat screen is ready. Connect it to your private online Sailor One server in Setup. The AI key stays on the server, never in this app.").setPositiveButton("SET UP", (d,w)->settings()).setNegativeButton("LATER",null).show();
    }

    private void bubble(String who,String body,boolean user){
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);wrap.setPadding(dp(13),dp(11),dp(13),dp(11));wrap.setBackground(shape(user?Color.rgb(24,74,54):PANEL,16));
        TextView title=text(who,10,user?MINT:GREEN,true);wrap.addView(title);
        TextView content=text(body,14,FG,false);content.setPadding(0,dp(5),0,0);content.setLineSpacing(dp(2),1f);wrap.addView(content);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);p.leftMargin=user?dp(26):0;p.rightMargin=user?0:dp(26);messages.addView(wrap,p);
        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void sendMessage(){
        String message=composer.getText().toString().trim();if(message.isEmpty())return;
        String endpoint=prefs.getString("endpoint",""),token=prefs.getString("token","");
        if(endpoint.isEmpty()||token.isEmpty()){settings();return;}
        composer.setText("");bubble("YOU",message,true);send.setEnabled(false);send.setText("…");
        try{history.add(new JSONObject().put("role","user").put("text",message));}catch(Exception ignored){}
        worker.execute(()->{
            String reply;int code=0;
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();
                c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(50000);c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","application/json");c.setRequestProperty("Authorization","Bearer "+token);
                JSONObject payload=new JSONObject().put("message",message).put("history",new JSONArray(history.subList(Math.max(0,history.size()-12),history.size()-1)));
                try(OutputStream os=c.getOutputStream()){os.write(payload.toString().getBytes(StandardCharsets.UTF_8));}
                code=c.getResponseCode();InputStream stream=code>=200&&code<300?c.getInputStream():c.getErrorStream();
                StringBuilder response=new StringBuilder();try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)response.append(line);}
                JSONObject json=new JSONObject(response.toString());reply=json.optString("reply",json.optString("error","The server returned no reply."));
                c.disconnect();
            }catch(Exception e){reply="Couldn't connect. Check the server URL, internet connection and token in Setup. ("+e.getClass().getSimpleName()+")";}
            final String result=reply;final boolean ok=code>=200&&code<300;
            runOnUiThread(()->{bubble("SAILOR ONE",result,false);if(ok){try{history.add(new JSONObject().put("role","model").put("text",result));}catch(Exception ignored){}}send.setEnabled(true);send.setText("SEND");});
        });
    }

    private void settings(){
        LinearLayout form=new LinearLayout(this);form.setOrientation(1);form.setPadding(dp(8),0,dp(8),0);
        EditText endpoint=new EditText(this);endpoint.setSingleLine(true);endpoint.setHint("https://your-domain/api/sailor/v1/assistant/chat");endpoint.setText(prefs.getString("endpoint",""));endpoint.setInputType( android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);form.addView(endpoint);
        EditText token=new EditText(this);token.setSingleLine(true);token.setHint("Private Sailor One access token");token.setText(prefs.getString("token",""));token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(token);
        new AlertDialog.Builder(this).setTitle("Connect private server").setMessage("Use your HTTPS API URL and the private Sailor One bearer token. Never paste your Gemini API key here.").setView(form).setNegativeButton("CANCEL",null).setPositiveButton("SAVE", (d,w)->{
            String url=endpoint.getText().toString().trim(),key=token.getText().toString().trim();
            if(!url.startsWith("https://")||key.length()<32){Toast.makeText(this,"Use an HTTPS URL and a token of at least 32 characters.",Toast.LENGTH_LONG).show();return;}
            prefs.edit().putString("endpoint",url).putString("token",key).apply();Toast.makeText(this,"Server settings saved on this phone.",Toast.LENGTH_SHORT).show();
        }).show();
    }
    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}
