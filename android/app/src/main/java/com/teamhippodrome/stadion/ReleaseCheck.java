package com.teamhippodrome.stadion;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

// No account, ROM data or file paths are sent. Only query our public stable release.
final class ReleaseCheck {
    private static final String API="https://api.github.com/repos/exusxt/stadion-ds/releases/latest";
    private static final long DAY=86400000L;
    private static native void completed(String result);

    static boolean newer(String tag, String installed) {
        String base=installed.split("[+]",2)[0];
        if (!tag.matches("v[0-9]{1,8}([.][0-9]{1,8}){2}") ||
                !base.matches("[0-9]{1,8}([.][0-9]{1,8}){2}")) throw new IllegalArgumentException();
        String[] a=tag.substring(1).split("[.]"), b=base.split("[.]");
        for (int i=0;i<3;i++) {
            int diff=Integer.parseInt(a[i])-Integer.parseInt(b[i]);
            if (diff!=0) return diff>0;
        }
        return false;
    }

    private static String fetch() throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL(API).openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent","Stadion-DS-Android");
        c.setRequestProperty("Accept","application/vnd.github+json");
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        try {
            if (c.getResponseCode()!=200) throw new java.io.IOException();
            try (InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buf=new byte[4096];
                for(int n;(n=in.read(buf))!=-1;) {
                    if(out.size()+n>524288) throw new java.io.IOException();
                    out.write(buf,0,n);
                }
                JSONObject release=new JSONObject(out.toString("UTF-8"));
                if(release.getBoolean("draft") || release.getBoolean("prerelease")) throw new java.io.IOException();
                return release.getString("tag_name");
            }
        } finally { c.disconnect(); }
    }

    static void start(Context context, boolean automatic) {
        new Thread(()->{
            String result="";
            try {
                SharedPreferences prefs=context.getSharedPreferences("ds-updates",Context.MODE_PRIVATE);
                long now=System.currentTimeMillis(), age=now-prefs.getLong("last",0);
                if (!automatic || age<0 || age>=DAY) {
                    String installed=context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;
                    String tag=fetch();
                    result=newer(tag,installed)?tag:"=";
                    prefs.edit().putLong("last",now).apply();
                }
            } catch (Exception offline) { result="-"; }
            completed(result);
        },"Stadion-release-check").start();
    }
}
