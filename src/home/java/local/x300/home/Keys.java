package local.x300.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;

/** Light on-screen keyboard for the remote control: arrows move, OK types, hold OK for a capital letter, Back closes. */
public class Keys extends InputMethodService {
  static final int SHIFT = -1, DEL = -2, LANG = -3, SYM = -4, LEFT = -5, RIGHT = -6, ENTER = -7, SPACE = ' ';
  static final String DIGITS = "1234567890-@";
  static final String[] NAMES = {"РУС", "УКР", "ENG"};
  static final String[] SET_NAMES = {"РУС, УКР, ENG", "РУС, ENG", "УКР, ENG", "Только ENG"}; static final int[][] SETS = {{0, 1, 2}, {0, 2}, {1, 2}, {2}};   // chosen in our settings
  static int set(Context c) { return c.getSharedPreferences("keys", 0).getInt("set", 0) % SETS.length; }
  static void set(Context c, int v) { c.getSharedPreferences("keys", 0).edit().putInt("set", v).apply(); }
  /** The saved language if it is still switched on, otherwise the first one. */
  private int saved() { int[] a = SETS[set(this)]; int l = prefs().getInt("lang", T.lang()); for (int x : a) if (x == l) return l; return a[0]; }
  private int next() { int[] a = SETS[set(this)]; for (int i = 0; i < a.length; i++) if (a[i] == lang) return a[(i + 1) % a.length]; return a[0]; }
  static final String[][] ABC = {
    {DIGITS, "йцукенгшщзхъ", "фывапролджэё", "ячсмитьбю.,?"},
    {DIGITS, "йцукенгшщзхї", "фівапролджєґ", "ячсмитьбю'.,"},
    {DIGITS, "qwertyuiop/:", "asdfghjkl_.,", "zxcvbnm?!&='"}};
  static final String[] MARKS = {DIGITS, "!?.,:;'\"()[]", "/\\|_+=*#%&$€", "<>{}~^`№₴₽°«"};
  static final int[] LAST = {SHIFT, SYM, LANG, SPACE, LEFT, RIGHT, DEL, ENTER};
  static final float[] WIDE = {1.4f, 1.2f, 1.3f, 3f, 1f, 1f, 1.5f, 1.6f};   // 12 columns in total

  private Board view; private int lang, r = 1, c = 0; private boolean caps, marks; private String action = "Ввод";
  private boolean down, held; private final Handler ui = new Handler();
  private final Runnable hold = new Runnable() { public void run() { held = true; longPress(); } };

  @Override public void onCreate() { super.onCreate(); lang = saved(); Dial.start(this); }
  private SharedPreferences prefs() { return getSharedPreferences("keys", 0); }
  @Override public View onCreateInputView() { return view = new Board(this); }
  // The projector pretends to have a hardware keyboard, so Android would hide this one.
  @Override public boolean onEvaluateInputViewShown() { super.onEvaluateInputViewShown(); return true; }
  /** A remote over Bluetooth counts as a real keyboard, and then Android ignores the request of an application to open ours. */
  @Override public boolean onShowInputRequested(int flags, boolean again) { return true; }
  @Override public boolean onEvaluateFullscreenMode() { return false; }

  @Override public void onStartInputView(EditorInfo e, boolean again) {
    super.onStartInputView(e, again);
    int k = e.inputType & InputType.TYPE_MASK_CLASS, v = e.inputType & InputType.TYPE_MASK_VARIATION;
    boolean digits = k == InputType.TYPE_CLASS_NUMBER || k == InputType.TYPE_CLASS_PHONE || k == InputType.TYPE_CLASS_DATETIME;
    boolean latin = k == InputType.TYPE_CLASS_TEXT && (v == InputType.TYPE_TEXT_VARIATION_URI || v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        || v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || v == InputType.TYPE_TEXT_VARIATION_PASSWORD
        || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
    if (!again) { lang = latin ? 2 : saved(); r = digits ? 0 : 1; c = 0; caps = false; marks = false; }
    int a = action(e);
    action = a == EditorInfo.IME_ACTION_SEARCH ? "Найти" : a == EditorInfo.IME_ACTION_GO ? "Перейти" : a == EditorInfo.IME_ACTION_NEXT ? "Далее"
        : a == EditorInfo.IME_ACTION_SEND ? "Отпр." : a == EditorInfo.IME_ACTION_DONE ? "Готово" : "Ввод";
    if (view != null) view.invalidate();
  }
  @Override public void onFinishInputView(boolean f) { ui.removeCallbacks(hold); down = false; super.onFinishInputView(f); }
  private static int action(EditorInfo e) {
    return e == null || (e.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 ? EditorInfo.IME_ACTION_NONE : e.imeOptions & EditorInfo.IME_MASK_ACTION;
  }

  private String[] rows() { return marks ? MARKS : ABC[lang]; }
  private int count(int row) { return row == 4 ? LAST.length : rows()[row].length(); }
  private int code(int row, int i) { return row == 4 ? LAST[i] : rows()[row].charAt(i); }

  private void type(int k, boolean upper) {
    InputConnection ic = getCurrentInputConnection();
    if (k == SHIFT) { caps = !caps; marks = false; }
    else if (k == SYM) marks = !marks;
    else if (k == LANG) { lang = next(); marks = false; prefs().edit().putInt("lang", lang).apply(); }
    else if (ic != null) {
      if (k == DEL) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
      else if (k == LEFT) sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT);
      else if (k == RIGHT) sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT);
      else if (k == ENTER) {
        int a = action(getCurrentInputEditorInfo());
        if (a == EditorInfo.IME_ACTION_NONE || a == EditorInfo.IME_ACTION_UNSPECIFIED) sendKeyChar('\n'); else ic.performEditorAction(a);
      } else {
        String s = String.valueOf((char) k); ic.commitText(caps != upper ? s.toUpperCase() : s, 1);
        caps = false;   // Shift works for one letter
      }
    }
    if (view != null) view.invalidate();
  }
  private void longPress() {
    int k = code(r, c);
    if (k == DEL) { InputConnection ic = getCurrentInputConnection(); if (ic != null) { CharSequence t = ic.getTextBeforeCursor(1000, 0); if (t != null) ic.deleteSurroundingText(t.length(), 0); } }
    else if (k > SPACE) type(k, true);
    else held = false;
  }
  private void move(int dx, int dy) {
    if (dy != 0) { float x = view.mid(r, c); r = (r + dy + 5) % 5; c = view.at(r, x); }
    else c = (c + dx + count(r)) % count(r);
    view.invalidate();
  }
  // Search screens made for TV ask for it ("escapeNorth"): Up from the top row goes to the suggestions, which are between the text and the keyboard.
  private boolean gone;
  private boolean north() { EditorInfo i = getCurrentInputEditorInfo(); return i != null && i.privateImeOptions != null && i.privateImeOptions.contains("escapeNorth"); }
  private void out() { gone = true; requestHideSelf(0); ui.postDelayed(new Runnable() { public void run() { if (!isInputViewShown()) sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN); } }, 250); }
  private static boolean ok(int k) { return k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER; }

  // The stock HDMI and USB-C player asks "exit?" on Back and then opens the stock home screen by name. That one is off, so the
  // player crashed. Keys pass through the keyboard first, also in windows without text: leave the player as the Home button does.
  private boolean leaving;
  private boolean player() { EditorInfo i = getCurrentInputEditorInfo(); return i != null && "com.mstar.tv.tvplayer.ui".equals(i.packageName) && !isInputViewShown(); }

  @Override public boolean onKeyDown(int k, KeyEvent e) {
    if (k == KeyEvent.KEYCODE_BACK && player()) {
      if (e.getRepeatCount() > 0) return true;
      try { startActivity(new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return leaving = true; }
      catch (RuntimeException x) { android.util.Log.e("X300Home", "leave the player", x); }
    }
    // Events with FLAG_SOFT_KEYBOARD are our own cursor keys on their way to the text field.
    if (view == null || !isInputViewShown() || (e.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) != 0) return super.onKeyDown(k, e);
    if (ok(k)) {
      if (e.getRepeatCount() == 0) { down = true; held = false; ui.postDelayed(hold, 600); }
      else if (e.isLongPress() && down && !held) { ui.removeCallbacks(hold); hold.run(); }
      return true;
    }
    switch (k) {
      case KeyEvent.KEYCODE_DPAD_LEFT: move(-1, 0); return true;
      case KeyEvent.KEYCODE_DPAD_RIGHT: move(1, 0); return true;
      case KeyEvent.KEYCODE_DPAD_UP: if (r > 0 || !north()) move(0, -1); else if (e.getRepeatCount() == 0) out(); return true;
      case KeyEvent.KEYCODE_DPAD_DOWN: move(0, 1); return true;
    }
    return super.onKeyDown(k, e);
  }
  @Override public boolean onKeyUp(int k, KeyEvent e) {
    if (k == KeyEvent.KEYCODE_BACK && leaving) { leaving = false; return true; }
    if (k == KeyEvent.KEYCODE_DPAD_UP && gone) { gone = false; return true; }
    if (view == null || !isInputViewShown() || (e.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) != 0) return super.onKeyUp(k, e);
    if (ok(k)) { ui.removeCallbacks(hold); boolean press = down && !held; down = false; if (press) type(code(r, c), false); return true; }
    if (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT) return true;
    return super.onKeyUp(k, e);
  }

  private class Board extends View {
    static final float L = 210, CELL = 125, H = 82, GAP = 8, TOP = 22;   // for a screen 1920 wide
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF box = new RectF();
    Board(Context x) { super(x); text.setTypeface(Typeface.create("sans-serif-medium", 0)); text.setTextAlign(Paint.Align.CENTER); }
    @Override protected void onMeasure(int w, int h) { int x = MeasureSpec.getSize(w); setMeasuredDimension(x, Math.round((TOP * 2 + H * 5 + GAP * 4 + 40) * x / 1920f)); }
    float left(int row, int i) { if (row < 4) return L + i * CELL; float x = L; for (int n = 0; n < i; n++) x += WIDE[n] * CELL; return x; }
    float width(int row, int i) { return (row < 4 ? 1 : WIDE[i]) * CELL - GAP; }
    float mid(int row, int i) { return left(row, i) + width(row, i) / 2; }
    int at(int row, float x) { int best = 0; for (int i = 0; i < count(row); i++) if (x >= left(row, i) - GAP / 2) best = i; return best; }
    void place(int row, int i) { float x = left(row, i), y = TOP + row * (H + GAP); box.set(x, y, x + width(row, i), y + H); }
    @Override protected void onDraw(Canvas k) {
      k.drawColor(0xFF111315); float z = getWidth() / 1920f; k.scale(z, z);
      for (int y = 0; y < 5; y++) for (int i = 0; i < count(y); i++) {
        int n = code(y, i); boolean on = y == r && i == c, lit = n == SHIFT && caps || n == SYM && marks;
        place(y, i); fill.setColor(on ? Color.WHITE : lit ? 0xFF2563C9 : y == 4 || y == 0 ? 0xFF1C1F22 : 0xFF2B2F33); k.drawRoundRect(box, 12, 12, fill);
        String s = n == SHIFT ? "Аа" : n == SYM ? (marks ? "абв" : "#+=") : n == LANG ? NAMES[lang] : n == SPACE ? "Пробел" : n == LEFT ? "◀" : n == RIGHT ? "▶" : n == DEL ? "Стереть" : n == ENTER ? action : String.valueOf((char) n);
        if (n > SPACE && caps) s = s.toUpperCase();
        text.setTextSize(y == 4 ? 30 : 42); text.setColor(on ? 0xFF0B0C0D : 0xFFF3F3F1);
        k.drawText(T.t(s), box.centerX(), box.centerY() + (y == 4 ? 11 : 15), text);
      }
      text.setTextSize(24); text.setColor(0xFFB9BBB8);
      k.drawText(T.t(north() ? "OK: ввести.  Удерживать OK: заглавная буква.  Вверх с цифр: к подсказкам.  Назад: закрыть" : "OK: ввести.  Удерживать OK: заглавная буква, на «Стереть» удалить всё.  Назад: закрыть"), 960, TOP + 5 * H + 4 * GAP + 38, text);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
      if (e.getAction() != MotionEvent.ACTION_UP) return true;
      float x = e.getX() * 1920 / getWidth(), y = e.getY() * 1920 / getWidth();
      for (int a = 0; a < 5; a++) for (int i = 0; i < count(a); i++) { place(a, i); if (box.contains(x, y)) { r = a; c = i; type(code(a, i), false); return true; } }
      return true;
    }
  }
}
