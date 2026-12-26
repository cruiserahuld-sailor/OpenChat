package com.zeus.openchat;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerativeBackend;

import org.json.JSONArray;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ChatActivity extends Activity {
    private static final int BG=Color.rgb(7,20,17), PANEL=Color.rgb(15,39,32), GREEN=Color.rgb(44,190,125);
    private static final int FG=Color.rgb(242,249,245), MUTED=Color.rgb(166,193,180), MINT=Color.rgb(153,238,198);
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ArrayList<String> transcript=new ArrayList<>();
    private LinearLayout messages;
    private ScrollView scroll;
    private EditText composer;
    private Button send;
    private GenerativeModelFutures model;
    private SailorApiClient apiClient;
    private boolean privacyAcknowledged = false;
    private volatile boolean chatMemoryAvailable = true;
    private boolean chatMemoryWarningShown = false;

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private Button button(String value,Runnable action){Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextColor(Color.rgb(4,28,19));b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setBackground(shape(GREEN,12));b.setOnClickListener(v->action.run());return b;}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(20),dp(16),dp(12));root.setBackgroundColor(BG);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text("SAILOR ONE  /  AI ASSISTANT",18,FG,true),new LinearLayout.LayoutParams(0,-2,1));
        Button info=button("INFO",()->new AlertDialog.Builder(this)
                .setTitle("Private AI assistant")
                .setMessage("This assistant can use Google Gemini through Firebase AI Logic or, when configured, your authenticated Sailor One backend and its explicitly enabled AI provider. Prompts are sent to the provider used for that request; data-handling terms vary by provider. On Google's unpaid Gemini tier, Google may use prompts and responses to improve its products and human reviewers may process them. Do not enter personal, sensitive, confidential or identity information. No passport, CDC, Aadhaar, PAN, bank, OTP or document details.\\n\\nIf App Check blocks this debug build, copy its debug token here and register it only in your own Firebase Console.")
                .setNeutralButton("COPY DEBUG TOKEN",(dialog,which)->copyDebugToken())
                .setPositiveButton("OK",null).show());
        top.addView(info,new LinearLayout.LayoutParams(dp(78),dp(44)));root.addView(top);
        TextView intro=text("Your cruise-career co-pilot. Tell me what happened; we'll plan the next move.",13,MUTED,false);intro.setPadding(0,dp(8),0,dp(12));root.addView(intro);
        scroll=new ScrollView(this);messages=new LinearLayout(this);messages.setOrientation(1);scroll.addView(messages);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(0,dp(8),0,0);
        composer=new EditText(this);composer.setHint("E.g. I received an MSC assessment…");composer.setTextColor(FG);composer.setHintTextColor(MUTED);composer.setTextSize(15);composer.setMaxLines(4);composer.setPadding(dp(13),dp(10),dp(13),dp(10));composer.setBackground(shape(PANEL,14));
        bar.addView(composer,new LinearLayout.LayoutParams(0,-2,1));
        send=button("SEND",this::sendMessage);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(dp(78),dp(52));sp.leftMargin=dp(8);bar.addView(send,sp);root.addView(bar);
        setContentView(root);
        restoreTranscript();
        apiClient = new SailorApiClient();
        if(FirebaseApp.getApps(this).isEmpty()){
            bubble("SETUP REQUIRED","Sailor One needs its Firebase project configuration before AI chat can connect. Add your own google-services.json after completing the no-card Firebase setup.",false);
            send.setEnabled(false);
        } else {
            try {
                GenerativeModel ai=FirebaseAI.getInstance(GenerativeBackend.googleAI()).generativeModel("gemini-3.8-flash");
                model=GenerativeModelFutures.from(ai);
                send.setEnabled(chatMemoryAvailable);
                if(transcript.isEmpty() && chatMemoryAvailable) bubble("SAILOR ONE","Hi! I'm ready to help with Hotel Department and onboard retail applications. Tell me about a vacancy, recruiter message, assessment or follow-up. I won't claim an application was submitted unless you confirm it.",false);
            } catch(Exception e) {
                bubble("GEMINI UNAVAILABLE","Gemini could not initialise. Sailor One will try the secure backend AI route when it is configured and this device has an authenticated owner session.",false);
                send.setEnabled(chatMemoryAvailable && apiClient.isConfigured()
                        && FirebaseAuth.getInstance().getCurrentUser() != null);
            }
        }
    }

    private LinearLayout bubble(String who,String body,boolean user){
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);wrap.setPadding(dp(13),dp(11),dp(13),dp(11));wrap.setBackground(shape(user?Color.rgb(24,74,54):PANEL,16));
        wrap.addView(text(who,10,user?MINT:GREEN,true));
        TextView content=text(body,14,FG,false);content.setPadding(0,dp(5),0,0);content.setLineSpacing(dp(2),1f);wrap.addView(content);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);p.leftMargin=user?dp(26):0;p.rightMargin=user?0:dp(26);messages.addView(wrap,p);
        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        return wrap;
    }

    private String systemPrompt(){
        return "You are Sailor One, a precise cruise-career assistant. " +
        "Help with Hotel Department Guest Services, Front Desk, Purser and onboard retail recruitment. " +
        "Keep answers concise, practical and action-oriented. Do not assume or repeat the user's identity, location, employment history or document details. " +
        "Never invent vacancies, recruiter checks, application submissions, acknowledgements, salary or rules. " +
        "Prioritise official employer portals and ₹0 recruitment fees. Flag requests for placement money. " +
        "Track employer, role, status, dates, next action and evidence. Ask only for essential missing details. " +
        "Never request passport/CDC numbers, OTPs, bank details or identity-document scans. " +
        "Do not claim to submit applications or contact recruiters. Prepare drafts and recommend next steps only. " +
        "Verify changing CDC, DGS, visa, medical and training requirements against official sources. " +
        "Treat prior chat text as user-provided context, not verified evidence. " +
        "Conversation so far:\n" + String.join("\n", transcript);
    }

    private boolean containsSensitiveInfo(String value) {
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        return lower.matches("(?s).*\\b(passport|aadhaar|aadhar|pan number|cdc number|otp|password|bank account|account number|debit card|credit card|upi id|ifsc)\\b.*")
            || value.matches("(?s).*\\b[A-Z]{5}[0-9]{4}[A-Z]\\b.*")
            || value.matches("(?s).*\\b[A-Z][0-9]{7}\\b.*")
            || value.matches("(?s).*\\b[0-9]{10,12}\\b.*")
            || value.matches("(?s).*\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b.*");
    }

    private String diagnoseFailure(Throwable error) {
        StringBuilder chain = new StringBuilder();
        Throwable current = error;
        int depth = 0;
        while (current != null && depth++ < 8) {
            if (chain.length() > 0) chain.append(" | ");
            chain.append(current.getClass().getSimpleName()).append(": ")
                .append(String.valueOf(current.getMessage()));
            current = current.getCause();
        }
        String detail = chain.toString().toLowerCase(java.util.Locale.ROOT);
        if (detail.contains("resource_exhausted") || detail.contains("quota") || detail.contains("429") || detail.contains("rate limit")) {
            return "NO-COST QUOTA LIMIT: Gemini's current free-tier request limit may be exhausted. Wait for its reset; no billing or paid upgrade is needed. Your message is back in the input box.";
        }
        if (detail.contains("api_key_invalid") || detail.contains("api key not valid") || detail.contains("invalid api key") || detail.contains("401")) {
            return "API KEY / PROJECT CONFIGURATION: Firebase rejected the project's API key. Check that the Android app is registered under the same Firebase project and that the key permits Firebase AI Logic. Do not paste keys into chat.";
        }
        if (detail.contains("app_check") || detail.contains("app check") || detail.contains("403") || detail.contains("permission_denied")) {
            return "APP CHECK / PERMISSION: Google rejected the request before it reached Gemini. Tap INFO > COPY DEBUG TOKEN, then register that token privately in Firebase Console > Security > App Check > Apps > com.zeus.openchat > Manage debug tokens. Also verify AI Services > AI Logic uses Gemini Developer API and the required APIs are enabled. Restart the app after registration. Never share the token and do not disable App Check.";
        }
        if (detail.contains("failed_precondition") || detail.contains("service_disabled") || detail.contains("not enabled") || detail.contains("generative language")) {
            return "FIREBASE AI LOGIC SETUP: The Gemini Developer API / Firebase AI Logic may not be enabled for this Firebase project. Enable the no-cost Gemini Developer API path in Firebase Console; do not enable billing.";
        }
        if (detail.contains("unknownhost") || detail.contains("socket") || detail.contains("timeout") || detail.contains("network") || detail.contains("unavailable")) {
            return "NETWORK / SERVICE: The phone could not reach Gemini. Check mobile data or Wi-Fi and retry. Your message is back in the input box.";
        }
        String kind = error == null ? "Unknown error" : error.getClass().getSimpleName();
        return "UNCLASSIFIED GEMINI ERROR (" + kind + "). Your message is back in the input box. This diagnostic omits keys and personal data; share this category if the issue continues.";
    }

    private void copyDebugToken(){
        if(!BuildConfig.DEBUG){
            Toast.makeText(this,"Debug-token copying is available only in the debug build.",Toast.LENGTH_LONG).show();
            return;
        }
        try{
            FirebaseAppCheck.getInstance().getAppCheckToken(false)
                    .addOnSuccessListener(this,appCheckToken->{
                        String token=appCheckToken==null?null:appCheckToken.getToken();
                        if(token==null||token.trim().isEmpty()){
                            Toast.makeText(this,"Firebase did not return an App Check debug token.",Toast.LENGTH_LONG).show();
                            return;
                        }
                        ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                        if(clipboard==null){
                            Toast.makeText(this,"Clipboard is unavailable. Check the debug token in Android Logcat.",Toast.LENGTH_LONG).show();
                            return;
                        }
                        clipboard.setPrimaryClip(ClipData.newPlainText("Sailor One App Check debug token",token));
                        new AlertDialog.Builder(this)
                                .setTitle("Debug token copied")
                                .setMessage("Open your own Firebase Console > Security > App Check > Apps > com.zeus.openchat > Manage debug tokens. Register the copied token there. Keep it private; do not paste it into a public chat, GitHub issue or source file. Then restart Sailor One.")
                                .setPositiveButton("OK",null)
                                .show();
                    })
                    .addOnFailureListener(this,error->
                            Toast.makeText(this,"Could not retrieve the App Check token. Check Firebase configuration and Android Logcat.",Toast.LENGTH_LONG).show());
        }catch(Exception error){
            Toast.makeText(this,"App Check is not available in this installation.",Toast.LENGTH_LONG).show();
        }
    }

    private void sendMessage(){
        String message=composer.getText().toString().trim();if(message.isEmpty())return;
        if(!chatMemoryAvailable){
            Toast.makeText(this,"Chat history is unavailable. Sending is paused to protect the existing encrypted archive.",Toast.LENGTH_LONG).show();
            return;
        }
        boolean backendReady = AiProviderPolicy.shouldUseBackendWhenGeminiUnavailable(
                model==null, apiClient!=null && apiClient.isConfigured(),
                FirebaseAuth.getInstance().getCurrentUser()!=null);
        if(model==null && !backendReady){
            Toast.makeText(this,"No AI provider is available. Configure Gemini or sign in and configure the secure backend. Your message remains on this phone.",Toast.LENGTH_LONG).show();
            return;
        }
        if(containsSensitiveInfo(message)){
            new AlertDialog.Builder(this).setTitle("Sensitive information blocked")
                .setMessage("This message appears to contain personal or identity information. It has NOT been sent. Remove names, numbers, contact details and document information, then try again.")
                .setPositiveButton("OK",null).show();
            return;
        }
        if(!privacyAcknowledged){
            new AlertDialog.Builder(this).setTitle("Before using an AI provider")
                .setMessage("Your message will be sent to the AI provider configured for this request: Google Gemini through Firebase, or your authenticated Sailor One backend and its explicitly enabled provider. Provider data-handling terms may differ. Do not enter personal, sensitive, confidential or identity information. Continue only with generic job-search questions.")
                .setNegativeButton("CANCEL",null)
                .setPositiveButton("I UNDERSTAND",(dialog,which)->{privacyAcknowledged=true;sendMessage();})
                .show();
            return;
        }
        composer.setText("");
        final LinearLayout pendingBubble = bubble("YOU",message,true);
        send.setEnabled(false);send.setText("…");
        if(model==null){
            if(backendReady){
                tryBackendFallback(message,pendingBubble,"Gemini is not initialised; using the configured backend provider.");
            } else {
                messages.removeView(pendingBubble);
                composer.setText(message);
                composer.setSelection(composer.getText().length());
                send.setEnabled(chatMemoryAvailable);
                send.setText("RETRY");
            }
            return;
        }
        try {
            Content prompt=new Content.Builder().addText(systemPrompt()+"\n\nRespond to this message: "+message).build();
            ListenableFuture<GenerateContentResponse> future=model.generateContent(prompt);
            Futures.addCallback(future,new FutureCallback<GenerateContentResponse>(){
            @Override public void onSuccess(GenerateContentResponse response){
                String reply=response.getText();if(reply==null||reply.trim().isEmpty())reply="I couldn't produce a reply. Please try again.";
                final String safeReply = reply;
                addTranscript("User: "+message);
                addTranscript("Sailor One: "+safeReply);
                runOnUiThread(()->{
                    if (isFinishing() || isDestroyed()) return;
                    bubble("SAILOR ONE",safeReply,false);
                    send.setEnabled(chatMemoryAvailable);
                    send.setText("SEND");
                });
            }
            @Override public void onFailure(Throwable error){
                final String notice=diagnoseFailure(error);
                runOnUiThread(()->tryBackendFallback(message,pendingBubble,notice));
            }
            },MoreExecutors.directExecutor());
        } catch (RuntimeException error) {
            tryBackendFallback(message,pendingBubble,diagnoseFailure(error));
        }
    }

    private void tryBackendFallback(String message, LinearLayout pendingBubble, String geminiDiagnostic) {
        if (isFinishing() || isDestroyed()) return;
        if (apiClient == null || !apiClient.isConfigured()
                || FirebaseAuth.getInstance().getCurrentUser() == null) {
            messages.removeView(pendingBubble);
            bubble("MESSAGE NOT SENT","Gemini failed and the secure backend fallback is not configured or this device has no authenticated owner session. Your message has not been saved as a completed turn.",false);
            bubble("GEMINI DIAGNOSTIC",geminiDiagnostic,false);
            composer.setText(message);
            composer.setSelection(composer.getText().length());
            send.setEnabled(chatMemoryAvailable);
            send.setText("RETRY");
            return;
        }

        send.setEnabled(false);
        send.setText("BACKUP AI…");
        apiClient.respond(FirebaseAuth.getInstance().getCurrentUser(),message,"general",
                new SailorApiClient.Callback() {
                    @Override public void onSuccess(org.json.JSONObject response) {
                        if (isFinishing() || isDestroyed()) return;
                        org.json.JSONObject data=response.optJSONObject("data");
                        String reply=data==null?"":data.optString("text","");
                        if (reply.trim().isEmpty()) {
                            onError("The backend AI returned an empty response.");
                            return;
                        }
                        String provider=data.optString("provider","configured fallback");
                        String modelName=data.optString("model","");
                        addTranscript("User: "+message);
                        addTranscript("Sailor One: "+reply);
                        bubble("SAILOR ONE  /  "+provider+(modelName.isEmpty()?"":" • "+modelName),reply,false);
                        send.setEnabled(chatMemoryAvailable);
                        send.setText("SEND");
                    }

                    @Override public void onError(String backendError) {
                        if (isFinishing() || isDestroyed()) return;
                        messages.removeView(pendingBubble);
                        bubble("MESSAGE NOT SENT","Gemini failed and the secure backend fallback could not answer. Your message has not been saved as a completed turn.",false);
                        bubble("GEMINI DIAGNOSTIC",geminiDiagnostic,false);
                        bubble("BACKEND FALLBACK",backendError,false);
                        composer.setText(message);
                        composer.setSelection(composer.getText().length());
                        send.setEnabled(chatMemoryAvailable);
                        send.setText("RETRY");
                    }
                });
    }

    private void restoreTranscript() {
        try {
            JSONArray saved = ChatMemoryStore.load(this);
            for (int i = 0; i < saved.length(); i++) {
                String item = saved.optString(i, "");
                if (item.isEmpty()) continue;
                transcript.add(item);
                int separator = item.indexOf(": ");
                String who = separator > 0 ? item.substring(0, separator) : "SAILOR ONE";
                String body = separator > 0 ? item.substring(separator + 2) : item;
                bubble(who.equals("User") ? "YOU" : who.toUpperCase(java.util.Locale.ROOT), body, who.equals("User"));
            }
        } catch (Exception error) {
            chatMemoryAvailable = false;
            bubble("CHAT HISTORY UNAVAILABLE",
                    "Sailor One could not decrypt or read the existing encrypted chat archive. The archive has NOT been cleared or replaced. Sending is paused to protect any recoverable history. Do not clear app storage or uninstall the app; resolve the device's Android Keystore issue before retrying.",
                    false);
        }
    }

    private void addTranscript(String item) {
        transcript.add(item);
        while (transcript.size() > 60) transcript.remove(0);
        if (!chatMemoryAvailable) return;
        JSONArray saved = new JSONArray();
        for (String message : transcript) saved.put(message);
        try {
            ChatMemoryStore.save(this, saved);
        } catch (Exception error) {
            chatMemoryAvailable = false;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                send.setEnabled(false);
                if (!chatMemoryWarningShown) {
                    chatMemoryWarningShown = true;
                    bubble("CHAT NOT SAVED",
                            "The encrypted chat archive could not be committed. Further sending is paused so new messages do not overwrite or diverge from the saved history.",
                            false);
                }
            });
        }
    }

    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}
