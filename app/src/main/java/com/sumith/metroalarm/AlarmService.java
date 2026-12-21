package com.sumith.metroalarm;
import android.app.*;
import android.content.*;
import android.location.*;
import android.media.*;
import android.os.*;
import android.speech.tts.TextToSpeech;

public class AlarmService extends Service implements LocationListener {
    static boolean running;
    static String status = "", popup;
    private final Handler h = new Handler(Looper.getMainLooper());
    private LocationManager lm;
    private TextToSpeech tts;
    private Ringtone ring;
    private PowerManager.WakeLock wake;
    private SharedPreferences p;
    private int target;
    private double dist = -1, speed;
    private long fixAt, gpsAt;
    private boolean first, second;

    public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        p = getSharedPreferences("s", 0);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("run", "Trip tracking", NotificationManager.IMPORTANCE_LOW));
        NotificationChannel c = new NotificationChannel("alert", "Arrival alerts", NotificationManager.IMPORTANCE_HIGH);
        c.setSound(null, null);
        c.enableVibration(true);
        nm.createNotificationChannel(c);
        tts = new TextToSpeech(this, s -> {});
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "metro:trip");
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || "stop".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        startForeground(1, note("run", "Trip started"));
        running = true;
        if (!wake.isHeld()) wake.acquire(3 * 60 * 60 * 1000L);
        setTarget(i.getIntExtra("target", 0));
        lm = getSystemService(LocationManager.class);
        try {
            lm.removeUpdates(this);
            for (String prov : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER})
                if (lm.getAllProviders().contains(prov)) lm.requestLocationUpdates(prov, 1000, 0, this);
        } catch (SecurityException e) { stopSelf(); }
        h.removeCallbacks(tick);
        h.post(tick);
        return START_NOT_STICKY;
    }

    private void setTarget(int t) {
        target = t; first = second = false; dist = -1;
        speed = t == Stops.BUS ? 7 : 12; // average m/s until GPS measures it
        status = "Waiting for location...";
    }

    public void onLocationChanged(Location l) {
        long now = SystemClock.elapsedRealtime();
        boolean gps = LocationManager.GPS_PROVIDER.equals(l.getProvider());
        if (!gps && (now - gpsAt < 10000 || l.getAccuracy() > 200)) return;
        double[] t = Stops.get(target, p);
        if (t == null) return;
        float[] r = new float[1];
        Location.distanceBetween(l.getLatitude(), l.getLongitude(), t[0], t[1], r);
        dist = r[0];
        fixAt = now;
        if (gps) gpsAt = now;
        if (l.hasSpeed() && l.getSpeed() > 3) speed = 0.9 * speed + 0.1 * l.getSpeed();
        check();
    }

    private final Runnable tick = new Runnable() {
        public void run() { check(); h.postDelayed(this, 1000); }
    };

    private void check() {
        if (dist < 0) return;
        double age = (SystemClock.elapsedRealtime() - fixAt) / 1000.0;
        boolean lost = age > 5;
        double left = lost ? Math.max(0, dist - speed * age) : dist;
        int eta = (int) (left / Math.max(speed, 3));
        String name = Stops.NAMES[target], me = p.getString("name", "Sumith");
        String at = new java.text.SimpleDateFormat("h:mm a").format(new java.util.Date(System.currentTimeMillis() + eta * 1000L));
        status = name + "\n" + (int) left + " m  •  " + eta / 60 + " min " + eta % 60 + " sec\nReach about " + at + (lost ? "\nGPS lost: estimating by average speed" : "");
        getSystemService(NotificationManager.class).notify(1, note("run", status.replace('\n', ' ')));
        if (target == Stops.BUS) {
            if (!first && eta <= 45) { first = true; alert(me + ", you will reach your bus stop in 45 seconds"); }
        } else {
            if (!second && eta <= 15) { first = second = true; alert(me + ", you will reach " + name + " in 15 seconds"); }
            else if (!first && eta <= 60) { first = true; alert(me + ", you will reach " + name + " in 1 minute"); }
            // after arriving at DIP, switch to the bus leg
            if (target == 0 && second && !lost && dist < 150 && Stops.get(Stops.BUS, p) != null) setTarget(Stops.BUS);
        }
    }

    private Notification note(String channel, String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, channel).setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle("Metro Alarm").setContentText(text).setContentIntent(open).setOnlyAlertOnce("run".equals(channel)).build();
    }

    private void alert(String msg) {
        popup = msg;
        getSystemService(NotificationManager.class).notify(2, note("alert", msg));
        AudioAttributes a = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build();
        if (ring != null) ring.stop();
        ring = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if (ring != null) { ring.setAudioAttributes(a); ring.play(); }
        getSystemService(Vibrator.class).vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 300, 600, 300, 600}, -1), a);
        h.postDelayed(() -> {
            if (ring != null) ring.stop();
            tts.setAudioAttributes(a);
            tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "a");
        }, 4000);
    }

    @Override public void onDestroy() {
        running = false; status = "";
        h.removeCallbacksAndMessages(null);
        if (lm != null) lm.removeUpdates(this);
        if (ring != null) ring.stop();
        tts.shutdown();
        if (wake.isHeld()) wake.release();
    }
    public void onProviderEnabled(String s) {}
    public void onProviderDisabled(String s) {}
    public void onStatusChanged(String s, int i, Bundle b) {}
}
