package com.zeus.openchat;

import android.app.Activity;
import android.app.AlertDialog;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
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
        home();
    }
    private GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private TextView label(String s,int size,boolean bold,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private Button btn(String s,boolean primary,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(primary?Color.rgb(4,28,19):MINT);b.setBackground(shape(primary?GREEN:PANEL2,14));b.setPadding(dp(12),dp(10),dp(12),dp(10));b.setMinHeight(dp(48));b.setOnClickListener(v->r.run());return b;}
    private void gap(int h){View v=new View(this);body.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private void screen(String sub){
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(1);
        root.setBackgroundColor(BG);

        ScrollView sv=new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(1);
        page.setPadding(dp(18),dp(22),dp(18),dp(26));
        page.setBackgroundColor(BG);
        sv.addView(page,new ScrollView.LayoutParams(-1,-2));

        LinearLayout brand=new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo=label("S",24,true,BG);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(shape(GREEN,13));
        brand.addView(logo,new LinearLayout.LayoutParams(dp(42),dp(42)));
        LinearLayout names=new LinearLayout(this);
        names.setOrientation(1);
        names.setPadding(dp(10),0,0,0);
        names.addView(label("SAILOR ONE",23,true,FG));
        names.addView(label("YOUR PERSONAL VOYAGE COMMAND CENTRE",9,true,MINT));
        brand.addView(names);
        page.addView(brand);

        TextView st=label(sub,13,false,MUTED);
        st.setPadding(0,dp(8),0,dp(8));
        page.addView(st);
        body=page;

        LinearLayout bottomNav=new LinearLayout(this);
        bottomNav.setGravity(Gravity.CENTER);
        bottomNav.setPadding(dp(5),dp(5),dp(5),dp(5));
        bottomNav.setBackgroundColor(PANEL);
        bottomNav.addView(navBtn("HOME",this::home),new LinearLayout.LayoutParams(0,dp(54),1));
        bottomNav.addView(navBtn("DISCOVER",this::discover),new LinearLayout.LayoutParams(0,dp(54),1));
        bottomNav.addView(navBtn("PIPELINE",this::records),new LinearLayout.LayoutParams(0,dp(54),1));
        bottomNav.addView(navBtn("INBOX",this::emailActivity),new LinearLayout.LayoutParams(0,dp(54),1));
        bottomNav.addView(navBtn("ZEUS",this::chat),new LinearLayout.LayoutParams(0,dp(54),1));

        root.addView(sv,new LinearLayout.LayoutParams(-1,0,1f));
        View divider=new View(this);
        divider.setBackgroundColor(Color.rgb(36,82,63));
        root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        root.addView(bottomNav,new LinearLayout.LayoutParams(-1,dp(64)));
        setContentView(root);
    }
    private Button navBtn(String s,Runnable r){
        Button b=new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(10);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setTextColor(MINT);
        b.setBackground(shape(PANEL2,10));
        b.setMinHeight(dp(48));
        b.setOnClickListener(v->r.run());
        return b;
    }
    private void discover(){
        screen("Verified shipboard opportunities from official sources");
        card("SOURCE INTEGRITY","A vacancy is shown only when the backend provides an employer, role and valid HTTPS source. Check the source date and requirements before saving.");
        body.addView(btn("REFRESH VERIFIED JOB FEED",true,this::refreshJobFeed),new LinearLayout.LayoutParams(-1,dp(50)));
        body.addView(btn("ADD OPPORTUNITY MANUALLY",false,this::add),new LinearLayout.LayoutParams(-1,dp(48)));
        gap(8);
        card("OFFICIAL SHIPBOARD CAREER PORTALS","These links open employer or onboard-retail career pages. They are source directories, not a claim that a vacancy is currently open. Check that each role is shipboard before applying.");
        portal("Royal Caribbean Group","Shipboard careers · Hotel, Guest Services, excursions and other onboard departments.","https://careers.royalcaribbeangroup.com/ship/");
        portal("MSC Cruises","Onboard careers · Hotel and other shipboard departments.","https://careers.msccruises.com/gb/en/msccruises/onboard-roles");
        portal("Explora Journeys","Luxury onboard careers · Guest Services, Hotel Operations, Retail and destination experiences.","https://careers.msccruises.com/explorajourneys/gb/en/onboard-roles");
        portal("Harding+","Shipboard retail vacancies · Sales Associate, jewellery, watches and retail management.","https://careers.hardingretail.com/Department/Shipboard");
        portal("Starboard Cruise Services","Cruise retail careers · Use the careers centre to review current openings.","https://careersatsea-starboardcruise.icims.com/jobs/intro?mobile=true&needsRedirect=false");
        portal("Park West Gallery","Cruise ship art careers · Auctioneer and onboard gallery opportunities.","https://parkwestcareers.com/");
        renderSavedJobFeed();
    }

    private void portal(String name,String detail,String url){
        LinearLayout item=new LinearLayout(this);
        item.setOrientation(1);
        item.setPadding(dp(14),dp(12),dp(14),dp(12));
        item.setBackground(shape(PANEL,15));
        item.addView(label(name,15,true,FG));
        TextView description=label(detail,12,false,MUTED);
        description.setPadding(0,dp(5),0,dp(8));
        item.addView(description);
        item.addView(btn("OPEN OFFICIAL PORTAL",false,()->openHttpsUrl(url)),new LinearLayout.LayoutParams(-1,dp(44)));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(8);
        body.addView(item,params);
    }
    private void card(String title,String detail){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(16),dp(15),dp(16),dp(15));c.setBackground(shape(PANEL,18));c.addView(label(title,16,true,FG));TextView d=label(detail,13,false,MUTED);d.setLineSpacing(dp(3),1f);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);c.addView(d,p);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=dp(12);body.addView(c,cp);animate(c);}
    private void animate(View v){v.setAlpha(0f);v.setTranslationY(dp(9));v.animate().alpha(1f).translationY(0).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();}
    private void chat(){ startActivity(new Intent(this, ChatActivity.class)); }

    private void home(){
        screen("One mission. Your next ship. Every action tracked.");
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(1);hero.setPadding(dp(18),dp(19),dp(18),dp(19));hero.setBackground(shape(PANEL2,22));
        hero.addView(label("YOUR NEXT CHAPTER",10,true,MINT));TextView h=label("Get ship-ready.\nGet hired. Get onboard.",25,true,FG);h.setLineSpacing(dp(2),1f);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=dp(8);hero.addView(h,hp);
        TextView target=label("JOINING TARGET  ·  FEBRUARY 2027 ONWARD",11,true,GOLD);target.setPadding(0,dp(12),0,dp(12));hero.addView(target);
        hero.addView(btn("+ FIND & SAVE AN OPPORTUNITY",true,this::discover));
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(-1, dp(50));
        refreshParams.topMargin = dp(10);
        body.addView(btn("↻ REFRESH SAVED JOB FEED", false, this::refreshJobFeed), refreshParams);
        card("SAVED-FEED SYNC STATUS", dailyRefreshStatus());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(15);body.addView(hero,p);animate(hero);
        renderSavedJobFeed();
        gap(7);
        body.addView(label("YOUR JOB SEARCH",17,true,FG));gap(2);
        LinearLayout stats=new LinearLayout(this);stats.setOrientation(0);
        stat(stats,""+db.count(),"SAVED LEADS");stat(stats,""+db.countStatus("Applied"),"APPLIED");stat(stats,""+db.countStatus("Interview"),"INTERVIEWS");
        p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);body.addView(stats,p);
        renderFollowUps();
        if(db.count()>0) pipelineChart();
        card("PIPELINE SNAPSHOT",db.count()==0?"No applications have been added yet. Your tracker starts empty rather than inventing historical applications. Open Discover to browse sources or save a real opportunity.":db.countStatus("Applied")+" submitted applications, "+db.countStatus("Assessment")+" in assessment, and "+db.countStatus("Interview")+" interview-stage records. Open My Pipeline to see each employer and role. These are your saved records, not live vacancy claims.");
        card("Your target roles","HOTEL DEPARTMENT  ·  Guest Services · Front Desk · Reception · Purser\n\nONBOARD RETAIL  ·  Retail Sales · Effy · Harding+ · Starboard · Park West");
        card("Next best move",db.count()==0?"Save your first genuine vacancy from an official cruise-line or retail employer portal. Add the source and application link so you can act quickly.":"Open My Pipeline, check the next follow-up, and move every live application to its correct stage.");
        body.addView(btn("OPEN MY APPLICATION PIPELINE",false,this::records),new LinearLayout.LayoutParams(-1,dp(50)));
        card("Your readiness checklist","Keep your CV, passport validity, CDC / STCW status, medical requirements and visa plan organised. Confirm current requirements and who pays before accepting an offer.");
        card("Recruitment rule","₹0 recruitment fee. Never pay for placement, an interview or a guaranteed job. A saved lead is not verified until its employer and recruitment channel are checked.");
        body.addView(btn("ACCOUNT & SAFETY SETTINGS",false,this::safety),new LinearLayout.LayoutParams(-1,dp(46)));
        TextView foot=label("PRIVATE LOCAL MODE  ·  Your records stay on this phone.",10,true,MUTED);foot.setPadding(0,dp(16),0,0);body.addView(foot);
    }
    private void renderFollowUps(){
        Cursor cursor=db.followUps();
        StringBuilder summary=new StringBuilder();
        int shown=0;
        long startOfToday=java.time.LocalDate.now(java.time.ZoneId.systemDefault()).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("dd MMM yyyy",java.util.Locale.getDefault());
        while(cursor.moveToNext()&&shown<5){
            long due=cursor.getLong(cursor.getColumnIndexOrThrow("follow_up_at"));
            String company=cursor.getString(cursor.getColumnIndexOrThrow("company"));
            String role=cursor.getString(cursor.getColumnIndexOrThrow("role"));
            if(shown>0)summary.append("\n\n");
            summary.append(due<startOfToday?"OVERDUE  ":"UPCOMING  ").append(format.format(new java.util.Date(due)))
                    .append("\n").append(company).append(" · ").append(role);
            shown++;
        }
        cursor.close();
        card("FOLLOW-UP REMINDERS",shown==0?"No follow-up dates are scheduled. Add a YYYY-MM-DD date to an opportunity to see it here.":summary.toString());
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
                            location, sourceUrl, applyUrl, notes, 0L);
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
        String status = prefs.getString("job_feed_status", "not_started");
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
            case "not_started":
            default:
                statusLine = "No saved-feed sync has completed yet; configuration and authentication are still pending.";
                break;
        }
        if (last == 0L) {
            String scheduleLine = new SailorApiClient().isConfigured()
                    ? "Android's daily saved-feed sync is registered; it downloads existing backend leads only."
                    : "A daily sync is not scheduled because the secure backend URL is not configured.";
            return scheduleLine + " " + statusLine + " " + attemptLine
                    + " External employer-site discovery is a separate backend process and is not claimed as live.";
        }
        String scanStatus = prefs.getString("job_scan_status", "not_reported");
        String scanSummary = prefs.getString("job_scan_summary", "");
        String scanFinished = prefs.getString("job_scan_finished_at", "");
        String scanLine = "not_reported".equals(scanStatus)
                ? "Backend discovery scan: no run history received yet."
                : "Backend discovery scan: " + scanStatus + " · " + prefs.getInt("job_scan_sources_checked", 0)
                    + " official sources · " + prefs.getInt("job_scan_new_jobs", 0) + " new jobs · " + scanFinished;
        String scanError = prefs.getString("job_scan_error", "");
        return "Last saved-feed sync: " + format.format(new java.util.Date(last))
                + " · " + prefs.getInt("job_feed_count", 0)
                + " backend leads available. " + attemptLine + " " + statusLine + " " + scanLine
                + (scanSummary.isEmpty() ? "" : "\n" + scanSummary)
                + (scanError.isEmpty() ? "" : "\nSource diagnostics: " + scanError)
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
        screen("Recruitment email evidence");
        card("GMAIL · PRIVATE CONNECTION",
                "Sailor One does not ship with a copy of anyone's mailbox or application history. Connect your own Gmail account through the secure, read-only flow to import recruitment evidence. No email is sent, deleted or modified.");
        card("CONNECTION STATUS",
                "Live Gmail access is not configured until a secure HTTPS backend, owner authentication and your explicit Google consent are in place.");
        body.addView(btn("CONNECT SECURE ACCOUNT",false,this::connectSecureAccount),new LinearLayout.LayoutParams(-1,dp(48)));
        body.addView(btn("OPEN SAFETY & ACCOUNT SETTINGS",false,this::safety),new LinearLayout.LayoutParams(-1,dp(46)));
        body.addView(btn("CONNECT GMAIL · READ-ONLY",true,this::connectGmail),new LinearLayout.LayoutParams(-1,dp(50)));
        body.addView(btn("CHECK GMAIL CONNECTION",false,this::checkGmailConnection),new LinearLayout.LayoutParams(-1,dp(48)));
        body.addView(btn("SYNC RECENT RECRUITMENT EMAILS",false,this::syncGmail),new LinearLayout.LayoutParams(-1,dp(48)));
        body.addView(btn("DISCONNECT GMAIL",false,this::confirmDisconnectGmail),new LinearLayout.LayoutParams(-1,dp(48)));
        body.addView(btn("OPEN ACTION APPROVAL QUEUE",true,this::actionApprovalQueue),new LinearLayout.LayoutParams(-1,dp(50)));
    }

    private void actionApprovalQueue() {
        screen("Action approval queue");
        card("OWNER CONTROL",
                "Review requests before they execute. Approving an application pack creates a draft only; it never sends an email or submits an application.");
        if (!new SailorApiClient().isConfigured()) {
            card("BACKEND NOT CONFIGURED", "Your offline tracker remains available. Configure the approved HTTPS backend before using live approvals.");
            return;
        }
        FirebaseUser user = gmailUser();
        if (user == null) return;
        LinearLayout target = body;
        new SailorApiClient().getPendingActions(user, new SailorApiClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                if (body != target) return;
                JSONArray rows = response.optJSONArray("data");
                if (rows == null || rows.length() == 0) {
                    card("NO PENDING ACTIONS", "There are no action requests waiting for your approval.");
                    return;
                }
                card("PENDING REQUESTS", rows.length() + " action requests need your decision.");
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject item = rows.optJSONObject(i);
                    if (item == null) continue;
                    String id = item.optString("id", "");
                    String type = item.optString("action_type", "Unknown action");
                    JSONObject job = item.optJSONObject("job");
                    String employer = job == null ? "Opportunity unavailable" : job.optString("company", "Employer");
                    String role = job == null ? "Role unavailable" : job.optString("role", "Role");
                    String detail = "Action: " + type + "\nOpportunity: " + employer + " · " + role
                            + "\nRequested: " + item.optString("created_at", "Date unavailable")
                            + "\nApproval generates a draft only. No external submission will occur.";
                    card("REVIEW REQUEST", detail);
                    if (id.matches("[a-fA-F0-9-]{36}")) {
                        body.addView(btn("APPROVE · GENERATE DRAFT", true,
                                () -> confirmApproveAction(user, id, target)), new LinearLayout.LayoutParams(-1, dp(46)));
                        body.addView(btn("REJECT REQUEST", false,
                                () -> confirmRejectAction(user, id, target)), new LinearLayout.LayoutParams(-1, dp(46)));
                    }
                }
            }
            @Override public void onError(String message) {
                if (body == target) card("APPROVAL QUEUE UNAVAILABLE", message);
            }
        });
    }

    private void confirmApproveAction(FirebaseUser user, String actionId, LinearLayout target) {
        new AlertDialog.Builder(this)
                .setTitle("Generate this draft?")
                .setMessage("This will generate an application-pack draft inside Sailor One only. It will not send an email, submit an application, or contact the employer.")
                .setPositiveButton("GENERATE DRAFT", (dialog, which) ->
                        new SailorApiClient().approveAction(user, actionId, new SailorApiClient.Callback() {
                            @Override public void onSuccess(JSONObject response) {
                                if (body != target) return;
                                JSONObject result = response.optJSONObject("result");
                                if (result == null) {
                                    card("ACTION COMPLETED", "The action was processed, but no draft was returned.");
                                    return;
                                }
                                card("DRAFT GENERATED · NOT SUBMITTED",
                                        result.optString("company", "Employer") + " · " + result.optString("role", "Role")
                                                + "\n\n" + result.optString("cover_letter_draft", "Draft unavailable")
                                                + "\n\n" + result.optString("next_step", "Review before any external use."));
                                toast("Draft generated inside Sailor One. Nothing was submitted.");
                            }
                            @Override public void onError(String message) {
                                if (body == target) toast("Draft was not generated: " + message);
                            }
                        }))
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private void confirmRejectAction(FirebaseUser user, String actionId, LinearLayout target) {
        new AlertDialog.Builder(this)
                .setTitle("Reject this request?")
                .setMessage("The action request will be marked rejected. No application data will be submitted.")
                .setPositiveButton("REJECT", (dialog, which) ->
                        new SailorApiClient().rejectAction(user, actionId, new SailorApiClient.Callback() {
                            @Override public void onSuccess(JSONObject response) {
                                if (body != target) return;
                                toast("Action request rejected.");
                                actionApprovalQueue();
                            }
                            @Override public void onError(String message) {
                                if (body == target) toast("Request was not rejected: " + message);
                            }
                        }))
                .setNegativeButton("CANCEL", null)
                .show();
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
        screen("Add a real opportunity to your pipeline");
        card("START WITH TWO DETAILS","Enter the employer and exact role first. Add the official source link and follow-up information under optional details. Saving here never submits a job application.");
        TextView requiredHeading=label("REQUIRED DETAILS",11,true,MINT);
        requiredHeading.setPadding(0,dp(12),0,dp(5));
        body.addView(requiredHeading);
        EditText company=input("Employer / cruise line *",InputType.TYPE_CLASS_TEXT);
        EditText role=input("Exact role title *",InputType.TYPE_CLASS_TEXT);
        addFormField("Employer / cruise line",company);
        addFormField("Role title",role);

        LinearLayout optional=new LinearLayout(this);
        optional.setOrientation(1);
        optional.setVisibility(View.GONE);
        TextView optionalHeading=label("OPTIONAL DETAILS",11,true,MINT);
        optionalHeading.setPadding(0,dp(12),0,dp(5));
        optional.addView(optionalHeading);
        EditText dept=input("Department (Guest Services / Front Desk / Retail etc.)",InputType.TYPE_CLASS_TEXT);
        EditText brand=input("Cruise line / retail brand",InputType.TYPE_CLASS_TEXT);
        EditText location=input("Ship / joining port / location",InputType.TYPE_CLASS_TEXT);
        EditText source=input("Official vacancy source URL (HTTPS)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText apply=input("Direct application URL (HTTPS)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText closing=input("Next follow-up date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_DATE);
        EditText notes=input("Contact, requirements and notes",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        addFormField(optional,"Department",dept);
        addFormField(optional,"Cruise line / retail brand",brand);
        addFormField(optional,"Ship / joining port / location",location);
        addFormField(optional,"Official vacancy source URL",source);
        addFormField(optional,"Direct application URL",apply);
        addFormField(optional,"Closing / follow-up date",closing);
        addFormField(optional,"Notes",notes);

        Button detailsToggle=btn("SHOW OPTIONAL DETAILS",false,()->toggleOptionalDetails(optional));
        body.addView(detailsToggle,new LinearLayout.LayoutParams(-1,dp(46)));
        body.addView(optional,new LinearLayout.LayoutParams(-1,-2));
        gap(12);
        body.addView(btn("SAVE TO MY PIPELINE",true,()->{
            String companyValue=company.getText().toString().trim();
            String roleValue=role.getText().toString().trim();
            String locationValue=location.getText().toString().trim();
            String sourceValue=source.getText().toString().trim();
            String applyValue=apply.getText().toString().trim();
            if(companyValue.isEmpty()||roleValue.isEmpty()){
                toast("Enter the employer and role title first.");return;
            }
            if(!sourceValue.isEmpty()&&!SailorApiConfig.isValidHttpsUrl(sourceValue)){
                toast("Source URL must be a complete HTTPS address.");return;
            }
            if(!applyValue.isEmpty()&&!SailorApiConfig.isValidHttpsUrl(applyValue)){
                toast("Application URL must be a complete HTTPS address.");return;
            }
            if(db.hasDuplicate(companyValue,roleValue,locationValue,sourceValue)){
                toast("This opportunity is already in your pipeline. No duplicate was added.");return;
            }
            long followUpAt=parseFollowUpDate(closing.getText().toString());
            if(!closing.getText().toString().trim().isEmpty()&&followUpAt==0L){toast("Use the follow-up date format YYYY-MM-DD.");return;}
            db.insert(companyValue,roleValue,dept.getText().toString(),brand.getText().toString(),
                    locationValue,sourceValue,applyValue,notes.getText().toString(),followUpAt);
            toast("Saved locally. No application was submitted.");
            records();
        }),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);
        body.addView(btn("CANCEL",false,this::records),new LinearLayout.LayoutParams(-1,dp(46)));
    }

    private long parseFollowUpDate(String value){
        String trimmed=value==null?"":value.trim();
        if(trimmed.isEmpty())return 0L;
        try{
            return java.time.LocalDate.parse(trimmed,java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
                    .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        }catch(java.time.format.DateTimeParseException invalid){return 0L;}
    }
    private void addFormField(String title,EditText field){
        addFormField(body,title,field);
    }

    private void addFormField(LinearLayout target,String title,EditText field){
        TextView caption=label(title,12,true,FG);
        caption.setPadding(0,dp(9),0,dp(4));
        target.addView(caption);
        field.setBackground(shape(Color.rgb(255,255,255),12));
        field.setPadding(dp(12),dp(10),dp(12),dp(10));
        field.setMinHeight(dp(50));
        target.addView(field,new LinearLayout.LayoutParams(-1,dp(52)));
    }

    private void toggleOptionalDetails(LinearLayout optional){
        boolean expanded=optional.getVisibility()==View.VISIBLE;
        optional.setVisibility(expanded?View.GONE:View.VISIBLE);
        View parent=(View)optional.getParent();
        if(parent instanceof LinearLayout){
            LinearLayout container=(LinearLayout)parent;
            for(int i=0;i<container.getChildCount();i++){
                View child=container.getChildAt(i);
                if(child instanceof Button){
                    CharSequence title=((Button)child).getText();
                    if("SHOW OPTIONAL DETAILS".contentEquals(title)||"HIDE OPTIONAL DETAILS".contentEquals(title)){
                        ((Button)child).setText(expanded?"SHOW OPTIONAL DETAILS":"HIDE OPTIONAL DETAILS");
                        break;
                    }
                }
            }
        }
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
            long followUpAt=c.isNull(c.getColumnIndexOrThrow("follow_up_at"))?0L:c.getLong(c.getColumnIndexOrThrow("follow_up_at"));
            LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(15),dp(14),dp(15),dp(14));box.setBackground(shape(PANEL,17));
            box.addView(label(status.toUpperCase(),10,true,GREEN));box.addView(label(company,18,true,FG));box.addView(label(role,14,true,MINT));
            String followUpLabel=followUpAt>0L?"FOLLOW-UP  "+new java.text.SimpleDateFormat("dd MMM yyyy",java.util.Locale.getDefault()).format(new java.util.Date(followUpAt)):"";
            String detail=(dept.isEmpty()?"":dept+"  ·  ")+(brand.isEmpty()?"":brand+"\n")+(loc.isEmpty()?"":loc+"\n")+(followUpLabel.isEmpty()?"":followUpLabel+"\n")+(notes.isEmpty()?"":notes);
            TextView desc=label(detail,12,false,MUTED);desc.setPadding(0,dp(6),0,dp(3));box.addView(desc);
            if(!src.isEmpty())box.addView(label("SOURCE  "+src,10,false,MUTED));
            if(!apply.isEmpty())box.addView(label("APPLY  "+apply,10,true,MINT));
            LinearLayout actions=new LinearLayout(this);actions.setPadding(0,dp(8),0,0);
            actions.addView(btn("UPDATE STAGE",false,()->status(id,stages)),new LinearLayout.LayoutParams(-1,dp(46)));box.addView(actions);
            box.addView(btn("VIEW STATUS HISTORY",false,()->showStatusHistory(id,company,role)),new LinearLayout.LayoutParams(-1,dp(44)));
            box.addView(btn("EDIT DETAILS",false,()->editOpportunity(id,company,role,dept,brand,loc,src,apply,notes,followUpAt)),
                    new LinearLayout.LayoutParams(-1,dp(44)));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(11);body.addView(box,p);animate(box);
        }while(c.moveToNext());c.close();
        gap(8);body.addView(btn("EXPORT MY BACKUP",false,this::exportBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("IMPORT LOCAL BACKUP · MERGE ONLY",false,this::importBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("BACK UP TO MY PRIVATE CLOUD",false,this::confirmCloudBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("RESTORE FROM MY PRIVATE CLOUD",false,this::restoreCloudBackup),new LinearLayout.LayoutParams(-1,dp(50)));
    }
    private void editOpportunity(long id,String oldCompany,String oldRole,String oldDepartment,String oldBrand,
                                 String oldLocation,String oldSource,String oldApply,String oldNotes,long oldFollowUpAt){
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
        EditText followUp=input("Next follow-up date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME|InputType.TYPE_DATETIME_VARIATION_DATE);
        if(oldFollowUpAt>0L)followUp.setText(new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US).format(new java.util.Date(oldFollowUpAt)));
        EditText notes=input("Notes",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);notes.setText(oldNotes);
        EditText[] fields={company,role,department,brand,location,source,apply,followUp,notes};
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
                    long followUpAt=parseFollowUpDate(followUp.getText().toString());
                    if(!followUp.getText().toString().trim().isEmpty()&&followUpAt==0L){toast("Use the follow-up date format YYYY-MM-DD.");return;}
                    if(db.hasDuplicateExcept(id,companyValue,roleValue,locationValue,sourceValue)){
                        toast("Another pipeline record already has these employer, role, location and source details.");return;
                    }
                    if(!db.updateOpportunity(id,companyValue,roleValue,department.getText().toString(),
                            brand.getText().toString(),locationValue,sourceValue,applyValue,notes.getText().toString(),followUpAt)){
                        toast("No changes were saved. The existing record remains unchanged.");return;
                    }
                    toast("Opportunity details updated. Its existing stage was preserved.");
                    records();
                }).create();
        dialog.show();
    }
    private void status(long id,String[] stages){new AlertDialog.Builder(this).setTitle("Move application to stage").setItems(stages,(d,n)->{if(db.status(id,stages[n]))toast("Application stage updated and recorded.");records();}).show();}

    private void showStatusHistory(long id,String company,String role){
        Cursor history=db.history(id);
        StringBuilder details=new StringBuilder(company).append(" · ").append(role).append("\n\n");
        if(!history.moveToFirst()) details.append("No status history is available for this record yet.");
        else do{
            String from=history.getString(history.getColumnIndexOrThrow("from_status"));
            String to=history.getString(history.getColumnIndexOrThrow("to_status"));
            long changed=history.getLong(history.getColumnIndexOrThrow("changed_at"));
            String note=history.getString(history.getColumnIndexOrThrow("note"));
            java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",java.util.Locale.getDefault());
            details.append(from==null||from.isEmpty()?"Record created":from).append(" → ").append(to)
                    .append("\n").append(format.format(new java.util.Date(changed)));
            if(note!=null&&!note.isEmpty())details.append("\n").append(note);
            details.append("\n\n");
        }while(history.moveToNext());
        history.close();
        new AlertDialog.Builder(this).setTitle("Application status history").setMessage(details.toString()).setPositiveButton("CLOSE",null).show();
    }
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
        card("Local follow-up notifications","Sailor One can remind you about saved application follow-up dates. These reminders are processed on this phone; employer names and notes are not uploaded for notifications.");
        gap(7);
        body.addView(btn("ENABLE FOLLOW-UP NOTIFICATIONS",true,this::enableFollowUpNotifications),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(8);
        body.addView(btn("CONNECT SECURE ACCOUNT",false,this::connectSecureAccount),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("BACK UP TO MY PRIVATE CLOUD",false,this::confirmCloudBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        gap(7);body.addView(btn("RESTORE FROM MY PRIVATE CLOUD",false,this::restoreCloudBackup),new LinearLayout.LayoutParams(-1,dp(50)));
        card("Secure account status","Optional Firebase sign-in is user-triggered. It creates or reuses an anonymous Firebase identity and does not upload your local job records.");
    }
    private void enableFollowUpNotifications(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},77);
            return;
        }
        runFollowUpReminderCheck();
    }

    private void runFollowUpReminderCheck(){
        OneTimeWorkRequest request=new OneTimeWorkRequest.Builder(FollowUpReminderWorker.class).build();
        WorkManager.getInstance(this).enqueue(request);
        toast("Follow-up reminder check queued on this phone.");
    }

    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==77){
            if(grantResults.length>0 && grantResults[0]==PackageManager.PERMISSION_GRANTED){
                runFollowUpReminderCheck();
            }else{
                toast("Notifications remain off. You can still view follow-up dates in your pipeline.");
            }
        }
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
                    String[] columns={"id","company","role","department","cruise_line","location","source_url","apply_url","status","notes","created_at","follow_up_at"};
                    for(String column:columns){
                        int index=cursor.getColumnIndexOrThrow(column);
                        if("created_at".equals(column)||"follow_up_at".equals(column)){if(cursor.isNull(index))item.put(column,JSONObject.NULL);else item.put(column,cursor.getLong(index));}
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
    // Local backup exports history newest-first. The pure validator walks each
    // opportunity's events backwards and also verifies timestamp chronology.
    private static boolean hasValidStatusChain(JSONObject item,JSONArray historyItems){
        String backupId=item.optString("id","");
        String expectedCurrent=item.optString("status","Interested");
        java.util.List<BackupStatusValidator.StatusEvent> events=new java.util.ArrayList<>();
        for(int i=0;i<historyItems.length();i++){
            JSONObject event=historyItems.optJSONObject(i);
            if(event==null)continue;
            String eventId=event.optString("opportunity_id","");
            String from=event.isNull("from_status")?null:event.optString("from_status","");
            events.add(new BackupStatusValidator.StatusEvent(eventId,from,
                    event.optString("to_status",""),event.optLong("changed_at",0L),event.has("from_status")));
        }
        return BackupStatusValidator.hasValidStatusChain(backupId,expectedCurrent,events);
    }

    private void importBackup(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        startActivityForResult(intent,RESTORE_BACKUP);
    }
    private void exportBackup(){
        try{
            JSONArray arr=new JSONArray();
            JSONArray historyItems=new JSONArray();
            Cursor c=db.all();
            while(c.moveToNext()){
                long opportunityId=c.getLong(c.getColumnIndexOrThrow("id"));
                JSONObject o=new JSONObject();
                String[] cols={"id","company","role","department","cruise_line","location","source_url","apply_url","status","notes","created_at","follow_up_at"};
                for(String k:cols){int index=c.getColumnIndexOrThrow(k);if("id".equals(k)||"created_at".equals(k)||"follow_up_at".equals(k)){if(c.isNull(index))o.put(k,JSONObject.NULL);else o.put(k,c.getLong(index));}else o.put(k,c.getString(index));}
                arr.put(o);
                Cursor history=db.history(opportunityId);
                while(history.moveToNext()){
                    JSONObject event=new JSONObject();
                    event.put("opportunity_id",opportunityId);
                    int fromIndex=history.getColumnIndexOrThrow("from_status");
                    if(history.isNull(fromIndex))event.put("from_status",JSONObject.NULL);else event.put("from_status",history.getString(fromIndex));
                    event.put("to_status",history.getString(history.getColumnIndexOrThrow("to_status")));
                    event.put("changed_at",history.getLong(history.getColumnIndexOrThrow("changed_at")));
                    int noteIndex=history.getColumnIndexOrThrow("note");
                    event.put("note",history.isNull(noteIndex)?"":history.getString(noteIndex));
                    historyItems.put(event);
                }
                history.close();
            }
            c.close();
            JSONObject root=new JSONObject();
            root.put("app","Sailor One");
            root.put("format_version",2);
            root.put("opportunities",arr);
            root.put("status_history",historyItems);
            backupJson=root.toString(2);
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
                int formatVersion=root.optInt("format_version",-1);
                JSONArray historyItems=root.optJSONArray("status_history");
                if((formatVersion!=1&&formatVersion!=2)||items==null||items.length()>5000||(formatVersion==2&&historyItems==null)|| (historyItems!=null&&historyItems.length()>50000))
                    throw new IllegalArgumentException("Unsupported or invalid backup");
                Set<String> backupIds=new HashSet<>();
                for(int i=0;i<items.length();i++){
                    JSONObject item=items.optJSONObject(i);
                    if(item==null||item.optString("company").trim().isEmpty()||item.optString("role").trim().isEmpty())
                        throw new IllegalArgumentException("Backup contains an invalid application");
                    String backupId=item.optString("id","").trim();
                    if(historyItems!=null&&(backupId.isEmpty()||!backupIds.add(backupId)))
                        throw new IllegalArgumentException("Backup contains a missing or duplicate application ID");
                    String itemStatus=item.optString("status","Interested");
                    if(!BackupStatusValidator.isAllowedStatus(itemStatus))
                        throw new IllegalArgumentException("Backup contains an invalid application stage");
                    if(historyItems!=null&&!hasValidStatusChain(item,historyItems))
                        throw new IllegalArgumentException("Backup status history is incomplete or inconsistent with the current stage");
                }
                if(historyItems!=null){
                    for(int i=0;i<historyItems.length();i++){
                        JSONObject event=historyItems.optJSONObject(i);
                        if(event==null||event.optString("opportunity_id","").trim().isEmpty()
                                ||!backupIds.contains(event.optString("opportunity_id",""))
                                ||!BackupStatusValidator.isAllowedStatus(event.optString("to_status",""))
                                ||(!event.isNull("from_status")&&!BackupStatusValidator.isAllowedStatus(event.optString("from_status","")))
                                ||event.optLong("changed_at",0L)<=0L)
                            throw new IllegalArgumentException("Backup contains invalid or unlinked status history");
                    }
                }
                int added=db.mergeFromBackup(items,historyItems);
                toast(added+" missing records imported with available stage history. Existing applications were preserved.");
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
        LocalDb(Activity a){super(a,"sailor_one_local.db",null,4);}
        @Override public void onConfigure(SQLiteDatabase database){
            super.onConfigure(database);
            // Keep the declared opportunity -> status-history relationship active
            // for every connection, not merely documented in the CREATE TABLE SQL.
            database.setForeignKeyConstraintsEnabled(true);
        }
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE opportunities(id INTEGER PRIMARY KEY AUTOINCREMENT,company TEXT NOT NULL,role TEXT NOT NULL,department TEXT,cruise_line TEXT,location TEXT,source_url TEXT,apply_url TEXT,status TEXT NOT NULL DEFAULT 'Interested',notes TEXT,created_at INTEGER NOT NULL,follow_up_at INTEGER)");createHistoryTable(d);}
        public void onUpgrade(SQLiteDatabase d,int o,int n){if(o<3){createHistoryTable(d);d.execSQL("INSERT INTO opportunity_status_history(opportunity_id,from_status,to_status,changed_at,note) SELECT id,NULL,status,created_at,'Baseline captured during upgrade; earlier stage-change dates were not available.' FROM opportunities");}if(o<4){d.execSQL("ALTER TABLE opportunities ADD COLUMN follow_up_at INTEGER");}}
        private void createHistoryTable(SQLiteDatabase d){d.execSQL("CREATE TABLE IF NOT EXISTS opportunity_status_history(id INTEGER PRIMARY KEY AUTOINCREMENT,opportunity_id INTEGER NOT NULL,from_status TEXT,to_status TEXT NOT NULL,changed_at INTEGER NOT NULL,note TEXT,FOREIGN KEY(opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE)");d.execSQL("CREATE INDEX IF NOT EXISTS idx_opportunity_status_history_record_time ON opportunity_status_history(opportunity_id,changed_at,id)");}
        boolean hasDuplicate(String co,String ro,String lo,String so){
            return hasDuplicateInternal(-1L,false,co,ro,lo,so);
        }
        boolean hasDuplicateExcept(long id,String co,String ro,String lo,String so){
            return hasDuplicateInternal(id,true,co,ro,lo,so);
        }
        private boolean hasDuplicateInternal(long excludedId,boolean excludeId,String co,String ro,String lo,String so){
            String query="SELECT source_url FROM opportunities WHERE "
                    +"lower(trim(company))=lower(trim(?)) AND lower(trim(role))=lower(trim(?)) "
                    +"AND lower(trim(COALESCE(location,'')))=lower(trim(?))"
                    +(excludeId?" AND id<>?":"");
            String[] args=excludeId
                    ?new String[]{co,ro,lo,String.valueOf(excludedId)}
                    :new String[]{co,ro,lo};
            Cursor existing=getReadableDatabase().rawQuery(query,args);
            boolean found=false;
            try{
                while(existing.moveToNext()){
                    String existingSource=existing.isNull(0)?"":existing.getString(0);
                    if(BackupStatusValidator.sameOpportunitySource(so,existingSource)){
                        found=true;
                        break;
                    }
                }
            }finally{existing.close();}
            return found;
        }
        boolean updateOpportunity(long id,String co,String ro,String de,String li,String lo,String so,String ap,String no,long followUpAt){
            ContentValues values=new ContentValues();
            values.put("company",co.trim());values.put("role",ro.trim());values.put("department",de.trim());
            values.put("cruise_line",li.trim());values.put("location",lo.trim());values.put("source_url",so.trim());
            values.put("apply_url",ap.trim());values.put("notes",no.trim());if(followUpAt>0L)values.put("follow_up_at",followUpAt);else values.putNull("follow_up_at");
            return getWritableDatabase().update("opportunities",values,"id=?",new String[]{String.valueOf(id)})==1;
        }
        void insert(String co,String ro,String de,String li,String lo,String so,String ap,String no,long followUpAt){insertWithStatus(co,ro,de,li,lo,so,ap,no,"Interested",followUpAt);}
        private void insertWithStatus(String co,String ro,String de,String li,String lo,String so,String ap,String no,String status,long followUpAt){SQLiteDatabase database=getWritableDatabase();database.beginTransaction();try{long now=System.currentTimeMillis();ContentValues v=new ContentValues();v.put("company",co.trim());v.put("role",ro.trim());v.put("department",de.trim());v.put("cruise_line",li.trim());v.put("location",lo.trim());v.put("source_url",so.trim());v.put("apply_url",ap.trim());v.put("status",status);v.put("notes",no.trim());v.put("created_at",now);if(followUpAt>0L)v.put("follow_up_at",followUpAt);else v.putNull("follow_up_at");long id=database.insertOrThrow("opportunities",null,v);ContentValues event=new ContentValues();event.put("opportunity_id",id);event.putNull("from_status");event.put("to_status",status);event.put("changed_at",now);event.put("note","Initial stage recorded when this opportunity was saved.");database.insertOrThrow("opportunity_status_history",null,event);database.setTransactionSuccessful();}finally{database.endTransaction();}}
        Cursor all(){return getReadableDatabase().rawQuery("SELECT * FROM opportunities ORDER BY created_at DESC",null);}
        Cursor followUps(){return getReadableDatabase().rawQuery("SELECT id,company,role,follow_up_at FROM opportunities WHERE follow_up_at IS NOT NULL ORDER BY follow_up_at ASC",null);}
        int count(){return scalar("SELECT COUNT(*) FROM opportunities");}
        int countStatus(String s){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM opportunities WHERE status=?",new String[]{s});c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        int scalar(String q){Cursor c=getReadableDatabase().rawQuery(q,null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        boolean status(long id,String s){SQLiteDatabase database=getWritableDatabase();database.beginTransaction();try{Cursor current=database.rawQuery("SELECT status FROM opportunities WHERE id=?",new String[]{String.valueOf(id)});if(!current.moveToFirst()){current.close();return false;}String previous=current.getString(0);current.close();if(s.equals(previous)){database.setTransactionSuccessful();return false;}long now=System.currentTimeMillis();ContentValues values=new ContentValues();values.put("status",s);int changed=database.update("opportunities",values,"id=?",new String[]{String.valueOf(id)});if(changed!=1)return false;ContentValues event=new ContentValues();event.put("opportunity_id",id);event.put("from_status",previous);event.put("to_status",s);event.put("changed_at",now);event.put("note","Stage changed in the local Pipeline.");database.insertOrThrow("opportunity_status_history",null,event);database.setTransactionSuccessful();return true;}finally{database.endTransaction();}}
        Cursor history(long id){return getReadableDatabase().rawQuery("SELECT from_status,to_status,changed_at,note FROM opportunity_status_history WHERE opportunity_id=? ORDER BY changed_at DESC,id DESC",new String[]{String.valueOf(id)});}
        int mergeFromBackup(JSONArray items) throws Exception { return mergeFromBackup(items,null); }
        int mergeFromBackup(JSONArray items,JSONArray historyItems) throws Exception {
            SQLiteDatabase database=getWritableDatabase();
            int added=0;
            Map<String,Long> restoredIds=new HashMap<>();
            database.beginTransaction();
            try{
                for(int i=0;i<items.length();i++){
                    JSONObject item=items.getJSONObject(i);
                    String company=item.getString("company").trim();
                    String role=item.getString("role").trim();
                    String location=item.optString("location","").trim();
                    String sourceUrl=item.optString("source_url","").trim();
                    Cursor existing=database.rawQuery(
                        "SELECT source_url FROM opportunities WHERE lower(trim(company))=lower(trim(?)) AND lower(trim(role))=lower(trim(?)) AND lower(trim(location))=lower(trim(?))",
                        new String[]{company,role,location});
                    boolean found=false;
                    try{
                        while(existing.moveToNext()){
                            String existingSource=existing.isNull(0)?"":existing.getString(0);
                            if(BackupStatusValidator.sameOpportunitySource(sourceUrl,existingSource)){
                                found=true;
                                break;
                            }
                        }
                    }finally{existing.close();}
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
                    if(item.has("follow_up_at")&&!item.isNull("follow_up_at")&&item.optLong("follow_up_at",0L)>0L)values.put("follow_up_at",item.optLong("follow_up_at",0L));
                    long restoredId=database.insertOrThrow("opportunities",null,values);
                    String backupId=item.optString("id","");
                    if(!backupId.isEmpty())restoredIds.put(backupId,restoredId);
                    int importedEvents=0;
                    if(historyItems!=null&&!backupId.isEmpty()){
                        // Export is newest-first, but SQLite assigns increasing IDs on insert.
                        // Reinsert oldest-first so ORDER BY changed_at DESC,id DESC remains stable.
                        for(int h:BackupStatusValidator.oldestFirstIndices(historyItems.length())){
                            JSONObject event=historyItems.optJSONObject(h);
                            if(event==null||!backupId.equals(event.optString("opportunity_id","")))continue;
                            ContentValues historyValue=new ContentValues();
                            historyValue.put("opportunity_id",restoredId);
                            if(event.isNull("from_status"))historyValue.putNull("from_status");else historyValue.put("from_status",event.optString("from_status",""));
                            historyValue.put("to_status",event.optString("to_status",validStatus?restoredStatus:"Interested"));
                            historyValue.put("changed_at",event.optLong("changed_at",item.optLong("created_at",System.currentTimeMillis())));
                            historyValue.put("note",event.optString("note","Imported status history."));
                            database.insertOrThrow("opportunity_status_history",null,historyValue);
                            importedEvents++;
                        }
                    }
                    if(importedEvents==0){
                        ContentValues baseline=new ContentValues();baseline.put("opportunity_id",restoredId);baseline.putNull("from_status");baseline.put("to_status",validStatus?restoredStatus:"Interested");baseline.put("changed_at",item.optLong("created_at",System.currentTimeMillis()));baseline.put("note","Baseline imported from a legacy backup; earlier stage-change history was unavailable.");database.insertOrThrow("opportunity_status_history",null,baseline);
                    }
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