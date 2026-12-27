package com.example.chata;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class MessageReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String msg = intent.getStringExtra("message");
        if (msg == null) return;
        Intent i = new Intent("com.example.chata.SHOW_MESSAGE");
        i.putExtra("msg", msg);
        i.setPackage(context.getPackageName());
        context.sendBroadcast(i);
        Notifier.notifyNewMessage(context, msg);
    }
}
