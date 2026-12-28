package ru.interval.timer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.net.Uri;
import android.provider.Settings;
import android.speech.tts.Voice;
import android.view.*;
import android.widget.*;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int BG = 0xFFF7F6F2, INK = 0xFF242333, MUTED = 0xFF7A7889, PURPLE = 0xFF6551D8;
    private Spinner minutes, seconds;
    private TextView durationHint;
    private boolean updatingDuration;
    private Button toggle, languageChoice, voiceChoice;
    private Button backgroundPermission;
    private TextView backgroundStatus;
    private TextView interval, elapsed, remaining, completed, voice;
    private QuarterProgressView progress;
    private TimerService service;
    private boolean bound, running;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((TimerService.LocalBinder) binder).service();
            service.speechSettings().refresh();
            service.setListener(MainActivity.this::render);
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            service = null;
            running = false;
            toggle.setEnabled(false);
            languageChoice.setEnabled(false);
            voiceChoice.setEnabled(false);
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(20), dp(24), dp(24));
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setFocusableInTouchMode(true);
        scroll.addView(root);
        // Apply system-bar insets on Android 15, including landscape and cutouts.
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars;
            if (Build.VERSION.SDK_INT >= 30) {
                bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard));
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(scroll);

        TextView title = label(getString(R.string.app_name), 28, INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add(root, title, -1, -2, 0);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(16), dp(20), dp(16));
        card.setBackground(background(Color.WHITE, 22));
        add(root, card, -1, -2, 16);
        add(card, label("Длительность интервала", 14, INK), -1, -2, 0);
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        add(card, inputRow, -1, -2, 8);
        minutes = durationSpinner(inputRow, "Минуты", 60);
        seconds = durationSpinner(inputRow, "Секунды", 59);
        int savedDuration = getPreferences(MODE_PRIVATE).getInt("duration_seconds",
            getPreferences(MODE_PRIVATE).getInt("minutes", 1) * 60);
        if (savedInstanceState != null) savedDuration = savedInstanceState.getInt("duration_seconds", savedDuration);
        setDurationSelection(Math.max(0, Math.min(IntervalClock.MAX_SECONDS, savedDuration)));
        durationHint = label("От 00:01 до 60:00 · меняется до старта", 12, MUTED);
        add(card, durationHint, -1, -2, 6);

        toggle = new Button(this);
        toggle.setText("Старт");
        toggle.setAllCaps(false);
        toggle.setTextSize(18);
        toggle.setTextColor(Color.WHITE);
        toggle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        toggle.setBackgroundTintList(null);
        toggle.setBackground(background(PURPLE, 20));
        toggle.setEnabled(false);
        toggle.setOnClickListener(view -> toggleTimer());
        add(root, toggle, -1, dp(60), 18);

        interval = label("1", 22, INK);
        interval.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add(root, interval, -1, -2, 24);
        elapsed = label("00:00", 28, INK);
        add(root, elapsed, -1, -2, 12);
        progress = new QuarterProgressView(this);
        add(root, progress, -1, dp(16), 8);
        remaining = label("До следующего · 01:00", 14, MUTED);
        add(root, remaining, -1, -2, 6);

        completed = label("Завершено интервалов: 0", 14, INK);
        add(root, completed, -1, -2, 12);

        LinearLayout backgroundCard = new LinearLayout(this);
        backgroundCard.setOrientation(LinearLayout.VERTICAL);
        backgroundCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        backgroundCard.setBackground(background(Color.WHITE, 22));
        add(root, backgroundCard, -1, -2, 24);
        TextView backgroundTitle = label("Работа с выключенным экраном", 18, INK);
        backgroundTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add(backgroundCard, backgroundTitle, -1, -2, 0);
        backgroundStatus = label("", 12, MUTED);
        add(backgroundCard, backgroundStatus, -1, -2, 10);
        backgroundPermission = choiceButton("Разрешить фоновую работу");
        backgroundPermission.setEnabled(true);
        backgroundPermission.setOnClickListener(view -> requestBackgroundOperation());
        add(backgroundCard, backgroundPermission, -1, -2, 8);
        boolean honor = Build.MANUFACTURER.toLowerCase(Locale.ROOT).contains("honor");
        String backgroundHelp = honor
            ? "На HONOR найдите в настройках «Запуск приложений», выберите MyIntervals, отключите «Автоматическое управление» и включите «Работа в фоновом режиме». При необходимости разрешите также «Автозапуск» и «Косвенный запуск»."
            : "Если звуки всё ещё пропадают: в настройках батареи MyIntervals выберите «Без ограничений» и разрешите работу в фоне, если такая настройка есть.";
        add(backgroundCard, label(backgroundHelp + " Разрешение сохраняется после остановки. Фоновая работа таймера прекращается по кнопке «Стоп».", 12, MUTED), -1, -2, 10);
        refreshBackgroundStatus();

        LinearLayout speechCard = new LinearLayout(this);
        speechCard.setOrientation(LinearLayout.VERTICAL);
        speechCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        speechCard.setBackground(background(Color.WHITE, 22));
        add(root, speechCard, -1, -2, 24);
        TextView speechTitle = label("Озвучивание", 18, INK);
        speechTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        add(speechCard, speechTitle, -1, -2, 0);
        add(speechCard, label("Язык озвучивания номеров", 12, MUTED), -1, -2, 12);
        languageChoice = choiceButton("Подготовка…");
        languageChoice.setOnClickListener(view -> chooseLanguage());
        add(speechCard, languageChoice, -1, -2, 4);
        add(speechCard, label("Голос", 12, MUTED), -1, -2, 12);
        voiceChoice = choiceButton("Подготовка…");
        voiceChoice.setOnClickListener(view -> chooseVoice());
        add(speechCard, voiceChoice, -1, -2, 4);
        voice = label("Подготовка голоса…", 12, MUTED);
        add(speechCard, voice, -1, -2, 12);
        Button settings = choiceButton("Настройки голоса Android");
        settings.setEnabled(true);
        settings.setOnClickListener(view -> openSpeechSettings());
        add(speechCard, settings, -1, -2, 8);
        TextView hint = label("В середине интервала — короткий beep.\nВ конце — только номер: 1, 2, 3…\nПосле выбора голоса прозвучит пример.", 12, MUTED);
        hint.setLineSpacing(dp(3), 1);
        add(root, hint, -1, -2, 8);
        AdapterView.OnItemSelectedListener durationListener = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                onDurationChanged();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
        minutes.setOnItemSelectedListener(durationListener);
        seconds.setOnItemSelectedListener(durationListener);
        onDurationChanged();
    }

    private int selectedSeconds() {
        return Math.max(0, minutes.getSelectedItemPosition()) * 60 + Math.max(0, seconds.getSelectedItemPosition());
    }

    private void setDurationSelection(int totalSeconds) {
        updatingDuration = true;
        int minute = totalSeconds / 60;
        if (minutes.getSelectedItemPosition() != minute) minutes.setSelection(minute);
        int count = minute == 60 ? 1 : 60;
        if (seconds.getCount() != count) setNumberOptions(seconds, count - 1);
        int second = totalSeconds % 60;
        if (seconds.getSelectedItemPosition() != second) seconds.setSelection(second);
        seconds.setEnabled(!running && minute < 60);
        updatingDuration = false;
    }

    private void onDurationChanged() {
        if (updatingDuration || running) return;
        setDurationSelection(Math.min(IntervalClock.MAX_SECONDS, selectedSeconds()));
        int duration = selectedSeconds();
        durationHint.setText(duration == 0 ? "Выберите длительность не меньше 1 секунды" : "От 00:01 до 60:00 · меняется до старта");
        toggle.setEnabled(service != null && duration > 0);
        if (duration > 0) getPreferences(MODE_PRIVATE).edit().putInt("duration_seconds", duration).apply();
        if (service != null) render(service.snapshot(), service.speechSettings().status());
        else remaining.setText(getString(R.string.next_interval, TimerService.formatTime(duration * 1000L)));
    }

    private void toggleTimer() {
        if (service == null) return;
        if (service.snapshot().running) {
            startService(new Intent(this, TimerService.class).setAction(TimerService.STOP));
            return;
        }
        int value = selectedSeconds();
        if (value < 1 || value > IntervalClock.MAX_SECONDS) {
            Toast.makeText(this, "Выберите длительность от 00:01 до 60:00", Toast.LENGTH_SHORT).show();
            return;
        }
        getPreferences(MODE_PRIVATE).edit().putInt("duration_seconds", value).apply();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        toggle.setEnabled(false);
        startForegroundService(new Intent(this, TimerService.class).setAction(TimerService.START).putExtra("duration_seconds", value));
        if (!backgroundAllowed() && !getPreferences(MODE_PRIVATE).getBoolean("background_prompted", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("background_prompted", true).apply();
            requestBackgroundOperation();
        }
    }

    private void render(IntervalClock.Snapshot state, String voiceStatus) {
        running = state.running;
        toggle.setEnabled(running || selectedSeconds() > 0);
        toggle.setText(running ? "Стоп" : "Старт");
        toggle.setBackground(background(running ? INK : PURPLE, 20));
        if (running) setDurationSelection((int) (state.durationMs / 1000));
        minutes.setEnabled(!running);
        seconds.setEnabled(!running && minutes.getSelectedItemPosition() < 60);
        durationHint.setText(selectedSeconds() == 0 ? "Выберите длительность не меньше 1 секунды" : "От 00:01 до 60:00 · меняется до старта");
        boolean fresh = !running && state.completed == 0 && state.elapsedMs == 0;
        long duration = fresh ? selectedSeconds() * 1000L : state.durationMs;
        interval.setText(getString(R.string.current_interval, state.completed + 1));
        elapsed.setText(getString(R.string.elapsed_time, TimerService.formatTime(state.elapsedMs)));
        interval.setContentDescription(getString(R.string.interval_accessibility, state.completed + 1));
        elapsed.setContentDescription(getString(R.string.elapsed_accessibility, TimerService.formatTime(state.elapsedMs)));
        progress.setProgress(duration > 0 ? (int) (state.elapsedMs * 1000 / duration) : 0);
        long left = (duration - state.elapsedMs + 999) / 1000 * 1000;
        remaining.setText(getString(R.string.next_interval, TimerService.formatTime(left)));
        completed.setText(getString(R.string.completed_intervals, state.completed));
        voice.setText(voiceStatus);
        SpeechSettings speech = service.speechSettings();
        languageChoice.setText(speech.languageLabel());
        languageChoice.setEnabled(!speech.languages().isEmpty());
        voiceChoice.setText(speech.voiceName().isEmpty() ? "Выберите голос" : speech.voiceName());
        voiceChoice.setEnabled(!speech.voicesForLanguage().isEmpty());
    }

    @Override protected void onStart() {
        super.onStart();
        bound = bindService(new Intent(this, TimerService.class), connection, BIND_AUTO_CREATE);
    }
    @Override protected void onResume() {
        super.onResume();
        refreshBackgroundStatus();
    }
    @Override protected void onStop() {
        if (service != null) service.setListener(null);
        if (bound) unbindService(connection);
        bound = false;
        service = null;
        super.onStop();
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text); view.setTextSize(size); view.setTextColor(color);
        return view;
    }
    private GradientDrawable background(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color); drawable.setCornerRadius(dp(radius));
        return drawable;
    }
    private void add(LinearLayout parent, View view, int width, int height, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.topMargin = dp(top);
        parent.addView(view, params);
    }

    private Spinner durationSpinner(LinearLayout row, String title, int maximum) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) params.leftMargin = dp(12);
        row.addView(column, params);
        add(column, label(title, 12, MUTED), -1, -2, 0);
        Spinner spinner = new Spinner(this, Spinner.MODE_DROPDOWN);
        spinner.setContentDescription(title);
        setNumberOptions(spinner, maximum);
        add(column, spinner, -1, dp(56), 4);
        return spinner;
    }

    private void setNumberOptions(Spinner spinner, int maximum) {
        String[] values = new String[maximum + 1];
        for (int i = 0; i <= maximum; i++) values[i] = String.format(Locale.ROOT, "%02d", i);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, values) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView item = (TextView) super.getView(position, recycled, parent);
                item.setTextSize(26);
                item.setTextColor(INK);
                return item;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    private Button choiceButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(14);
        button.setTextColor(PURPLE);
        button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setPadding(dp(12), dp(10), dp(12), dp(10));
        button.setMinHeight(dp(48));
        button.setBackgroundTintList(null);
        button.setBackground(background(0xFFF0EDF9, 12));
        button.setEnabled(false);
        return button;
    }

    private void chooseLanguage() {
        if (service == null) return;
        SpeechSettings speech = service.speechSettings();
        List<Locale> languages = speech.languages();
        if (languages.isEmpty()) return;
        String[] labels = new String[languages.size()];
        int selected = -1;
        for (int i = 0; i < languages.size(); i++) {
            labels[i] = languages.get(i).getDisplayName(Locale.forLanguageTag("ru"));
            if (languages.get(i).toLanguageTag().equals(speech.languageTag())) selected = i;
        }
        new AlertDialog.Builder(this).setTitle("Язык озвучивания")
            .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                if (service != null) service.speechSettings().chooseLanguage(languages.get(which).toLanguageTag());
                dialog.dismiss();
            }).setNegativeButton("Отмена", null).show();
    }

    private void chooseVoice() {
        if (service == null) return;
        SpeechSettings speech = service.speechSettings();
        List<Voice> voices = speech.voicesForLanguage();
        if (voices.isEmpty()) return;
        String[] labels = new String[voices.size()];
        int selected = -1;
        for (int i = 0; i < voices.size(); i++) {
            labels[i] = voices.get(i).getName();
            if (voices.get(i).getName().equals(speech.voiceName())) selected = i;
        }
        new AlertDialog.Builder(this).setTitle("Офлайн-голос")
            .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                if (service != null) service.speechSettings().chooseVoice(voices.get(which).getName());
                dialog.dismiss();
            }).setNegativeButton("Отмена", null).show();
    }

    private void openSpeechSettings() {
        try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); }
        catch (ActivityNotFoundException unavailable) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
            catch (ActivityNotFoundException missing) {
                Toast.makeText(this, "Откройте настройки синтеза речи на телефоне", Toast.LENGTH_LONG).show();
            }
        }
    }

    private boolean backgroundAllowed() {
        return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
    }

    private void refreshBackgroundStatus() {
        if (backgroundStatus == null) return;
        boolean allowed = backgroundAllowed();
        backgroundStatus.setText(allowed
            ? "MyIntervals разрешена работа без оптимизации батареи. На некоторых телефонах требуется также разрешить работу в фоне в настройках производителя."
            : "Android может задерживать звуки при погашенном экране. Разрешите MyIntervals работать без оптимизации батареи. Это может увеличить расход заряда во время отсчёта.");
        backgroundPermission.setText(allowed ? "Настройки приложения" : "Разрешить фоновую работу");
    }

    // Continuous user-started interval cues are the core function and can be sub-second.
    // Doze blocks the wake lock; rate-limited idle alarms / WorkManager cannot replace it.
    // This opens Android's own consent dialog and never changes the setting silently.
    @android.annotation.SuppressLint("BatteryLife")
    private void requestBackgroundOperation() {
        Uri app = Uri.parse("package:" + getPackageName());
        if (!backgroundAllowed()) {
            if (openSettings(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app))) return;
            if (openSettings(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) return;
        }
        if (openSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))) return;
        if (!openSettings(new Intent(Settings.ACTION_SETTINGS))) {
            Toast.makeText(this, "В настройках батареи разрешите MyIntervals работу без ограничений", Toast.LENGTH_LONG).show();
        }
    }

    private boolean openSettings(Intent intent) {
        try { startActivity(intent); return true; }
        catch (ActivityNotFoundException | SecurityException unavailable) { return false; }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("duration_seconds", selectedSeconds());
        super.onSaveInstanceState(outState);
    }
}
