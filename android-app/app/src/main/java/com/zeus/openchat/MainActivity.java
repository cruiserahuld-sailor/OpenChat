package com.zeus.openchat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public final class MainActivity extends Activity {
    private static final int BACKUP=41, RESTORE_BACKUP=42;
    private static final int BG=Color.rgb(7,20,17), PANEL=Color.rgb(15,39,32), PANEL2=Color.rgb(20,54,43);
    private static final int GREEN=Color.rgb(44,190,125), MINT=Color.rgb(153,238,198), GOLD=Color.rgb(221,190,116);
    private static final int FG=Color.rgb(242,249,245), MUTED=Color.rgb(166,193,180);
    private LocalDb db; private LinearLayout body; private String backupJson;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        db=new LocalDb(this);
        android.content.SharedPreferences setup=getSharedPreferences("sailor_one_setup",MODE_PRIVATE);
        if(!setup.getBoolean("documented_pipeline_seeded_v1",false)){
            // Seed only a genuinely empty first-run database.
            if(db.count()==0) db.seedDocumentedPipelineIfEmpty();
            setup.edit().putBoolean("documented_pipeline_seeded_v1",true).apply();
        }
        if(!setup.getBoolean("gmail_confirmed_applications_seeded_v1",false)){
            // Add only new, mailbox-confirmed records. This migration is idempotent and never deletes.
            db.seedGmailConfirmedPipeline();
            setup.edit().putBoolean("gmail_confirmed_applications_seeded_v1",true).apply();
        }
        home();
    }
    private GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private TextView label(String s,int size,boolean bold,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private Button btn(String s,boolean primary,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(primary?Color.rgb(4,28,19):MINT);b.setBackground(shape(primary?GREEN:PANEL2,14));b.setPadding(dp(12),dp(10),dp(12),dp(10));b.setMinHeight(dp(48));b.setOnClickListener(v->r.run());return b;}
    private void gap(int h){View v=new View(this);body.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private void screen(String sub){
        ScrollView sv=new ScrollView(this);sv.setFillViewport(true);
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(18),dp(24),dp(18),dp(30));page.setBackgroundColor(BG);sv.addView(page);
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo=label("S",24,true,BG);logo.setGravity(Gravity.CENTER);logo.setBackground(shape(GREEN,13));brand.addView(logo,new LinearLayout.LayoutParams(dp(42),dp(42)));
        LinearLayout names=new LinearLayout(this);names.setOrientation(1);names.setPadding(dp(10),0,0,0);names.addView(label("SAILOR ONE",23,true,FG));names.addView(label("YOUR SHIP-JOINING WORKSPACE",9,true,MINT));brand.addView(names);page.addView(brand);
        TextView st=label(sub,13,false,MUTED);st.setPadding(0,dp(8),0,dp(14));page.addView(st);
        LinearLayout nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER);nav.setPadding(0,dp(3),0,dp(12));
        nav.addView(navBtn("CHAT",this::chat),new LinearLayout.LayoutParams(0,dp(46),1));
        nav.addView(navBtn("HOME",this::home),new LinearLayout.LayoutParams(0,dp(46),1));
        nav.addView(navBtn("PIPELINE",this::records),new LinearLayout.LayoutParams(0,dp(46),1));
        nav.addView(navBtn("EMAIL",this::emailActivity),new LinearLayout.LayoutParams(0,dp(46),1));
        nav.addView(navBtn("SAFETY",this::safety),new LinearLayout.LayoutParams(0,dp(46),1));page.addView(nav);
        View line=new View(this);line.setBackgroundColor(Color.rgb(36,82,63));page.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        body=page;setContentView(sv);
    }
    private Button navBtn(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(10);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(MINT);b.setBackground(shape(PANEL,10));b.setOnClickListener(v->r.run());return b;}
    private void card(String title,String detail){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(16),dp(15),dp(16),dp(15));c.setBackground(shape(PANEL,18));c.addView(label(title,16,true,FG));TextView d=label(detail,13,false,MUTED);d.setLineSpacing(dp(3),1f);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);c.addView(d,p);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=dp(12);body.addView(c,cp);animate(c);}
    private void animate(View v){v.setAlpha(0f);v.setTranslationY(dp(9));v.animate().alpha(1f).translationY(0).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();}
    private void chat(){ startActivity(new Intent(this, ChatActivity.class)); }

    private void home(){
        screen("One mission. Your next ship. Every action tracked.");
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(1);hero.setPadding(dp(18),dp(19),dp(18),dp(19));hero.setBackground(shape(PANEL2,22));
        hero.addView(label("YOUR NEXT CHAPTER",10,true,MINT));TextView h=label("Get ship-ready.\nGet hired. Get onboard.",25,true,FG);h.setLineSpacing(dp(2),1f);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=dp(8);hero.addView(h,hp);
        TextView target=label("JOINING TARGET  ·  FEBRUARY 2027 ONWARD",11,true,GOLD);target.setPadding(0,dp(12),0,dp(12));hero.addView(target);
        hero.addView(btn("+ FIND & SAVE AN OPPORTUNITY",true,this::add));
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(-1, dp(50));
        refreshParams.topMargin = dp(10);
        body.addView(btn("↻ REFRESH SAVED JOB FEED", false, this::refreshJobFeed), refreshParams);
        card("DAILY REFRESH STATUS", dailyRefreshStatus());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(15);body.addView(hero,p);animate(hero);
        renderSavedJobFeed();
        gap(7);
        body.addView(label("YOUR JOB SEARCH",17,true,FG));gap(2);
        LinearLayout stats=new LinearLayout(this);stats.setOrientation(0);
        stat(stats,""+db.count(),"SAVED LEADS");stat(stats,""+db.countStatus("Applied"),"APPLIED");stat(stats,""+db.countStatus("Interview"),"INTERVIEWS");
        p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);body.addView(stats,p);
        pipelineChart();
        card("APPLICATIONS ALREADY IN YOUR TRACKER",db.countStatus("Applied")+" submitted applications, "+db.countStatus("Assessment")+" in assessment, and "+db.countStatus("Interview")+" interview-stage records. Open My Pipeline to see each employer and role. These are historical records, not live vacancy claims.");
        card("Your target roles","HOTEL DEPARTMENT  ·  Guest Services · Front Desk · Reception · Purser\n\nONBOARD RETAIL  ·  Retail Sales · Effy · Harding+ · Starboard · Park West");
        card("Next best move",db.count()==0?"Save your first genuine vacancy from an official cruise-line or retail employer portal. Add the source and application link so you can act quickly.":"Open My Pipeline, check the next follow-up, and move every live application to its correct stage.");
        body.addView(btn("OPEN MY APPLICATION PIPELINE",false,this::records),new LinearLayout.LayoutParams(-1,dp(50)));
        card("Your readiness checklist","Keep your CV, passport validity, CDC / STCW status, medical requirements and visa plan organised. Confirm current requirements and who pays before accepting an offer.");
        card("Recruitment rule","₹0 recruitment fee. Never pay for placement, an interview or a guaranteed job. A saved lead is not verified until its employer and recruitment channel are checked.");
        TextView foot=label("PRIVATE LOCAL MODE  ·  Your records stay on this phone.",10,true,MUTED);foot.setPadding(0,dp(16),0,0);body.addView(foot);
    }
    private void renderSavedJobFeed() {
        android.content.SharedPreferences prefs = getSharedPreferences("sailor_one_refresh", MODE_PRIVATE);
        String raw = prefs.getString("job_feed_json", "");
        if (raw.trim().isEmpty()) {
            card("SAVED JOBS FEED", "No live backend leads have been downloaded. The feed will show verified source records here after the secure backend and official-source scanner are connected.");
            return;
        }
        try {
            JSONArray leads = new JSONObject(raw).optJSONArray("data");
            if (leads == null || leads.length() == 0) {
                card("SAVED JOBS FEED", "The last successful backend sync returned no job leads. Check the scan history and source coverage before assuming there are no vacancies.");
                return;
            }
            card("SAVED JOBS FEED", leads.length() + " backend records received. Review the employer, role and source before saving an opportunity. A listing is not an application.");
            int shown = 0;
            for (int i = 0; i < leads.length() && shown < 10; i++) {
                JSONObject lead = leads.optJSONObject(i);
                if (lead == null) continue;
                String company = lead.optString("company", "").trim();
                String role = lead.optString("role", "").trim();
                String location = lead.optString("location", "").trim();
                String sourceUrl = lead.optString("source_url", "").trim();
                String applyUrl = lead.optString("apply_url", "").trim();
                if (company.isEmpty() || role.isEmpty() || !SailorApiConfig.isValidHttpsUrl(sourceUrl)) continue;

                LinearLayout item = new LinearLayout(this);
                item.setOrientation(1);
                item.setPadding(dp(15), dp(14), dp(15), dp(14));
                item.setBackground(shape(PANEL, 16));
                item.addView(label(role, 16, true, FG));
                item.addView(label(company, 13, true, MINT));
                StringBuilder details = new StringBuilder();
                if (!location.isEmpty()) details.append(location);
                String department = lead.optString("department", "").trim();
                if (!department.isEmpty()) {
                    if (details.length() > 0) details.append(" · ");
                    details.append(department);
                }
                String employment = lead.optString("employment_type", "").trim();
                if (!employment.isEmpty()) {
                    if (details.length() > 0) details.append("\n");
                    details.append(employment);
                }
                String compensation = lead.optString("compensation", "").trim();
                String currency = lead.optString("currency", "").trim();
                if (!compensation.isEmpty()) {
                    if (details.length() > 0) details.append("\n");
                    details.append("Compensation: ");
                    if (!currency.isEmpty()) details.append(currency).append(" ");
                    details.append(compensation);
                }
                String verified = lead.optString("last_verified_at", "").trim();
                if (!verified.isEmpty()) {
                    if (details.length() > 0) details.append("\n");
                    details.append("Source checked: ").append(verified);
                }
                JSONArray flags = lead.optJSONArray("integrity_flags");
                if (flags != null && flags.length() > 0) {
                    details.append("\nSource content warning: ").append(flags.length()).append(" integrity flag(s). Review carefully.");
                }
                TextView desc = label(details.toString(), 12, false, MUTED);
                desc.setPadding(0, dp(7), 0, dp(7));
                item.addView(desc);
                item.addView(btn("SAVE TO MY PIPELINE", true, () -> {
                    if (db.hasDuplicate(company, role, location, sourceUrl)) {
                        toast("This job is already in your pipeline. No duplicate was added.");
                        return;
                    }
                    String notes = "Imported from the Sailor One backend feed. Source last checked: "
                            + (verified.isEmpty() ? "not reported" : verified)
                            + (flags == null || flags.length() == 0 ? "" : "\nSource integrity flags require manual review.");
                    db.insert(company, role, department, lead.optString("cruise_line", ""),
                            location, sourceUrl, applyUrl, notes);
                    toast("Job saved to your local pipeline. No application was submitted.");
                    records();
                }), new LinearLayout.LayoutParams(-1, dp(46)));
                item.addView(btn("OPEN OFFICIAL SOURCE", false, () -> openHttpsUrl(sourceUrl)),
                        new LinearLayout.LayoutParams(-1, dp(44)));
                if (SailorApiConfig.isValidHttpsUrl(applyUrl)) {
                    item.addView(btn("OPEN APPLICATION PAGE", false, () -> openHttpsUrl(applyUrl)),
                            new LinearLayout.LayoutParams(-1, dp(44)));
                }
                LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(-1, -2);
                itemParams.topMargin = dp(10);
                body.addView(item, itemParams);
                shown++;
            }
            if (shown == 0) {
                card("SAVED JOBS FEED", "The backend returned records, but none had the required employer, role and valid HTTPS source fields. No unverified record was shown as a job.");
            } else if (leads.length() > shown) {
                card("MORE BACKEND LEADS", "Showing the first " + shown + " valid records. " + (leads.length() - shown) + " additional record(s) were not displayed in this dashboard view.");
            }
        } catch (Exception error) {
            card("SAVED JOBS FEED", "The last backend response could not be read safely. Existing local applications remain unchanged.");
        }
    }

    private void openHttpsUrl(String value) {
        if (!SailorApiConfig.isValidHttpsUrl(value)) {
            toast("This link is not a valid HTTPS address.");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(value)));
        } catch (Exception error) {
            toast("No browser is available to open this link.");
        }
    }

    private void refreshJobFeed() {
        android.content.SharedPreferences prefs = getSharedPreferences("sailor_one_refresh", MODE_PRIVATE);
        if (!new SailorApiClient().isConfigured()) {
            prefs.edit().putString("job_feed_status", "backend_not_configured").apply();
            home();
            toast("Job feed is not connected yet. A secure HTTPS backend must be configured before jobs can be refreshed.");
            return;
        }
        if (FirebaseApp.getApps(this).isEmpty()) {
            prefs.edit().putString("job_feed_status", "firebase_not_configured").apply();
            home();
            toast("Firebase is not configured in this installation. The offline pipeline is still available.");
            return;
        }
        FirebaseUser user;
        try {
            user = FirebaseAuth.getInstance(FirebaseApp.getInstance()).getCurrentUser();
        } catch (IllegalStateException unavailable) {
            prefs.edit().putString("job_feed_status", "firebase_unavailable").apply();
            home();
            toast("Secure account authentication is temporarily unavailable.");
            return;
        }
        if (user == null) {
            prefs.edit().putString("job_feed_status", "firebase_sign_in_required").apply();
            home();
            toast("Connect your secure account from Safety before syncing the job feed.");
            return;
        }

        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(DailyJobRefreshWorker.class)
                .setConstraints(constraints)
                .build();
        prefs.edit().putString("job_feed_status", "queued").apply();
        WorkManager.getInstance(this).enqueueUniqueWork(
                "sailor-one-manual-job-refresh",
                ExistingWorkPolicy.KEEP,
                request);
        home();
        toast("Job-feed sync queued. This downloads leads already stored by the backend; it does not start the separate cruise-site scanner.");
    }

    private String dailyRefreshStatus() {
        android.content.SharedPreferences prefs = getSharedPreferences("sailor_one_refresh", MODE_PRIVATE);
        long last = prefs.getLong("job_feed_last_success", 0L);
        long attempted = prefs.getLong("job_feed_last_attempt", 0L);
        String status = prefs.getString("job_feed_status", "scheduled_waiting_for_backend");
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault());
        String attemptLine = attempted == 0L ? "No refresh attempt has been recorded yet."
                : "Last attempt: " + format.format(new java.util.Date(attempted)) + ".";
        String statusLine;
        switch (status) {
            case "queued":
                statusLine = "Saved-feed sync is queued and waiting for Android's network constraints.";
                break;
            case "backend_not_configured":
                statusLine = "Secure backend URL is not configured.";
                break;
            case "firebase_not_configured":
                statusLine = "Firebase is not configured in this installation.";
                break;
            case "firebase_unavailable":
                statusLine = "Firebase authentication is temporarily unavailable.";
                break;
            case "firebase_sign_in_required":
                statusLine = "Sign-in is required before the saved feed can sync.";
                break;
            case "sync_timeout":
                statusLine = "The backend did not respond before the sync timeout.";
                break;
            case "success":
                statusLine = "Last feed sync completed successfully.";
                break;
            default:
                statusLine = "First successful sync is still pending configuration and authentication.";
                break;
        }
        if (last == 0L) {
            return "Daily on-device refresh is scheduled. " + statusLine + " " + attemptLine
                    + " External employer-site discovery is a separate backend process and is not claimed as live.";
        }
        String scanStatus = prefs.getString("job_scan_status", "not_reported");
        String scanSummary = prefs.getString("job_scan_summary", "");
        String scanFinished = prefs.getString("job_scan_finished_at", "");
        String scanLine = "not_reported".equals(scanStatus)
                ? "Backend discovery scan: no run history received yet."
                : "Backend discovery scan: " + scanStatus + " · " + prefs.getInt("job_scan_sources_checked", 0)
                    + " official sources · " + prefs.getInt("job_scan_new_jobs", 0) + " new jobs · " + scanFinished;
        return "Last saved-feed sync: " + format.format(new java.util.Date(last))
                + " · " + prefs.getInt("job_feed_count", 0)
                + " backend leads available. " + attemptLine + " " + statusLine + " " + scanLine
                + (scanSummary.isEmpty() ? "" : "\n" + scanSummary)
                + "\nThe phone sync reads backend leads; the backend scanner is a separate scheduled process.";
    }

    private void pipelineChart(){
        card("LIVE PIPELINE CHART","Application stages calculated directly from the records saved on this phone.");
        String[] stages={"Applied","Assessment","Interview","Offer","Joining","Other"};
        int applied=db.countStatus("Applied"),assessment=db.countStatus("Assessment"),interview=db.countStatus("Interview");
        int offer=db.countStatus("Offer"),joining=db.countStatus("Joining");
        int other=Math.max(0,db.count()-applied-assessment-interview-offer-joining);
        int[] values={applied,assessment,interview,offer,joining,other};
        int max=Math.max(1,db.count());
        for(int i=0;i<stages.length;i++){
            LinearLayout row=new LinearLayout(this);row.setOrientation(1);row.setPadding(dp(10),dp(7),dp(10),dp(7));
            LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.addView(label(stages[i],12,true,FG),new LinearLayout.LayoutParams(0,-2,1));
            heading.addView(label(String.valueOf(values[i]),12,true,MINT));row.addView(heading);
            android.widget.ProgressBar bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            bar.setMax(max);bar.setProgress(values[i]);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(37,65,53)));
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(7));bp.topMargin=dp(5);row.addView(bar,bp);
            body.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private void emailActivity(){
        screen("Recruitment activity found in your connected Gmail mailbox");
        card("GMAIL SNAPSHOT · 25 DECEMBER 2026","Read-only snapshot from the connected Gmail mailbox. Recruitment messages are summarised below. OTPs, passwords, login links and other security messages are deliberately excluded. This is an imported snapshot, not live Gmail synchronisation yet.");
        card("Royal Caribbean · Guest Services","Application receipt email found · 23 Dec 2026. Status: Applied / acknowledgement received.");
        card("Royal Caribbean · Shore Excursions","Application receipt email found · 24 Dec 2026. Status: Applied / acknowledgement received.");
        card("MSC Cruises · Guest Service Agent","Application receipt email found · 20 Dec 2026. Status: Applied / acknowledgement received.");
        card("MSC Cruises · Bike Leader","Application receipt email found · 24 Dec 2026. Status: Applied / acknowledgement received.");
        card("MSC Cruises · Cruise Ambassador","User-confirmed submission · 25 Dec 2026. No matching acknowledgement found in the mailbox snapshot yet. Do not submit a duplicate.");
        card("Explora Journeys · Assistant Retail Manager","Application receipt email found · 23 Dec 2026. Status: Applied / acknowledgement received.");
        card("Costa Cruises · Shop Supervisor","CruiseCareers confirmation found · 24 Dec 2026. Status: Applied / submission confirmed.");
        card("EFFY Jewelry · Jewelry Specialists / Brand Ambassadors","Application receipt email found · 24 Dec 2026. Status: Applied / acknowledgement received.");
        card("EFFY Jewelry · Luxury Retail Associates / Brand Ambassadors","Separate application receipt email found · 24 Dec 2026. Status: Applied / acknowledgement received.");
        card("Harding Brothers · Onboard Retail","Application acknowledgement found · 24 Dec 2026. Status: Under review; recruitment email describes a next assessment step.");
        card("CruiseCareers / CSSI · Assessment","Assessment-completion email found · 24 Dec 2026. This confirms an assessment milestone, not a role-specific job application.");
        card("Park West Gallery · Shipboard Sales","Recruiter replied · 24 Dec 2026. Applicants must use the employer's ATS. This reply is not proof that an application was submitted.");
        card("ROHI Global Services · Guest Relations","Interview recorded in your tracker for 10 May 2027 at 10:00 AM. An earlier-slot request was sent on 21 Dec 2026.");
        card("Air Borne Recruiting · Candidate registration","Registration acknowledgement found · 20 Dec 2026. This is a recruiter registration, not a confirmed employer application.");
        card("Live sync status","The backend now supports owner-authorised Gmail read-only connection and recent recruitment-mail sync. Connect only after the private HTTPS backend is configured. Your existing snapshot remains available offline.");
        body.addView(btn("CONNECT GMAIL · READ-ONLY",true,this::connectGmail),new LinearLayout.LayoutParams(-1,dp(50)));
        body.addView(btn("CHECK GMAIL CONNECTION",false,this::checkGmailConnection),new LinearLayout.LayoutParams(-1,dp(48)));
        body.addView(btn("SYNC RECENT RECRUITMENT EMAILS",false,this::syncGmail),new LinearLayout.LayoutParams(-1,dp(48)));
        body.addView(btn("DISCONNECT GMAIL",false,this::confirmDisconnectGmail),new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout reviewTarget = body;
        Button refreshReview = btn("REFRESH MAIL EVIDENCE & REVIEW QUEUE", false, () -> {});
        reviewTarget.addView(refreshReview, new LinearLayout.LayoutParams(-1, dp(50)));
        final int reviewStart = reviewTarget.getChildCount();
        refreshReview.setOnClickListener(v -> {
            if (body != reviewTarget) return;
            while (reviewTarget.getChildCount() > reviewStart) {
                reviewTarget.removeViewAt(reviewStart);
            }
            loadMailReview(reviewTarget);
        });
        loadMailReview(reviewTarget);
    }

    private FirebaseUser gmailUser() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            toast("Firebase is not configured on this build.");
            return null;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) toast("Sign in to your private Sailor One workspace first.");
        return user;
    }

    private void connectGmail() {
        SailorApiClient api = new SailorApiClient();
        if (!api.isConfigured()) {
            toast("Secure HTTPS backend URL is not configured. Offline email snapshot remains available.");
            return;
        }
        FirebaseUser user = gmailUser();
        if (user == null) return;
        api.getGmailOAuthStart(user, new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                String url = response.optString("authorization_url", "");
                if (url.isEmpty() || !url.startsWith("https://accounts.google.com/")) {
                    toast("Backend did not return a valid Google authorization link.");
                    return;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    toast("Complete Google consent in your browser, then return here and check connection status.");
                } catch (Exception error) {
                    toast("Could not open the secure Google consent page.");
                }
            }
            @Override public void onError(String message) { toast(message); }
        });
    }

    private void checkGmailConnection() {
        FirebaseUser user = gmailUser();
        if (user == null) return;
        new SailorApiClient().getGmailOAuthStatus(user, new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                if (body == null) return;
                String status = response.optString("status", "unknown");
                String mailbox = response.optString("mailbox", "Not connected");
                String lastSync = response.optString("last_synced_at", "Never");
                card("GMAIL CONNECTION", "Status: " + status + "\nMailbox: " + mailbox
                        + "\nLast sync: " + lastSync
                        + "\nPermission: " + response.optString("scope", "Not granted"));
            }
            @Override public void onError(String message) { toast(message); }
        });
    }

    private void syncGmail() {
        FirebaseUser user = gmailUser();
        if (user == null) return;
        LinearLayout target = body;
        new SailorApiClient().syncGmail(user, new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                if (body != target) return;
                String summary = "Scanned: " + response.optInt("scanned")
                        + " · New: " + response.optInt("inserted")
                        + " · Failed: " + response.optInt("failed")
                        + "\nPartial: " + response.optBoolean("partial");
                card("GMAIL SYNC RESULT", summary);
                toast("Gmail evidence sync completed. No email was sent or modified.");
                emailActivity();
            }
            @Override public void onError(String message) {
                if (body == target) card("GMAIL SYNC NOT COMPLETED", message);
            }
        });
    }

    private void confirmDisconnectGmail() {
        new AlertDialog.Builder(this)
                .setTitle("Disconnect Gmail?")
                .setMessage("This removes the encrypted refresh token from the Sailor One backend. Existing imported email evidence remains in your tracker.")
                .setPositiveButton("DISCONNECT", (dialog, which) -> {
                    FirebaseUser user = gmailUser();
                    if (user == null) return;
                    new SailorApiClient().disconnectGmail(user, new SailorApiClient.Callback() {
                        @Override public void onSuccess(JSONObject response) {
                            toast("Gmail disconnected. Existing evidence was preserved.");
                            emailActivity();
                        }
                        @Override public void onError(String message) { toast(message); }
                    });
                })
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private void loadMailReview(LinearLayout target) {
        if (!new SailorApiClient().isConfigured()) {
            if (body == target) card("Live mail connection","Secure backend URL is not configured. The dated Gmail snapshot above remains available; no live mailbox access is claimed.");
            return;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            if (body == target) card("Live mail connection","Sign in to the private Sailor One workspace to view synced evidence.");
            return;
        }
        SailorApiClient api = new SailorApiClient();
        api.getMailEvidence(user, new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                if (body != target) return;
                JSONArray rows = response.optJSONArray("data");
                if (rows == null || rows.length() == 0) {
                    card("Synced mail evidence","No Gmail messages have been synced to this workspace yet. Gmail OAuth consent and the read-only sync worker are still required.");
                    return;
                }
                card("SYNCED GMAIL EVIDENCE", rows.length() + " stored message records. Duplicate message IDs are ignored; email text is retained as evidence, not instructions.");
                for (int i=0;i<rows.length();i++) {
                    JSONObject item=rows.optJSONObject(i); if(item==null) continue;
                    String subject=item.optString("subject","(No subject)");
                    String detail=item.optString("sender","Unknown sender")+" · "+item.optString("received_at","Date unavailable")
                            +"\n"+item.optString("classification","general")+"\n"+item.optString("snippet","");
                    card(subject,detail);
                }
            }
            @Override public void onError(String message) {
                if (body == target) card("Mail evidence unavailable",message);
            }
        });
        api.getMailProposals(user, new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                if (body != target) return;
                JSONArray rows=response.optJSONArray("data");
                if(rows==null || rows.length()==0) {
                    card("APPLICATION UPDATE REVIEW","No pending email-based status changes. Nothing is changed automatically.");
                    return;
                }
                card("PENDING APPLICATION UPDATES",rows.length()+" proposed changes need your review. Approval records the evidence in application history.");
                for(int i=0;i<rows.length();i++) {
                    JSONObject item=rows.optJSONObject(i); if(item==null) continue;
                    String id=item.optString("id","");
                    String title=item.optString("employer","Employer")+" · "+item.optString("role","Role");
                    String detail="Current: "+item.optString("current_status","unknown")+"\nProposed: "+item.optString("proposed_status","unknown")
                            +"\nFrom: "+item.optString("sender","Unknown sender")
                            +"\nReceived: "+item.optString("received_at","Date unavailable")
                            +"\nEvidence: "+item.optString("subject","Email")+" · "+item.optString("classification","general")
                            +"\nExcerpt: "+item.optString("snippet","No excerpt available")
                            +"\nConfidence: "+item.optString("confidence","n/a");
                    card(title,detail);
                    if(!id.isEmpty()) {
                        body.addView(btn("APPROVE THIS STATUS UPDATE",false,()->approveMailProposal(user,id,target)),
                                new LinearLayout.LayoutParams(-1,dp(46)));
                        body.addView(btn("REJECT THIS PROPOSAL",false,()->rejectMailProposal(user,id,target)),
                                new LinearLayout.LayoutParams(-1,dp(46)));
                    }
                }
            }
            @Override public void onError(String message) {
                if (body == target) card("Review queue unavailable",message);
            }
        });
    }

    private void rejectMailProposal(FirebaseUser user,String proposalId,LinearLayout target) {
        new SailorApiClient().rejectMailProposal(user,proposalId,new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                if(body!=target) return;
                toast("Proposal rejected. Application history remains unchanged.");
                loadMailReview(target);
            }
            @Override public void onError(String message) {
                if(body==target) toast("Proposal was not rejected: "+message);
            }
        });
    }

    private void approveMailProposal(FirebaseUser user,String proposalId,LinearLayout target) {
        new SailorApiClient().approveMailProposal(user,proposalId,new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                if(body!=target) return;
                toast("Approved. Application history has been updated.");
                loadMailReview(target);
            }
            @Override public void onError(String message) {
                if(body==target) toast("Update was not applied: "+message);
            }
        });
    }

    private void stat(LinearLayout row,String value,String caption){LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(11),dp(12),dp(7),dp(12));box.setBackground(shape(PANEL,14));box.addView(label(value,23,true,GREEN));box.addView(label(caption,9,true,MUTED));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),0,dp(3),0);row.addView(box,p);}
    private EditText input(String hint,int type){EditText e=new EditText(this);e.setHint(hint);e.setTextColor(Color.rgb(24,43,35));e.setHintTextColor(Color.rgb(119,145,132));e.setTextSize(15);e.setSingleLine(type!= (InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE));e.setInputType(type);return e;}
    private void add(){
        LinearLayout f=new LinearLayout(this);f.setOrientation(1);f.setPadding(dp(12),dp(3),dp(12),dp(3));
        EditText company=input("Employer / cruise line *",InputType.TYPE_CLASS_TEXT);
        EditText role=input("Role title *",InputType.TYPE_CLASS_TEXT);
        EditText dept=input("Department (Hotel / Guest Services / Retail)",InputType.TYPE_CLASS_TEXT);
        EditText brand=input("Cruise line / retail brand",InputType.TYPE_CLASS_TEXT);
        EditText location=input("Ship / joining port / location",InputType.TYPE_CLASS_TEXT);
        EditText source=input("Official vacancy source URL",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText apply=input("Direct application URL",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText closing=input("Closing date / follow-up date",InputType.TYPE_CLASS_TEXT);
        EditText notes=input("Contact name, requirements and notes",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText[] es={company,role,dept,brand,location,source,apply,closing,notes};
        for(EditText e:es){f.addView(e,new LinearLayout.LayoutParams(-1,dp(58)));}
        ScrollView sc=new ScrollView(this);sc.addView(f);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Save your opportunity").setView(sc).setNegativeButton("CANCEL",null).setPositiveButton("SAVE LEAD",(d,w)->{
            String companyValue=company.getText().toString().trim();
            String roleValue=role.getText().toString().trim();
            String locationValue=location.getText().toString().trim();
            String sourceValue=source.getText().toString().trim();
            String applyValue=apply.getText().toString().trim();
            if(companyValue.isEmpty()||roleValue.isEmpty()){toast("Employer and role are required.");return;}
            if(!sourceValue.isEmpty()&&!SailorApiConfig.isValidHttpsUrl(sourceValue)){toast("Source URL must be a complete HTTPS address, for example https://careers.example.com/jobs.");return;}
            if(!applyValue.isEmpty()&&!SailorApiConfig.isValidHttpsUrl(applyValue)){toast("Application URL must be a complete HTTPS address.");return;}
            if(db.hasDuplicate(companyValue,roleValue,locationValue,sourceValue)){toast("This opportunity already appears in your pipeline. No duplicate was added.");return;}
            db.insert(companyValue,roleValue,dept.getText().toString(),brand.getText().toString(),locationValue,sourceValue,applyValue,closing.getText().toString()+"\n"+notes.getText().toString());
            toast("Opportunity saved to your private pipeline.");records();
        }).create();dialog.show();
    }
    private void records(){
        screen("Your personal opportunity and application pipeline");
        body.addView(btn("+ SAVE A NEW OPPORTUNITY",true,this::add),new LinearLayout.LayoutParams(-1,dp(50)));
        String[] stages={"Interested","Researching","Registered","Enquiry","Applied","Assessment","Interview","Offer","Joining","Hired","Rejected","Withdrawn"};
        Cursor c=db.all();if(!c.moveToFirst()){card("Your pipeline is ready","No saved opportunities yet. Start with official Hotel Department or onboard retail vacancies.");c.close();return;}
        do{
            long id=c.getLong(c.getColumnIndexOrThrow("id"));
            String company=c.getString(c.getColumnIndexOrThrow("company")),role=c.getString(c.getColumnIndexOrThrow("role")),status=c.getString(c.getColumnIndexOrThrow("status"));
            String dept=c.getString(c.getColumnIndexOrThrow("department")),brand=c.getString(c.getColumnIndexOrThrow("cruise_line")),loc=c.getString(c.getColumnIndexOrThrow("location"));
            String notes=c.getString(c.getColumnIndexOrThrow("notes")),src=c.getString(c.getColumnIndexOrThrow("source_url")),apply=c.getString(c.getColumnIndexOrThrow("apply_url"));
            LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(15),dp(14),dp(15),dp(14));box.setBackground(shape(PANEL,17));
            box.addView(label(status.toUpperCase(),10,true,GREEN));box.addView(label(company,18,true,FG));box.addView(label(role,14,true,MINT));
            String detail=(dept.isEmpty()?"":dept+"  ·  ")+(brand.isEmpty()?"":brand+"\n")+(loc.isEmpty()?"":loc+"\n")+(notes.isEmpty()?"":notes);
            TextView desc=label(detail,12,false,MUTED);desc.setPadding(0,dp(6),0,dp(3));box.addView(desc);
            if(!src.isEmpty())box.addView(label("SOURCE  "+src,10,false,MUTED));
            if(!apply.isEmpty())box.addView(label("APPLY  "+apply,10,true,MINT));
            LinearLayout actions=new LinearLayout(this);actions.setPadding(0,dp(8),0,0);
            actions.addView(btn("UPDATE STAGE",false,()->status(id,stages)),new LinearLayout.LayoutParams(-1,dp(46)));box.addView(actions);
            box.addView(btn("EDIT DETAILS",false,()->editOpportunity(id,company,role,dept,brand,loc,src,apply,notes)),
                    new LinearLayout.LayoutParams(-1,dp(44)));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(11);body.addView(box,p);animate(box);
        }while(c.moveToNext());c.close();
        gap(8);body.addView(btn("EXPORT MY BACKUP",false,this::exportBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("IMPORT LOCAL BACKUP · MERGE ONLY",false,this::importBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("BACK UP TO MY PRIVATE CLOUD",false,this::confirmCloudBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("RESTORE FROM MY PRIVATE CLOUD",false,this::restoreCloudBackup),new LinearLayout.LayoutParams(-1,dp(50)));
    }
    private void editOpportunity(long id,String oldCompany,String oldRole,String oldDepartment,String oldBrand,
                                 String oldLocation,String oldSource,String oldApply,String oldNotes){
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(1);
        form.setPadding(dp(12),dp(3),dp(12),dp(3));
        EditText company=input("Employer / cruise line *",InputType.TYPE_CLASS_TEXT);company.setText(oldCompany);
        EditText role=input("Role title *",InputType.TYPE_CLASS_TEXT);role.setText(oldRole);
        EditText department=input("Department",InputType.TYPE_CLASS_TEXT);department.setText(oldDepartment);
        EditText brand=input("Cruise line / retail brand",InputType.TYPE_CLASS_TEXT);brand.setText(oldBrand);
        EditText location=input("Ship / joining port / location",InputType.TYPE_CLASS_TEXT);location.setText(oldLocation);
        EditText source=input("Official vacancy source URL (HTTPS)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);source.setText(oldSource);
        EditText apply=input("Direct application URL (HTTPS)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);apply.setText(oldApply);
        EditText notes=input("Notes and follow-up details",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);notes.setText(oldNotes);
        EditText[] fields={company,role,department,brand,location,source,apply,notes};
        for(EditText field:fields) form.addView(field,new LinearLayout.LayoutParams(-1,dp(58)));
        ScrollView scroller=new ScrollView(this);scroller.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(this)
                .setTitle("Edit opportunity details")
                .setMessage("Saving changes keeps the existing application stage and record. No application is submitted.")
                .setView(scroller)
                .setNegativeButton("CANCEL",null)
                .setPositiveButton("SAVE CHANGES",(d,w)->{
                    String companyValue=company.getText().toString().trim();
                    String roleValue=role.getText().toString().trim();
                    String locationValue=location.getText().toString().trim();
                    String sourceValue=source.getText().toString().trim();
                    String applyValue=apply.getText().toString().trim();
                    if(companyValue.isEmpty()||roleValue.isEmpty()){
                        toast("Employer and role are required.");return;
                    }
                    if(!sourceValue.isEmpty()&&!SailorApiConfig.isValidHttpsUrl(sourceValue)){
                        toast("Source URL must be a complete HTTPS address.");return;
                    }
                    if(!applyValue.isEmpty()&&!SailorApiConfig.isValidHttpsUrl(applyValue)){
                        toast("Application URL must be a complete HTTPS address.");return;
                    }
                    if(db.hasDuplicateExcept(id,companyValue,roleValue,locationValue,sourceValue)){
                        toast("Another pipeline record already has these employer, role, location and source details.");return;
                    }
                    if(!db.updateOpportunity(id,companyValue,roleValue,department.getText().toString(),
                            brand.getText().toString(),locationValue,sourceValue,applyValue,notes.getText().toString())){
                        toast("No changes were saved. The existing record remains unchanged.");return;
                    }
                    toast("Opportunity details updated. Its existing stage was preserved.");
                    records();
                }).create();
        dialog.show();
    }
    private void status(long id,String[] stages){new AlertDialog.Builder(this).setTitle("Move application to stage").setItems(stages,(d,n)->{db.status(id,stages[n]);records();}).show();}
    private void safety(){
        screen("Protect your money, documents and joining plan");
        card("NON-NEGOTIABLE  ·  ₹0 FEES","Do not pay a recruiter or intermediary for placement, registration, interview, processing or a guaranteed job.");
        card("Verify the employer","Start from the cruise line or retail employer's official careers portal. Confirm that any recruiter is named by the employer. A WhatsApp message or personal email is not proof.");
        card("Verify Indian recruitment","Check the agency's current RPSL licence and exact legal name through the Directorate General of Shipping's official website. Do not rely on a screenshot sent by an agent.");
        card("Check the written offer","Confirm employer, vessel, role, department, contract length, pay currency, deductions, joining port, travel, visa, medical, training payer and zero-fee terms in writing.");
        card("Protect your identity","Do not store passport numbers, OTPs, bank details or identity-document scans in vacancy notes. Share documents only through a verified official process.");
        card("CDC · STCW · medical · visa","Confirm current requirements and who pays each cost with the employer and relevant authority. Requirements and charges can change; this app does not perform government-register checks.");
        card("Official reference","Directorate General of Shipping, India\nhttps://www.dgshipping.gov.in/");
        card("Backup reminder","Export your JSON backup regularly. It may contain personal job-search notes and links, so keep the file private.");
        gap(8);
        body.addView(btn("CONNECT SECURE ACCOUNT",false,this::connectSecureAccount),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("BACK UP TO MY PRIVATE CLOUD",false,this::confirmCloudBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("RESTORE FROM MY PRIVATE CLOUD",false,this::restoreCloudBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        card("Secure account status","Optional Firebase sign-in is user-triggered. It creates or reuses an anonymous Firebase identity and does not upload your local job records.");
    }
    private void confirmCloudBackup(){
        if(FirebaseApp.getApps(this).isEmpty()){
            toast("Firebase is not configured on this installation. Your local backup remains available.");
            return;
        }
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null){
            new AlertDialog.Builder(this).setTitle("Connect your secure account first")
                .setMessage("Use CONNECT SECURE ACCOUNT on this screen. Cloud backup requires Firebase sign-in and the Anonymous provider enabled in your Firebase project.")
                .setPositiveButton("OK",null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Back up your pipeline to Firebase?")
            .setMessage("This merges your saved employer names, roles, application stages, dates, source/application links and notes with the previous cloud snapshot. Cloud-only applications are preserved; matching records use the current local version. It does not upload chat transcripts or identity-document numbers. Anonymous sign-in may not be recoverable after app data is cleared or the app is reinstalled; do not rely on cloud backup alone. Keep a local JSON export too. Anyone with access to this Firebase account can access the backup.")
            .setNegativeButton("CANCEL",null)
            .setPositiveButton("BACK UP NOW",(dialog,which)->uploadCloudBackup(user))
            .show();
    }
    private void uploadCloudBackup(FirebaseUser user){
        try{
            JSONArray localOpportunities=new JSONArray();
            Cursor cursor=db.all();
            try{
                while(cursor.moveToNext()){
                    JSONObject item=new JSONObject();
                    String[] columns={"id","company","role","department","cruise_line","location","source_url","apply_url","status","notes","created_at"};
                    for(String column:columns){
                        int index=cursor.getColumnIndexOrThrow(column);
                        if("created_at".equals(column)) item.put(column,cursor.getLong(index));
                        else item.put(column,cursor.getString(index));
                    }
                    localOpportunities.put(item);
                }
            }finally{cursor.close();}
            String path="users/"+user.getUid()+"/private/snapshot";
            FirebaseFirestore.getInstance().document(path).get()
                .addOnSuccessListener(previous->{
                    try{
                        JSONArray merged=new JSONArray();
                        Set<String> seen=new HashSet<>();
                        // Local versions are added first so current local stages win for duplicates.
                        appendUniqueOpportunities(merged,seen,localOpportunities);
                        if(previous.exists()){
                            String previousPayload=previous.getString("payload");
                            Long previousCount=previous.getLong("record_count");
                            if(previousPayload==null||previousPayload.getBytes(StandardCharsets.UTF_8).length>700*1024){
                                toast("Cloud backup was not overwritten: the previous snapshot could not be safely read.");
                                return;
                            }
                            JSONObject previousRoot=new JSONObject(previousPayload);
                            JSONArray previousItems=previousRoot.optJSONArray("opportunities");
                            if(previousRoot.optInt("format_version",-1)!=1||previousItems==null||previousItems.length()>5000
                                ||previousCount==null||previousCount.longValue()!=previousItems.length()){
                                toast("Cloud backup was not overwritten: the previous snapshot failed validation.");
                                return;
                            }
                            appendUniqueOpportunities(merged,seen,previousItems);
                        }
                        if(merged.length()>5000){
                            toast("Cloud backup stopped: the merged pipeline exceeds 5,000 records. Existing cloud data was preserved.");
                            return;
                        }
                        JSONObject snapshot=new JSONObject();
                        snapshot.put("format_version",1);
                        snapshot.put("exported_at",System.currentTimeMillis());
                        snapshot.put("opportunities",merged);
                        String payload=snapshot.toString();
                        if(payload.getBytes(StandardCharsets.UTF_8).length>700*1024){
                            toast("Cloud backup stopped: the merged pipeline is too large. Existing cloud data was preserved.");
                            return;
                        }
                        Map<String,Object> document=new HashMap<>();
                        document.put("format_version",1);
                        document.put("record_count",merged.length());
                        document.put("payload",payload);
                        document.put("updated_at",FieldValue.serverTimestamp());
                        FirebaseFirestore.getInstance().document(path).set(document)
                            .addOnSuccessListener(unused->toast("Cloud backup merged. "+merged.length()+" records retained; local applications were not deleted."))
                            .addOnFailureListener(error->new AlertDialog.Builder(this)
                                .setTitle("Cloud backup unavailable")
                                .setMessage("Your local records are safe. Firebase did not accept the merged backup. Existing cloud data was not changed.")
                                .setPositiveButton("OK",null).show());
                    }catch(Exception error){
                        toast("Cloud backup merge failed safely. The previous cloud snapshot was not overwritten.");
                    }
                })
                .addOnFailureListener(error->new AlertDialog.Builder(this)
                    .setTitle("Cloud backup unavailable")
                    .setMessage("Could not read the previous cloud snapshot, so Sailor One did not overwrite it. Your local records remain safe.")
                    .setPositiveButton("OK",null).show());
        }catch(Exception error){
            toast("Could not prepare cloud backup. Your local records remain unchanged.");
        }
    }
    private void appendUniqueOpportunities(JSONArray target,Set<String> seen,JSONArray source) throws Exception{
        for(int i=0;i<source.length();i++){
            JSONObject item=source.optJSONObject(i);
            if(item==null) continue;
            String company=item.optString("company","").trim();
            String role=item.optString("role","").trim();
            String location=item.optString("location","").trim();
            if(company.isEmpty()||role.isEmpty()) continue;
            String key=company.toLowerCase(java.util.Locale.ROOT)+"|"+role.toLowerCase(java.util.Locale.ROOT)+"|"+location.toLowerCase(java.util.Locale.ROOT);
            if(seen.add(key)) target.put(item);
        }
    }
    private void restoreCloudBackup(){
        if(FirebaseApp.getApps(this).isEmpty()){
            toast("Firebase is not configured on this installation. Your local records are unchanged.");
            return;
        }
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null){
            new AlertDialog.Builder(this).setTitle("Connect your secure account first")
                .setMessage("Sign in with the same Firebase account used when the backup was created.")
                .setPositiveButton("OK",null).show();
            return;
        }
        FirebaseFirestore.getInstance().document("users/"+user.getUid()+"/private/snapshot").get()
            .addOnSuccessListener(snapshot->{
                if(!snapshot.exists()){
                    toast("No cloud backup was found for this account.");
                    return;
                }
                String payload=snapshot.getString("payload");
                if(payload==null||payload.getBytes(StandardCharsets.UTF_8).length>700*1024){
                    toast("Cloud backup is missing or exceeds the supported size. Local records were not changed.");
                    return;
                }
                try{
                    JSONObject root=new JSONObject(payload);
                    if(root.optInt("format_version",-1)!=1){
                        toast("This backup version is not supported. Local records were not changed.");
                        return;
                    }
                    JSONArray items=root.optJSONArray("opportunities");
                    Long declaredCount=snapshot.getLong("record_count");
                    if(items==null||items.length()>5000||declaredCount==null||declaredCount.longValue()!=items.length()){
                        toast("Backup data is invalid, incomplete or too large. Local records were not changed.");
                        return;
                    }
                    for(int i=0;i<items.length();i++){
                        JSONObject item=items.optJSONObject(i);
                        if(item==null||item.optString("company").trim().isEmpty()||item.optString("role").trim().isEmpty()){
                            toast("Backup contains an invalid opportunity. Local records were not changed.");
                            return;
                        }
                    }
                    new AlertDialog.Builder(this).setTitle("Merge cloud pipeline safely?")
                        .setMessage("The cloud backup contains "+items.length()+" records. Sailor One will ADD missing records only. Existing local applications will never be deleted or overwritten. Duplicate employer / role / location entries will be skipped.")
                        .setNegativeButton("CANCEL",null)
                        .setPositiveButton("ADD MISSING RECORDS",(dialog,which)->{
                            try{
                                int added=db.mergeFromBackup(items);
                                toast(added+" new records added. Existing applications were preserved.");
                                home();
                            }catch(Exception error){
                                toast("Restore failed. Existing local applications were not deleted.");
                            }
                        }).show();
                }catch(Exception error){
                    toast("Cloud backup could not be read. Local records were not changed.");
                }
            })
            .addOnFailureListener(error->new AlertDialog.Builder(this)
                .setTitle("Cloud restore unavailable")
                .setMessage("Your local records were not changed. Check your connection, Firestore setup and sign-in account.")
                .setPositiveButton("OK",null).show());
    }
    private void connectSecureAccount(){
        if(com.google.firebase.FirebaseApp.getApps(this).isEmpty()){
            toast("Firebase is not configured on this installation.");
            return;
        }
        try{
            FirebaseAuth auth=FirebaseAuth.getInstance();
            FirebaseUser existing=auth.getCurrentUser();
            if(existing!=null){
                verifyAndShowOwnerId(existing);
                return;
            }
            auth.signInAnonymously().addOnCompleteListener(this,task->{
                if(task.isSuccessful()&&auth.getCurrentUser()!=null){
                    verifyAndShowOwnerId(auth.getCurrentUser());
                }else{
                    new AlertDialog.Builder(this)
                        .setTitle("Secure sign-in unavailable")
                        .setMessage("Enable the Anonymous sign-in provider in Firebase Console for the sailor-one project, then try again. No job data was uploaded.")
                        .setPositiveButton("OK",null).show();
                }
            });
        }catch(Exception error){
            toast("Secure sign-in could not start. No job data was uploaded.");
        }
    }
    private void verifyAndShowOwnerId(FirebaseUser user){
        user.getIdToken(true).addOnCompleteListener(this,task->{
            if(!task.isSuccessful()||task.getResult()==null||task.getResult().getToken()==null){
                toast("Firebase identity exists, but its ID token could not be refreshed.");
                return;
            }
            String uid=user.getUid();
            new AlertDialog.Builder(this)
                .setTitle("Secure identity ready")
                .setMessage("Your Firebase owner ID is ready. Copy it into the private backend setting SAILOR_ONE_OWNER_FIREBASE_UID when backend hosting is configured. Do not paste it into public chats or code.")
                .setPositiveButton("COPY OWNER ID",(dialog,which)->{
                    android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                    if(clipboard!=null){
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Sailor One owner ID",uid));
                        toast("Owner ID copied. Keep it private.");
                    }
                })
                .setNegativeButton("CLOSE",null).show();
        });
    }
    private void importBackup(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        startActivityForResult(intent,RESTORE_BACKUP);
    }
    private void exportBackup(){
        try{JSONArray arr=new JSONArray();Cursor c=db.all();while(c.moveToNext()){JSONObject o=new JSONObject();String[] cols={"id","company","role","department","cruise_line","location","source_url","apply_url","status","notes","created_at"};for(String k:cols)o.put(k,c.getString(c.getColumnIndexOrThrow(k)));arr.put(o);}c.close();JSONObject root=new JSONObject();root.put("app","Sailor One");root.put("format_version",1);root.put("opportunities",arr);backupJson=root.toString(2);
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,"sailor-one-backup.json");startActivityForResult(i,BACKUP);
        }catch(Exception e){toast("Could not prepare backup.");}
    }
    @Override protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(req==BACKUP&&res==RESULT_OK&&data!=null&&backupJson!=null){
            try(OutputStream output=getContentResolver().openOutputStream(data.getData())){
                if(output==null) throw new IllegalStateException("Could not open backup destination");
                output.write(backupJson.getBytes(StandardCharsets.UTF_8));
                toast("Backup exported. Keep this file safe before changing app installations.");
            }catch(Exception error){toast("Backup export failed.");}
            backupJson=null;
            return;
        }
        if(req==RESTORE_BACKUP&&res==RESULT_OK&&data!=null&&data.getData()!=null){
            try(InputStream input=getContentResolver().openInputStream(data.getData());
                ByteArrayOutputStream output=new ByteArrayOutputStream()){
                if(input==null) throw new IllegalStateException("Could not open backup file");
                byte[] buffer=new byte[8192];int total=0,read;
                while((read=input.read(buffer))!=-1){
                    total+=read;
                    if(total>700*1024) throw new IllegalArgumentException("Backup exceeds 700 KB");
                    output.write(buffer,0,read);
                }
                JSONObject root=new JSONObject(output.toString("UTF-8"));
                JSONArray items=root.optJSONArray("opportunities");
                if(root.optInt("format_version",-1)!=1||items==null||items.length()>5000)
                    throw new IllegalArgumentException("Unsupported or invalid backup");
                for(int i=0;i<items.length();i++){
                    JSONObject item=items.optJSONObject(i);
                    if(item==null||item.optString("company").trim().isEmpty()||item.optString("role").trim().isEmpty())
                        throw new IllegalArgumentException("Backup contains an invalid application");
                }
                int added=db.mergeFromBackup(items);
                toast(added+" missing records imported. Existing applications were preserved.");
                records();
            }catch(Exception error){
                new AlertDialog.Builder(this).setTitle("Backup import stopped safely")
                    .setMessage("The file could not be validated. No existing application was deleted or overwritten.")
                    .setPositiveButton("OK",null).show();
            }
        }
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private static final class LocalDb extends SQLiteOpenHelper{
        LocalDb(Activity a){super(a,"sailor_one_local.db",null,2);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE opportunities(id INTEGER PRIMARY KEY AUTOINCREMENT,company TEXT NOT NULL,role TEXT NOT NULL,department TEXT,cruise_line TEXT,location TEXT,source_url TEXT,apply_url TEXT,status TEXT NOT NULL DEFAULT 'Interested',notes TEXT,created_at INTEGER NOT NULL)");}
        public void onUpgrade(SQLiteDatabase d,int o,int n){}
        boolean hasDuplicate(String co,String ro,String lo,String so){
            Cursor existing=getReadableDatabase().rawQuery(
                    "SELECT 1 FROM opportunities WHERE lower(trim(company))=lower(trim(?)) AND lower(trim(role))=lower(trim(?)) AND lower(trim(COALESCE(location,'')))=lower(trim(?)) AND lower(trim(COALESCE(source_url,'')))=lower(trim(?)) LIMIT 1",
                    new String[]{co,ro,lo,so});
            boolean found=existing.moveToFirst();existing.close();return found;
        }
        boolean hasDuplicateExcept(long id,String co,String ro,String lo,String so){
            Cursor existing=getReadableDatabase().rawQuery(
                    "SELECT 1 FROM opportunities WHERE id<>? AND lower(trim(company))=lower(trim(?)) AND lower(trim(role))=lower(trim(?)) AND lower(trim(COALESCE(location,'')))=lower(trim(?)) AND lower(trim(COALESCE(source_url,'')))=lower(trim(?)) LIMIT 1",
                    new String[]{String.valueOf(id),co,ro,lo,so});
            boolean found=existing.moveToFirst();existing.close();return found;
        }
        boolean updateOpportunity(long id,String co,String ro,String de,String li,String lo,String so,String ap,String no){
            ContentValues values=new ContentValues();
            values.put("company",co.trim());values.put("role",ro.trim());values.put("department",de.trim());
            values.put("cruise_line",li.trim());values.put("location",lo.trim());values.put("source_url",so.trim());
            values.put("apply_url",ap.trim());values.put("notes",no.trim());
            return getWritableDatabase().update("opportunities",values,"id=?",new String[]{String.valueOf(id)})==1;
        }
        void insert(String co,String ro,String de,String li,String lo,String so,String ap,String no){insertWithStatus(co,ro,de,li,lo,so,ap,no,"Interested");}
        private void insertWithStatus(String co,String ro,String de,String li,String lo,String so,String ap,String no,String status){ContentValues v=new ContentValues();v.put("company",co.trim());v.put("role",ro.trim());v.put("department",de.trim());v.put("cruise_line",li.trim());v.put("location",lo.trim());v.put("source_url",so.trim());v.put("apply_url",ap.trim());v.put("status",status);v.put("notes",no.trim());v.put("created_at",System.currentTimeMillis());getWritableDatabase().insertOrThrow("opportunities",null,v);}
        private void insertIfMissing(String co,String ro,String de,String li,String lo,String so,String ap,String no,String status){
            Cursor existing=getReadableDatabase().rawQuery("SELECT 1 FROM opportunities WHERE company=? AND role=? AND location=? LIMIT 1",new String[]{co,ro,lo});
            boolean found=existing.moveToFirst();existing.close();
            if(!found)insertWithStatus(co,ro,de,li,lo,so,ap,no,status);
        }
        void seedGmailConfirmedPipeline(){
            insertIfMissing("MSC Cruises","Guest Service Agent","Hotel Department / Guest Services","MSC Cruises","Shipboard","https://careers.msccruises.com/","https://careers.msccruises.com/","Application acknowledgement received by email on 20 Dec 2026. Awaiting review.","Applied");
            insertIfMissing("EFFY Jewelry","Jewelry Specialists / Brand Ambassadors","Onboard Retail","EFFY","Shipboard","","","Separate application receipt email found 24 Dec 2026; awaiting review.","Applied");
            insertIfMissing("EFFY Jewelry","Luxury Retail Associates / Brand Ambassadors","Onboard Retail","EFFY","Shipboard","","","Separate application receipt email found 24 Dec 2026; awaiting review.","Applied");
        }
        void seedDocumentedPipelineIfEmpty(){
            // Import every known pipeline entry idempotently. Never skip the rest merely
            // because the user already has one manually saved opportunity.
            insertIfMissing("Royal Caribbean","Guest Services Officer","Hotel Department","Royal Caribbean","Shipboard","https://rclctrac.com/","https://rclctrac.com/","Previously submitted through C-TRAC. SeaTrack/C-TRAC is the application channel, not a separate employer. Awaiting employer response.","Applied");
            insertIfMissing("Royal Caribbean","Shore Excursions Staff","Guest Activities","Royal Caribbean","Shipboard","https://rclctrac.com/","https://rclctrac.com/","Previously recorded as submitted. Keep grouped under Royal Caribbean; do not count SeaTrack separately.","Applied");
            insertIfMissing("MSC Cruises","Bike Leader","Onboard Activities","MSC Cruises","Shipboard","","","Application acknowledgement received 24 Dec 2026; Talent Acquisition says application is under review.","Applied");
            insertIfMissing("MSC Cruises","Guest Service Agent","Hotel Department / Guest Services","MSC Cruises","Shipboard","https://careers.msccruises.com/","https://careers.msccruises.com/","Application acknowledgement received by email on 20 Dec 2026. Awaiting review.","Applied");
            insertIfMissing("MSC Cruises","Assistant Bike Leader","Onboard Activities","MSC Cruises","Shipboard","","","Separate application acknowledgement received 24 Dec 2026; Talent Acquisition says application is under review.","Applied");
            insertIfMissing("MSC Cruises","Cruise Ambassador","Guest Services / Guest Experience","MSC Cruises","Shipboard","https://careers.msccruises.com/","https://careers.msccruises.com/","Candidate reports application submitted using a CV prepared externally (Claude). Record as user-reported Applied on 25 Dec 2026; employer acknowledgement / ATS receipt not yet verified. Await screening. Do not duplicate this application.","Applied");
            insertIfMissing("Explora Journeys","Assistant Retail Manager","Retail","Explora Journeys","Shipboard","https://careers.msccruises.com/","https://careers.msccruises.com/","Application confirmed in the user's recruitment tracker. Awaiting response.","Applied");
            insertIfMissing("Margaritaville at Sea","Guest Services Associate","Hotel Department","Margaritaville at Sea","Shipboard","","","Application and verification forms were submitted. Awaiting response / next assessment instructions.","Applied");
            insertIfMissing("Park West Gallery","Art Sales Associate","Onboard Retail / Art","Park West Gallery","Shipboard","","","ATS submission was recorded in the recruitment tracker; verify current portal acknowledgement.","Applied");
            insertIfMissing("Costa Cruises","Shop Supervisor","Onboard Retail","Costa Cruises","Shipboard","","","CruiseCareers portal confirmed successful application on 24 Dec 2026; reference held in the candidate portal.","Applied");
            insertIfMissing("EFFY Jewelry","Retail Sales Associate / Brand Ambassador","Onboard Retail","EFFY","Shipboard","","","Application acknowledgement received 24 Dec 2026 from the recruitment platform; awaiting review.","Applied");
            insertIfMissing("EFFY Jewelry","Jewelry Specialists / Brand Ambassadors","Onboard Retail","EFFY","Shipboard","","","Separate application receipt email found 24 Dec 2026; awaiting review.","Applied");
            insertIfMissing("EFFY Jewelry","Luxury Retail Associates / Brand Ambassadors","Onboard Retail","EFFY","Shipboard","","","Separate application receipt email found 24 Dec 2026; awaiting review.","Applied");
            insertIfMissing("Crystal Cruises","Shipboard recruitment enquiry","Hotel / Guest Services / Retail","Crystal Cruises","Shipboard","","","Email enquiry acknowledged 24 Dec 2026. This is an acknowledgement of an enquiry, not a role-specific application.","Enquiry");
            insertIfMissing("Harding Brothers / Harding+","Retail Assistant Manager","Onboard Retail","Harding+","Shipboard","","","Application under review. Big5 assessment portal access email received 24 Dec 2026; assessment completion reported by candidate 25 Dec 2026. Keep portal credentials private.","Assessment");
            insertIfMissing("ROHI Global Services","Guest Relations","Hotel Department","Cruise placements","Shipboard","","","Interview scheduled for 10 May 2027 at 10:00 AM (Teams), per recruitment tracker. Verify current recruiter/licence status before paying or sharing documents; ₹0 placement fees.","Interview");
            insertIfMissing("CSSI","Cruise Hotel Department candidate process","Hotel Department","Carnival brands","India / Mumbai","","","Candidate process and assessments recorded as completed. Confirm exact role, current licence and employer mandate directly; no placement fee.","Assessment");
            insertIfMissing("Kamaxi","Cruise recruitment candidate process","Hotel Department","Cruise placements","India","","","Skills assessment recorded as pending in the tracker. Confirm exact role and authorised recruitment route.","Assessment");
            insertIfMissing("Air Borne Recruiting","Candidate registration / Hotel Department roles","Recruitment partner","Multiple cruise lines","India / Mumbai","","","Registered; CV and follow-up sent. This is a recruiter pipeline entry, not a confirmed employer application.","Registered");
            insertIfMissing("Holland America Line / Seabourn","Talent community profile","Hotel Department","Holland America / Seabourn","Online","","","Talent community profile recorded. Keep distinct from a submitted role-specific application.","Registered");
            insertIfMissing("Clarendon at Sea","Hotel Department enquiry","Hotel Department","Cruise placements","Online","","","CV/enquiry email recorded as sent; role-specific application acknowledgement not confirmed.","Enquiry");
            insertIfMissing("Cordelia Cruises","Hotel Department CV submission","Hotel Department","Cordelia Cruises","India / Shipboard","","","CV email recorded as sent; awaiting response.","Enquiry");
            insertIfMissing("Viking","Cruise Hotel Department enquiry","Hotel Department","Viking","Online","","","Email/enquiry recorded as sent. Verify attachment delivery and any response.","Enquiry");
            insertIfMissing("Ocean K","Cruise recruitment enquiry","Hotel Department","Cruise placements","India / Mumbai","","","Enquiry recorded; do not treat as an application or verified recruiter until confirmed.","Enquiry");
            insertIfMissing("Effy","Retail recruitment enquiry","Onboard Retail","Effy","Online","","","Direct enquiry recorded separately from the Harding+ Retail Assistant Manager application.","Enquiry");
            insertIfMissing("Starboard Cruise Services","Onboard Retail opportunity","Onboard Retail","Starboard","Shipboard","","","Retail opportunity identified; submission was still pending in the last tracker snapshot. Do not mark as applied until submission is confirmed.","Researching");
            insertIfMissing("Joncia","Cruise recruitment outreach","Hotel Department","Cruise placements","India / Mumbai","","","Outreach message recorded as sent; no role-specific application confirmation available.","Enquiry");
            insertIfMissing("Aatlaantas","Cruise recruitment outreach","Hotel Department","Cruise placements","India / Mumbai","","","Outreach message recorded as sent; no role-specific application confirmation available.","Enquiry");
        }
        Cursor all(){return getReadableDatabase().rawQuery("SELECT * FROM opportunities ORDER BY created_at DESC",null);}
        int count(){return scalar("SELECT COUNT(*) FROM opportunities");}
        int countStatus(String s){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM opportunities WHERE status=?",new String[]{s});c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        int scalar(String q){Cursor c=getReadableDatabase().rawQuery(q,null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        void status(long id,String s){ContentValues v=new ContentValues();v.put("status",s);getWritableDatabase().update("opportunities",v,"id=?",new String[]{String.valueOf(id)});}
        int mergeFromBackup(JSONArray items) throws Exception {
            SQLiteDatabase database=getWritableDatabase();
            int added=0;
            database.beginTransaction();
            try{
                for(int i=0;i<items.length();i++){
                    JSONObject item=items.getJSONObject(i);
                    String company=item.getString("company").trim();
                    String role=item.getString("role").trim();
                    String location=item.optString("location","").trim();
                    Cursor existing=database.rawQuery(
                        "SELECT 1 FROM opportunities WHERE lower(company)=lower(?) AND lower(role)=lower(?) AND lower(location)=lower(?) LIMIT 1",
                        new String[]{company,role,location});
                    boolean found=existing.moveToFirst();
                    existing.close();
                    if(found) continue;
                    ContentValues values=new ContentValues();
                    values.put("company",company);
                    values.put("role",role);
                    values.put("department",item.optString("department",""));
                    values.put("cruise_line",item.optString("cruise_line",""));
                    values.put("location",location);
                    values.put("source_url",item.optString("source_url",""));
                    values.put("apply_url",item.optString("apply_url",""));
                    String restoredStatus=item.optString("status","Interested");
                    String[] allowedStatuses={"Interested","Researching","Registered","Enquiry","Applied","Assessment","Interview","Offer","Joining","Hired","Rejected","Withdrawn"};
                    boolean validStatus=false;
                    for(String allowed:allowedStatuses){if(allowed.equals(restoredStatus)){validStatus=true;break;}}
                    values.put("status",validStatus?restoredStatus:"Interested");
                    values.put("notes",item.optString("notes",""));
                    values.put("created_at",item.optLong("created_at",System.currentTimeMillis()));
                    database.insertOrThrow("opportunities",null,values);
                    added++;
                }
                database.setTransactionSuccessful();
            }finally{
                database.endTransaction();
            }
            return added;
        }
    }
}