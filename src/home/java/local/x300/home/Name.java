package local.x300.home;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.*;
import android.util.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

/** The name phones see: screen mirroring (local.x300.screen reads the same setting), YouTube and Bluetooth. */
public class Name extends Activity {
  static final String KEY = "x300_name", STOCK = "NOMVDIC X300"; private static final int MAX = 24;
  private EditText field;

  static String get(Context c) { String s = Settings.Global.getString(c.getContentResolver(), KEY); return s == null || s.isEmpty() ? STOCK : s; }
  /** An empty name returns the usual one. */
  private boolean set(String s) {
    s = s.replaceAll("[\\p{Cntrl}<>&\"]", " ").trim().replaceAll(" +", " ");
    try { Settings.Global.putString(getContentResolver(), KEY, s); } catch (SecurityException e) { Log.w("X300Home", "name: " + e); return false; }
    try { BluetoothAdapter b = BluetoothAdapter.getDefaultAdapter(); if (b != null) b.setName(get(this)); } catch (RuntimeException e) { Log.w("X300Home", "name bt: " + e); } return true;
  }
  private TextView text(String s, float size, int color, boolean bold) { TextView t = new TextView(this); t.setText(T.t(s)); t.setTextColor(color); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size); if (bold) t.setTypeface(Typeface.create("sans-serif-medium", 0)); return t; }
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); final float u = getResources().getDisplayMetrics().widthPixels / 1920f; LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setBackgroundColor(0xFF060607); int p = (int) (96 * u); v.setPadding(p, (int) (60 * u), p, 0);
    v.addView(text("Имя проектора", 48 * u, Home.LIGHT, true)); EditText f = field = new EditText(this);
    f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); f.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN); f.setSingleLine(); f.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX)}); f.setTextColor(Home.LIGHT); f.setTextSize(TypedValue.COMPLEX_UNIT_PX, 44 * u);
    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(Home.DARK); g.setCornerRadius(16 * u); g.setStroke((int) (4 * u), Home.LIGHT); f.setBackground(g); int q = (int) (28 * u); f.setPadding(q, q, q, q); f.setText(get(this)); f.setSelection(f.length());
    LinearLayout.LayoutParams m = new LinearLayout.LayoutParams((int) (1200 * u), -2); m.topMargin = (int) (30 * u); v.addView(f, m);
    final TextView h = text("Так проектор виден на телефоне.  «Готово»: сохранить.  Назад: отмена", 28 * u, Home.GREY, false); LinearLayout.LayoutParams n = new LinearLayout.LayoutParams(-1, -2); n.topMargin = (int) (24 * u); v.addView(h, n);
    f.setOnEditorActionListener((x, a, e) -> { if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true; if (set(f.getText().toString())) finish(); else h.setText(T.t("Не удалось изменить")); return true; });
    setContentView(v); f.requestFocus(); f.postDelayed(() -> { if (!isFinishing()) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(f, 0); }, 200);
  }
  @Override protected void onStop() { super.onStop(); finish(); }
}
