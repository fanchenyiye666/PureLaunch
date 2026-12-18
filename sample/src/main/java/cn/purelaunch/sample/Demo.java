package cn.purelaunch.sample;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.*;
import java.net.InetAddress;

public class Demo extends Activity {
    // Only synthetic fixture progress. The main APK has no access to this file.
    private void mark(String value) {
        try (java.io.FileOutputStream f = openFileOutput("state", MODE_PRIVATE)) {
            f.write(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException ignored) {}
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        mark("started");
        long start = SystemClock.elapsedRealtime();
        boolean guide = getIntent().getBooleanExtra("guide", false);
        boolean dns = getIntent().getBooleanExtra("dns", false);
        FrameLayout panel = new FrameLayout(this);
        panel.setBackgroundColor(0xffcaefdb);
        setContentView(panel);
        TextView label = new TextView(this);
        label.setTextColor(0xff134c3e);
        label.setGravity(Gravity.CENTER);
        label.setTextSize(25);
        label.setText(dns ? "解析中" : guide ? "新手引导" : "广告");
        panel.addView(label);
        if (dns) {
            new Thread(() -> {
                String result;
                try {
                    InetAddress.getAllByName("ad.toutiao.com");
                    result = "解析成功";
                } catch (Exception e) { result = "未解析"; }
                final String text = result;
                runOnUiThread(() -> label.setText(text));
            }).start();
            return;
        }
        String scenario = getIntent().getStringExtra("scenario");
        if (scenario != null) {
            controls(panel, scenario);
            return;
        }
        if (!guide) {
            int layers = Math.min(5, Math.max(1, getIntent().getIntExtra("layers", 3)));
            layer(panel, label, start, 1, layers);
            return;
        }
        Button b = new Button(this);
        b.setText("跳过");
        panel.addView(b, corner());
        mark("guide");
        b.setOnClickListener(v -> { mark("guide-clicked"); label.setText("引导页收到点击"); });
    }

    // Generic examples for nested semantics, ambiguous buttons and a custom touch surface.
    private void controls(FrameLayout panel, String scenario) {
        mark("show-" + scenario);
        TextView text = new TextView(this);
        text.setText("5 | 跳过");
        text.setTextSize(16);
        text.setPadding(35, 18, 35, 18);
        text.setBackgroundColor(0xff134c3e);
        text.setTextColor(0xffffffff);
        if ("touch".equals(scenario)) {
            panel.addView(text, corner());
            text.setOnTouchListener((v,e) -> {
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                    mark("clicked-touch");
                    panel.removeView(text);
                }
                return true;
            });
            return;
        }
        FrameLayout outer = new FrameLayout(this);
        outer.setId(R.id.generic_ad_closed);
        outer.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        FrameLayout button = new FrameLayout(this);
        button.addView(text, new FrameLayout.LayoutParams(-2,-2));
        outer.addView(button, new FrameLayout.LayoutParams(-2,-2));
        panel.addView(outer, corner());
        button.setOnClickListener(v -> {
            mark("clicked-" + scenario);
            panel.removeView(outer);
        });
        if ("ambiguous".equals(scenario)) {
            Button second = new Button(this);
            second.setText("跳过广告");
            FrameLayout.LayoutParams pos = corner();
            pos.gravity = Gravity.TOP | Gravity.START;
            panel.addView(second, pos);
            second.setOnClickListener(v -> mark("clicked-other"));
        }
    }

    private FrameLayout.LayoutParams corner() {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        p.topMargin = (int)(54 * getResources().getDisplayMetrics().density);
        p.rightMargin = 40;
        return p;
    }

    private void layer(FrameLayout panel, TextView label, long start, int n, int layers) {
        mark("show-" + n);
        label.setText("广告");
        TextView progress = new TextView(this);
        progress.setText("开屏练习场    /    第 " + n + " 层");
        progress.setTextColor(0xff134c3e);
        progress.setTextSize(17);
        progress.setGravity(Gravity.CENTER);
        progress.setTranslationY(155);
        panel.addView(progress);
        FrameLayout target = new FrameLayout(this);
        TextView caption = new TextView(this);
        caption.setText(n == 1 ? "跳过广告" : n == 2 ? "5s | 跳过" : "关闭广告");
        caption.setTextColor(0xffffffff);
        caption.setTextSize(16);
        caption.setPadding(40, 22, 40, 22);
        target.setBackgroundColor(0xff134c3e);
        target.addView(caption, new FrameLayout.LayoutParams(-2,-2));
        panel.addView(target, corner());
        target.setOnClickListener(v -> {
            mark("clicked-" + n);
            panel.removeView(target);
            panel.removeView(progress);
            if (n == layers) {
                label.setText("已点击 " + n + " 层\n" + (SystemClock.elapsedRealtime() - start) + " ms");
            } else {
                label.setText("第 " + n + " 层已关闭");
                panel.postDelayed(() -> layer(panel,label,start,n+1,layers), n == 1 ? 550 : 850);
            }
        });
        target.postDelayed(() -> {
            if (target.getParent() != null) {
                panel.removeView(target);
                panel.removeView(progress);
                mark("expired-" + n);
                label.setText("第 " + n + " 层自然结束");
            }
        }, 5000);
    }
}
