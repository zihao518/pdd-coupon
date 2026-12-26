package com.example.pddcoupon;
import android.accessibilityservice.*;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.accessibility.*;
import java.util.*;
import java.util.concurrent.*;

public class CouponService extends AccessibilityService {
    private ScheduledExecutorService exec;
    private volatile long lastAction = 0;
    private volatile int btnX = -1, btnY = -1;
    private volatile long lastPullSlot = -1;

    protected void onServiceConnected() {
        super.onServiceConnected();
        exec = Executors.newSingleThreadScheduledExecutor();
        exec.scheduleAtFixedRate(this::tick, 0, 150, TimeUnit.MILLISECONDS);
    }

    private void tick() {
        try {
            Calendar c = Calendar.getInstance();
            int min = c.get(Calendar.MINUTE), sec = c.get(Calendar.SECOND);
            int w = getResources().getDisplayMetrics().widthPixels;
            int h = getResources().getDisplayMetrics().heightPixels;
            if (min % 30 == 29 && sec >= 40) { recordButton(w, h); return; }
            if (!(min % 30 == 0 && sec <= 12)) return;
            long now = System.currentTimeMillis();
            if (now - lastAction < 650) return;
            lastAction = now;
            long slot = now / 60000L;
            if (lastPullSlot != slot && sec <= 1) {
                lastPullSlot = slot;
                pullDown(w, h);
                return;
            }
            if (clickExactButton(w, h)) return;
            int x = btnX > 0 ? btnX : (int) (w * 0.80f);
            int y = btnY > 0 ? btnY : (int) (h * 0.235f);
            tap(x, y);
        } catch (Exception ignored) {}
    }

    private void recordButton(int w, int h) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        int bestY = Integer.MAX_VALUE;
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText("待开始")) {
            if (n.getText() == null || !"待开始".equals(n.getText().toString().trim())) continue;
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.centerY() < h * 0.35f && r.centerX() > w * 0.5f && r.centerY() < bestY) {
                bestY = r.centerY(); btnX = r.centerX(); btnY = r.centerY();
            }
        }
    }

    private boolean clickExactButton(int w, int h) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        for (String kw : new String[]{"立即抢", "马上抢", "立即领取", "去抢券", "开抢"}) {
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(kw)) {
                if (n.getText() == null || !kw.equals(n.getText().toString().trim())) continue;
                Rect r = new Rect(); n.getBoundsInScreen(r);
                if (r.centerY() > h * 0.40f) continue;
                tap(r.centerX(), r.centerY());
                return true;
            }
        }
        return false;
    }

    private void tap(int x, int y) {
        int jx = x + (int) (Math.random() * 16 - 8);
        int jy = y + (int) (Math.random() * 10 - 5);
        Path p = new Path(); p.moveTo(jx, jy);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 80)).build(), null, null);
    }

    private void pullDown(int w, int h) {
        Path p = new Path();
        p.moveTo(w / 2f, h * 0.20f);
        p.lineTo(w / 2f, h * 0.55f);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 350)).build(), null, null);
    }

    public void onAccessibilityEvent(AccessibilityEvent e) {}
    public void onInterrupt() {}
    public void onDestroy() { if (exec != null) exec.shutdownNow(); super.onDestroy(); }
}
