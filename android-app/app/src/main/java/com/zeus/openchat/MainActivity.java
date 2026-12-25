package com.zeus.openchat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class MainActivity extends Activity {
    private static final int BACKUP = 41;
    private static final int BG=Color.rgb(10,16,30), PANEL=Color.rgb(23,33,54), FG=Color.rgb(242,246,255), MUTED=Color.rgb(169,183,207);
    private LocalDb db;
    private LinearLayout body;
    private String backupJson;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){super.onCreate(b);db=new LocalDb(this);home();}
    private TextView label(String s,int size,boolean bold,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private Button btn(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setOnClickListener(v->r.run());return b;}
    private void screen(String sub){
        ScrollView sv=new ScrollView(this);LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(18),dp(22),dp(18),dp(28));page.setBackgroundColor(BG);sv.addView(page);
        page.addView(label("SAILOR ONE",26,true,FG));TextView st=label(sub,13,false,MUTED);page.addView(st);
        LinearLayout nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER);
        nav.addView(btn("HOME",this::home),new LinearLayout.LayoutParams(0,-2,1));
        nav.addView(btn("TRACKER",this::records),new LinearLayout.LayoutParams(0,-2,1));
        nav.addView(btn("SAFETY",this::safety),new LinearLayout.LayoutParams(0,-2,1));page.addView(nav);
        View divider=new View(this);divider.setBackgroundColor(Color.rgb(52,68,96));page.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        body=page;setContentView(sv);
    }
    private void card(String title,String detail){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(15),dp(13),dp(15),dp(13));c.setBackgroundColor(PANEL);c.addView(label(title,17,true,FG));TextView d=label(detail,13,false,MUTED);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(6);c.addView(d,p);p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);body.addView(c,p);}
    private void home(){
        screen("Private cruise-career workspace · stored on this phone");
        card("Your tracker",db.count()+" saved opportunities\n"+db.active()+" not marked hired\nNo server, account, API key or subscription required.");
        body.addView(btn("+ ADD CRUISE OPPORTUNITY",this::add));
        card("Offline features","• Save cruise hotel and onboard retail vacancies\n• Track applications and follow-ups\n• Keep recruitment-safety guidance close\n• Export a JSON backup whenever you choose");
        card("Important","A saved vacancy is not automatically verified. Check official employer portals and current Indian RPSL / DGS requirements before sharing documents or paying anyone. Never pay a recruiter for placement.");
        body.addView(btn("EXPORT MY BACKUP",this::exportBackup));
        body.addView(label("LOCAL MODE · Records stay in this app's private storage.",11,true,MUTED));
    }
    private EditText input(String hint,int type){EditText e=new EditText(this);e.setHint(hint);e.setTextColor(FG);e.setHintTextColor(MUTED);e.setInputType(type);return e;}
    private void add(){
        LinearLayout f=new LinearLayout(this);f.setOrientation(1);f.setPadding(dp(16),dp(4),dp(16),dp(4));
        EditText company=input("Company / cruise line",InputType.TYPE_CLASS_TEXT);
        EditText role=input("Role (e.g. Guest Services Associate)",InputType.TYPE_CLASS_TEXT);
        EditText dept=input("Department (Hotel / Guest Services / Retail)",InputType.TYPE_CLASS_TEXT);
        EditText line=input("Cruise line / retail brand",InputType.TYPE_CLASS_TEXT);
        EditText location=input("Ship / location",InputType.TYPE_CLASS_TEXT);
        EditText source=input("Official vacancy source URL",InputType.TYPE_TEXT_VARIATION_URI);
        EditText apply=input("Application URL",InputType.TYPE_TEXT_VARIATION_URI);
        EditText notes=input("Notes / follow-up date",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText[] es={company,role,dept,line,location,source,apply,notes};for(EditText e:es)f.addView(e);
        ScrollView sc=new ScrollView(this);sc.addView(f);
        new AlertDialog.Builder(this).setTitle("Save opportunity").setView(sc).setNegativeButton("CANCEL",null).setPositiveButton("SAVE", (d,w)->{
            if(company.getText().toString().trim().isEmpty()||role.getText().toString().trim().isEmpty()){toast("Company and role are required.");return;}
            db.insert(company.getText().toString(),role.getText().toString(),dept.getText().toString(),line.getText().toString(),location.getText().toString(),source.getText().toString(),apply.getText().toString(),notes.getText().toString());
            toast("Saved on this phone.");records();
        }).show();
    }
    private void records(){
        screen("Saved vacancies and application progress");body.addView(btn("+ ADD OPPORTUNITY",this::add));
        Cursor c=db.all();if(c.getCount()==0)card("No opportunities yet","Add your first cruise hotel-department or onboard retail vacancy.");
        while(c.moveToNext()){
            long id=c.getLong(c.getColumnIndexOrThrow("id"));
            String company=c.getString(c.getColumnIndexOrThrow("company")),role=c.getString(c.getColumnIndexOrThrow("role"));
            String status=c.getString(c.getColumnIndexOrThrow("status")),dept=c.getString(c.getColumnIndexOrThrow("department"));
            String line=c.getString(c.getColumnIndexOrThrow("cruise_line")),loc=c.getString(c.getColumnIndexOrThrow("location"));
            String notes=c.getString(c.getColumnIndexOrThrow("notes")),src=c.getString(c.getColumnIndexOrThrow("source_url")),apply=c.getString(c.getColumnIndexOrThrow("apply_url"));
            String detail=status+(dept.isEmpty()?"":" · "+dept)+(line.isEmpty()?"":"\n"+line)+(loc.isEmpty()?"":" · "+loc)+(notes.isEmpty()?"":"\nNotes: "+notes)+(src.isEmpty()?"":"\nSource: "+src)+(apply.isEmpty()?"":"\nApply: "+apply);
            LinearLayout cbox=new LinearLayout(this);cbox.setOrientation(1);cbox.setPadding(dp(14),dp(12),dp(14),dp(12));cbox.setBackgroundColor(PANEL);
            cbox.addView(label(company,17,true,FG));cbox.addView(label(role,14,true,Color.rgb(210,224,255)));cbox.addView(label(detail,12,false,MUTED));
            LinearLayout actions=new LinearLayout(this);actions.addView(btn("STATUS",()->status(id)),new LinearLayout.LayoutParams(0,-2,1));actions.addView(btn("DELETE",()->delete(id)),new LinearLayout.LayoutParams(0,-2,1));cbox.addView(actions);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);body.addView(cbox,p);
        }c.close();
    }
    private void status(long id){String[] a={"Interested","Researching","Applied","Assessment","Interview","Offer","Rejected","Withdrawn","Hired"};new AlertDialog.Builder(this).setTitle("Application status").setItems(a,(d,n)->{db.status(id,a[n]);records();}).show();}
    private void delete(long id){new AlertDialog.Builder(this).setTitle("Delete record?").setMessage("This removes it from this phone.").setNegativeButton("CANCEL",null).setPositiveButton("DELETE",(d,w)->{db.remove(id);records();}).show();}
    private void safety(){
        screen("Recruitment checks · review before sharing documents");
        card("Zero-fee rule","Do not pay a recruiter, agent or intermediary for placement, registration, interview, processing or a guaranteed job.");
        card("Verify the employer","Start at the cruise line's official careers website. Confirm application links and named recruitment partners. Be cautious of WhatsApp-only offers and personal email accounts.");
        card("Verify Indian recruitment","Check an Indian RPSL agency's current licence status on the official Directorate General of Shipping website. Match the agency name and licence details exactly.");
        card("Verify the written offer","Ask for cruise line, vessel, department, role, contract duration, pay currency, deductions, joining port, visa responsibility, medical and training payer, and written zero-fee confirmation.");
        card("Protect your documents","Never share OTPs, bank details or original certificates with an unverified contact. Share sensitive documents only through a verified official process.");
        card("CDC, medical, STCW and visa","Confirm current requirements and who pays each cost with the relevant authority and employer. Rules and fees can change.");
        CheckBox ack=new CheckBox(this);ack.setText("I understand saved leads are not automatically verified.");ack.setTextColor(FG);ack.setChecked(getPreferences(0).getBoolean("safety_ack",false));ack.setOnCheckedChangeListener((b,v)->getPreferences(0).edit().putBoolean("safety_ack",v).apply());body.addView(ack);
        card("Official reference","Directorate General of Shipping, India: https://www.dgshipping.gov.in/");
    }
    private void exportBackup(){
        try{JSONArray arr=new JSONArray();Cursor c=db.all();while(c.moveToNext()){JSONObject o=new JSONObject();String[] cols={"id","company","role","department","cruise_line","location","source_url","apply_url","status","notes","created_at"};for(String k:cols)o.put(k,c.getString(c.getColumnIndexOrThrow(k)));arr.put(o);}c.close();JSONObject root=new JSONObject();root.put("app","Sailor One");root.put("format_version",1);root.put("opportunities",arr);backupJson=root.toString(2);
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,"sailor-one-backup.json");startActivityForResult(i,BACKUP);
        }catch(Exception e){toast("Could not prepare backup.");}
    }
    @Override protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);if(req==BACKUP&&res==RESULT_OK&&data!=null&&backupJson!=null){try(OutputStream o=getContentResolver().openOutputStream(data.getData())){o.write(backupJson.getBytes(StandardCharsets.UTF_8));toast("Backup exported.");}catch(Exception e){toast("Backup export failed.");}}backupJson=null;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private static final class LocalDb extends SQLiteOpenHelper{
        LocalDb(Activity a){super(a,"sailor_one_local.db",null,1);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE opportunities(id INTEGER PRIMARY KEY AUTOINCREMENT,company TEXT NOT NULL,role TEXT NOT NULL,department TEXT,cruise_line TEXT,location TEXT,source_url TEXT,apply_url TEXT,status TEXT NOT NULL DEFAULT 'Interested',notes TEXT,created_at INTEGER NOT NULL)");}
        public void onUpgrade(SQLiteDatabase d,int o,int n){}
        void insert(String co,String ro,String de,String li,String lo,String so,String ap,String no){ContentValues v=new ContentValues();v.put("company",co.trim());v.put("role",ro.trim());v.put("department",de.trim());v.put("cruise_line",li.trim());v.put("location",lo.trim());v.put("source_url",so.trim());v.put("apply_url",ap.trim());v.put("status","Interested");v.put("notes",no.trim());v.put("created_at",System.currentTimeMillis());getWritableDatabase().insertOrThrow("opportunities",null,v);}
        Cursor all(){return getReadableDatabase().rawQuery("SELECT * FROM opportunities ORDER BY created_at DESC",null);}
        int count(){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM opportunities",null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        int active(){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM opportunities WHERE status!='Hired'",null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        void status(long id,String s){ContentValues v=new ContentValues();v.put("status",s);getWritableDatabase().update("opportunities",v,"id=?",new String[]{String.valueOf(id)});}
        void remove(long id){getWritableDatabase().delete("opportunities","id=?",new String[]{String.valueOf(id)});}
    }
}
