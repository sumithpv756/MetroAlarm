package com.sumith.metroalarm;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.widget.*;

public class MainActivity extends Activity implements LocationListener {
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout box;
    private TextView where, trip;
    private EditText name;
    private Spinner stop;
    private Location here;
    private SharedPreferences p;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("s", 0);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 96, 48, 48);
        box.setBackgroundColor(0xFFF3F6FA);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(box);
        setContentView(sv);
        text("Metro Alarm", 30, 0xFFC8102E);
        where = card("Finding your location...");
        button("Open my location in Maps", 0xFF455A64, () -> {
            if (here == null) return;
            String q = here.getLatitude() + "," + here.getLongitude();
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + q + "?q=" + q))); }
            catch (Exception e) { toast("No maps app found"); }
        });
        text("Your name", 14, 0xFF555555);
        name = new EditText(this);
        name.setText(p.getString("name", "Sumith"));
        box.addView(name);
        text("Where are you going?", 14, 0xFF555555);
        stop = new Spinner(this);
        stop.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Stops.NAMES));
        box.addView(stop);
        button("Set my bus stop", 0xFF1565C0, this::setBus);
        button("START ALARM", 0xFF2E7D32, this::start);
        button("STOP", 0xFFC8102E, () -> stopService(new Intent(this, AlarmService.class)));
        trip = card("No trip running");
        requestPermissions(Build.VERSION.SDK_INT >= 33
            ? new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS}
            : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setPadding(0, 16, 0, 8);
        box.addView(t);
        return t;
    }
    private GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(32);
        return g;
    }
    private TextView card(String s) {
        TextView t = text(s, 18, 0xFF17202A);
        t.setBackground(round(0xFFFFFFFF)); t.setPadding(40, 40, 40, 40);
        return t;
    }
    private void button(String s, int color, Runnable r) {
        Button b = new Button(this);
        b.setText(s); b.setTextColor(0xFFFFFFFF); b.setBackground(round(color));
        b.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = 24;
        box.addView(b, lp);
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void setBus() {
        EditText e = new EditText(this);
        e.setHint("25.00000, 55.15000");
        double[] old = Stops.get(Stops.BUS, p);
        if (old != null) e.setText(old[0] + ", " + old[1]);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Bus stop location")
            .setMessage("Paste latitude, longitude from Google Maps, or use where you are now.")
            .setView(e)
            .setPositiveButton("Save", (x, w) -> {
                try {
                    String[] s = e.getText().toString().split(",");
                    save(Double.parseDouble(s[0].trim()), Double.parseDouble(s[1].trim()));
                } catch (Exception ex) { toast("Wrong format, not saved"); }
            })
            .setNeutralButton("Use current", (x, w) -> {
                if (here == null) toast("No location yet"); else save(here.getLatitude(), here.getLongitude());
            }).create();
        d.show();
    }
    private void save(double a, double o) {
        p.edit().putFloat("lat", (float) a).putFloat("lon", (float) o).apply();
        toast("Bus stop saved");
    }

    private void start() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != 0) { toast("Allow precise location in Settings"); return; }
        int t = stop.getSelectedItemPosition();
        if (Stops.get(t, p) == null) { toast("Set your bus stop first"); return; }
        p.edit().putString("name", name.getText().toString().trim()).apply();
        startForegroundService(new Intent(this, AlarmService.class).putExtra("target", t));
    }

    private final Runnable ui = new Runnable() {
        public void run() {
            trip.setText(AlarmService.running ? AlarmService.status : "No trip running");
            if (AlarmService.popup != null) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Get ready!").setMessage(AlarmService.popup).setPositiveButton("OK", null).show();
                AlarmService.popup = null;
            }
            h.postDelayed(this, 1000);
        }
    };

    @Override protected void onResume() { super.onResume(); listen(); h.post(ui); }
    @Override protected void onPause() {
        super.onPause();
        h.removeCallbacks(ui);
        getSystemService(LocationManager.class).removeUpdates(this);
    }
    @Override public void onRequestPermissionsResult(int c, String[] s, int[] r) { listen(); }

    private void listen() {
        LocationManager lm = getSystemService(LocationManager.class);
        try {
            for (String prov : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER})
                if (lm.getAllProviders().contains(prov)) lm.requestLocationUpdates(prov, 2000, 0, this);
        } catch (SecurityException e) { where.setText("Location permission needed"); }
    }

    public void onLocationChanged(Location l) {
        here = l;
        int best = 0;
        float near = Float.MAX_VALUE;
        float[] r = new float[1];
        for (int i = 0; i < Stops.POS.length; i++) {
            Location.distanceBetween(l.getLatitude(), l.getLongitude(), Stops.POS[i][0], Stops.POS[i][1], r);
            if (r[0] < near) { near = r[0]; best = i; }
        }
        where.setText(String.format("You are here\n%.5f, %.5f\nNearest listed station: %s (%.1f km)", l.getLatitude(), l.getLongitude(), Stops.NAMES[best], near / 1000));
    }
    public void onProviderEnabled(String s) {}
    public void onProviderDisabled(String s) {}
    public void onStatusChanged(String s, int i, Bundle b) {}
}
