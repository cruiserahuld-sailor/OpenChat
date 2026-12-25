package com.zeus.openchat;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.webkit.HttpAuthHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewDatabase;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final String PREFS = "sailor_one_private_settings";
    private static final String KEY_SERVER = "server_url";

    private LinearLayout root;
    private LinearLayout connectPanel;
    private WebView webView;
    private ProgressBar progress;
    private EditText serverInput;
    private String trustedOrigin;
    private String trustedHost;
    private String authUser;
    private String authPassword;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        showConnectScreen();
    }

    private void showConnectScreen() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 17, 32));
        root.setPadding(dp(24), dp(36), dp(24), dp(24));

        TextView title = new TextView(this);
        title.setText("SAILOR ONE");
        title.setTextColor(Color.WHITE);
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Your private command centre");
        subtitle.setTextColor(Color.rgb(190, 199, 220));
        subtitle.setTextSize(15);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.topMargin = dp(8);
        root.addView(subtitle, subParams);

        connectPanel = new LinearLayout(this);
        connectPanel.setOrientation(LinearLayout.VERTICAL);
        connectPanel.setPadding(dp(18), dp(22), dp(18), dp(18));
        connectPanel.setBackgroundColor(Color.rgb(25, 34, 56));
        LinearLayout.LayoutParams card = new LinearLayout.LayoutParams(-1, -2);
        card.topMargin = dp(36);
        root.addView(connectPanel, card);

        TextView label = new TextView(this);
        label.setText("Private server address");
        label.setTextColor(Color.WHITE);
        label.setTextSize(15);
        connectPanel.addView(label);

        serverInput = new EditText(this);
        serverInput.setSingleLine(true);
        serverInput.setHint("https://your-private-server.example");
        serverInput.setTextColor(Color.WHITE);
        serverInput.setHintTextColor(Color.rgb(155, 166, 190));
        serverInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        String saved = getPreferences(MODE_PRIVATE).getString(KEY_SERVER, "");
        serverInput.setText(saved);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(-1, -2);
        inputParams.topMargin = dp(10);
        connectPanel.addView(serverInput, inputParams);

        Button connect = new Button(this);
        connect.setText("CONNECT TO SAILOR ONE");
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, -2);
        buttonParams.topMargin = dp(18);
        connectPanel.addView(connect, buttonParams);
        connect.setOnClickListener(v -> connect());

        TextView privacy = new TextView(this);
        privacy.setText("HTTPS only. Your server address is saved on this device. Dashboard credentials are encrypted with Android Keystore and stored on this device.");
        privacy.setTextColor(Color.rgb(165, 178, 205));
        privacy.setTextSize(12);
        LinearLayout.LayoutParams privacyParams = new LinearLayout.LayoutParams(-1, -2);
        privacyParams.topMargin = dp(20);
        root.addView(privacy, privacyParams);

        setContentView(root);
    }

    private void connect() {
        String raw = serverInput.getText().toString().trim();
        Uri uri = Uri.parse(raw);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
            serverInput.setError("Enter a valid HTTPS server address on port 443");
            return;
        }

        trustedOrigin = uri.getScheme().toLowerCase() + "://" + uri.getAuthority().toLowerCase();
        trustedHost = uri.getHost();
        String target = raw.endsWith("/") ? raw : raw + "/";
        getPreferences(MODE_PRIVATE).edit().putString(KEY_SERVER, target).apply();
        authUser = null;
        authPassword = null;
        try {
            String[] savedCredentials = CredentialStore.load(this, trustedOrigin);
            if (savedCredentials != null) {
                authUser = savedCredentials[0];
                authPassword = savedCredentials[1];
            }
        } catch (Exception error) {
            Toast.makeText(this, "Saved login could not be unlocked. Please sign in again.", Toast.LENGTH_LONG).show();
        }
        showWebApp(target);
    }

    private void showWebApp(String url) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setPadding(dp(12), dp(6), dp(12), dp(6));
        toolbar.setBackgroundColor(Color.rgb(12, 17, 32));
        TextView brand = new TextView(this);
        brand.setText("SAILOR ONE");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(17);
        brand.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        toolbar.addView(brand, new LinearLayout.LayoutParams(0, dp(44), 1));
        Button reconnect = new Button(this);
        reconnect.setText("SERVER");
        toolbar.addView(reconnect);
        reconnect.setOnClickListener(v -> showConnectScreen());
        root.addView(toolbar);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setSafeBrowsingEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri target = request.getUrl();
                String origin = target.getScheme() + "://" + target.getAuthority();
                if (trustedOrigin.equalsIgnoreCase(origin)) return false;
                Toast.makeText(MainActivity.this, "Blocked navigation outside your private server.", Toast.LENGTH_LONG).show();
                return true;
            }

            @Override
            public void onReceivedHttpAuthRequest(WebView view, HttpAuthHandler handler,
                                                  String host, String realm) {
                if (trustedHost == null || !trustedHost.equalsIgnoreCase(host)) {
                    handler.cancel();
                    return;
                }
                if (authUser != null && authPassword != null) {
                    handler.proceed(authUser, authPassword);
                    return;
                }
                showLoginDialog(handler);
            }

            @Override
            public void onReceivedError(WebView view, android.webkit.WebResourceRequest request,
                                        android.webkit.WebResourceError error) {
                if (request.isForMainFrame()) {
                    Toast.makeText(MainActivity.this,
                            "Could not load Sailor One. Check the server address and connection.",
                            Toast.LENGTH_LONG).show();
                }
            }
        });
        root.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        webView.loadUrl(url);
    }

    private void showLoginDialog(HttpAuthHandler handler) {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), dp(8), dp(20), 0);
        EditText username = new EditText(this);
        username.setSingleLine(true);
        username.setHint("Dashboard username");
        fields.addView(username);
        EditText password = new EditText(this);
        password.setSingleLine(true);
        password.setHint("Dashboard password");
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        fields.addView(password);

        new AlertDialog.Builder(this)
                .setTitle("Private Sailor One login")
                .setMessage("Enter the dashboard credentials configured on your server.")
                .setView(fields)
                .setCancelable(false)
                .setPositiveButton("SIGN IN", (dialog, which) -> {
                    String user = username.getText().toString();
                    String pass = password.getText().toString();
                    if (user.isEmpty() || pass.isEmpty()) {
                        handler.cancel();
                        Toast.makeText(this, "Both fields are required.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        CredentialStore.save(MainActivity.this, trustedOrigin, user, pass);
                        authUser = user;
                        authPassword = pass;
                        handler.proceed(user, pass);
                    } catch (Exception error) {
                        handler.cancel();
                        Toast.makeText(MainActivity.this, "Could not securely save login on this device.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("CANCEL", (dialog, which) -> handler.cancel())
                .show();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
            showConnectScreen();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        authPassword = null;
        WebViewDatabase.getInstance(this).clearHttpAuthUsernamePassword();
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
