package com.example.chatb;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    // Stel hier je update-feed in (JSON: {"versionCode":2,"versionName":"1.1","url":"https://...apk"})
    private static final String UPDATE_CHECK_URL = "";

    private LinearLayout messagesContainer;
    private ScrollView scrollMessages;
    private EditText edtMessage;
    private TextView txtStatus;
    private TextView txtEmpty;
    private TextView btnUpdate;
    private BroadcastReceiver displayReceiver;
    private String updateUrl = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Notifier.ensureChannels(this);
        requestNotifPermissionIfNeeded();

        messagesContainer = findViewById(R.id.messagesContainer);
        scrollMessages = findViewById(R.id.scrollMessages);
        edtMessage = findViewById(R.id.edtMessage);
        txtStatus = findViewById(R.id.txtStatus);
        txtEmpty = findViewById(R.id.txtEmpty);
        btnUpdate = findViewById(R.id.btnUpdate);
        TextView btnSend = findViewById(R.id.btnSend);

        btnSend.setOnClickListener(v -> sendMessage());
        edtMessage.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });

        bindChip(R.id.chip1, R.string.quick_1);
        bindChip(R.id.chip2, R.string.quick_2);
        bindChip(R.id.chip3, R.string.quick_3);

        btnUpdate.setOnClickListener(v -> {
            if (updateUrl != null) {
                openUpdateUrl(updateUrl);
            } else {
                checkForUpdates(true);
            }
        });

        setStatus(getString(R.string.status_ready));
        checkForUpdates(false);
    }

    private void requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1001);
            }
        }
    }

    private void bindChip(int id, final int textRes) {
        TextView chip = findViewById(id);
        chip.setOnClickListener(v -> {
            edtMessage.setText(textRes);
            edtMessage.setSelection(edtMessage.getText().length());
            edtMessage.requestFocus();
        });
    }

    private void sendMessage() {
        String msg = edtMessage.getText().toString().trim();
        if (TextUtils.isEmpty(msg)) return;

        Intent intent = new Intent("com.example.chata.RECEIVE_MESSAGE");
        intent.setComponent(new ComponentName("com.example.chata", "com.example.chata.MessageReceiver"));
        intent.putExtra("message", msg);
        try {
            sendBroadcast(intent);
            appendMessage(getString(R.string.you_label), msg, true);
            edtMessage.setText("");
            setStatus(getString(R.string.status_sent));
        } catch (Exception e) {
            setStatus(getString(R.string.status_missing_peer));
        }
    }

    private void appendMessage(String sender, String message, boolean outgoing) {
        if (txtEmpty.getVisibility() == View.VISIBLE) {
            txtEmpty.setVisibility(View.GONE);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(14);
        int padV = dp(10);
        row.setPadding(padH, padV, padH, padV);
        row.setBackgroundResource(outgoing ? R.drawable.bg_bubble_out : R.drawable.bg_bubble_in);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.gravity = outgoing ? Gravity.END : Gravity.START;
        int maxWidth = (int) (getResources().getDisplayMetrics().widthPixels * 0.78f);
        row.setMinimumWidth(dp(96));
        row.setLayoutParams(lp);

        TextView meta = new TextView(this);
        meta.setText(sender + " · " + timeNow());
        meta.setTextSize(11);
        meta.setTextColor(color(outgoing ? R.color.bubble_out_text : R.color.text_muted));
        meta.setAlpha(outgoing ? 0.85f : 1f);

        TextView body = new TextView(this);
        body.setText(message);
        body.setTextSize(15);
        body.setLineSpacing(dp(2), 1f);
        body.setTextColor(color(outgoing ? R.color.bubble_out_text : R.color.bubble_in_text));
        body.setMaxWidth(maxWidth);

        row.addView(meta);
        row.addView(body);
        messagesContainer.addView(row);

        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }

    private void setStatus(String status) {
        txtStatus.setText(status);
        txtStatus.setTextColor(color(status.contains("niet") || status.contains("mislukt") ? R.color.danger : R.color.text_muted));
    }

    private void checkForUpdates(boolean userInitiated) {
        if (UPDATE_CHECK_URL == null || UPDATE_CHECK_URL.trim().isEmpty()) {
            if (userInitiated) {
                setStatus(getString(R.string.update_no_server));
            }
            return;
        }
        if (userInitiated) {
            btnUpdate.setText(R.string.update_checking);
            btnUpdate.setEnabled(false);
        }
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(UPDATE_CHECK_URL).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/json");
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                conn.disconnect();

                JSONObject json = new JSONObject(sb.toString());
                int remoteCode = json.optInt("versionCode", -1);
                String remoteName = json.optString("versionName", "");
                String remoteUrl = json.optString("url", "");
                int localCode = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;

                runOnUiThread(() -> {
                    btnUpdate.setEnabled(true);
                    if (remoteCode > localCode && !remoteUrl.isEmpty()) {
                        updateUrl = remoteUrl;
                        btnUpdate.setText(getString(R.string.update_now));
                        setStatus(getString(R.string.update_available) + (remoteName.isEmpty() ? "" : " (v" + remoteName + ")"));
                        Notifier.notifyUpdateAvailable(MainActivity.this, remoteName.isEmpty() ? String.valueOf(remoteCode) : remoteName);
                    } else {
                        updateUrl = null;
                        btnUpdate.setText(getString(R.string.update_check));
                        if (userInitiated) setStatus(getString(R.string.update_latest));
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    btnUpdate.setEnabled(true);
                    btnUpdate.setText(getString(R.string.update_check));
                    if (userInitiated) setStatus(getString(R.string.update_failed));
                });
            }
        }).start();
    }

    private void openUpdateUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
        } catch (Exception ignored) {
            setStatus(getString(R.string.update_failed));
        }
    }

    private String timeNow() {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int color(int resId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return getResources().getColor(resId, getTheme());
        }
        return getResources().getColor(resId);
    }

    @Override
    protected void onResume() {
        super.onResume();
        displayReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String msg = intent.getStringExtra("msg");
                if (msg != null) {
                    appendMessage(getString(R.string.peer_label), msg, false);
                    setStatus(getString(R.string.status_received));
                }
            }
        };
        IntentFilter filter = new IntentFilter("com.example.chatb.SHOW_MESSAGE");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(displayReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(displayReceiver, filter);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (displayReceiver != null) {
            unregisterReceiver(displayReceiver);
            displayReceiver = null;
        }
    }
}
