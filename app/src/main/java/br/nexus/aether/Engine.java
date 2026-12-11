package br.nexus.aether;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.util.Random;

public class Engine extends Service {
  static volatile float volume = 0.3f;
  private volatile int generation;
  private Thread thread;
  private AudioFocusRequest focus;
  private final BroadcastReceiver unplug = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) { generation++; stopSelf(); }
  };
  public IBinder onBind(Intent i) { return null; }
  public void onCreate() {
    registerReceiver(unplug, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
  }
  public int onStartCommand(Intent in, int flags, int id) {
    if (in == null || "stop".equals(in.getAction())) { generation++; stopSelf(); return START_NOT_STICKY; }
    NotificationManager nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("a", "Sessão", NotificationManager.IMPORTANCE_LOW));
    PendingIntent stop = PendingIntent.getService(this, 1,
        new Intent(this, Engine.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
    startForeground(1, new Notification.Builder(this, "a").setSmallIcon(android.R.drawable.ic_media_play)
        .setContentTitle("AETHER tocando (toque para parar)").setContentIntent(stop).build());
    int mine = ++generation;
    if (thread != null) try { thread.join(500); } catch (InterruptedException e) { }
    AudioManager am = getSystemService(AudioManager.class);
    if (focus != null) am.abandonAudioFocusRequest(focus);
    focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setOnAudioFocusChangeListener(f -> { if (f < 0) { generation++; stopSelf(); } }).build();
    am.requestAudioFocus(focus);
    int mode = in.getIntExtra("mode", 0);
    double carrier = in.getDoubleExtra("carrier", 400), beat = in.getDoubleExtra("beat", 10);
    int minutes = in.getIntExtra("minutes", 5);
    boolean blind = in.getBooleanExtra("blind", false);
    thread = new Thread(() -> play(mine, mode, carrier, beat, minutes, blind));
    thread.start();
    return START_NOT_STICKY;
  }
  private void play(int mine, int mode, double fc, double fb, int minutes, boolean blind) {
    final int rate = 48000, n = 1024;
    PowerManager.WakeLock lock = getSystemService(PowerManager.class)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aether:audio");
    lock.acquire((minutes + 1) * 60000L);
    AudioTrack t = new AudioTrack.Builder()
        .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
        .setBufferSizeInBytes(Math.max(n * 16, AudioTrack.getMinBufferSize(rate,
            AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT))).build();
    float[] buf = new float[n * 2];
    double p1 = 0, p2 = 0, pb = 0, b0 = 0, b1 = 0, b2 = 0, brown = 0, tau = 2 * Math.PI;
    float gain = 0;
    long done = 0, total = minutes * 60L * rate;
    Random r = new Random();
    t.play();
    while (true) {
      boolean ending = mine != generation || done >= total;
      if (ending && gain <= 0) break;
      for (int i = 0; i < n; i++) {
        gain = ending || done >= total ? Math.max(0, gain - 1f / 4800) : Math.min(1, gain + 1f / rate);
        p1 = (p1 + tau * fc / rate) % tau;
        p2 = (p2 + tau * (fc + fb) / rate) % tau;
        pb = (pb + tau * fb / rate) % tau;
        double w = r.nextDouble() * 2 - 1, left = Math.sin(p1), right = left;
        if (mode == 0) right = Math.sin(p2);
        else if (mode == 1) left = right = (left + Math.sin(p2)) / 2;
        else if (mode == 2) left = right = left * Math.max(0, Math.min(1, 0.5 + 2 * Math.sin(pb)));
        else if (mode == 4) left = right = w * 0.5;
        else if (mode == 5) {
          b0 = 0.99765 * b0 + w * 0.099046;
          b1 = 0.963 * b1 + w * 0.2965164;
          b2 = 0.57 * b2 + w * 1.0526913;
          left = right = (b0 + b1 + b2 + w * 0.1848) * 0.15;
        } else if (mode == 6) {
          brown = (brown + 0.02 * w) / 1.02;
          left = right = brown * 3.5;
        }
        float g = gain * Math.min(volume, 0.5f);
        buf[2 * i] = (float) Math.max(-1, Math.min(1, left)) * g;
        buf[2 * i + 1] = (float) Math.max(-1, Math.min(1, right)) * g;
        done++;
      }
      t.write(buf, 0, buf.length, AudioTrack.WRITE_BLOCKING);
    }
    t.stop();
    t.release();
    if (lock.isHeld()) lock.release();
    if (mine == generation) {
      if (blind) getSharedPreferences("lab", 0).edit().putBoolean("ready", true).apply();
      stopSelf();
    }
  }
  public void onDestroy() {
    generation++;
    unregisterReceiver(unplug);
    if (focus != null) getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
  }
}
