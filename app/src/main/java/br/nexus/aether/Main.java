package br.nexus.aether;
import android.app.Activity;
import android.content.*;
import android.os.*;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
  private LinearLayout box;
  private TextView info;
  private SharedPreferences lab;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final List<Long> times = new ArrayList<>();
  private long shown;

  public void onCreate(Bundle s) {
    super.onCreate(s);
    lab = getSharedPreferences("lab", 0);
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setPadding(40, 90, 40, 90);
    ScrollView scroll = new ScrollView(this);
    scroll.addView(box);
    setContentView(scroll);
    label("AETHER · laboratório de som").setTextSize(24);
    label("Use volume baixo. Binaural exige fones. Não trata doenças. Não use dirigindo. Se tiver epilepsia, consulte um médico antes.");
    Spinner mode = new Spinner(this);
    mode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
        new String[]{"Binaural", "Monaural", "Isocrônico", "Tom puro", "Ruído branco", "Ruído rosa", "Ruído marrom"}));
    box.addView(mode);
    EditText carrier = field("Portadora (20 a 1500 Hz)", "400");
    EditText beat = field("Batimento (0,5 a 40 Hz)", "10");
    EditText minutes = field("Duração (1 a 60 min)", "15");
    label("Volume (limitado)");
    SeekBar vol = new SeekBar(this);
    vol.setMax(50);
    vol.setProgress((int) (Engine.volume * 100));
    vol.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar b, int p, boolean u) { Engine.volume = p / 100f; }
      public void onStartTrackingTouch(SeekBar b) { }
      public void onStopTrackingTouch(SeekBar b) { }
    });
    box.addView(vol);
    button("▶ Tocar", v -> {
      lab.edit().remove("cond").remove("ready").apply();
      start(mode.getSelectedItemPosition(), num(carrier, 20, 1500), num(beat, 0.5, 40), (int) num(minutes, 1, 60), false);
    });
    button("■ Parar", v -> startService(new Intent(this, Engine.class).setAction("stop")));
    label("MODO CEGO: 5 min com ou sem batimento de 10 Hz (sorteado e oculto). Depois, teste de reação.");
    button("Iniciar sessão cega", v -> {
      int cond = new Random().nextInt(2);
      lab.edit().putInt("cond", cond).remove("ready").apply();
      start(0, 400, cond == 1 ? 10 : 0, 5, true);
    });
    button("Fazer teste de reação", v -> {
      if (!lab.getBoolean("ready", false)) info.setText("Complete uma sessão cega primeiro.");
      else if (times.isEmpty() && shown == 0) next();
    });
    Button tap = button("TOQUE quando aparecer AGORA", v -> tap());
    tap.setMinHeight(300);
    info = label("");
    report();
  }
  private void start(int mode, double c, double b, int min, boolean blind) {
    startForegroundService(new Intent(this, Engine.class).putExtra("mode", mode).putExtra("carrier", c)
        .putExtra("beat", b).putExtra("minutes", min).putExtra("blind", blind));
  }
  private void next() {
    shown = -1;
    info.setText("Espere... (" + (times.size() + 1) + "/10)");
    handler.postDelayed(() -> { shown = SystemClock.uptimeMillis(); info.setText("AGORA"); },
        1000 + new Random().nextInt(2500));
  }
  private void tap() {
    if (shown == 0) return;
    if (shown < 0) { handler.removeCallbacksAndMessages(null); next(); return; }
    times.add(SystemClock.uptimeMillis() - shown);
    if (times.size() < 10) { next(); return; }
    Collections.sort(times);
    long median = (times.get(4) + times.get(5)) / 2;
    int c = lab.getInt("cond", 0);
    lab.edit().putLong("sum" + c, lab.getLong("sum" + c, 0) + median)
        .putInt("n" + c, lab.getInt("n" + c, 0) + 1).remove("ready").apply();
    times.clear();
    shown = 0;
    report();
  }
  private void report() {
    int a = lab.getInt("n0", 0), b = lab.getInt("n1", 0);
    if (a < 5 || b < 5) info.setText("Sessões cegas registradas: " + (a + b) + ". Resultado aparece com 5+ de cada tipo.");
    else info.setText("Sem batimento: " + lab.getLong("sum0", 0) / a + " ms (" + a + ")\nCom 10 Hz: "
        + lab.getLong("sum1", 0) / b + " ms (" + b + ")\nMenor = mais rápido. Amostra pequena não prova efeito.");
  }
  private double num(EditText e, double min, double max) {
    double v = min;
    try { v = Double.parseDouble(e.getText().toString().replace(',', '.')); } catch (NumberFormatException x) { }
    v = Math.max(min, Math.min(max, v));
    e.setText(v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v));
    return v;
  }
  private TextView label(String s) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setPadding(0, 20, 0, 10);
    box.addView(t);
    return t;
  }
  private EditText field(String name, String value) {
    label(name);
    EditText e = new EditText(this);
    e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
    e.setText(value);
    box.addView(e);
    return e;
  }
  private Button button(String s, View.OnClickListener l) {
    Button b = new Button(this);
    b.setText(s);
    b.setOnClickListener(l);
    box.addView(b);
    return b;
  }
}
