
package cz.bakaprumery.app;

import android.os.Handler;
import android.os.Looper;
import android.app.Dialog;
import android.app.DatePickerDialog;
import android.app.ProgressDialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.print.PageRange;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import android.view.ViewGroup;

import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class MainActivity extends AppCompatActivity {

    private static final String DEFAULT_SERVER =
            "https://znamky.panska.cz";

    private static final String PRIVACY_POLICY_URL =
            "https://moje-znamky.cz/ochrana-soukromi.html";

    private static final String SERVER_KEY = "server_url";
    private static final String SCHOOL_NAME_KEY = "school_display_name";
    private static final String TOKEN_KEY = "refresh_token";
    private static final String USER_KEY = "username";
    private static final String USER_PROFILE_CACHE_KEY = "user_profile_cache";
    private static final String PARENT_SIGNATURE_KEY = "apology_parent_signature";
    private static final String CACHE_KEY = "marks_cache";
    private static final String LOCAL_KEY = "local_marks";
    private static final String DARK_KEY = "dark_mode";
    private static final String SCALE_KEY = "ui_scale";
    private static final String RECEIVED_MESSAGES_CACHE_KEY = "received_messages_html_cache";
    /** Kam má aplikace skočit po klepnutí na oznámení (NotificationJobService.KIND_*). */
    static final String EXTRA_OPEN_TARGET = "cz.bakaprumery.app.OPEN_TARGET";
    /** Datum yyyy-MM-dd změny v rozvrhu – rozvrh se otevře na jejím týdnu. */
    static final String EXTRA_OPEN_DATE = "cz.bakaprumery.app.OPEN_DATE";
    /** Spuštění po přepnutí účtu uvnitř aplikace (ne nové otevření aplikace uživatelem). */
    private static final String EXTRA_ACCOUNT_SWITCH = "cz.bakaprumery.app.ACCOUNT_SWITCH";
    private static final String TIMETABLE_CACHE_PREFIX = "timetable_cache_";

    // Jedna pomalá síťová operace nesmí zablokovat načítání všech ostatních stránek.
    private final ExecutorService executor =
            Executors.newFixedThreadPool(4);

    // Refresh tokeny se mohou po obnovení změnit; stejný zámek používá i služba oznámení.
    static final Object AUTH_TOKEN_LOCK = new Object();
    private static final String NOTIFICATIONS_ENABLED_KEY = "notifications_enabled";
    private static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 8041;
    private static final int REQUEST_SAVE_TIMETABLE_EXPORT = 9253;
    private static final String PENDING_TIMETABLE_PDF_FILE = "timetable_export_pending.pdf";
    private static final String PENDING_TIMETABLE_JPG_FILE = "timetable_export_pending.jpg";
    private static final String TIMETABLE_EXPORT_PREFS = "timetable_export_options";
    private boolean timetableExportPreparing = false;

    private JSONObject absenceData;
    private JSONObject accountProfile;
    private String accountUserType = "";
    private boolean accountCanSendMessages = false;
    private int absenceTab = 0;
    private String expandedAbsenceMonth = null;
    private final ArrayList<Subject> subjects = new ArrayList<>();

    private SharedPreferences prefs;
    /** Aktivní účet (null = žádný přihlášený účet). Demo režim je speciální položka. */
    private AccountRegistry.Account account;
    private boolean demoMode;
    private DemoBackend demoBackend;
    private String tokenKeyAlias = AccountRegistry.LEGACY_TOKEN_ALIAS;
    private boolean reloginPromptShown;
    private boolean removingAccount;
    private ScrollView scroll;
    private LinearLayout content;
    private LinearLayout subjectList;

    private String expandedFinalYearKey = null;
    private String expandedOverviewYearKey = null;
    private TextView mainTitle;
    private TextView navigationButton;
    private TextView headerSubtitle;
    private TextView headerSettingsButton;
    private boolean semesterSwipeAnimating = false;
    private boolean timetableShowingPermanentFallback = false;

    // Stav stránky zachováme při otočení telefonu.
    private static final String STATE_ACTIVE_PAGE = "state_active_page";
    private static final String STATE_ABSENCE_TAB = "state_absence_tab";
    private static final String STATE_SEMESTER_TAB = "state_semester_tab";
    private static final String STATE_EXPANDED_FINAL_YEAR = "state_expanded_final_year";
    private static final String STATE_EXPANDED_OVERVIEW_YEAR = "state_expanded_overview_year";
    private static final String STATE_RECENT_GRADES_MODE = "state_recent_grades_mode";
    private static final String STATE_EXPANDED_SUBJECT = "state_expanded_subject";
    private static final String STATE_TIMETABLE_MODE = "state_timetable_mode";
    private static final String STATE_TIMETABLE_DATE = "state_timetable_date";
    private static final String STATE_TIMETABLE_SCROLL_X = "state_timetable_scroll_x";
    private static final String STATE_TIMETABLE_SELECTOR_SCROLL_X = "state_timetable_selector_scroll_x";
    private static final String STATE_MESSAGES_TAB = "state_messages_tab";
    private static final String STATE_SCROLL_Y = "state_scroll_y";

    private String activePage = "home";
    private boolean timetableFullWidth = false;
    private JSONObject timetableData;
    private JSONObject timetableSubjectsData;
    // week / next / 2weeks / 3weeks / 4weeks / permanent / calendar
    private String timetableMode = "week";
    private String timetableDate = "";
    private android.widget.HorizontalScrollView timetableHorizontalScrollView;
    private int timetableHorizontalScrollX = 0;
    // Pozice horní řady výběru týdnů se musí zachovat i při překreslení rozvrhu.
    private android.widget.HorizontalScrollView timetableModeSelectorScrollView;
    private int timetableModeSelectorScrollX = 0;
    // Časovou osu automaticky zobrazíme jen při prvním otevření rozvrhu,
    // nikdy při pravidelné aktualizaci již otevřené tabulky.
    private boolean timetableInitialPositionPending = false;
    private View timetableTimeIndicator;

    // Skrytý WebView načítá detailní docházku hodin z webového rozhraní Bakalářů.
    // Mobilní API v3 poskytuje rozvrh, ale docházkový stav každého atomu je dostupný
    // v odpovědi /Timetable/GetContentData.
    private static final String TIMETABLE_ATTENDANCE_CACHE_PREFIX = "timetable_attendance_";
    private WebView timetableAttendanceWebView;
    private boolean timetableAttendanceWebViewLoading = false;
    private boolean timetableAttendanceWebViewReady = false;
    private long timetableAttendanceRequestGeneration = 0L;
    private JSONObject timetableAttendanceData;
    private String timetableAttendanceMode = "";
    private String timetableAttendanceDate = "";

    private final Handler timetableClockHandler = new Handler(Looper.getMainLooper());
    private Runnable timetableClockRunnable;
    private int systemInsetLeft;
    private int systemInsetTop;
    private int systemInsetRight;
    private int systemInsetBottom;
    // Aktuální spodní inset klávesnice (IME). Na edge-to-edge Androidu 15+
    // se samotný adjustResize nemusí projevit zmenšením ScrollView, proto
    // podle skutečného překryvu upravujeme jeho spodní bezpečnou oblast.
    private int imeInsetBottom;
    private int pendingRestoreScrollY;
    private boolean pendingScrollRestore;
    // Identifies the current visit/page selection; invalidates stale delayed scroll callbacks.
    private long navigationGeneration = 0L;

    private JSONObject semesterFinalMarks;
    private JSONObject semesterMeasures;
    private JSONObject receivedMessagesData;
    private JSONObject noticeboardMessagesData;
    private String receivedMessagesError;
    private String noticeboardMessagesError;
    private int messagesTab = 0;

    // Skrytý WebView slouží pouze k načtení HTML historie; nikdy se nezobrazuje uživateli.
    private WebView receivedMessagesWebView;
    private boolean receivedWebViewLoading = false;
    private boolean receivedWebViewAttempted = false;
    // Tečka s počtem nepřečtených zpráv na ikoně „Zprávy“ v Menu (bez nepřečtených skrytá).
    private TextView homeMessagesBadge;
    private android.widget.ImageView homeMessagesIcon;
    private long unreadCheckedAt = 0L;
    private boolean receivedWebViewExtractionRunning = false;
    private int receivedWebViewExtractionAttempts = 0;
    private String receivedWebViewError;
    private boolean receivedMessagesFromWebHistory = false;

    private int semesterTab = 0;
    private boolean dark;
    private float uiScale = 1.0f;
    private int normalScaleTapCount = 0;
    private String refreshToken;
    private static final String LAST_SUCCESSFUL_UPDATE_KEY = "last_successful_update_ms";
    private static final String ABSENCE_PREDICTION_LIMIT_KEY = "absence_prediction_limit_percent";
    private static final String ABSENCE_PREDICTION_OVERRIDES_KEY = "absence_prediction_subject_overrides";
    private static final String ABSENCE_PREDICTION_SELECTED_SUBJECT_KEY = "absence_prediction_selected_subject";
    private static final String LAST_SEEN_APP_VERSION_KEY = "last_seen_app_version_code";
    private static final String LAST_APP_UPDATE_TIME_KEY = "last_app_update_time_ms";
    /** Stav aplikace společný pro všechny účty (např. zobrazení poznámek k aktualizaci). */
    private static final String APP_STATE_PREFS = "mz_app_state";
    private static final String DEMO_STATE_KEY = "demo_backend_state";
    private static final long AUTO_REFRESH_INTERVAL_MS = 30_000L;

    private final Handler autoRefreshHandler =
            new Handler(Looper.getMainLooper());

    private long lastRefreshAttemptAt = 0L;

    /** Pevná frekvence automatické aktualizace dat při otevřené aplikaci. */
    private long autoRefreshIntervalMs() {
        return AUTO_REFRESH_INTERVAL_MS;
    }

    private void markSuccessfulUpdate() {
        long now = System.currentTimeMillis();
        if (prefs != null) prefs.edit().putLong(LAST_SUCCESSFUL_UPDATE_KEY, now).apply();
    }

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (refreshToken != null
                    && !refreshToken.isEmpty()
                    && !isFinishing()) {

                refreshMarks();
                refreshCurrentPageData();

                long interval = autoRefreshIntervalMs();
                if (interval > 0L) autoRefreshHandler.postDelayed(this, interval);
            }
        }
    };

    private void startAutoRefresh() {
        autoRefreshHandler.removeCallbacks(autoRefreshRunnable);

        long interval = autoRefreshIntervalMs();
        if (refreshToken != null && !refreshToken.isEmpty() && interval > 0L) {
            autoRefreshHandler.postDelayed(autoRefreshRunnable, interval);
        }
    }

    private String expandedSubject;
    private boolean recentGradesMode = false;

    private int backgroundColor;
    private int cardColor;
    private int textColor;
    private int secondaryColor;
    private int borderColor;
    private int accentColor;
    private int fieldColor;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        // Modern Android back gestures no longer reliably call the deprecated
        // Activity.onBackPressed(). Every section is a child of Menu, so Back
        // returns to Menu; Back on Menu closes the activity.
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!"home".equals(activePage)) {
                    showHomePage();
                } else {
                    finish();
                }
            }
        });

        if (state != null) {
            activePage = state.getString(STATE_ACTIVE_PAGE, "home");
            int restoredAbsenceTab = state.getInt(STATE_ABSENCE_TAB, 0);
            // Staré záložky Po dnech (1) a Po měsících (2) jsou nyní sjednocené.
            // Predikce se přesunula z indexu 3 na index 2.
            absenceTab = restoredAbsenceTab == 3 ? 2
                    : (restoredAbsenceTab == 1 || restoredAbsenceTab == 2 ? 1
                    : restoredAbsenceTab);
            expandedAbsenceMonth = state.getString("state_expanded_absence_month");
            semesterTab = state.getInt(STATE_SEMESTER_TAB, 0);
            expandedFinalYearKey = state.getString(STATE_EXPANDED_FINAL_YEAR);
            expandedOverviewYearKey = state.getString(STATE_EXPANDED_OVERVIEW_YEAR);
            recentGradesMode = state.getBoolean(STATE_RECENT_GRADES_MODE, false);
            expandedSubject = state.getString(STATE_EXPANDED_SUBJECT);
            pendingRestoreScrollY = state.getInt(STATE_SCROLL_Y, 0);
            pendingScrollRestore = true;
            timetableMode = state.getString(STATE_TIMETABLE_MODE, "week");
            timetableDate = state.getString(STATE_TIMETABLE_DATE, "");
            timetableHorizontalScrollX = state.getInt(STATE_TIMETABLE_SCROLL_X, 0);
            timetableModeSelectorScrollX = state.getInt(STATE_TIMETABLE_SELECTOR_SCROLL_X, 0);
            messagesTab = state.getInt(STATE_MESSAGES_TAB, 0);
        } else {
            activePage = "home";
        }

        // Účet verze ≤ 1.0.1 se zapíše do seznamu účtů (bez kopírování dat); pak se otevře
        // izolované úložiště aktivního účtu s jeho vlastním šifrovacím klíčem.
        AccountStore.ensureMigrated(this);
        // Nové spuštění aplikace (ne přepnutí účtu uvnitř aplikace ani obnova po otočení)
        // demo nepřebírá: otevře se skutečný účet, nebo přihlášení s volbou demo režimu.
        if (state == null && !getIntent().getBooleanExtra(EXTRA_ACCOUNT_SWITCH, false)) {
            AccountRegistry launchRegistry = AccountStore.load(this);
            if (launchRegistry.leaveDemoOnLaunch()) AccountStore.save(this, launchRegistry);
        }
        account = AccountStore.active(this);
        demoMode = account != null && account.isDemo();
        prefs = AccountStore.prefs(this, account);
        tokenKeyAlias = account == null ? AccountRegistry.LEGACY_TOKEN_ALIAS : account.tokenKeyAlias;
        if (demoMode) prepareDemoMode();
        // Migraci dokončíme před spuštěním síťových úloh, aby se nespustila souběžně
        // s odhlášením a odstraněním klíče Android Keystore.
        SecurePreferences.migrateLegacyData(this, prefs);
        // Přijaté zprávy z webové historie se uloží lokálně, aby se při dalším otevření
        // zobrazily okamžitě a nemuselo se čekat na nové načtení celé webové stránky.
        if (komensMessageCount(receivedMessagesData) == 0) {
            String cachedMessages = SecurePreferences.getString(this, prefs, RECEIVED_MESSAGES_CACHE_KEY, null);
            if (cachedMessages != null && !cachedMessages.isEmpty()) {
                try {
                    receivedMessagesData = new JSONObject(cachedMessages);
                    receivedMessagesFromWebHistory = komensMessageCount(receivedMessagesData) > 0;
                } catch (Exception e) {
                    android.util.Log.w("KomensReceived", "Uloženou historii zpráv se nepodařilo načíst", e);
                }
            }
        }
        dark = prefs.getBoolean(DARK_KEY, false);
        uiScale = prefs.getFloat(SCALE_KEY, 1.0f);
        String cachedProfile = SecurePreferences.getString(this, prefs, USER_PROFILE_CACHE_KEY, null);
        if (cachedProfile != null && !cachedProfile.isEmpty()) {
            try {
                applyAccountProfile(new JSONObject(cachedProfile), false);
            } catch (Exception e) {
                android.util.Log.w("AccountProfile", "Uložený profil účtu se nepodařilo načíst.", e);
            }
        }

        applyColors();
        buildScreen();
        if (state == null && "home".equals(activePage)) {
            showHomePage();
        }

        String cached = SecurePreferences.getString(this, prefs, CACHE_KEY, null);

        if (cached != null) {
            try {
                parseMarks(new JSONObject(cached));
                if ("grades".equals(activePage)) {
                    showSubjects();
                }
            } catch (Exception e) {
                if ("grades".equals(activePage)) {
                    showMessage("Uložené známky se nepodařilo načíst.");
                }
            }
        } else if ("grades".equals(activePage)) {
            showMessage("Načti své známky z Bakalářů.");
        }

        refreshToken = demoMode ? DemoBackend.REFRESH_TOKEN : loadToken();

        if (refreshToken == null || refreshToken.isEmpty()) {
            NotificationJobService.cancel(this);
            showLoginDialog(account != null && !demoMode
                    ? "Přihlášení k tomuto účtu chybí nebo není čitelné. Přihlas se znovu." : null,
                    account != null && !demoMode ? account : null);
        } else {
            if (demoMode) {
                NotificationJobService.cancel(this);
            } else if (prefs.getBoolean(AccountStore.SESSION_INVALID_KEY, false)) {
                promptReloginOnce();
            }
            if (!demoMode) NotificationJobService.ensureScheduled(this);
            // Profil určí typ účtu a dostupná oprávnění (např. rodičovské omluvenky).
            refreshAccountProfile();
            // Známky obnovíme hned při každém spuštění; následně vrátíme otevřenou stránku.
            refreshMarks();
            prefetchPermanentTimetableIfNeeded();
            // Domovská stránka se vykreslila dřív, než byl načten token, a kontrola
            // nepřečtených zpráv se proto přeskočila – spustíme ji teď.
            if ("home".equals(activePage)) refreshUnreadMessages();
            if (state != null) {
                restoreActivePage();
            }
            openNotificationTarget(getIntent());
        }

        // Poznámky se zobrazí jen po skutečné aktualizaci nainstalované aplikace.
        // První instalace nastaví výchozí verzi bez zobrazení dialogu.
        checkForAppUpdateNotes();
    }

    private void checkForAppUpdateNotes() {
        if (prefs == null) return;
        // Stav poznámek je společný pro všechny účty; přidání účtu je nesmí znovu zobrazit.
        SharedPreferences appState = getSharedPreferences(APP_STATE_PREFS, MODE_PRIVATE);
        SharedPreferences legacyState = AccountStore.legacyPrefs(this);
        if (!appState.contains(LAST_APP_UPDATE_TIME_KEY) && legacyState.contains(LAST_APP_UPDATE_TIME_KEY)) {
            appState.edit()
                    .putLong(LAST_APP_UPDATE_TIME_KEY, legacyState.getLong(LAST_APP_UPDATE_TIME_KEY, 0L))
                    .putLong(LAST_SEEN_APP_VERSION_KEY, legacyState.getLong(LAST_SEEN_APP_VERSION_KEY, 0L))
                    .apply();
        }

        try {
            android.content.pm.PackageInfo info =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            long currentVersionCode = android.os.Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode()
                    : info.versionCode;
            String versionName = info.versionName == null ? "" : info.versionName;

            boolean isUpdatedInstall = info.lastUpdateTime > info.firstInstallTime + 1000L;
            boolean hasPreviousUpdateTime = appState.contains(LAST_APP_UPDATE_TIME_KEY);
            long previousUpdateTime = appState.getLong(LAST_APP_UPDATE_TIME_KEY, 0L);
            boolean showNotes;

            if (!hasPreviousUpdateTime) {
                // Pokryje i uživatele, kteří aktualizovali starší verzi ještě
                // před zavedením této funkce. Čerstvá instalace poznámky nedostane.
                showNotes = isUpdatedInstall;
            } else {
                // Android změní lastUpdateTime při každé skutečné aktualizaci APK.
                // Tím se poznámky spustí i tehdy, kdy vývojář omylem nezmění versionCode.
                showNotes = info.lastUpdateTime > previousUpdateTime;
            }

            // Uložíme čas aktualizace před dialogem, aby se poznámky po otočení
            // obrazovky nebo dalším spuštění stejné verze nezobrazily znovu.
            appState.edit()
                    .putLong(LAST_SEEN_APP_VERSION_KEY, currentVersionCode)
                    .putLong(LAST_APP_UPDATE_TIME_KEY, info.lastUpdateTime)
                    .apply();

            if (!showNotes) return;

            String title = "Co je nového" + (versionName.isEmpty() ? "" : " · " + versionName);
            // Nová základní verze: starší historie aktualizací byla uzavřena.
            // Nové změny a opravy se budou přidávat do tohoto textu při dalších vydáních.
            String message = "Více účtů\n"
                    + "V Nastavení → Změnit účet můžeš přidat další účty Bakalářů (třeba sourozence "
                    + "nebo jinou školu) a přepínat mezi nimi bez nového přihlašování.\n\n"
                    + "Demo režim\n"
                    + "Aplikaci si můžeš vyzkoušet i bez přihlášení na ukázkových datech.";

            // Prázdný seznam znamená pouze reset historie, nikoli prázdné vyskakovací okno.
            if (message.trim().isEmpty()) return;

            if (scroll != null) {
                scroll.postDelayed(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    new android.app.AlertDialog.Builder(this)
                            .setTitle(title)
                            .setMessage(message)
                            .setPositiveButton("Pokračovat", null)
                            .show();
                }, 500L);
            }
        } catch (Exception e) {
            android.util.Log.w("UpdateNotes", "Poznámky k aktualizaci se nepodařilo zobrazit.", e);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putString(STATE_ACTIVE_PAGE, activePage);
        outState.putInt(STATE_ABSENCE_TAB, absenceTab);
        outState.putString("state_expanded_absence_month", expandedAbsenceMonth);
        outState.putInt(STATE_SEMESTER_TAB, semesterTab);
        outState.putString(STATE_EXPANDED_FINAL_YEAR, expandedFinalYearKey);
        outState.putString(STATE_EXPANDED_OVERVIEW_YEAR, expandedOverviewYearKey);
        outState.putBoolean(STATE_RECENT_GRADES_MODE, recentGradesMode);
        outState.putString(STATE_EXPANDED_SUBJECT, expandedSubject);
        outState.putInt(STATE_SCROLL_Y, scroll == null ? 0 : scroll.getScrollY());

        // Do Bundle ukládáme pouze navigaci a stav ovládacích prvků.
        // Známky, zprávy, absence a rozvrh zůstávají v šifrovaném úložišti,
        // případně se po obnově obrazovky znovu načtou ze školního serveru.
        if ("timetable".equals(activePage)) {
            outState.putString(STATE_TIMETABLE_MODE, timetableMode);
            outState.putString(STATE_TIMETABLE_DATE, timetableDate);
            if (timetableHorizontalScrollView != null) {
                timetableHorizontalScrollX = timetableHorizontalScrollView.getScrollX();
            }
            outState.putInt(STATE_TIMETABLE_SCROLL_X, timetableHorizontalScrollX);
            if (timetableModeSelectorScrollView != null) {
                timetableModeSelectorScrollX = timetableModeSelectorScrollView.getScrollX();
            }
            outState.putInt(STATE_TIMETABLE_SELECTOR_SCROLL_X, timetableModeSelectorScrollX);
        } else if ("messages".equals(activePage)) {
            outState.putInt(STATE_MESSAGES_TAB, messagesTab);
        }

        super.onSaveInstanceState(outState);
    }

    private void restoreActivePage() {
        switch (activePage) {
            case "home":
                showHomePage();
                break;

            case "timetable":
                if (timetableData != null && timetableSubjectsData != null) {
                    loadTimetableAttendanceOverlay(timetableMode, timetableDate);
                    setTimetableFullWidth(true);
                    if (mainTitle != null) mainTitle.setText("Rozvrh");
                    renderTimetable(timetableData, timetableSubjectsData);
                    restoreSavedScrollPosition();
                } else {
                    openTimetable();
                }
                break;

            case "absence":
                if (absenceData != null) {
                    setTimetableFullWidth(false);
                    if (mainTitle != null) mainTitle.setText("Absence");
                    renderAbsencePage();
                    restoreSavedScrollPosition();
                } else {
                    openAbsencePage();
                }
                break;

            case "semester":
                if (semesterFinalMarks != null && semesterMeasures != null) {
                    setTimetableFullWidth(false);
                    if (mainTitle != null) mainTitle.setText("Pololetí");
                    renderSemesterPage();
                    restoreSavedScrollPosition();
                } else {
                    openSemesterPage();
                }
                break;

            case "messages":
                if (receivedMessagesData != null && noticeboardMessagesData != null) {
                    setTimetableFullWidth(false);
                    if (mainTitle != null) mainTitle.setText("Zprávy");
                    renderMessagesPage();
                    restoreSavedScrollPosition();
                } else {
                    openMessagesPage();
                }
                break;

            default:
                activePage = "home";
                showHomePage();
                break;
        }
    }

    private void restoreSavedScrollPosition() {
        if (!pendingScrollRestore || scroll == null) return;

        final int targetY = "timetable".equals(activePage) ? 0 : pendingRestoreScrollY;
        final String pageWhenScheduled = activePage;
        final long generationWhenScheduled = navigationGeneration;
        scroll.post(() -> {
            // Otočení telefonu může obnovit pozici, ale pozdější callback už
            // nesmí přepsat navigaci, kterou uživatel mezitím zvolil.
            if (scroll == null || !pendingScrollRestore
                    || generationWhenScheduled != navigationGeneration
                    || !pageWhenScheduled.equals(activePage)) {
                return;
            }
            scroll.scrollTo(0, Math.max(0, targetY));
            pendingScrollRestore = false;
        });
    }

    /**
     * Po změně sekce udrží hlavní stránku nahoře i po přepočtu layoutu.
     * Skrytý WebView ani dříve zaměřené kartičky nesmějí scrollovat rodičovský
     * ScrollView zpět k sobě po dokončení asynchronního načítání.
     */
    private void resetMainScrollToTop(long expectedGeneration) {
        if (scroll == null) return;

        Runnable reset = () -> {
            if (scroll == null || expectedGeneration != navigationGeneration) return;
            scroll.scrollTo(0, 0);
        };

        if (content != null) content.clearFocus();
        if (subjectList != null) subjectList.clearFocus();
        scroll.clearFocus();
        scroll.setFocusableInTouchMode(true);
        scroll.requestFocus();
        scroll.scrollTo(0, 0);
        scroll.post(reset);
        // Layout výšky se může změnit až po přepnutí obsahu; krátká pojistka
        // dorovná pozici pouze pro stále aktuální navigaci.
        scroll.postDelayed(reset, 180L);
    }

    private void applyColors() {
        if (dark) {
            backgroundColor = Color.rgb(15, 18, 23);
            cardColor = Color.rgb(27, 32, 39);
            textColor = Color.rgb(239, 243, 249);
            secondaryColor = Color.rgb(166, 177, 192);
            borderColor = Color.rgb(55, 64, 76);
            accentColor = Color.rgb(91, 174, 235);
            fieldColor = Color.rgb(37, 43, 52);
        } else {
            backgroundColor = Color.rgb(244, 246, 250);
            cardColor = Color.WHITE;
            textColor = Color.rgb(23, 35, 61);
            secondaryColor = Color.rgb(105, 115, 134);
            borderColor = Color.rgb(225, 230, 239);
            accentColor = Color.rgb(55, 133, 196);
            fieldColor = Color.rgb(248, 249, 252);
        }
    }

    /** Nastaví kontrastní systémové lišty podle motivu aplikace. */
    private void applySystemBarAppearance() {
        Window window = getWindow();
        if (window == null) return;

        int systemBarColor = dark
                ? backgroundColor
                : Color.rgb(235, 237, 242);
        window.setStatusBarColor(systemBarColor);
        window.setNavigationBarColor(systemBarColor);

        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
            window.setNavigationBarDividerColor(
                    dark ? borderColor : Color.rgb(222, 225, 232));
        }

        androidx.core.view.WindowInsetsControllerCompat controller =
                androidx.core.view.WindowCompat.getInsetsController(
                        window, window.getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(!dark);
            controller.setAppearanceLightNavigationBars(!dark);
        }
    }

    /**
     * Samostatná hlavní nabídka aplikace. Nahrazuje dřívější překryvné menu.
     */
    private void showHomePage() {
        final long generation = ++navigationGeneration;
        pendingScrollRestore = false;
        pendingRestoreScrollY = 0;
        activePage = "home";
        semesterSwipeAnimating = false;
        if (subjectList != null) {
            subjectList.animate().cancel();
            subjectList.setTranslationX(0f);
            subjectList.setAlpha(1f);
        }
        stopTimetableClock();
        setTimetableFullWidth(false);

        if (mainTitle != null) mainTitle.setText("Menu");
        updateNavigationHeader();
        if (subjectList == null) return;
        subjectList.removeAllViews();

        // Původní pořadí hlavní nabídky: nejdřív Známky, potom Rozvrh.
        int[] icons = {
                R.drawable.ic_nav_grades,
                R.drawable.ic_nav_timetable,
                R.drawable.ic_nav_messages,
                R.drawable.ic_nav_absence,
                R.drawable.ic_nav_semester,
                R.drawable.ic_nav_settings
        };
        String[] labels = {
                "Známky", "Rozvrh", "Zprávy", "Absence", "Pololetí", "Nastavení"
        };
        Runnable[] actions = {
                this::openGradesPage,
                this::openTimetable,
                this::openMessagesPage,
                this::openAbsencePage,
                this::openSemesterPage,
                this::showSettings
        };

        homeMessagesBadge = null;
        homeMessagesIcon = null;
        if (demoMode) addDemoBanner();
        for (int i = 0; i < icons.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.TOP);
            LinearLayout.LayoutParams rowParams =
                    new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(12);
            subjectList.addView(row, rowParams);

            addHomeTile(row, icons[i], labels[i], actions[i], true);
            if (i + 1 < icons.length) {
                addHomeTile(row, icons[i + 1], labels[i + 1],
                        actions[i + 1], false);
            }
        }

        updateHomeMessagesBadge();
        refreshUnreadMessages();
        resetMainScrollToTop(generation);
    }

    /**
     * Nepřečtené zprávy (přijaté + nástěnka): ikona s tečkou a počtem vepsaným do tečky.
     * Bez nepřečtených zpráv se zobrazí ikona bez tečky.
     */
    private void updateHomeMessagesBadge() {
        if (homeMessagesBadge == null) return;
        int unread = unreadKomensCount(receivedMessagesData) + unreadKomensCount(noticeboardMessagesData);
        if (homeMessagesIcon != null) {
            homeMessagesIcon.setImageResource(unread > 0
                    ? R.drawable.ic_nav_messages_unread : R.drawable.ic_nav_messages);
        }
        String label = unread > 99 ? "99+" : String.valueOf(unread);
        homeMessagesBadge.setText(label);
        // Tečka má pevnou velikost, delší číslo proto zmenšíme, aby se do ní vešlo.
        homeMessagesBadge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                dp(label.length() >= 3 ? 7 : label.length() == 2 ? 9 : 11));
        homeMessagesBadge.setVisibility(unread > 0 ? View.VISIBLE : View.GONE);
        View tile = (View) homeMessagesBadge.getParent();
        if (tile != null && tile.getParent() instanceof View) {
            ((View) tile.getParent()).setContentDescription(unread > 0
                    ? "Zprávy, " + unread + " nepřečtených" : "Zprávy");
        }
    }

    /** Na pozadí zjistí nepřečtené zprávy pro tečku v Menu, nejvýš jednou za minutu. */
    private void refreshUnreadMessages() {
        long now = System.currentTimeMillis();
        if (refreshToken == null || refreshToken.isEmpty() || now - unreadCheckedAt < 60_000L) return;
        unreadCheckedAt = now;
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                JSONObject received = requestJson("POST",
                        baseUrl() + "/api/3/komens/messages/received", access, "");
                JSONObject board = requestJson("POST",
                        baseUrl() + "/api/3/komens/messages/noticeboard", access, "");
                runOnUiThread(() -> {
                    // Stejné pravidlo jako openMessagesPage: prázdné API nepřepíše webovou historii.
                    if (komensMessageCount(received) > 0) {
                        receivedMessagesData = received;
                        receivedMessagesFromWebHistory = false;
                    }
                    noticeboardMessagesData = board;
                    updateHomeMessagesBadge();
                });
            } catch (Exception e) {
                android.util.Log.w("Komens", "Počet nepřečtených zpráv se nepodařilo zjistit", e);
            }
        });
    }

    private void addHomeTile(
            LinearLayout row,
            int iconRes,
            String label,
            Runnable action,
            boolean leftColumn) {

        // Hlavní nabídka používá pouze ikonu a její název, bez rámečku a popisku.
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(4), dp(12), dp(4), dp(12));
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setBackgroundColor(Color.TRANSPARENT);
        tile.setContentDescription(label);

        LinearLayout.LayoutParams tileParams =
                new LinearLayout.LayoutParams(0, -2, 1f);
        if (leftColumn) {
            tileParams.rightMargin = dp(10);
        } else {
            tileParams.leftMargin = dp(10);
        }
        row.addView(tile, tileParams);

        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageResource(iconRes);
        icon.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        icon.setContentDescription(null);
        // Ořízne tmavé rohy zdrojových PNG podle zaobleného tvaru ikony.
        icon.setClipToOutline(true);
        icon.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(19));
            }
        });
        android.widget.FrameLayout iconFrame = new android.widget.FrameLayout(this);
        iconFrame.addView(icon, new android.widget.FrameLayout.LayoutParams(dp(84), dp(84)));
        if (iconRes == R.drawable.ic_nav_messages) {
            // Při nepřečtených zprávách se ikona vymění za variantu s tečkou
            // (ic_nav_messages_unread) a počet se vepíše přímo do tečky.
            // Střed tečky v ikoně 84 dp je přibližně (65, 23) dp, průměr ≈ 15 dp.
            homeMessagesIcon = icon;
            TextView badge = text("", 11, Color.rgb(90, 55, 0), true);
            badge.setGravity(Gravity.CENTER);
            badge.setIncludeFontPadding(false);
            badge.setPadding(0, 0, 0, 0);
            badge.setMaxLines(1);
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            badge.setVisibility(View.GONE);
            android.widget.FrameLayout.LayoutParams badgeParams =
                    new android.widget.FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP | Gravity.START);
            badgeParams.leftMargin = dp(56);
            badgeParams.topMargin = dp(14);
            iconFrame.addView(badge, badgeParams);
            homeMessagesBadge = badge;
        }
        tile.addView(iconFrame, new LinearLayout.LayoutParams(dp(84), dp(84)));

        TextView title = text(label, 15, textColor, true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(1);
        LinearLayout.LayoutParams titleParams =
                new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(9);
        tile.addView(title, titleParams);

        tile.setOnClickListener(v -> {
            final long generation = ++navigationGeneration;
            pendingScrollRestore = false;
            pendingRestoreScrollY = 0;
            action.run();
            if (!"home".equals(activePage)) {
                resetMainScrollToTop(generation);
            }
        });
    }

    /** Aktualizuje horní navigaci podle toho, zda je otevřené Menu nebo sekce. */
    private void updateNavigationHeader() {
        boolean onHome = "home".equals(activePage);
        if (navigationButton != null) {
            navigationButton.setVisibility(onHome ? View.GONE : View.VISIBLE);
            navigationButton.setText("←");
            navigationButton.setContentDescription("Zpět do menu");
            navigationButton.setOnClickListener(v -> showHomePage());
        }
        // Název aplikace v horním řádku už nezobrazujeme.
        if (headerSubtitle != null) {
            if (demoMode) {
                // Demo režim musí být vždy jasně označený.
                headerSubtitle.setText("DEMO");
                headerSubtitle.setTextColor(accentColor);
                headerSubtitle.setTypeface(null, Typeface.BOLD);
                headerSubtitle.setVisibility(View.VISIBLE);
            } else {
                // INVISIBLE ponechá pružnou mezeru, takže ozubené kolečko zůstane vpravo.
                headerSubtitle.setVisibility(View.INVISIBLE);
            }
        }
        if (mainTitle != null && onHome) {
            mainTitle.setText("Menu");
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (refreshToken != null && !refreshToken.isEmpty()) openNotificationTarget(intent);
    }

    /** Klepnutí na oznámení: známka → Nedávné známky, zpráva → Přijaté, nástěnka → Nástěnka. */
    private void openNotificationTarget(Intent intent) {
        if (intent == null) return;
        String target = intent.getStringExtra(EXTRA_OPEN_TARGET);
        if (target == null) return;
        String openDate = intent.getStringExtra(EXTRA_OPEN_DATE);
        // Jen jednou – po otočení displeje nebo návratu se nemá skákat znovu.
        intent.removeExtra(EXTRA_OPEN_TARGET);
        intent.removeExtra(EXTRA_OPEN_DATE);
        Runnable open;
        switch (target) {
            case NotificationJobService.KIND_GRADE:
                open = () -> {
                    activePage = "grades";
                    recentGradesMode = true;
                    expandedSubject = null;
                    setTimetableFullWidth(false);
                    if (mainTitle != null) mainTitle.setText("Známky");
                    showSubjects();
                };
                break;
            case NotificationJobService.KIND_RECEIVED:
                open = () -> { messagesTab = 0; openMessagesPage(); };
                break;
            case NotificationJobService.KIND_BOARD:
                open = () -> { messagesTab = 1; openMessagesPage(); };
                break;
            case NotificationJobService.KIND_TIMETABLE:
                open = () -> {
                    selectTimetableWeekFor(openDate);
                    timetableInitialPositionPending = true;
                    loadTimetableSelection();
                };
                break;
            default:
                return;
        }
        // Stejně jako klepnutí na dlaždici v menu.
        final long generation = ++navigationGeneration;
        pendingScrollRestore = false;
        pendingRestoreScrollY = 0;
        stopTimetableClock();
        open.run();
        updateNavigationHeader();
        resetMainScrollToTop(generation);
    }

    /** Tento / příští týden podle data, jinak konkrétní datum přes „Kalendář“. */
    private void selectTimetableWeekFor(String dateIso) {
        String today = currentTimetableDate();
        if (dateIso == null || !dateIso.matches("\\d{4}-\\d{2}-\\d{2}")) dateIso = today;
        java.time.LocalDate monday = java.time.LocalDate.parse(today)
                .with(java.time.DayOfWeek.MONDAY);
        java.time.LocalDate target = java.time.LocalDate.parse(dateIso);
        if (target.isBefore(monday.plusDays(7))) {
            timetableMode = "week";
            timetableDate = today;
        } else if (target.isBefore(monday.plusDays(14))) {
            timetableMode = "next";
            timetableDate = datePlusDays(today, 7);
        } else {
            timetableMode = "calendar";
            timetableDate = dateIso;
        }
    }

    private void openGradesPage() {
        activePage = "grades";
        recentGradesMode = false;
        expandedSubject = null;
        setTimetableFullWidth(false);
        if (mainTitle != null) mainTitle.setText("Známky");
        showSubjects();
    }

    private void addTimetableCell(
            LinearLayout row,
            int width,
            String title,
            String subtitle,
            boolean header) {

        LinearLayout cell = createTimetableCell(width, header);

        TextView titleView = text(
                title,
                header ? 12 : 13,
                header ? accentColor : textColor,
                true
        );

        titleView.setGravity(Gravity.CENTER);
        cell.addView(titleView);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subtitleView = text(
                    subtitle, 10, secondaryColor, false);

            subtitleView.setGravity(Gravity.CENTER);
            cell.addView(subtitleView);
        }

        row.addView(cell);
    }

    private LinearLayout createTimetableCell(
            int width,
            boolean header) {

        LinearLayout cell = new LinearLayout(this);

        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_VERTICAL);

        cell.setPadding(
                dp(3), dp(4), dp(3), dp(4));

        cell.setMinimumHeight(dp(header ? 46 : 66));

        // Pravoúhlá buňka s tenkým okrajem.
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();

        background.setShape(
                android.graphics.drawable.GradientDrawable.RECTANGLE);

        background.setColor(
                header ? cardColor : backgroundColor);

        background.setStroke(dp(1), borderColor);

        cell.setBackground(background);

        // Bez mezer a bez zaoblených kartiček.
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(dp(width), -1);

        params.setMargins(0, 0, 0, 0);

        cell.setLayoutParams(params);

        return cell;
    }

    private int timeToMinutes(String value) {
        try {
            String[] parts = value.split(":");

            return Integer.parseInt(parts[0]) * 60
                    + Integer.parseInt(parts[1]);

        } catch (Exception e) {
            return Integer.MAX_VALUE;
        }
    }

    private void openTimetable() {
        boolean enteringTimetable = !"timetable".equals(activePage);
        if (enteringTimetable) {
            timetableInitialPositionPending = true;
        }
        activePage = "timetable";
        setTimetableFullWidth(true);
        if (mainTitle != null) mainTitle.setText("Rozvrh");
        // Rozvrh se vždy otevře nahoře; starší callback už nesmí posunout jinou sekci.
        final long timetableGeneration = navigationGeneration;
        if (scroll != null) {
            scroll.post(() -> {
                if (scroll != null
                        && "timetable".equals(activePage)
                        && timetableGeneration == navigationGeneration) {
                    scroll.scrollTo(0, 0);
                }
            });
        }

        if (timetableDate == null || timetableDate.isEmpty()) {
            timetableDate = currentTimetableDate();
        }

        if (timetableData != null && timetableSubjectsData != null) {
            loadTimetableAttendanceOverlay(timetableMode, timetableDate);
            renderTimetable(timetableData, timetableSubjectsData);
            restoreSavedScrollPosition();
        } else {
            timetableMode = "week";
            timetableDate = currentTimetableDate();
            loadTimetableSelection();
        }
    }

    private String currentTimetableDate() {
        return new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
    }

    private String datePlusDays(String baseDate, int days) {
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        try {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd", java.util.Locale.US);
            calendar.setTime(format.parse(baseDate));
        } catch (Exception ignored) {
            calendar.setTime(new java.util.Date());
        }
        calendar.add(java.util.Calendar.DAY_OF_YEAR, days);
        return new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US).format(calendar.getTime());
    }

    /** Vrátí název českého státního nebo ostatního svátku pro datum yyyy-MM-dd. */
    private String czechPublicHolidayName(String dateIso) {
        if (dateIso == null || !dateIso.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return "";
        }

        String monthDay = dateIso.substring(5);
        switch (monthDay) {
            case "01-01": return "Nový rok / Den obnovy samostatného českého státu";
            case "05-01": return "Svátek práce";
            case "05-08": return "Den vítězství";
            case "07-05": return "Den slovanských věrozvěstů Cyrila a Metoděje";
            case "07-06": return "Den upálení mistra Jana Husa";
            case "09-28": return "Den české státnosti";
            case "10-28": return "Den vzniku samostatného československého státu";
            case "11-17": return "Den boje za svobodu a demokracii a Mezinárodní den studentstva";
            case "12-24": return "Štědrý den";
            case "12-25": return "1. svátek vánoční";
            case "12-26": return "2. svátek vánoční";
        }

        int year;
        try {
            year = Integer.parseInt(dateIso.substring(0, 4));
        } catch (NumberFormatException e) {
            return "";
        }

        // Meeus/Jones/Butcherův algoritmus pro datum Velikonoční neděle.
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int easterValue = h + l - 7 * m + 114;
        int easterMonth = easterValue / 31;
        int easterDay = easterValue % 31 + 1;
        String easterSunday = String.format(Locale.US, "%04d-%02d-%02d",
                year, easterMonth, easterDay);

        if (dateIso.equals(datePlusDays(easterSunday, -2))) return "Velký pátek";
        if (dateIso.equals(datePlusDays(easterSunday, 1))) return "Velikonoční pondělí";
        return "";
    }

    /** Otevře detail dne v rozvrhu včetně svátků a případného státního svátku. */
    private void showTimetableDayDetails(
            String dateIso, String dayName, String holidayName) {
        boolean hasDate = dateIso != null
                && dateIso.matches("\\d{4}-\\d{2}-\\d{2}");
        String formattedDate = hasDate
                ? dateIso.substring(8, 10) + ". "
                    + dateIso.substring(5, 7) + ". "
                    + dateIso.substring(0, 4)
                : "Datum není přiřazeno";

        StyledDialog d = makeStyledDialog(dayName);
        d.body.addView(text("Datum", 12, secondaryColor, false));
        d.body.addView(text(formattedDate, 16, textColor, true));

        if (holidayName != null && !holidayName.trim().isEmpty()) {
            LinearLayout.LayoutParams holidayParams =
                    new LinearLayout.LayoutParams(-1, -2);
            holidayParams.topMargin = dp(12);
            d.body.addView(text("Výjimečný den", 12, secondaryColor, false), holidayParams);
            d.body.addView(text(holidayName, 15, accentColor, true));
        }

        LinearLayout.LayoutParams nameDayLabelParams =
                new LinearLayout.LayoutParams(-1, -2);
        nameDayLabelParams.topMargin = dp(12);
        d.body.addView(text("SVÁTKY", 12, secondaryColor, true), nameDayLabelParams);

        TextView nameDayValue = text(
                hasDate ? "Načítám svátky…" : "Pro stálý rozvrh není konkrétní datum.",
                16, textColor, true);
        d.body.addView(nameDayValue);
        dialogAction(d, "Zavřít", false, d.dialog::dismiss);
        d.dialog.show();

        if (!hasDate) return;

        String cacheKey = "nameday_" + dateIso;
        String cachedName = prefs.getString(cacheKey, null);
        if (cachedName != null) {
            nameDayValue.setText(cachedName.isEmpty() ? "Svátky nejsou uvedeny." : cachedName);
            return;
        }

        executor.execute(() -> {
            String resultName = "";
            try {
                // Veřejné české kalendářní API vrací název svátku v poli `name`.
                JSONObject response = requestJson(
                        "GET", "https://svatkyapi.cz/api/day/" + dateIso, null, null);
                resultName = response.optString("name", "").trim();
            } catch (Exception e) {
                android.util.Log.w("NameDay",
                        "Svátky pro " + dateIso + " se nepodařilo načíst", e);
            }

            final String finalName = resultName;
            prefs.edit().putString(cacheKey, finalName).apply();
            runOnUiThread(() -> {
                if (!isFinishing() && nameDayValue.isAttachedToWindow()) {
                    nameDayValue.setText(finalName.isEmpty()
                            ? "Svátky se nepodařilo načíst." : finalName);
                }
            });
        });
    }

    private void selectTimetableMode(String mode) {
        if ("calendar".equals(mode)) {
            showTimetableDatePicker();
            return;
        }

        timetableMode = mode;
        if ("week".equals(mode)) {
            timetableDate = currentTimetableDate();
        } else if ("next".equals(mode)) {
            timetableDate = datePlusDays(currentTimetableDate(), 7);
        } else if ("2weeks".equals(mode)) {
            timetableDate = datePlusDays(currentTimetableDate(), 14);
        } else if ("3weeks".equals(mode)) {
            timetableDate = datePlusDays(currentTimetableDate(), 21);
        } else if ("4weeks".equals(mode)) {
            timetableDate = datePlusDays(currentTimetableDate(), 28);
        } else if ("permanent".equals(mode)) {
            timetableDate = "";
        }
        loadTimetableSelection();
    }

    private void showTimetableDatePicker() {
        java.util.Calendar selected = java.util.Calendar.getInstance();
        if (timetableDate != null && timetableDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
            try {
                java.text.SimpleDateFormat format = new java.text.SimpleDateFormat(
                        "yyyy-MM-dd", java.util.Locale.US);
                selected.setTime(format.parse(timetableDate));
            } catch (Exception ignored) {
            }
        }

        DatePickerDialog picker = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    timetableMode = "calendar";
                    timetableDate = String.format(
                            java.util.Locale.US, "%04d-%02d-%02d",
                            year, month + 1, dayOfMonth);
                    loadTimetableSelection();
                },
                selected.get(java.util.Calendar.YEAR),
                selected.get(java.util.Calendar.MONTH),
                selected.get(java.util.Calendar.DAY_OF_MONTH)
        );
        picker.show();
    }

    private void addTimetableExportChoice(StyledDialog dialog, String title,
                                          String[] choices, int[] selected,
                                          IntConsumer onSelected) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(13), dp(11), dp(13), dp(11));
        row.setBackground(round(fieldColor, borderColor, 11));

        TextView label = text(title, 13, textColor, true);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView value = text(choices[Math.max(0, Math.min(selected[0], choices.length - 1))],
                13, accentColor, true);
        row.addView(value);
        row.setContentDescription(title + ": " + value.getText());
        row.setFocusable(true);
        row.setClickable(true);
        row.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(choices, selected[0], (choiceDialog, which) -> {
                    selected[0] = which;
                    value.setText(choices[which]);
                    row.setContentDescription(title + ": " + choices[which]);
                    choiceDialog.dismiss();
                    if (onSelected != null) onSelected.accept(which);
                })
                .setNegativeButton("Zrušit", null)
                .show());

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(7);
        dialog.body.addView(row, params);
    }

    private CheckBox createTimetableExportCheckBox(String label, boolean checked) {
        CheckBox box = new CheckBox(this);
        box.setText(label);
        box.setTextColor(textColor);
        box.setTextSize(13 * uiScale);
        box.setChecked(checked);
        box.setPadding(0, dp(2), 0, dp(2));
        return box;
    }

    private void showTimetableExportDialog() {
        if (timetableData == null || timetableSubjectsData == null) {
            // Stálý rozvrh se může ještě načítat do cache; samotný export si data umí načíst.
            if (refreshToken == null || refreshToken.isEmpty()) {
                Toast.makeText(this, "Nejdřív se přihlas.", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        SharedPreferences exportPrefs = getSharedPreferences(TIMETABLE_EXPORT_PREFS, MODE_PRIVATE);
        final int[] formatIndex = {Math.max(0, Math.min(1, exportPrefs.getInt("format", 0)))};
        final int[] colorIndex = {Math.max(0, Math.min(1, exportPrefs.getInt("color", 0)))};
        final int[] paperIndex = {Math.max(0, Math.min(1, exportPrefs.getInt("paper", 0)))};
        // Výchozí volba je záměrně stálý rozvrh, nezávisle na právě otevřeném týdnu.
        final int[] modeIndex = {Math.max(0, Math.min(6, exportPrefs.getInt("exportMode", 0)))};
        final String[] customDate = {exportPrefs.getString("exportCustomDate", currentTimetableDate())};
        if (customDate[0] == null || !customDate[0].matches("\\d{4}-\\d{2}-\\d{2}")) {
            customDate[0] = currentTimetableDate();
        }

        String[] formats = {"PDF dokument", "JPG obrázek"};
        String[] colors = {"Barevně", "Černobíle / odstíny šedi"};
        String[] papers = {"A4 – běžný formát", "A3 – větší formát"};
        String[] exportModes = {
                "Stálý rozvrh", "Tento týden", "Příští týden", "Za 2 týdny",
                "Za 3 týdny", "Za 4 týdny", "Vybrat konkrétní datum…"
        };

        StyledDialog dialog = makeStyledDialog("Export rozvrhu");
        dialog.body.addView(text(
                "Vyber, jaký rozvrh chceš exportovat. Ve výchozím nastavení se použije stálý rozvrh.",
                13, secondaryColor, false));

        LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        dateRow.setPadding(dp(13), dp(11), dp(13), dp(11));
        dateRow.setBackground(round(fieldColor, borderColor, 11));
        TextView dateLabel = text("Datum týdne", 13, textColor, true);
        dateRow.addView(dateLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView dateValue = text(formatTimetableExportDate(customDate[0]), 13, accentColor, true);
        dateRow.addView(dateValue);
        dateRow.setContentDescription("Datum týdne: " + dateValue.getText());
        dateRow.setFocusable(true);
        dateRow.setClickable(true);
        dateRow.setVisibility(modeIndex[0] == 6 ? View.VISIBLE : View.GONE);
        dateRow.setOnClickListener(v -> showTimetableExportDatePicker(customDate[0], value -> {
            customDate[0] = value;
            dateValue.setText(formatTimetableExportDate(value));
            dateRow.setContentDescription("Datum týdne: " + dateValue.getText());
        }));
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(-1, -2);
        dateParams.topMargin = dp(7);

        addTimetableExportChoice(dialog, "Rozvrh", exportModes, modeIndex,
                which -> dateRow.setVisibility(which == 6 ? View.VISIBLE : View.GONE));
        dialog.body.addView(dateRow, dateParams);
        addTimetableExportChoice(dialog, "Formát souboru", formats, formatIndex, null);
        addTimetableExportChoice(dialog, "Barevnost", colors, colorIndex, null);
        addTimetableExportChoice(dialog, "Velikost stránky", papers, paperIndex, null);

        CheckBox showTeachers = createTimetableExportCheckBox(
                "Zobrazit učitele", exportPrefs.getBoolean("teachers", true));
        CheckBox showRooms = createTimetableExportCheckBox(
                "Zobrazit učebny", exportPrefs.getBoolean("rooms", true));
        CheckBox showSubjectNames = createTimetableExportCheckBox(
                "Zobrazit celé názvy předmětů", exportPrefs.getBoolean("subjectNames", true));
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(-1, -2);
        checkParams.topMargin = dp(5);
        dialog.body.addView(showTeachers, checkParams);
        dialog.body.addView(showRooms, checkParams);
        dialog.body.addView(showSubjectNames, checkParams);

        dialog.body.addView(text(
                "PDF je vhodnější pro tisk, JPG pro sdílení. Volby se zapamatují pro příště.",
                11, secondaryColor, false));

        Runnable rememberOptions = () -> exportPrefs.edit()
                .putInt("format", formatIndex[0])
                .putInt("color", colorIndex[0])
                .putInt("paper", paperIndex[0])
                .putInt("exportMode", modeIndex[0])
                .putString("exportCustomDate", customDate[0])
                .putBoolean("teachers", showTeachers.isChecked())
                .putBoolean("rooms", showRooms.isChecked())
                .putBoolean("subjectNames", showSubjectNames.isChecked())
                .apply();

        dialogAction(dialog, "Zavřít", false, dialog.dialog::dismiss);
        dialogAction(dialog, "Tisk", false, () -> {
            rememberOptions.run();
            TimetablePdfExporter.Options options = buildTimetableExportOptions(
                    formatIndex[0], colorIndex[0], paperIndex[0], showTeachers.isChecked(),
                    showRooms.isChecked(), showSubjectNames.isChecked());
            String[] selection = resolveTimetableExportSelection(modeIndex[0], customDate[0]);
            dialog.dialog.dismiss();
            prepareTimetableExport(selection[0], selection[1], options, true);
        });
        dialogAction(dialog, "Exportovat", true, () -> {
            rememberOptions.run();
            TimetablePdfExporter.Options options = buildTimetableExportOptions(
                    formatIndex[0], colorIndex[0], paperIndex[0], showTeachers.isChecked(),
                    showRooms.isChecked(), showSubjectNames.isChecked());
            String[] selection = resolveTimetableExportSelection(modeIndex[0], customDate[0]);
            dialog.dialog.dismiss();
            prepareTimetableExport(selection[0], selection[1], options, false);
        });

        dialog.dialog.show();
    }

    private interface ExportDateCallback {
        void onDateSelected(String date);
    }

    private void showTimetableExportDatePicker(String dateIso, ExportDateCallback callback) {
        java.util.Calendar selected = java.util.Calendar.getInstance();
        try {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd", java.util.Locale.US);
            format.setLenient(false);
            Date parsed = format.parse(dateIso);
            if (parsed != null) selected.setTime(parsed);
        } catch (Exception ignored) { }
        DatePickerDialog picker = new DatePickerDialog(this,
                (view, year, month, day) -> callback.onDateSelected(String.format(
                        java.util.Locale.US, "%04d-%02d-%02d", year, month + 1, day)),
                selected.get(java.util.Calendar.YEAR), selected.get(java.util.Calendar.MONTH),
                selected.get(java.util.Calendar.DAY_OF_MONTH));
        picker.show();
    }

    private String formatTimetableExportDate(String isoDate) {
        if (isoDate == null || !isoDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return "Vybrat datum";
        }
        return isoDate.substring(8, 10) + ". " + isoDate.substring(5, 7)
                + ". " + isoDate.substring(0, 4);
    }

    private String[] resolveTimetableExportSelection(int index, String customDate) {
        switch (index) {
            case 1: return new String[]{"week", currentTimetableDate()};
            case 2: return new String[]{"next", datePlusDays(currentTimetableDate(), 7)};
            case 3: return new String[]{"2weeks", datePlusDays(currentTimetableDate(), 14)};
            case 4: return new String[]{"3weeks", datePlusDays(currentTimetableDate(), 21)};
            case 5: return new String[]{"4weeks", datePlusDays(currentTimetableDate(), 28)};
            case 6: return new String[]{"calendar", customDate};
            case 0:
            default: return new String[]{"permanent", ""};
        }
    }

    private TimetablePdfExporter.Options buildTimetableExportOptions(
            int formatIndex, int colorIndex, int paperIndex,
            boolean showTeachers, boolean showRooms, boolean showSubjectNames) {
        return new TimetablePdfExporter.Options(
                formatIndex == 1 ? TimetablePdfExporter.Options.FORMAT_JPG
                        : TimetablePdfExporter.Options.FORMAT_PDF,
                colorIndex == 1 ? TimetablePdfExporter.Options.GRAYSCALE
                        : TimetablePdfExporter.Options.COLOR,
                paperIndex == 1 ? TimetablePdfExporter.Options.A3
                        : TimetablePdfExporter.Options.A4,
                showTeachers, showRooms, showSubjectNames);
    }

    private void prepareTimetableExport(String mode, String date,
                                        TimetablePdfExporter.Options options, boolean print) {
        if (timetableExportPreparing) {
            Toast.makeText(this, "Export se už připravuje.", Toast.LENGTH_SHORT).show();
            return;
        }
        timetableExportPreparing = true;
        ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("Načítám vybraný rozvrh…");
        progress.setIndeterminate(true);
        progress.setCancelable(false);
        progress.show();

        final JSONObject[] cached = readTimetableCache(mode, date);
        final JSONObject currentSubjects = timetableSubjectsData;
        executor.execute(() -> {
            JSONObject loadedTimetable = null;
            JSONObject loadedSubjects = currentSubjects;
            Exception loadError = null;
            try {
                String access = obtainAccessToken();
                String endpoint = "permanent".equals(mode)
                        ? baseUrl() + "/api/3/timetable/permanent"
                        : baseUrl() + "/api/3/timetable/actual?date="
                        + java.net.URLEncoder.encode(date,
                        java.nio.charset.StandardCharsets.UTF_8.name());
                loadedTimetable = requestJson("GET", endpoint, access, null);
                if (loadedSubjects == null && cached != null) loadedSubjects = cached[1];
                if (loadedSubjects == null) {
                    loadedSubjects = requestJson("GET", baseUrl() + "/api/3/subjects", access, null);
                }
                saveTimetableCache(mode, date, loadedTimetable, loadedSubjects);
            } catch (Exception e) {
                loadError = e;
                android.util.Log.w("TimetableExport",
                        "Aktuální data rozvrhu se nepodařilo načíst; zkouším uloženou cache.", e);
            }
            if (loadedTimetable == null && cached != null) loadedTimetable = cached[0];
            if (loadedSubjects == null && cached != null) loadedSubjects = cached[1];

            final JSONObject finalTimetable = loadedTimetable;
            final JSONObject finalSubjects = loadedSubjects;
            final Exception finalError = loadError;
            final boolean usedCachedData = loadError != null && cached != null
                    && finalTimetable != null && finalSubjects != null;
            runOnUiThread(() -> {
                timetableExportPreparing = false;
                if (!isFinishing() && progress.isShowing()) progress.dismiss();
                if (finalTimetable == null || finalSubjects == null) {
                    String message = finalError == null || finalError.getMessage() == null
                            ? "Vybraný rozvrh není dostupný." : finalError.getMessage();
                    Toast.makeText(this, "Rozvrh se nepodařilo načíst: " + message,
                            Toast.LENGTH_LONG).show();
                    return;
                }
                if (usedCachedData) {
                    Toast.makeText(this, "Server není dostupný – používám naposledy uložený rozvrh.",
                            Toast.LENGTH_LONG).show();
                }
                if (print) {
                    printTimetable(finalTimetable, finalSubjects, mode, date, options);
                } else {
                    saveTimetableExport(finalTimetable, finalSubjects, mode, date, options);
                }
            });
        });
    }

    private byte[] createTimetablePdf(JSONObject timetable, JSONObject subjectsData,
                                      String mode, String date,
                                      TimetablePdfExporter.Options options) throws Exception {
        return TimetablePdfExporter.createPdf(timetable, subjectsData, mode, date, options);
    }

    private byte[] createTimetableJpg(JSONObject timetable, JSONObject subjectsData,
                                      String mode, String date,
                                      TimetablePdfExporter.Options options) throws Exception {
        return TimetablePdfExporter.createJpeg(timetable, subjectsData, mode, date, options);
    }

    private String timetableExportFileName(TimetablePdfExporter.Options options,
                                           String mode, String date) {
        String suffix;
        if ("permanent".equals(mode)) {
            suffix = "staly_rozvrh";
        } else {
            String safeDate = date == null ? "" : date;
            suffix = "rozvrh_" + safeDate;
        }
        suffix = suffix.replaceAll("[^A-Za-z0-9_-]", "_");
        return "MojeZnamky_" + suffix + (options.isJpg() ? ".jpg" : ".pdf");
    }

    private void saveTimetableExport(JSONObject timetable, JSONObject subjectsData,
                                     String mode, String date,
                                     TimetablePdfExporter.Options options) {
        java.io.File pendingPdf = new java.io.File(getCacheDir(), PENDING_TIMETABLE_PDF_FILE);
        java.io.File pendingJpg = new java.io.File(getCacheDir(), PENDING_TIMETABLE_JPG_FILE);
        //noinspection ResultOfMethodCallIgnored
        pendingPdf.delete();
        //noinspection ResultOfMethodCallIgnored
        pendingJpg.delete();
        java.io.File pendingFile = options.isJpg() ? pendingJpg : pendingPdf;
        try {
            byte[] data = options.isJpg()
                    ? createTimetableJpg(timetable, subjectsData, mode, date, options)
                    : createTimetablePdf(timetable, subjectsData, mode, date, options);
            try (FileOutputStream output = new FileOutputStream(pendingFile, false)) {
                output.write(data);
                output.flush();
            }
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(options.isJpg() ? "image/jpeg" : "application/pdf");
            intent.putExtra(Intent.EXTRA_TITLE, timetableExportFileName(options, mode, date));
            startActivityForResult(intent, REQUEST_SAVE_TIMETABLE_EXPORT);
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            pendingFile.delete();
            android.util.Log.e("TimetableExport", "Export rozvrhu se nepodařil vytvořit.", e);
            Toast.makeText(this, "Export se nepodařilo vytvořit: "
                    + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void printTimetable(JSONObject timetable, JSONObject subjectsData,
                                 String mode, String date,
                                 TimetablePdfExporter.Options options) {
        try {
            final byte[] pdf = createTimetablePdf(timetable, subjectsData, mode, date, options);
            PrintManager printManager = (PrintManager) getSystemService(PRINT_SERVICE);
            if (printManager == null) {
                Toast.makeText(this, "Tisková služba Androidu není dostupná.", Toast.LENGTH_LONG).show();
                return;
            }
            TimetablePdfExporter.Options printOptions = new TimetablePdfExporter.Options(
                    TimetablePdfExporter.Options.FORMAT_PDF, options.colorMode,
                    options.paperSize, options.showTeachers, options.showRooms,
                    options.showSubjectNames);
            final String printName = timetableExportFileName(printOptions, mode, date);
            PrintDocumentAdapter adapter = new PrintDocumentAdapter() {
                @Override
                public void onLayout(PrintAttributes oldAttributes,
                                     PrintAttributes newAttributes,
                                     CancellationSignal cancellationSignal,
                                     LayoutResultCallback callback,
                                     Bundle extras) {
                    if (cancellationSignal.isCanceled()) {
                        callback.onLayoutCancelled();
                        return;
                    }
                    PrintDocumentInfo info = new PrintDocumentInfo.Builder(printName)
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(1)
                            .build();
                    callback.onLayoutFinished(info, !newAttributes.equals(oldAttributes));
                }

                @Override
                public void onWrite(PageRange[] pages,
                                    ParcelFileDescriptor destination,
                                    CancellationSignal cancellationSignal,
                                    WriteResultCallback callback) {
                    if (cancellationSignal.isCanceled()) {
                        callback.onWriteCancelled();
                        return;
                    }
                    try (FileOutputStream output = new FileOutputStream(destination.getFileDescriptor())) {
                        output.write(pdf);
                        output.flush();
                        if (cancellationSignal.isCanceled()) {
                            callback.onWriteCancelled();
                        } else {
                            callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
                        }
                    } catch (Exception e) {
                        android.util.Log.e("TimetableExport", "PDF se nepodařilo předat tiskové službě.", e);
                        callback.onWriteFailed(e.getMessage() == null
                                ? "PDF se nepodařilo připravit." : e.getMessage());
                    }
                }
            };
            PrintAttributes.MediaSize mediaSize = options.isA3()
                    ? PrintAttributes.MediaSize.ISO_A3.asLandscape()
                    : PrintAttributes.MediaSize.ISO_A4.asLandscape();
            PrintAttributes attributes = new PrintAttributes.Builder()
                    .setMediaSize(mediaSize)
                    .setColorMode(options.isColor()
                            ? PrintAttributes.COLOR_MODE_COLOR
                            : PrintAttributes.COLOR_MODE_MONOCHROME)
                    .setMinMargins(new PrintAttributes.Margins(18, 18, 18, 18))
                    .build();
            printManager.print("MojeZnamky_Rozvrh", adapter, attributes);
        } catch (Exception e) {
            android.util.Log.e("TimetableExport", "Tisk rozvrhu se nepodařilo připravit.", e);
            Toast.makeText(this, "Rozvrh se nepodařilo připravit k tisku: "
                    + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void addTimetableModeSelector() {
        // Nejdřív zachováme přesnou pozici staré řady. renderTimetable()
        // překresluje i při načtení docházky, ale uživatel nesmí být posouván zpět.
        if (timetableModeSelectorScrollView != null) {
            timetableModeSelectorScrollX = timetableModeSelectorScrollView.getScrollX();
        }
        final int savedSelectorScrollX = Math.max(0, timetableModeSelectorScrollX);

        android.widget.HorizontalScrollView selectorScroll =
                new android.widget.HorizontalScrollView(this);
        timetableModeSelectorScrollView = selectorScroll;
        selectorScroll.setHorizontalScrollBarEnabled(false);
        selectorScroll.setFillViewport(false);
        selectorScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        modes.setGravity(Gravity.CENTER_VERTICAL);
        modes.setPadding(dp(2), 0, dp(2), 0);
        selectorScroll.addView(modes, new android.widget.HorizontalScrollView.LayoutParams(-2, -2));
        selectorScroll.setOnScrollChangeListener((View v, int scrollX, int scrollY,
                                                   int oldScrollX, int oldScrollY) -> {
            timetableModeSelectorScrollX = scrollX;
        });

        LinearLayout.LayoutParams modesParams = new LinearLayout.LayoutParams(-1, -2);
        modesParams.bottomMargin = dp(6);
        subjectList.addView(selectorScroll, modesParams);

        String[][] options = {
                {"week", "Tento týden"},
                {"next", "Příští týden"},
                {"2weeks", "Za 2 týdny"},
                {"3weeks", "Za 3 týdny"},
                {"4weeks", "Za 4 týdny"},
                {"permanent", "Stálý"},
                {"calendar", "Kalendář"},
                {"export", "Exportovat"}
        };

        for (String[] option : options) {
            final String mode = option[0];
            final boolean exportAction = "export".equals(mode);
            boolean selected = !exportAction && mode.equals(timetableMode);
            boolean highlighted = selected || exportAction;
            TextView tab = text(option[1], 12,
                    highlighted ? Color.WHITE : textColor, highlighted);
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine(true);
            tab.setMinHeight(dp(40));
            tab.setMinWidth(dp(72));
            tab.setPadding(dp(10), dp(5), dp(10), dp(5));
            tab.setBackground(round(
                    highlighted ? accentColor : cardColor,
                    highlighted ? accentColor : borderColor,
                    10));

            LinearLayout.LayoutParams tabParams =
                    new LinearLayout.LayoutParams(-2, -2);
            tabParams.leftMargin = dp(3);
            tabParams.rightMargin = dp(3);
            modes.addView(tab, tabParams);
            tab.setContentDescription(exportAction
                    ? "Exportovat rozvrh" : option[1]);
            tab.setOnClickListener(v -> {
                if (exportAction) {
                    showTimetableExportDialog();
                } else {
                    selectTimetableMode(mode);
                }
            });
        }

        // Po běžné aktualizaci obnovíme scroll přesně na stejné místo.
        // Výběr aktivního týdne už nikdy nespouští automatické smoothScrollTo().
        selectorScroll.post(() -> {
            int maxScroll = Math.max(0, modes.getWidth() - selectorScroll.getWidth());
            int target = Math.min(savedSelectorScrollX, maxScroll);
            selectorScroll.scrollTo(target, 0);
            timetableModeSelectorScrollX = target;
        });
    }

    /** Jednorázově stáhne stálý rozvrh do cache, aby mohl sloužit jako rychlá záloha. */
    private void prefetchPermanentTimetableIfNeeded() {
        if (prefs == null || refreshToken == null || refreshToken.isEmpty()) return;
        try {
            String rawCache = SecurePreferences.getString(this, prefs, timetableCacheKey("permanent", ""), null);
            if (rawCache != null && !rawCache.isEmpty()) {
                JSONObject wrapper = new JSONObject(rawCache);
                long savedAt = wrapper.optLong("savedAt", 0L);
                long twelveHours = 12L * 60L * 60L * 1000L;
                if (savedAt > 0 && System.currentTimeMillis() - savedAt < twelveHours) {
                    return;
                }
            }
        } catch (Exception ignored) {
            // Poškozenou nebo starou cache stáhneme znovu.
        }

        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                JSONObject permanent = requestJson(
                        "GET", baseUrl() + "/api/3/timetable/permanent", access, null);
                JSONObject loadedSubjects = timetableSubjectsData;
                if (loadedSubjects == null) {
                    loadedSubjects = requestJson(
                            "GET", baseUrl() + "/api/3/subjects", access, null);
                }
                saveTimetableCache("permanent", "", permanent, loadedSubjects);
                final JSONObject subjectsResult = loadedSubjects;
                runOnUiThread(() -> {
                    if (timetableSubjectsData == null) {
                        timetableSubjectsData = subjectsResult;
                    }
                });
            } catch (Exception e) {
                android.util.Log.w("TimetableCache",
                        "Přednačtení stálého rozvrhu se nepodařilo", e);
            }
        });
    }

    private String timetableCacheKey(String mode, String date) {
        if ("permanent".equals(mode)) {
            return TIMETABLE_CACHE_PREFIX + "permanent";
        }
        return TIMETABLE_CACHE_PREFIX + mode + "_" + (date == null ? "" : date);
    }

    private JSONObject[] readTimetableCache(String mode, String date) {
        if (prefs == null) return null;
        try {
            String raw = SecurePreferences.getString(this, prefs, timetableCacheKey(mode, date), null);
            if (raw == null || raw.isEmpty()) return null;
            JSONObject wrapper = new JSONObject(raw);
            JSONObject cachedTimetable = wrapper.optJSONObject("timetable");
            JSONObject cachedSubjects = wrapper.optJSONObject("subjects");
            if (cachedTimetable == null || cachedSubjects == null) return null;
            return new JSONObject[]{cachedTimetable, cachedSubjects};
        } catch (Exception e) {
            android.util.Log.w("TimetableCache", "Poškozená cache rozvrhu", e);
            return null;
        }
    }

    private void saveTimetableCache(String mode, String date,
                                    JSONObject timetable, JSONObject subjectsData) {
        if (prefs == null || timetable == null || subjectsData == null) return;
        try {
            JSONObject wrapper = new JSONObject();
            wrapper.put("timetable", timetable);
            wrapper.put("subjects", subjectsData);
            wrapper.put("savedAt", System.currentTimeMillis());
            SecurePreferences.putString(this, prefs, timetableCacheKey(mode, date), wrapper.toString());
        } catch (Exception e) {
            android.util.Log.w("TimetableCache", "Nepodařilo se uložit cache rozvrhu", e);
        }
    }

    private void loadTimetableSelection() {
        loadTimetableSelection(false);
    }

    /**
     * @param silentRefresh true = automatická aktualizace na pozadí: nepřekresluje z cache
     *                      a rozvrh překreslí jen tehdy, když server vrátil jiná data.
     *                      Dřív se celý rozvrh každých 30 s 2–3× zbořil a postavil znovu.
     */
    private void loadTimetableSelection(boolean silentRefresh) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            showLoginDialog(null);
            return;
        }

        activePage = "timetable";
        setTimetableFullWidth(true);
        if (mainTitle != null) mainTitle.setText("Rozvrh");

        if ("week".equals(timetableMode)
                && (timetableDate == null || timetableDate.isEmpty())) {
            timetableDate = currentTimetableDate();
        }
        if ("next".equals(timetableMode)
                && (timetableDate == null || timetableDate.isEmpty())) {
            timetableDate = datePlusDays(currentTimetableDate(), 7);
        }

        final String requestedMode = timetableMode;
        final String requestedDate = timetableDate == null ? "" : timetableDate;

        // Obnovíme případnou uloženou docházku okamžitě a na pozadí vyžádáme aktuální.
        loadTimetableAttendanceOverlay(requestedMode, requestedDate);

        // Při tiché aktualizaci už je rozvrh na obrazovce – necháme ho být a jen se zeptáme serveru.
        boolean keepCurrentView = silentRefresh
                && timetableData != null && timetableSubjectsData != null;
        if (!keepCurrentView) {
            stopTimetableClock();
            timetableShowingPermanentFallback = false;
            JSONObject[] cached = readTimetableCache(requestedMode, requestedDate);
            boolean usingPermanentFallback = false;
            if (cached == null && !"permanent".equals(requestedMode)) {
                cached = readTimetableCache("permanent", "");
                usingPermanentFallback = cached != null;
            }

            if (cached != null) {
                timetableData = cached[0];
                timetableSubjectsData = cached[1];
                timetableShowingPermanentFallback = usingPermanentFallback;
                // Zobrazíme naposledy uložený rozvrh okamžitě, síťové načítání běží na pozadí.
                renderTimetable(timetableData, timetableSubjectsData);
            } else {
                timetableData = null;
                timetableSubjectsData = null;
                subjectList.removeAllViews();
                addTimetableModeSelector();
                addSemesterMessage("Načítám rozvrh…");
            }
        }

        executor.execute(() -> {
            try {
                String access = obtainAccessToken();

                String endpoint;
                if ("permanent".equals(requestedMode)) {
                    endpoint = baseUrl() + "/api/3/timetable/permanent";
                } else {
                    endpoint = baseUrl() + "/api/3/timetable/actual?date="
                            + java.net.URLEncoder.encode(
                                    requestedDate, java.nio.charset.StandardCharsets.UTF_8.name());
                }

                JSONObject loadedTimetable = requestJson(
                        "GET", endpoint, access, null);

                JSONObject loadedSubjects = timetableSubjectsData;
                if (loadedSubjects == null) {
                    loadedSubjects = requestJson(
                            "GET", baseUrl() + "/api/3/subjects", access, null);
                }
                final JSONObject subjectsResult = loadedSubjects;

                runOnUiThread(() -> {
                    // Zastaralá odpověď nesmí přepsat novější výběr týdne.
                    if (!"timetable".equals(activePage)
                            || !requestedMode.equals(timetableMode)
                            || !requestedDate.equals(timetableDate == null ? "" : timetableDate)) {
                        return;
                    }

                    markSuccessfulUpdate();
                    boolean unchanged = timetableData != null && timetableSubjectsData != null
                            && !timetableShowingPermanentFallback
                            && loadedTimetable.toString().equals(timetableData.toString())
                            && subjectsResult.toString().equals(timetableSubjectsData.toString());
                    if (unchanged) return; // nic nového – nepřekreslovat, uživatel může dál posouvat

                    timetableData = loadedTimetable;
                    timetableSubjectsData = subjectsResult;
                    timetableShowingPermanentFallback = false;
                    // Šifrování a zápis cache neblokují hlavní vlákno.
                    executor.execute(() -> saveTimetableCache(requestedMode, requestedDate,
                            loadedTimetable, subjectsResult));
                    setTimetableFullWidth(true);
                    if (mainTitle != null) mainTitle.setText("Rozvrh");
                    renderTimetable(timetableData, timetableSubjectsData);
                    restoreSavedScrollPosition();
                });

            } catch (Exception e) {
                android.util.Log.e("Timetable", "Nepodařilo se načíst rozvrh", e);
                runOnUiThread(() -> {
                    if (!"timetable".equals(activePage)
                            || !requestedMode.equals(timetableMode)
                            || !requestedDate.equals(timetableDate == null ? "" : timetableDate)) {
                        return;
                    }
                    if (timetableData == null || timetableSubjectsData == null) {
                        stopTimetableClock();
                        subjectList.removeAllViews();
                        addTimetableModeSelector();
                        addSemesterMessage(
                                "Rozvrh se nepodařilo načíst: "
                                        + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()));
                    } else {
                        android.util.Log.w("TimetableCache",
                                "Nový rozvrh se nepodařilo načíst; ponechávám zobrazenou uloženou verzi.", e);
                    }
                    // Při automatické aktualizaci bez sítě by hláška vyskakovala každých 30 s.
                    if (!silentRefresh) {
                        Toast.makeText(this, "Nový rozvrh se nepodařilo načíst; zobrazuji uloženou verzi.", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    /**
     * Načte per-hodinovou docházku z webového rozhraní Bakalářů.
     * Mobilní /api/3/timetable/actual nemá StudentAbsence/StudentAbsenceText,
     * zatímco /Timetable/GetContentData je vrací přímo u každé hodiny.
     */
    private void loadTimetableAttendanceOverlay(String mode, String date) {
        timetableAttendanceRequestGeneration++;
        if (demoMode) {
            // Docházka se čte z webové části školního serveru – v demo režimu ji nenačítáme.
            timetableAttendanceData = null;
            timetableAttendanceMode = mode == null ? "week" : mode;
            timetableAttendanceDate = date == null ? "" : date;
            return;
        }
        android.util.Log.i("TimetableAttendance",
                "Spouštím načtení docházky; webViewReady=" + timetableAttendanceWebViewReady
                        + ", webViewLoading=" + timetableAttendanceWebViewLoading
                        + ", generation=" + timetableAttendanceRequestGeneration);
        if ("permanent".equals(mode)) {
            timetableAttendanceData = null;
            timetableAttendanceMode = mode;
            timetableAttendanceDate = date == null ? "" : date;
            return;
        }

        String newMode = mode == null ? "week" : mode;
        String newDate = date == null ? "" : date;
        // Stejný týden s už načtenou docházkou: cache znovu nedešifrujeme (blokovalo hlavní vlákno).
        boolean sameSelection = timetableAttendanceData != null
                && newMode.equals(timetableAttendanceMode)
                && newDate.equals(timetableAttendanceDate);
        timetableAttendanceMode = newMode;
        timetableAttendanceDate = newDate;
        String cacheKey = timetableAttendanceCacheKey(timetableAttendanceMode, timetableAttendanceDate);
        String cached = (sameSelection || prefs == null)
                ? null : SecurePreferences.getString(this, prefs, cacheKey, null);
        if (!sameSelection) timetableAttendanceData = null;
        if (cached != null && !cached.isEmpty()) {
            try {
                timetableAttendanceData = new JSONObject(cached);
            } catch (Exception e) {
                android.util.Log.w("TimetableAttendance", "Poškozená cache docházky", e);
                prefs.edit().remove(cacheKey).apply();
            }
        }

        if (refreshToken == null || refreshToken.isEmpty()) {
            android.util.Log.w("TimetableAttendance", "Docházku nelze načíst: chybí přihlašovací token.");
            return;
        }

        if (timetableAttendanceWebViewReady && timetableAttendanceWebView != null) {
            android.util.Log.i("TimetableAttendance", "Skrytý webový rozvrh je připravený; žádám o data.");
            requestTimetableAttendanceFromWebView();
            return;
        }
        if (timetableAttendanceWebViewLoading) {
            android.util.Log.i("TimetableAttendance", "Webový rozvrh se stále načítá; další přihlášení nespouštím.");
            return;
        }

        android.util.Log.i("TimetableAttendance", "Webový rozvrh zatím není připravený; získávám jednorázový přihlašovací token.");
        timetableAttendanceWebViewLoading = true;
        final long generation = timetableAttendanceRequestGeneration;
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                android.util.Log.i("TimetableAttendance", "Přístupový token získán; žádám Bakaláře o jednorázový token pro webový rozvrh.");
                String tokenResponse = requestText(
                        "GET", baseUrl() + "/api/3/logintoken", access).trim();
                String loginToken = tokenResponse;
                try {
                    Object parsed = new org.json.JSONTokener(tokenResponse).nextValue();
                    if (parsed instanceof String) loginToken = (String) parsed;
                } catch (Exception ignored) {
                    // Některé servery vracejí token jako prostý text.
                }
                if (loginToken == null || loginToken.trim().isEmpty()) {
                    throw new Exception("Server nevrátil jednorázový přihlašovací token pro rozvrh.");
                }

                String returnPath = "Timetable/Timetable/Index";
                String encodedReturnPath = URLEncoder.encode(
                        returnPath, StandardCharsets.UTF_8.name());
                String encodedLoginToken = URLEncoder.encode(
                        loginToken.trim(), StandardCharsets.UTF_8.name());
                String loginUrl = baseUrl() + "/api/3/login/" + encodedLoginToken
                        + "?returnUrl=" + encodedReturnPath;

                android.util.Log.i("TimetableAttendance", "Jednorázový token pro webový rozvrh byl získán.");
                runOnUiThread(() -> {
                    if (isFinishing()) {
                        timetableAttendanceWebViewLoading = false;
                        return;
                    }
                    if (generation != timetableAttendanceRequestGeneration) {
                        timetableAttendanceWebViewLoading = false;
                        if (!"permanent".equals(timetableAttendanceMode)) {
                            loadTimetableAttendanceOverlay(
                                    timetableAttendanceMode, timetableAttendanceDate);
                        }
                        return;
                    }
                    ensureTimetableAttendanceWebView();
                    if (timetableAttendanceWebView != null) {
                        timetableAttendanceWebView.loadUrl(loginUrl);
                    } else {
                        timetableAttendanceWebViewLoading = false;
                    }
                });
            } catch (Exception e) {
                android.util.Log.w("TimetableAttendance",
                        "Nepodařilo se přihlásit do webového rozvrhu", e);
                runOnUiThread(() -> timetableAttendanceWebViewLoading = false);
            }
        });
    }

    private String timetableAttendanceCacheKey(String mode, String date) {
        return TIMETABLE_ATTENDANCE_CACHE_PREFIX + mode + "_" + (date == null ? "" : date);
    }

    private void ensureTimetableAttendanceWebView() {
        if (timetableAttendanceWebView != null) return;

        timetableAttendanceWebView = new WebView(MainActivity.this);
        timetableAttendanceWebView.setAlpha(0f);
        timetableAttendanceWebView.setVisibility(View.INVISIBLE);
        timetableAttendanceWebView.setSaveEnabled(false);
        timetableAttendanceWebView.setFocusable(false);
        timetableAttendanceWebView.setFocusableInTouchMode(false);
        timetableAttendanceWebView.setDescendantFocusability(
                ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        timetableAttendanceWebView.clearFocus();
        timetableAttendanceWebView.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        WebSettings settings = timetableAttendanceWebView.getSettings();
        settings.setJavaScriptEnabled(true); // Required for Bakaláři page data extraction.
        settings.setDomStorageEnabled(true);
        settings.setLoadsImagesAutomatically(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (android.os.Build.VERSION.SDK_INT >= 26) settings.setSafeBrowsingEnabled(true);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(
                timetableAttendanceWebView, false);
        // Bezpečnost: nepřipojujeme JavascriptInterface. Výsledek čteme přes
        // evaluateJavascript, takže stránka nemá přímý přístup k metodám Java.

        timetableAttendanceWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                // URL záměrně nelogujeme: přihlašovací cesta může obsahovat jednorázový token.
                android.util.Log.i("TimetableAttendance", "WebView začal načítat stránku.");
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                String lower = url == null ? "" : url.toLowerCase(Locale.ROOT);
                String pageTitle = view.getTitle() == null
                        ? "" : view.getTitle().toLowerCase(Locale.ROOT);
                boolean timetablePage = lower.contains("timetable")
                        && !lower.contains("/api/3/login");
                // Některé školní instalace po jednorázovém přihlášení přesměrují
                // na lokalizovanou adresu bez názvu controlleru; název stránky
                // „Bakaláři - Rozvrh“ je v takovém případě spolehlivá záloha.
                timetablePage = timetablePage || pageTitle.contains("rozvrh");
                android.util.Log.i("TimetableAttendance",
                        "WebView dokončil stránku; title=" + pageTitle
                                + ", rozvrhRozpoznán=" + timetablePage
                                + ", loginRedirect=" + lower.contains("/api/3/login"));
                if (timetablePage) {
                    timetableAttendanceWebViewReady = true;
                    timetableAttendanceWebViewLoading = false;
                    requestTimetableAttendanceFromWebView();
                } else {
                    android.util.Log.w("TimetableAttendance",
                            "Načtená stránka nebyla rozpoznána jako rozvrh; čekám na přesměrování.");
                }
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView view,
                    android.webkit.WebResourceRequest request) {
                if (request != null && !isTrustedSchoolWebUrl(request.getUrl().toString())) {
                    android.util.Log.w("WebViewSecurity", "Zablokována navigace WebView mimo školní HTTPS server.");
                    return true;
                }
                return false;
            }

            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView view, android.webkit.WebResourceRequest request) {
                if (request != null) {
                    String resourceUrl = request.getUrl().toString();
                    // Kontrolujeme i hlavní požadavky: shouldOverrideUrlLoading se
                    // nevolá pro každý typ navigace (např. POST formuláře).
                    // JavaScript bridge je dostupný všem rámcům, proto nepovolujeme
                    // žádné cizí originy ani přesměrování mimo školní server.
                    if (!isTrustedSchoolWebUrl(resourceUrl)) {
                        return new android.webkit.WebResourceResponse(
                                "text/plain", "UTF-8",
                                new ByteArrayInputStream(new byte[0]));
                    }
                    if (!request.isForMainFrame()) {
                        String lowerResourceUrl = resourceUrl.toLowerCase(Locale.ROOT);
                        if (lowerResourceUrl.matches(
                                ".*\\.(png|jpe?g|gif|webp|bmp|ico|woff2?|ttf|otf)([?#].*)?$")) {
                            return new android.webkit.WebResourceResponse(
                                    "text/plain", "UTF-8",
                                    new ByteArrayInputStream(new byte[0]));
                        }
                    }
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onReceivedSslError(WebView view,
                    android.webkit.SslErrorHandler handler,
                    android.net.http.SslError error) {
                handler.cancel();
                android.util.Log.w("WebViewSecurity", "Certifikát školního serveru nebyl ověřen; spojení zrušeno.");
            }

            @Override
            public void onReceivedError(WebView view,
                                        android.webkit.WebResourceRequest request,
                                        android.webkit.WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request != null && request.isForMainFrame()) {
                    timetableAttendanceWebViewLoading = false;
                    timetableAttendanceWebViewReady = false;
                    android.util.Log.w("TimetableAttendance",
                            "Webový rozvrh se nepodařilo načíst.");
                }
            }
        });

        View root = findViewById(android.R.id.content);
        if (root instanceof ViewGroup) {
            FrameLayout.LayoutParams hiddenParams =
                    new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.START);
            timetableAttendanceWebView.setLayoutParams(hiddenParams);
            ((ViewGroup) root).addView(timetableAttendanceWebView, hiddenParams);
        }
    }

    private void requestTimetableAttendanceFromWebView() {
        if (!timetableAttendanceWebViewReady || timetableAttendanceWebView == null
                || "permanent".equals(timetableAttendanceMode)) return;

        final long requestId = timetableAttendanceRequestGeneration;
        final String mode = timetableAttendanceMode;
        String date = timetableAttendanceDate;
        if (date == null || !date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            date = currentTimetableDate();
        }

        String webTerm;
        switch (mode) {
            case "next": webTerm = "next"; break;
            case "calendar":
            case "2weeks":
            case "3weeks":
            case "4weeks":
                webTerm = "cal";
                break;
            default: webTerm = "now"; break;
        }
        String webDate = "next".equals(mode) ? currentTimetableDate() : date;
        String jsDate = webDate + "T12:00:00";
        String script = "(function(){var id=" + requestId + ";"
                + "window.__bakaAttendanceResult=null;"
                + "function sendData(data){window.__bakaAttendanceResult={id:id,data:data,error:null};}"
                + "function sendError(message){window.__bakaAttendanceResult={id:id,data:null,error:String(message||'Chyba načítání')};}"
                + "function sendInitialModel(){try{"
                + "var model=(typeof timetableContentModel!=='undefined')?timetableContentModel:window.timetableContentModel;"
                + "var mapping=(typeof ko!=='undefined')?ko:window.ko;"
                + "if(!model||!model.TimetableData||!mapping||typeof mapping.toJS!=='function')return false;"
                + "var data=mapping.toJS(model.TimetableData);"
                + "if(data&&data.Days&&data.Days.length){sendData(data);return true;}"
                + "}catch(ignore){}return false;}"
                + "function load(){try{"
                + "var ax=(typeof axios!=='undefined'&&axios)?axios:window.axios;"
                + "if(!ax||typeof ax.post!=='function'){if(attempt++<40){setTimeout(load,250);return;}"
                + "if(!sendInitialModel())sendError('Rozvrh nezpřístupnil potřebná data.');return;}"
                + "var payload={term:'" + webTerm + "',date:new Date('" + jsDate + "'),selectedClassId:''};"
                + "ax.post('/Timetable/GetContentData',payload).then(function(response){"
                + "var data=response&&response.data?response.data.data:null;"
                + "if(data&&data.Days&&data.Days.length)sendData(data);"
                + "else if(!sendInitialModel())sendError('Odpověď rozvrhu neobsahuje dny.');"
                + "}).catch(function(error){if(!sendInitialModel())sendError(String(error&&error.message?error.message:'Chyba serveru'));});"
                + "}catch(error){sendError('Chyba při zpracování rozvrhu');}}"
                + "var attempt=0;load();return 'started';})()";
        timetableAttendanceWebView.evaluateJavascript(script,
                ignored -> pollTimetableAttendanceResult(requestId, 0));
    }

    /** Výsledek webového požadavku čteme pollingem; žádná metoda Java není vystavena JavaScriptu. */
    private void pollTimetableAttendanceResult(long requestId, int attempt) {
        if (requestId != timetableAttendanceRequestGeneration || isFinishing()
                || timetableAttendanceWebView == null
                || !isTrustedSchoolWebUrl(timetableAttendanceWebView.getUrl())) return;
        if (attempt >= 80) {
            timetableAttendanceWebViewLoading = false;
            android.util.Log.w("TimetableAttendance", "Vypršel čas čekání na odpověď webového rozvrhu.");
            return;
        }

        String script = "(function(){var r=window.__bakaAttendanceResult;"
                + "if(!r||r.id!==" + requestId + ")return null;"
                + "return JSON.stringify(r);})()";
        timetableAttendanceWebView.evaluateJavascript(script, value -> {
            if (requestId != timetableAttendanceRequestGeneration || isFinishing()) return;
            String decoded = value;
            try {
                Object parsed = new org.json.JSONTokener(value == null ? "null" : value).nextValue();
                if (parsed instanceof String) decoded = (String) parsed;
                else if (parsed == null || parsed == org.json.JSONObject.NULL) decoded = null;
            } catch (Exception ignored) {
            }

            if (decoded == null || decoded.isEmpty() || "null".equals(decoded)) {
                new Handler(Looper.getMainLooper()).postDelayed(
                        () -> pollTimetableAttendanceResult(requestId, attempt + 1), 250L);
                return;
            }
            try {
                JSONObject result = new JSONObject(decoded);
                JSONObject data = result.optJSONObject("data");
                if (data != null) {
                    handleTimetableAttendanceData(requestId, data.toString());
                } else {
                    timetableAttendanceWebViewLoading = false;
                    android.util.Log.w("TimetableAttendance", "Webový server nevrátil data docházky.");
                }
            } catch (Exception e) {
                timetableAttendanceWebViewLoading = false;
                android.util.Log.w("TimetableAttendance", "Odpověď docházky není platný JSON.", e);
            }
        });
    }

    private void handleTimetableAttendanceData(long requestId, String json) {
        if (json == null || json.trim().isEmpty() || json.length() > 2_000_000) return;
        runOnUiThread(() -> {
            if (requestId != timetableAttendanceRequestGeneration || isFinishing()
                    || timetableAttendanceWebView == null
                    || !isTrustedSchoolWebUrl(timetableAttendanceWebView.getUrl())) return;
            try {
                JSONObject data = new JSONObject(json);
                JSONArray days = data.optJSONArray("Days");
                if (days == null) throw new Exception("Odpověď neobsahuje dny rozvrhu.");
                int attendanceRecords = 0;
                int absentRecords = 0;
                for (int dayIndex = 0; dayIndex < days.length(); dayIndex++) {
                    JSONObject webDay = days.optJSONObject(dayIndex);
                    JSONArray webHours = webDay == null ? null : webDay.optJSONArray("Hours");
                    if (webHours == null) continue;
                    for (int hourIndex = 0; hourIndex < webHours.length(); hourIndex++) {
                        JSONObject webHour = webHours.optJSONObject(hourIndex);
                        JSONArray webAtoms = webHour == null ? null : webHour.optJSONArray("Atoms");
                        if (webAtoms == null) continue;
                        for (int atomIndex = 0; atomIndex < webAtoms.length(); atomIndex++) {
                            JSONObject webAtom = webAtoms.optJSONObject(atomIndex);
                            if (webAtom == null) continue;
                            attendanceRecords++;
                            if (resolveAttendanceBadge(webAtom) != null) absentRecords++;
                        }
                    }
                }
                android.util.Log.i("TimetableAttendance",
                        "Webový rozvrh načten: " + attendanceRecords
                                + " hodin, z toho " + absentRecords + " docházkových záznamů.");
                timetableAttendanceWebViewLoading = false;
                boolean unchanged = timetableAttendanceData != null
                        && json.equals(timetableAttendanceData.toString());
                if (unchanged) return; // docházka se nezměnila – rozvrh nepřekreslujeme
                timetableAttendanceData = data;
                String key = timetableAttendanceCacheKey(timetableAttendanceMode, timetableAttendanceDate);
                final String serialized = data.toString();
                executor.execute(() -> SecurePreferences.putString(this, prefs, key, serialized));

                if ("timetable".equals(activePage)
                        && timetableData != null && timetableSubjectsData != null
                        && timetableMode.equals(timetableAttendanceMode)
                        && (timetableDate == null ? "" : timetableDate).equals(timetableAttendanceDate)) {
                    final int savedVerticalScroll = scroll == null ? 0 : scroll.getScrollY();
                    if (timetableHorizontalScrollView != null) {
                        timetableHorizontalScrollX = timetableHorizontalScrollView.getScrollX();
                    }
                    renderTimetable(timetableData, timetableSubjectsData);
                    if (scroll != null) {
                        scroll.post(() -> {
                            if (scroll != null && "timetable".equals(activePage)) {
                                scroll.scrollTo(0, savedVerticalScroll);
                            }
                        });
                    }
                }
            } catch (Exception e) {
                timetableAttendanceWebViewLoading = false;
                android.util.Log.w("TimetableAttendance", "Docházku se nepodařilo zpracovat.", e);
            }
        });
    }

    /** Najde webový záznam docházky pro konkrétní hodinu nativního rozvrhu. */
    private JSONObject findTimetableAttendanceAtom(
            String dateIso,
            JSONObject nativeHour,
            String subjectAbbreviation,
            String subjectName,
            String teacherShort,
            String nativeGroupLabel) {
        if (timetableAttendanceData == null || dateIso == null || nativeHour == null) return null;

        String expectedDate = normalizeTimetableDate(dateIso, currentTimetableDate());
        if (expectedDate.isEmpty()) return null;

        JSONArray webDays = timetableAttendanceData.optJSONArray("Days");
        if (webDays == null) return null;

        String nativeBegin = normalizeTimetableTime(nativeHour.optString("BeginTime", ""));
        String nativeEnd = normalizeTimetableTime(nativeHour.optString("EndTime", ""));
        int captionIndex = parseTimetableHourNumber(nativeHour.optString("Caption", ""));
        int idIndex = parseTimetableHourNumber(nativeHour.optString("Id", ""));

        JSONObject bestExactMatch = null;
        int bestExactScore = Integer.MIN_VALUE;
        JSONObject uniqueFallbackMatch = null;
        int fallbackMatches = 0;

        for (int d = 0; d < webDays.length(); d++) {
            JSONObject webDay = webDays.optJSONObject(d);
            if (webDay == null) continue;

            String webDayDate = normalizeTimetableDate(
                    webDay.optString("Date", ""), expectedDate);
            if (!webDayDate.isEmpty() && !expectedDate.equals(webDayDate)) continue;

            JSONArray webHours = webDay.optJSONArray("Hours");
            if (webHours == null) continue;

            for (int h = 0; h < webHours.length(); h++) {
                JSONObject webHour = webHours.optJSONObject(h);
                if (webHour == null) continue;

                String webBegin = normalizeTimetableTime(webHour.optString("Begin", ""));
                String webEnd = normalizeTimetableTime(webHour.optString("End", ""));
                boolean timeMatches = !nativeBegin.isEmpty() && !nativeEnd.isEmpty()
                        && nativeBegin.equals(webBegin) && nativeEnd.equals(webEnd);
                int webIndex = webHour.optInt("Index", -1);
                boolean indexMatches = (captionIndex > 0 && webIndex == captionIndex)
                        || (idIndex > 0 && webIndex == idIndex);
                boolean exactHourMatches = timeMatches || indexMatches;

                JSONArray webAtoms = webHour.optJSONArray("Atoms");
                if (webAtoms == null) continue;
                for (int a = 0; a < webAtoms.length(); a++) {
                    JSONObject webAtom = webAtoms.optJSONObject(a);
                    if (webAtom == null) continue;

                    String atomDateText = webAtom.optString("Day", "").trim();
                    if (atomDateText.isEmpty()) {
                        String details = webAtom.optString("TooltipDetails", "");
                        try {
                            atomDateText = new JSONObject(details).optString("day", "");
                        } catch (Exception ignored) {
                        }
                    }
                    String atomDate = normalizeTimetableDate(atomDateText, expectedDate);
                    String effectiveDate = !atomDate.isEmpty() ? atomDate : webDayDate;
                    if (!expectedDate.equals(effectiveDate)) continue;

                    String webAbbreviation = webAtom.optString("SubjectAbbrev", "").trim();
                    String webSubjectName = webAtom.optString("SubjectText", "").trim();
                    boolean abbreviationMatches = !subjectAbbreviation.isEmpty()
                            && subjectAbbreviation.equalsIgnoreCase(webAbbreviation);
                    boolean nameMatches = !subjectName.isEmpty()
                            && subjectName.equalsIgnoreCase(webSubjectName);
                    boolean hasNativeSubject = (subjectAbbreviation != null
                            && !subjectAbbreviation.trim().isEmpty())
                            || (subjectName != null && !subjectName.trim().isEmpty());
                    if (hasNativeSubject && !abbreviationMatches && !nameMatches) continue;

                    String webGroups = webAtom.optString("GroupsNames",
                            webAtom.optString("GroupsFullNames", "")).trim();
                    boolean groupMatches = nativeGroupLabel == null || nativeGroupLabel.isEmpty()
                            || webGroups.isEmpty()
                            || nativeGroupLabel.equalsIgnoreCase(webGroups)
                            || nativeGroupLabel.contains(webGroups)
                            || webGroups.contains(nativeGroupLabel);
                    String webTeacher = webAtom.optString("Teacher", "").trim();
                    boolean teacherMatches = teacherShort == null || teacherShort.isEmpty()
                            || webTeacher.isEmpty()
                            || teacherShort.equalsIgnoreCase(webTeacher);

                    // Primárně trváme na datu + konkrétní hodině. Pokud se formát
                    // času/čísla hodiny mezi API liší, použijeme jen jednoznačnou
                    // shodu předmětu, učitele a skupiny v daném dni.
                    if (!exactHourMatches) {
                        if ((!hasNativeSubject || abbreviationMatches || nameMatches)
                                && teacherMatches && groupMatches) {
                            uniqueFallbackMatch = webAtom;
                            fallbackMatches++;
                        }
                        continue;
                    }

                    int score = 10;
                    if (timeMatches) score += 12;
                    if (indexMatches) score += 3;
                    if (abbreviationMatches) score += 5;
                    if (nameMatches) score += 5;
                    if (teacherMatches) score += 3;
                    if (groupMatches) score += 2;

                    if (score > bestExactScore) {
                        bestExactScore = score;
                        bestExactMatch = webAtom;
                    }
                }
            }
        }

        if (bestExactMatch != null) return bestExactMatch;
        // Nevybereme náhodnou hodinu, pokud má stejný předmět/skupinu více výskytů.
        return fallbackMatches == 1 ? uniqueFallbackMatch : null;
    }

    private int parseTimetableHourNumber(String value) {
        if (value == null) return -1;
        String digits = value.trim().replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return -1;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private String normalizeTimetableDate(String value, String referenceDate) {
        if (value == null || value.trim().isEmpty()) return "";
        String clean = value.trim();
        if (clean.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            return clean.substring(0, 10);
        }
        return parseCzechTimetableDate(clean, referenceDate);
    }

    private String parseCzechTimetableDate(String value, String referenceDate) {
        if (value == null || value.trim().isEmpty()) return "";
        String[] numbers = value.trim().split("[^0-9]+");
        try {
            if (numbers.length >= 3) {
                int day = Integer.parseInt(numbers[0]);
                int month = Integer.parseInt(numbers[1]);
                int year = Integer.parseInt(numbers[2]);
                return String.format(Locale.US, "%04d-%02d-%02d", year, month, day);
            }
            if (numbers.length >= 2 && referenceDate != null && referenceDate.length() >= 4) {
                int day = Integer.parseInt(numbers[0]);
                int month = Integer.parseInt(numbers[1]);
                int year = Integer.parseInt(referenceDate.substring(0, 4));
                return String.format(Locale.US, "%04d-%02d-%02d", year, month, day);
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private String normalizeTimetableTime(String value) {
        if (value == null) return "";
        String clean = value.trim();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("^(\\d{1,2}):(\\d{2})(?::\\d{2})?$")
                .matcher(clean);
        if (matcher.matches()) {
            int hour = Integer.parseInt(matcher.group(1));
            return String.format(Locale.US, "%02d:%s", hour, matcher.group(2));
        }
        return clean;
    }

    private AttendanceBadge resolveAttendanceBadge(JSONObject webAtom) {
        if (webAtom == null) return null;
        String code = webAtom.optString("StudentAbsence", "").trim();
        String label = webAtom.optString("StudentAbsenceText", "").trim();
        String combined = (code + " " + label).toLowerCase(Locale.ROOT);

        if (combined.isEmpty() || combined.contains("noabsent") || combined.contains("bez absence")) {
            return null;
        }
        // Neomluvenou kontrolujeme před omluvenou, protože obě slova obsahují "omluven".
        if (combined.contains("neomluven") || combined.contains("unexcused")
                || code.equalsIgnoreCase("AbsentNo")
                || code.equalsIgnoreCase("AbsentNotOk")) {
            return new AttendanceBadge("×", Color.rgb(221, 60, 60), "Neomluvená absence");
        }
        if (combined.contains("omluven") || code.equalsIgnoreCase("AbsentOk")
                || code.equalsIgnoreCase("Excused")) {
            return new AttendanceBadge("×", Color.rgb(32, 187, 89), "Omluvená absence");
        }
        if (combined.contains("pozdn") || combined.contains("příchod")
                || combined.contains("prichod") || combined.contains("late")) {
            return new AttendanceBadge("O", Color.rgb(249, 130, 11), "Pozdní příchod");
        }
        if (combined.contains("nezapoč") || combined.contains("nezapoc")
                || combined.contains("notcount") || combined.contains("uncount")) {
            return new AttendanceBadge("−", Color.rgb(125, 193, 21), "Nezapočtená absence");
        }
        if (combined.contains("odchod") || combined.contains("brzk")
                || combined.contains("departure") || combined.contains("earlyleave")) {
            return new AttendanceBadge("P", Color.rgb(230, 77, 0), "Brzký odchod");
        }
        if (combined.contains("absence") || combined.contains("absent")) {
            return new AttendanceBadge("/", Color.rgb(0, 162, 226),
                    label.isEmpty() ? "Absence" : label);
        }
        return null;
    }

    private static class AttendanceBadge {
        final String symbol;
        final int backgroundColor;
        final String description;

        AttendanceBadge(String symbol, int backgroundColor, String description) {
            this.symbol = symbol;
            this.backgroundColor = backgroundColor;
            this.description = description;
        }
    }

    /** Vektorově vykreslený štítek docházky podle dodaných SVG Bakalářů. */
    private static class AttendanceBadgeDrawable extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint = new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int backgroundColor;
        private final String symbol;

        AttendanceBadgeDrawable(int backgroundColor, String symbol) {
            this.backgroundColor = backgroundColor;
            this.symbol = symbol == null ? "" : symbol;
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect bounds = getBounds();
            if (bounds.width() <= 0 || bounds.height() <= 0) return;
            int save = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 16f, bounds.height() / 16f);

            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(backgroundColor);
            canvas.drawRoundRect(new android.graphics.RectF(0, 0, 16, 16),
                    3, 3, paint);

            paint.setColor(Color.rgb(249, 250, 251));
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            paint.setStyle(android.graphics.Paint.Style.STROKE);

            switch (symbol) {
                case "check": {
                    paint.setStrokeWidth(1.4f);
                    android.graphics.Path path = new android.graphics.Path();
                    path.moveTo(3.2f, 8f);
                    path.lineTo(6.8f, 11.6f);
                    path.lineTo(12.6f, 4f);
                    canvas.drawPath(path, paint);
                    break;
                }
                case "×": {
                    paint.setStrokeWidth(1.45f);
                    android.graphics.Path path = new android.graphics.Path();
                    path.moveTo(3.15f, 3.15f);
                    path.lineTo(12.85f, 12.85f);
                    path.moveTo(12.85f, 3.15f);
                    path.lineTo(3.15f, 12.85f);
                    canvas.drawPath(path, paint);
                    break;
                }
                case "O": {
                    paint.setStrokeWidth(1.3f);
                    canvas.drawOval(new android.graphics.RectF(4.65f, 3.55f, 11.35f, 12.45f), paint);
                    break;
                }
                case "−": {
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawRect(3f, 7.5f, 13f, 8.6f, paint);
                    break;
                }
                case "P": {
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    android.graphics.Path path = new android.graphics.Path();
                    path.moveTo(5f, 3f);
                    path.lineTo(8.6f, 3f);
                    path.cubicTo(10.9f, 3f, 12f, 4.1f, 12f, 6.05f);
                    path.cubicTo(12f, 8.0f, 10.8f, 9.05f, 8.6f, 9.05f);
                    path.lineTo(6.3f, 9.05f);
                    path.lineTo(6.3f, 13f);
                    path.lineTo(5f, 13f);
                    path.close();
                    android.graphics.Path hole = new android.graphics.Path();
                    hole.addRoundRect(new android.graphics.RectF(6.3f, 4.08f, 10.72f, 7.98f),
                            1.2f, 1.2f, android.graphics.Path.Direction.CCW);
                    path.addPath(hole);
                    canvas.drawPath(path, paint);
                    break;
                }
                case "/": {
                    paint.setStrokeWidth(1.05f);
                    paint.setStrokeCap(android.graphics.Paint.Cap.SQUARE);
                    canvas.drawLine(3f, 13f, 13f, 3f, paint);
                    break;
                }
                default:
                    break;
            }
            canvas.restoreToCount(save);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return 16;
        }

        @Override
        public int getIntrinsicHeight() {
            return 16;
        }
    }

    private void renderTimetable(JSONObject timetable, JSONObject subjectsData) {
        // Před překreslením si načti skutečnou aktuální pozici. Automatická
        // aktualizace pak může vyměnit data, aniž by uživatele odscrollovala.
        if (timetableHorizontalScrollView != null) {
            timetableHorizontalScrollX = timetableHorizontalScrollView.getScrollX();
        }
        stopTimetableClock();
        subjectList.removeAllViews();
        addTimetableModeSelector();

        final int DAY_WIDTH = 54;
        final int HOUR_WIDTH = 104;
        final int HEADER_HEIGHT = 48;
        final int DAY_ROW_HEIGHT = 92;
        final int TIMELINE_ORANGE = Color.rgb(255, 151, 45);

        ArrayList<JSONObject> hours = new ArrayList<>();
        JSONArray hourArray = timetable.optJSONArray("Hours");
        if (hourArray != null) {
            for (int i = 0; i < hourArray.length(); i++) {
                JSONObject item = hourArray.optJSONObject(i);
                if (item != null) hours.add(item);
            }
        }
        hours.sort((a, b) -> Integer.compare(
                timeToMinutes(a.optString("BeginTime", "")),
                timeToMinutes(b.optString("BeginTime", ""))));

        ArrayList<JSONObject> days = new ArrayList<>();
        JSONArray dayArray = timetable.optJSONArray("Days");
        if (dayArray != null) {
            for (int i = 0; i < dayArray.length(); i++) {
                JSONObject item = dayArray.optJSONObject(i);
                if (item != null) days.add(item);
            }
        }
        days.sort((a, b) -> Integer.compare(
                a.optInt("DayOfWeek", 0), b.optInt("DayOfWeek", 0)));

        if (hours.isEmpty() || days.isEmpty()) {
            addSemesterMessage("Rozvrh neobsahuje žádné hodiny nebo dny.");
            return;
        }

        // Předměty a jejich názvy.
        java.util.Map<String, String> subjectAbbreviations = new java.util.HashMap<>();
        java.util.Map<String, String> subjectFullNames = new java.util.HashMap<>();
        java.util.Map<String, String> fullNameByAbbreviation = new java.util.HashMap<>();

        JSONArray timetableSubjects = timetable.optJSONArray("Subjects");
        if (timetableSubjects != null) {
            for (int i = 0; i < timetableSubjects.length(); i++) {
                JSONObject item = timetableSubjects.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("Id", "").trim();
                String abbreviation = item.optString("Abbrev", "").trim();
                String name = item.optString("Name", "").trim();
                if (!id.isEmpty()) {
                    subjectAbbreviations.put(id, abbreviation);
                    subjectFullNames.put(id, name);
                }
                if (!abbreviation.isEmpty() && !name.isEmpty()) {
                    fullNameByAbbreviation.put(abbreviation, name);
                }
            }
        }

        JSONArray fallbackSubjects = subjectsData == null
                ? null : subjectsData.optJSONArray("Subjects");
        if (fallbackSubjects != null) {
            for (int i = 0; i < fallbackSubjects.length(); i++) {
                JSONObject item = fallbackSubjects.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("SubjectID", item.optString("Id", "")).trim();
                String abbreviation = item.optString("Abbrev", item.optString("SubjectAbbrev", "")).trim();
                String name = item.optString("Name", item.optString("SubjectName", "")).trim();
                if (!id.isEmpty()) {
                    if (!abbreviation.isEmpty()) subjectAbbreviations.putIfAbsent(id, abbreviation);
                    if (!name.isEmpty()) subjectFullNames.putIfAbsent(id, name);
                }
                if (!abbreviation.isEmpty() && !name.isEmpty()) {
                    fullNameByAbbreviation.putIfAbsent(abbreviation, name);
                }
            }
        }

        // Učitelé: zkratka do kartičky, celé jméno do detailu.
        java.util.Map<String, String> teacherNames = new java.util.HashMap<>();
        java.util.Map<String, String> teacherShortNames = new java.util.HashMap<>();
        JSONArray teachers = timetable.optJSONArray("Teachers");
        if (teachers != null) {
            for (int i = 0; i < teachers.length(); i++) {
                JSONObject item = teachers.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("Id", "").trim();
                String name = item.optString("Name", "").trim();
                String abbreviation = item.optString("Abbrev", "").trim();
                if (name.isEmpty()) name = abbreviation;
                if (abbreviation.isEmpty()) abbreviation = name;
                if (!id.isEmpty()) {
                    if (!name.isEmpty()) teacherNames.put(id, name);
                    if (!abbreviation.isEmpty()) teacherShortNames.put(id, abbreviation);
                }
            }
        }

        // Učebny.
        java.util.Map<String, String> roomNames = new java.util.HashMap<>();
        JSONArray rooms = timetable.optJSONArray("Rooms");
        if (rooms != null) {
            for (int i = 0; i < rooms.length(); i++) {
                JSONObject item = rooms.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("Id", "").trim();
                String abbreviation = item.optString("Abbrev", "").trim();
                String name = item.optString("Name", "").trim();
                String displayRoom = !abbreviation.isEmpty() ? abbreviation : name;
                if (!id.isEmpty() && !displayRoom.isEmpty()) roomNames.put(id, displayRoom);
            }
        }

        // Zkratky skupin (pokud je server vrací v rozvrhu).
        java.util.Map<String, String> groupNames = new java.util.HashMap<>();
        JSONArray groups = timetable.optJSONArray("Groups");
        if (groups != null) {
            for (int i = 0; i < groups.length(); i++) {
                JSONObject item = groups.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("Id", "").trim();
                String label = firstTimetableValue(item,
                        "Abbrev", "Name", "Description", "ShortName");
                if (!id.isEmpty() && !label.isEmpty()) groupNames.put(id, label);
            }
        }

        // Fiksovaný sloupec dnů a samostatně posuvná část hodin.
        LinearLayout gridWrapper = new LinearLayout(this);
        gridWrapper.setOrientation(LinearLayout.HORIZONTAL);
        gridWrapper.setGravity(Gravity.TOP);
        subjectList.addView(gridWrapper,
                new LinearLayout.LayoutParams(-1, -2));

        LinearLayout fixedDayColumn = new LinearLayout(this);
        fixedDayColumn.setOrientation(LinearLayout.VERTICAL);
        gridWrapper.addView(fixedDayColumn,
                new LinearLayout.LayoutParams(dp(DAY_WIDTH), -2));

        LinearLayout fixedHeader = createTimetableCell(DAY_WIDTH, true);
        fixedHeader.setGravity(Gravity.CENTER);
        TextView dayHeader = text("Den", 12, textColor, true);
        dayHeader.setGravity(Gravity.CENTER);
        dayHeader.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        fixedHeader.addView(dayHeader,
                new LinearLayout.LayoutParams(-1, -2));
        fixedDayColumn.addView(fixedHeader,
                new LinearLayout.LayoutParams(dp(DAY_WIDTH), dp(HEADER_HEIGHT)));

        android.widget.HorizontalScrollView horizontal =
                new android.widget.HorizontalScrollView(this);
        timetableHorizontalScrollView = horizontal;
        horizontal.setFillViewport(false);
        horizontal.setHorizontalScrollBarEnabled(true);
        horizontal.setClipToPadding(false);
        horizontal.setOnScrollChangeListener((View v, int scrollX, int scrollY,
                                               int oldScrollX, int oldScrollY) -> {
            timetableHorizontalScrollX = scrollX;
        });
        gridWrapper.addView(horizontal,
                new LinearLayout.LayoutParams(0, -2, 1f));

        FrameLayout gridFrame = new FrameLayout(this);
        horizontal.addView(gridFrame,
                new android.widget.HorizontalScrollView.LayoutParams(-2, -2));

        LinearLayout table = new LinearLayout(this);
        table.setOrientation(LinearLayout.VERTICAL);
        int totalWidth = dp(HOUR_WIDTH * hours.size());
        FrameLayout.LayoutParams tableParams =
                new FrameLayout.LayoutParams(totalWidth, -2, Gravity.TOP | Gravity.LEFT);
        gridFrame.addView(table, tableParams);

        // Hlavička s číslem hodiny a časy.
        LinearLayout hourHeader = new LinearLayout(this);
        hourHeader.setOrientation(LinearLayout.HORIZONTAL);
        table.addView(hourHeader,
                new LinearLayout.LayoutParams(totalWidth, dp(HEADER_HEIGHT)));
        for (int i = 0; i < hours.size(); i++) {
            JSONObject hour = hours.get(i);
            String number = hour.optString("Caption", String.valueOf(i + 1));
            addTimetableCell(hourHeader, HOUR_WIDTH, number,
                    hour.optString("BeginTime", "") + "–" + hour.optString("EndTime", ""), true);
        }

        String[] dayNames = {"", "Po", "Út", "St", "Čt", "Pá", "So", "Ne"};
        String[] fullDayNames = {"", "Pondělí", "Úterý", "Středa", "Čtvrtek", "Pátek", "Sobota", "Neděle"};
        String today = currentTimetableDate();
        boolean todayPresent = false;
        int todayRowIndex = -1;
        int attendanceAtomsMatched = 0;
        int attendanceBadgesShown = 0;

        for (int dayIndex = 0; dayIndex < days.size(); dayIndex++) {
            JSONObject day = days.get(dayIndex);
            int dayNumber = day.optInt("DayOfWeek", 0);
            String dayName = dayNumber >= 1 && dayNumber <= 7
                    ? dayNames[dayNumber] : "Den";
            String fullDayName = dayNumber >= 1 && dayNumber <= 7
                    ? fullDayNames[dayNumber] : "Den";
            String rawDate = day.optString("Date", "");
            // Mobilní API i některé školní instalace vracejí datum v odlišném
            // formátu (ISO timestamp nebo české d.M.yyyy). Sjednotíme ho,
            // jinak se docházka z webového rozvrhu nespáruje se dnem v tabulce.
            String dateIso = normalizeTimetableDate(rawDate, currentTimetableDate());
            String dateLabel = dateIso.length() >= 10
                    ? dateIso.substring(8, 10) + "." + dateIso.substring(5, 7) + "."
                    : "";
            boolean isToday = !timetableShowingPermanentFallback
                    && !"permanent".equals(timetableMode) && today.equals(dateIso);
            if (isToday) {
                todayPresent = true;
                todayRowIndex = dayIndex;
            }

            LinearLayout dayCell = createTimetableCell(DAY_WIDTH, false);
            dayCell.setGravity(Gravity.CENTER);
            TextView dayNameView = text(
                    dayName, 13, isToday ? TIMELINE_ORANGE : textColor, true);
            dayNameView.setGravity(Gravity.CENTER);
            dayNameView.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            dayCell.addView(dayNameView,
                    new LinearLayout.LayoutParams(-1, -2));
            if (!dateLabel.isEmpty()) {
                TextView dateView = text(dateLabel, 10,
                        isToday ? TIMELINE_ORANGE : secondaryColor, false);
                dateView.setGravity(Gravity.CENTER);
                dateView.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                dayCell.addView(dateView,
                        new LinearLayout.LayoutParams(-1, -2));
            }
            if (isToday) setTimetableTodayHighlight(dayCell, TIMELINE_ORANGE);
            dayCell.setClickable(true);
            dayCell.setFocusable(true);
            dayCell.setContentDescription("Detail dne: " + fullDayName
                    + (dateLabel.isEmpty() ? "" : ", " + dateLabel));
            dayCell.setOnClickListener(v -> showTimetableDayDetails(
                    dateIso, fullDayName, czechPublicHolidayName(dateIso)));
            fixedDayColumn.addView(dayCell,
                    new LinearLayout.LayoutParams(dp(DAY_WIDTH), dp(DAY_ROW_HEIGHT)));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.TOP);
            setTimetableDayRowOutline(row, isToday, TIMELINE_ORANGE);
            table.addView(row,
                    new LinearLayout.LayoutParams(totalWidth, dp(DAY_ROW_HEIGHT)));

            JSONArray atoms = day.optJSONArray("Atoms");
            boolean hasScheduledLesson = false;
            if (atoms != null) {
                for (int atomIndex = 0; atomIndex < atoms.length(); atomIndex++) {
                    JSONObject atom = atoms.optJSONObject(atomIndex);
                    if (atom == null) continue;
                    String atomHourId = atom.optString("HourId", "");
                    for (JSONObject hour : hours) {
                        if (atomHourId.equals(hour.optString("Id", ""))) {
                            hasScheduledLesson = true;
                            break;
                        }
                    }
                    if (hasScheduledLesson) break;
                }
            }

            if (!hasScheduledLesson) {
                String holidayName = czechPublicHolidayName(dateIso);
                LinearLayout dayNotice = new LinearLayout(this);
                dayNotice.setOrientation(LinearLayout.VERTICAL);
                dayNotice.setGravity(Gravity.CENTER);
                dayNotice.setPadding(dp(10), dp(6), dp(10), dp(6));

                int noticeColor = holidayName.isEmpty()
                        ? secondaryColor : Color.rgb(190, 112, 28);
                int noticeBackground = holidayName.isEmpty()
                        ? (dark ? Color.argb(30, 166, 177, 192) : Color.argb(24, 105, 115, 134))
                        : (dark ? Color.argb(38, 255, 170, 70) : Color.argb(32, 230, 145, 45));
                dayNotice.setBackground(round(noticeBackground, borderColor, 8));

                if (!holidayName.isEmpty()) {
                    // Samotný název svátku; bez nadbytečného nadpisu „SVÁTEK“.
                    TextView holidayTitle = text(holidayName, 14, noticeColor, true);
                    holidayTitle.setGravity(Gravity.CENTER);
                    holidayTitle.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                    holidayTitle.setMaxLines(4);
                    dayNotice.addView(holidayTitle,
                            new LinearLayout.LayoutParams(-1, -2));
                } else {
                    TextView noLessons = text("Bez naplánované výuky", 13,
                            secondaryColor, true);
                    noLessons.setGravity(Gravity.CENTER);
                    noLessons.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                    dayNotice.addView(noLessons,
                            new LinearLayout.LayoutParams(-1, -2));
                }

                row.addView(dayNotice,
                        new LinearLayout.LayoutParams(totalWidth, dp(DAY_ROW_HEIGHT)));
                continue;
            }

            for (JSONObject hour : hours) {
                String hourId = hour.optString("Id", "");
                LinearLayout cell = createTimetableCell(HOUR_WIDTH, false);
                cell.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(5), dp(4), dp(5), dp(3));

                // Každá hodina má vlastní šedé ohraničení; dnešek má jen jemný oranžový podklad.
                android.graphics.drawable.GradientDrawable hourCellBackground =
                        new android.graphics.drawable.GradientDrawable();
                hourCellBackground.setShape(
                        android.graphics.drawable.GradientDrawable.RECTANGLE);
                hourCellBackground.setColor(isToday
                        ? Color.argb(26, 255, 151, 45)
                        : backgroundColor);
                hourCellBackground.setStroke(dp(1), borderColor);
                cell.setBackground(hourCellBackground);

                row.addView(cell,
                        new LinearLayout.LayoutParams(dp(HOUR_WIDTH), -1));

                JSONObject matchingAtom = null;
                if (atoms != null) {
                    for (int i = 0; i < atoms.length(); i++) {
                        JSONObject atom = atoms.optJSONObject(i);
                        if (atom != null && hourId.equals(atom.optString("HourId", ""))) {
                            matchingAtom = atom;
                            break;
                        }
                    }
                }
                if (matchingAtom == null) continue;

                JSONObject atom = matchingAtom;
                String subjectId = atom.optString("SubjectId", "").trim();
                String abbreviation = subjectAbbreviations.getOrDefault(subjectId, "");
                String fullName = subjectFullNames.getOrDefault(subjectId, "");
                if (abbreviation.isEmpty()) abbreviation = atom.optString("SubjectAbbrev", "").trim();
                if (fullName.isEmpty()) fullName = atom.optString("SubjectName", "").trim();
                if (abbreviation.isEmpty()) abbreviation = fullName;
                if (fullName.isEmpty()) fullName = abbreviation;
                if (abbreviation.isEmpty()) abbreviation = "?";
                if (fullName.isEmpty()) fullName = "Neznámý předmět";

                String teacherId = atom.optString("TeacherId", "").trim();
                String teacher = teacherNames.getOrDefault(teacherId, "");
                String teacherShort = teacherShortNames.getOrDefault(teacherId, teacher);
                if (teacher.isEmpty()) teacher = atom.optString("TeacherName", "").trim();
                if (teacherShort.isEmpty()) teacherShort = atom.optString("TeacherAbbrev", "").trim();
                if (teacherShort.isEmpty()) teacherShort = teacher;

                String roomId = atom.optString("RoomId", "").trim();
                String room = roomNames.getOrDefault(roomId,
                        atom.optString("RoomAbbrev", atom.optString("RoomName", "")).trim());
                String theme = atom.optString("Theme", "").trim();
                JSONObject change = atom.optJSONObject("Change");
                String changeType = change == null ? "" : change.optString("ChangeType", "").trim();
                String changeText = "";
                if (change != null) {
                    changeText = change.optString("Description", "").trim();
                    if (changeText.isEmpty()) {
                        changeText = change.optString("TypeName", changeType.isEmpty()
                                ? "Změna rozvrhu" : changeType);
                    }
                }

                boolean canceled = "Canceled".equalsIgnoreCase(changeType)
                        || "Removed".equalsIgnoreCase(changeType);
                if (canceled) {
                    int canceledColor = Color.rgb(225, 75, 80);
                    setTimetableStatusColor(cell, canceledColor, isToday);
                    TextView canceledLabel = text("Zrušeno", 12, canceledColor, true);
                    canceledLabel.setGravity(Gravity.CENTER);
                    canceledLabel.setMaxLines(2);
                    cell.addView(canceledLabel,
                            new LinearLayout.LayoutParams(-1, -1));
                    final String canceledDescription = changeText.isEmpty()
                            ? "Hodina byla zrušena nebo odstraněna." : changeText;
                    cell.setOnClickListener(v -> showTimetableDetail(
                            "Zrušená hodina", "", "", "", "", canceledDescription));
                    continue;
                }

                // Added může obsahovat předmět, učitele a místnost v popisu změny.
                if (change != null && "Added".equalsIgnoreCase(changeType)) {
                    String added = changeText;
                    int colon = added.indexOf(':');
                    if (colon >= 0) added = added.substring(colon + 1).trim();
                    String[] parts = added.split(",");
                    if (parts.length >= 3) {
                        String newAbbreviation = parts[0].trim();
                        String newTeacher = parts[1].trim();
                        String newRoom = parts[2].trim();
                        if (!newAbbreviation.isEmpty()) {
                            abbreviation = newAbbreviation;
                            fullName = fullNameByAbbreviation.getOrDefault(newAbbreviation, newAbbreviation);
                        }
                        if (!newTeacher.isEmpty()) {
                            teacher = newTeacher;
                            teacherShort = newTeacher;
                        }
                        if (!newRoom.isEmpty()) room = newRoom;
                    }
                }

                // Změněné hodiny mají jen zvýrazněný okraj, ne celou obarvenou plochu.
                if (change != null && (!changeType.isEmpty() || !changeText.isEmpty())) {
                    int outline = ("Added".equalsIgnoreCase(changeType)
                            || "Substitution".equalsIgnoreCase(changeType))
                            ? Color.rgb(48, 188, 95) : Color.rgb(225, 75, 80);
                    setTimetableStatusColor(cell, outline, isToday);
                }

                cell.removeAllViews();
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(5), dp(4), dp(5), dp(3));
                // Zabarvení dne se řeší obrysem celé řádky, ne každou buňkou zvlášť.

                LinearLayout topInfo = new LinearLayout(this);
                topInfo.setOrientation(LinearLayout.HORIZONTAL);
                topInfo.setGravity(Gravity.CENTER_VERTICAL);
                cell.addView(topInfo, new LinearLayout.LayoutParams(-1, dp(18)));

                String classGroupLabel = timetableClassGroupLabel(timetable, atom, groupNames);
                TextView classView = text(classGroupLabel, 10, secondaryColor, false);
                classView.setMaxLines(1);
                classView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                topInfo.addView(classView, new LinearLayout.LayoutParams(0, -2, 1f));

                TextView roomViewTop = text(room, 10, secondaryColor, false);
                roomViewTop.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                roomViewTop.setMaxLines(1);
                roomViewTop.setEllipsize(android.text.TextUtils.TruncateAt.END);
                topInfo.addView(roomViewTop,
                        new LinearLayout.LayoutParams(-2, -2));

                LinearLayout centerInfo = new LinearLayout(this);
                centerInfo.setOrientation(LinearLayout.VERTICAL);
                centerInfo.setGravity(Gravity.CENTER);
                cell.addView(centerInfo,
                        new LinearLayout.LayoutParams(-1, 0, 1f));

                TextView abbreviationView = text(abbreviation, 18, textColor, true);
                abbreviationView.setGravity(Gravity.CENTER);
                abbreviationView.setMaxLines(1);
                abbreviationView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                centerInfo.addView(abbreviationView,
                        new LinearLayout.LayoutParams(-1, -2));

                TextView teacherView = text(teacherShort, 11, secondaryColor, false);
                teacherView.setGravity(Gravity.CENTER);
                teacherView.setMaxLines(1);
                teacherView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                centerInfo.addView(teacherView,
                        new LinearLayout.LayoutParams(-1, -2));

                LinearLayout bottomInfo = new LinearLayout(this);
                bottomInfo.setOrientation(LinearLayout.HORIZONTAL);
                bottomInfo.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                cell.addView(bottomInfo, new LinearLayout.LayoutParams(-1, dp(22)));

                boolean completed = isTimetableLessonCompleted(
                        dateIso, hour.optString("EndTime", ""));
                if (completed) {
                    View check = new View(this);
                    check.setBackground(new AttendanceBadgeDrawable(
                            Color.rgb(32, 187, 89), "check"));
                    check.setContentDescription("Proběhlá hodina");
                    bottomInfo.addView(check,
                            new LinearLayout.LayoutParams(dp(16), dp(16)));
                }

                // Fajfka za proběhlou hodinu zůstává; docházkový symbol je vedle ní.
                JSONObject webAttendanceAtom = findTimetableAttendanceAtom(
                        dateIso, hour, abbreviation, fullName, teacherShort, classGroupLabel);
                if (webAttendanceAtom != null) attendanceAtomsMatched++;
                AttendanceBadge attendanceBadge = resolveAttendanceBadge(webAttendanceAtom);
                if (isConfirmedExcusedAbsence(webAttendanceAtom)) {
                    setTimetableExcusedAbsenceBackground(cell);
                }
                if (attendanceBadge != null) {
                    attendanceBadgesShown++;
                    View badge = new View(this);
                    badge.setBackground(new AttendanceBadgeDrawable(
                            attendanceBadge.backgroundColor, attendanceBadge.symbol));
                    badge.setContentDescription(attendanceBadge.description);
                    LinearLayout.LayoutParams badgeParams =
                            new LinearLayout.LayoutParams(dp(16), dp(16));
                    if (completed) badgeParams.leftMargin = dp(3);
                    bottomInfo.addView(badge, badgeParams);
                }

                final String dialogSubject = fullName;
                final String dialogRoom = room.isEmpty() ? "Údaj není dostupný" : room;
                final String dialogTeacher = teacher.isEmpty() ? "Údaj není dostupný" : teacher;
                final String dialogTheme = theme.isEmpty() ? "Téma není uvedeno" : theme;
                final String dialogChange = changeText.isEmpty()
                        ? "Žádná změna není uvedena" : changeText;
                cell.setClickable(true);
                cell.setFocusable(true);
                cell.setOnClickListener(v -> showTimetableDetail(
                        dialogSubject, dialogRoom, dialogTeacher,
                        dialogTheme, dialogChange, ""));
            }
        }

        if (timetableAttendanceData != null) {
            android.util.Log.i("TimetableAttendance",
                    "Párování hodin: " + attendanceAtomsMatched
                            + " nalezených záznamů, " + attendanceBadgesShown
                            + " zobrazených ikon docházky.");
        }

        // Oranžová časová čára se pohybuje podle aktuálního času.
        final boolean drawCurrentTime = todayPresent
                && !timetableShowingPermanentFallback
                && !"permanent".equals(timetableMode);
        final int currentDayRowForIndicator = todayRowIndex;
        View indicator = new View(this) {
            private final android.graphics.Paint paint =
                    new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                if (!drawCurrentTime) return;

                java.util.Calendar now = java.util.Calendar.getInstance();
                int nowMinutes = now.get(java.util.Calendar.HOUR_OF_DAY) * 60
                        + now.get(java.util.Calendar.MINUTE);
                float x = timetableTimeLineX(hours, HOUR_WIDTH, nowMinutes);

                paint.setColor(TIMELINE_ORANGE);
                paint.setStrokeWidth(dp(3));
                canvas.drawLine(x, 0, x, getHeight(), paint);

                String time = new java.text.SimpleDateFormat(
                        "HH:mm", java.util.Locale.getDefault()).format(new java.util.Date());
                float bubbleCenter = Math.max(dp(24),
                        Math.min(getWidth() - dp(24), x));
                android.graphics.RectF bubble = new android.graphics.RectF(
                        bubbleCenter - dp(23), dp(2),
                        bubbleCenter + dp(23), dp(24));
                paint.setStyle(android.graphics.Paint.Style.FILL);
                canvas.drawRoundRect(bubble, dp(11), dp(11), paint);
                paint.setColor(Color.BLACK);
                paint.setTextSize(dp(11));
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                paint.setTextAlign(android.graphics.Paint.Align.CENTER);
                canvas.drawText(time, bubbleCenter, dp(17), paint);

                // Bod označuje průsečík aktuálního času a dneška.
                if (currentDayRowForIndicator >= 0) {
                    float todayY = dp(HEADER_HEIGHT + currentDayRowForIndicator * DAY_ROW_HEIGHT);
                    paint.setColor(TIMELINE_ORANGE);
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    canvas.drawCircle(x, todayY, dp(5), paint);
                }
                paint.setStyle(android.graphics.Paint.Style.STROKE);
            }
        };
        timetableTimeIndicator = indicator;
        indicator.setClickable(false);
        gridFrame.addView(indicator,
                new FrameLayout.LayoutParams(
                        totalWidth,
                        dp(HEADER_HEIGHT + DAY_ROW_HEIGHT * days.size()),
                        Gravity.TOP | Gravity.LEFT));
        indicator.bringToFront();

        // Kopie hodnoty mimo lambda; todayPresent se při sestavování řádků mění.
        final boolean hasToday = todayPresent;

        // Při prvním otevření rozvrhu můžeme jednorázově přiblížit aktuální čas.
        // Při každém dalším překreslení (zejména při automatickém refreshi) se
        // ale vždy zachová přesně stejná vodorovná pozice uživatele.
        horizontal.post(() -> {
            int viewportWidth = horizontal.getWidth();
            int maxScroll = Math.max(0, gridFrame.getWidth() - viewportWidth);
            int targetScroll = Math.max(0, Math.min(timetableHorizontalScrollX, maxScroll));

            if (viewportWidth > 0) {
                boolean shouldPositionToNow = timetableInitialPositionPending;
                timetableInitialPositionPending = false;

                if (shouldPositionToNow && hasToday && !timetableShowingPermanentFallback
                        && !"permanent".equals(timetableMode)) {
                    java.util.Calendar now = java.util.Calendar.getInstance();
                    int nowMinutes = now.get(java.util.Calendar.HOUR_OF_DAY) * 60
                            + now.get(java.util.Calendar.MINUTE);
                    int timeX = Math.round(timetableTimeLineX(hours, HOUR_WIDTH, nowMinutes));
                    int safeMargin = dp(30);
                    boolean timelineVisible = timeX >= targetScroll + safeMargin
                            && timeX <= targetScroll + viewportWidth - safeMargin;

                    if (!timelineVisible) {
                        targetScroll = Math.max(0, Math.min(maxScroll,
                                timeX - viewportWidth / 2));
                    }
                }
            }

            horizontal.scrollTo(targetScroll, 0);
            timetableHorizontalScrollX = targetScroll;
            indicator.invalidate();
        });

        timetableClockRunnable = new Runnable() {
            @Override
            public void run() {
                if (timetableTimeIndicator != null && "timetable".equals(activePage)) {
                    timetableTimeIndicator.invalidate();
                    timetableClockHandler.postDelayed(this, 30_000L);
                }
            }
        };
        timetableClockHandler.postDelayed(timetableClockRunnable, 1_000L);
    }

    private void stopTimetableClock() {
        if (timetableClockRunnable != null) {
            timetableClockHandler.removeCallbacks(timetableClockRunnable);
            timetableClockRunnable = null;
        }
        timetableTimeIndicator = null;
    }

    private float timetableTimeLineX(ArrayList<JSONObject> hours, int hourWidthDp,
                                     int nowMinutes) {
        float width = dp(hourWidthDp);
        if (hours.isEmpty()) return 0;
        int firstBegin = timeToMinutes(hours.get(0).optString("BeginTime", ""));
        if (nowMinutes <= firstBegin) return 0;

        for (int i = 0; i < hours.size(); i++) {
            JSONObject hour = hours.get(i);
            int begin = timeToMinutes(hour.optString("BeginTime", ""));
            int end = timeToMinutes(hour.optString("EndTime", ""));
            if (begin == Integer.MAX_VALUE || end == Integer.MAX_VALUE) continue;
            if (nowMinutes >= begin && nowMinutes <= end) {
                float fraction = (float) (nowMinutes - begin) / Math.max(1, end - begin);
                return i * width + fraction * width;
            }
            if (i + 1 < hours.size()) {
                int nextBegin = timeToMinutes(hours.get(i + 1).optString("BeginTime", ""));
                if (nowMinutes > end && nowMinutes < nextBegin) {
                    return (i + 1) * width;
                }
            }
        }
        return Math.min(hours.size() * width, Math.max(0, nowMinutes >= timeToMinutes(
                hours.get(hours.size() - 1).optString("EndTime", ""))
                ? hours.size() * width : 0));
    }

    private boolean isTimetableLessonCompleted(String isoDate, String endTime) {
        if ("permanent".equals(timetableMode) || isoDate == null || isoDate.length() < 10) {
            return false;
        }
        String today = currentTimetableDate();
        String date = isoDate.substring(0, 10);
        if (date.compareTo(today) < 0) return true;
        if (date.compareTo(today) > 0) return false;
        int end = timeToMinutes(endTime);
        if (end == Integer.MAX_VALUE) return false;
        java.util.Calendar now = java.util.Calendar.getInstance();
        int current = now.get(java.util.Calendar.HOUR_OF_DAY) * 60
                + now.get(java.util.Calendar.MINUTE);
        return current >= end;
    }

    private void setTimetableTodayHighlight(LinearLayout cell, int orange) {
        cell.setTag(Boolean.TRUE);
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        background.setColor(Color.argb(26, 255, 151, 45));
        background.setStroke(dp(2), orange);
        cell.setBackground(background);
    }

    private void setTimetableDayRowOutline(LinearLayout row, boolean today, int orange) {
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        background.setColor(today
                ? Color.argb(18, 255, 151, 45)
                : Color.TRANSPARENT);
        background.setStroke(dp(today ? 2 : 1), today ? orange : borderColor);
        row.setBackground(background);
    }

    private String firstTimetableValue(JSONObject object, String... keys) {
        if (object == null) return "";
        for (String key : keys) {
            String value = object.optString(key, "").trim();
            if (value.isEmpty() || "null".equalsIgnoreCase(value)
                    || value.startsWith("{") || value.startsWith("[")) {
                JSONObject nested = object.optJSONObject(key);
                if (nested != null) {
                    value = firstTimetableValue(nested,
                            "Abbrev", "Name", "Description", "ShortName");
                }
            }
            if (!value.isEmpty() && !"null".equalsIgnoreCase(value)
                    && !value.startsWith("{") && !value.startsWith("[")) {
                return value;
            }
        }
        return "";
    }

    private String timetableClassGroupLabel(JSONObject timetable, JSONObject atom,
                                             java.util.Map<String, String> groupNames) {
        String className = firstTimetableValue(atom,
                "ClassAbbrev", "ClassName", "ClassDescription", "Class");
        if (className.isEmpty()) {
            className = firstTimetableValue(timetable,
                    "ClassAbbrev", "ClassName", "ClassDescription");
        }
        String group = firstTimetableValue(atom,
                "GroupAbbrev", "GroupName", "GroupDescription", "Group");
        if (group.isEmpty()) {
            JSONArray ids = atom.optJSONArray("GroupIds");
            if (ids != null) {
                ArrayList<String> labels = new ArrayList<>();
                for (int i = 0; i < ids.length(); i++) {
                    String id = String.valueOf(ids.opt(i)).trim();
                    String label = groupNames.getOrDefault(id, "");
                    if (label.isEmpty() && !id.isEmpty()) label = id;
                    if (!label.isEmpty() && !labels.contains(label)) labels.add(label);
                }
                group = android.text.TextUtils.join(", ", labels);
            }
        }
        if (!className.isEmpty() && !group.isEmpty()) {
            if (className.equals(group)) return className;
            return className + " " + group;
        }
        if (!className.isEmpty()) return className;
        return group;
    }

    private void showTimetableDetail(String subject, String room, String teacher,
                                    String theme, String change, String extraMessage) {
        StyledDialog d = makeStyledDialog(subject == null || subject.isEmpty()
                ? "Detail hodiny" : subject);
        if (extraMessage != null && !extraMessage.isEmpty()) {
            d.body.addView(text(extraMessage, 14, secondaryColor, false));
        }
        if (room != null && !room.isEmpty()) {
            d.body.addView(text("Místnost", 12, secondaryColor, false));
            d.body.addView(text(room, 16, textColor, true));
        }
        if (teacher != null && !teacher.isEmpty()) {
            d.body.addView(text("Učitel", 12, secondaryColor, false));
            d.body.addView(text(teacher, 16, textColor, true));
        }
        if (theme != null && !theme.isEmpty()) {
            d.body.addView(text("Téma hodiny", 12, secondaryColor, false));
            d.body.addView(text(theme, 16, textColor, true));
        }
        if (change != null && !change.isEmpty()) {
            d.body.addView(text("Změna rozvrhu", 12, secondaryColor, false));
            d.body.addView(text(change, 14, textColor, false));
        }
        dialogAction(d, "Zavřít", false, d.dialog::dismiss);
        d.dialog.show();
    }

    private void setTimetableFullWidth(boolean enabled) {
        timetableFullWidth = enabled;
        if (!enabled) stopTimetableClock();

        if (mainTitle != null) {
            mainTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    enabled ? 25 : 30);
            ViewGroup.LayoutParams raw = mainTitle.getLayoutParams();
            if (raw instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) raw;
                params.topMargin = enabled ? 0 : dp(8);
                params.bottomMargin = enabled ? dp(5) : dp(20);
                mainTitle.setLayoutParams(params);
            }
        }
        if (content != null && content.getChildCount() > 0) {
            View first = content.getChildAt(0);
            ViewGroup.LayoutParams raw = first.getLayoutParams();
            if (raw instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) raw;
                params.topMargin = enabled ? 0 : dp(8);
                first.setLayoutParams(params);
            }
        }

        applyContentInsets();
        updateTimetableContentMargins();
        updateNavigationHeader();
    }

    private void applyContentInsets() {
        if (content == null) return;

        int sideBase = timetableFullWidth ? 0 : dp(18);

        // Bezpečná oblast musí být na samotném ScrollView. Některé kombinace
        // Androidu 15/16 a tří-tlačítkové navigace ale mohou doručit spodní inset
        // jako 0 (např. když jej spotřebuje nadřazený decor view). Proto vždy
        // rezervujeme alespoň 56 dp; skutečný inset má přednost, pokud je větší.
        // Přidaný prostor je součástí scrollovatelné oblasti a poslední karta se
        // tak dá celá posunout nad systémovou navigační lištu.
        if (scroll != null) {
            int safeBottom = Math.max(systemInsetBottom, dp(56));
            int imeOverlap = getImeOverlapWithScroll();
            if (imeOverlap > 0) {
                // Přidáváme jen část klávesnice, která skutečně překrývá
                // ScrollView. Pokud už adjustResize okno zmenšil, overlap je 0
                // a výška klávesnice se nezapočítá podruhé.
                safeBottom = Math.max(safeBottom, imeOverlap + dp(18));
            }
            scroll.setPadding(
                    systemInsetLeft,
                    systemInsetTop,
                    systemInsetRight,
                    safeBottom
            );
            scroll.setClipToPadding(true);
        }

        // Vnitřní odsazení zůstává pouze designové; systémové insets se zde
        // už znovu nepřičítají, aby nevznikla dvojitá mezera.
        content.setPadding(
                sideBase,
                dp(8),
                sideBase,
                dp(18)
        );
    }

    private void updateTimetableContentMargins() {
        if (content == null) return;

        // Horní řádek a hlavní nadpis si ponechají běžné odsazení.
        int headerMargin = timetableFullWidth ? dp(18) : 0;

        if (content.getChildCount() > 0) {
            setHorizontalViewMargins(content.getChildAt(0), headerMargin);
        }
        if (content.getChildCount() > 1) {
            setHorizontalViewMargins(content.getChildAt(1), headerMargin);
        }

        // Seznam – a tím i rozvrhová tabulka – bude bez bočních okrajů.
        if (subjectList != null) {
            ViewGroup.LayoutParams raw = subjectList.getLayoutParams();
            if (raw instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams params =
                        (LinearLayout.LayoutParams) raw;
                params.width = ViewGroup.LayoutParams.MATCH_PARENT;
                params.leftMargin = 0;
                params.rightMargin = 0;
                subjectList.setLayoutParams(params);
            }
        }
    }

    private void setHorizontalViewMargins(View view, int margin) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams params =
                    (LinearLayout.LayoutParams) raw;
            params.leftMargin = margin;
            params.rightMargin = margin;
            view.setLayoutParams(params);
        }
    }

    /** Zeleně podbarví pouze hodinu, kterou Bakaláři označili jako omluvenou. */
    private boolean isConfirmedExcusedAbsence(JSONObject webAtom) {
        if (webAtom == null) return false;
        String code = webAtom.optString("StudentAbsence", "").trim();
        String label = webAtom.optString("StudentAbsenceText", "").trim()
                .toLowerCase(Locale.ROOT);
        if (code.equalsIgnoreCase("AbsentOk") || code.equalsIgnoreCase("Excused")) {
            return true;
        }
        return label.contains("omluven") && !label.contains("neomluven");
    }

    private void setTimetableExcusedAbsenceBackground(LinearLayout cell) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.RECTANGLE);
        background.setColor(Color.argb(46, 32, 187, 89));
        background.setStroke(dp(2), Color.rgb(32, 187, 89));
        cell.setBackground(background);
    }

    private void setTimetableStatusColor(
            LinearLayout cell,
            int outlineColor,
            boolean todayRow) {

        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        int softTint = Color.argb(24,
                Color.red(outlineColor),
                Color.green(outlineColor),
                Color.blue(outlineColor));
        background.setColor(softTint);
        background.setStroke(dp(2), outlineColor);
        cell.setBackground(background);
        if (todayRow) cell.setTag(Boolean.TRUE);
    }
    private void renderAbsenceByDays() {
        if (absenceData == null) {
            addSemesterMessage("Absence není načtená.");
            return;
        }

        JSONArray list = absenceData.optJSONArray("Absences");

        if (list == null || list.length() == 0) {
            addSemesterMessage("Nejsou dostupné žádné záznamy absence.");
            return;
        }

        java.util.ArrayList<JSONObject> days =
                new java.util.ArrayList<>();

        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null) days.add(item);
        }

        // Nejnovější den bude nahoře.
        days.sort((a, b) ->
                b.optString("Date", "")
                        .compareTo(a.optString("Date", ""))
        );

        for (JSONObject day : days) {
            LinearLayout card = createSemesterCard();

            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(10);

            subjectList.addView(card, params);

            String date = formatSemesterDate(
                    day.optString("Date", ""));

            card.addView(text(
                    date, 16, textColor, true));

            card.addView(text(
                    absenceSummaryText(day),
                    13, secondaryColor, false));
        }
    }
    private void renderAbsenceByMonths() {
        if (absenceData == null) {
            addSemesterMessage("Absence není načtená.");
            return;
        }

        JSONArray list = absenceData.optJSONArray("Absences");
        if (list == null || list.length() == 0) {
            addSemesterMessage("Nejsou dostupné žádné záznamy absence.");
            return;
        }

        final String[] fields = {
                "Unsolved", "Ok", "Missed", "Late",
                "Soon", "School", "DistanceTeaching"
        };
        java.util.TreeMap<String, java.util.ArrayList<JSONObject>> months =
                new java.util.TreeMap<>((first, second) -> second.compareTo(first));
        java.util.HashMap<String, int[]> monthTotals = new java.util.HashMap<>();

        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;

            String date = item.optString("Date", "").trim();
            if (date.length() < 7 || date.charAt(4) != '-') continue;

            String month = date.substring(0, 7);
            months.computeIfAbsent(month, key -> new java.util.ArrayList<>()).add(item);
            int[] totals = monthTotals.computeIfAbsent(month, key -> new int[fields.length]);
            for (int j = 0; j < fields.length; j++) {
                totals[j] += item.optInt(fields[j], 0);
            }
        }

        if (months.isEmpty()) {
            addSemesterMessage("Záznamy neobsahují platná data.");
            return;
        }

        for (java.util.Map.Entry<String, java.util.ArrayList<JSONObject>> entry
                : months.entrySet()) {
            String monthKey = entry.getKey();
            java.util.ArrayList<JSONObject> days = entry.getValue();
            days.sort((first, second) ->
                    second.optString("Date", "").compareTo(first.optString("Date", "")));

            boolean expanded = monthKey.equals(expandedAbsenceMonth);
            LinearLayout monthCard = createSemesterCard();
            monthCard.setPadding(dp(15), dp(14), dp(15), dp(14));
            LinearLayout.LayoutParams monthParams =
                    new LinearLayout.LayoutParams(-1, -2);
            monthParams.bottomMargin = dp(11);
            subjectList.addView(monthCard, monthParams);

            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            monthCard.addView(header);

            LinearLayout titleColumn = new LinearLayout(this);
            titleColumn.setOrientation(LinearLayout.VERTICAL);
            header.addView(titleColumn, new LinearLayout.LayoutParams(0, -2, 1f));
            titleColumn.addView(text(
                    formatAbsenceMonth(monthKey), 16, textColor, true));
            TextView summary = text(
                    absenceSummaryText(monthTotals.get(monthKey)),
                    12, secondaryColor, false);
            LinearLayout.LayoutParams summaryParams =
                    new LinearLayout.LayoutParams(-1, -2);
            summaryParams.topMargin = dp(4);
            titleColumn.addView(summary, summaryParams);

            TextView count = text(
                    days.size() + (days.size() == 1 ? " den" : " dní"),
                    12, accentColor, true);
            count.setPadding(dp(8), dp(5), dp(8), dp(5));
            count.setBackground(round(fieldColor, borderColor, 10));
            header.addView(count);

            TextView arrow = text(expanded ? "⌃" : "⌄", 22, secondaryColor, false);
            arrow.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams arrowParams =
                    new LinearLayout.LayoutParams(dp(28), dp(34));
            header.addView(arrow, arrowParams);

            LinearLayout dayList = new LinearLayout(this);
            dayList.setOrientation(LinearLayout.VERTICAL);
            dayList.setVisibility(expanded ? View.VISIBLE : View.GONE);
            LinearLayout.LayoutParams dayListParams =
                    new LinearLayout.LayoutParams(-1, -2);
            dayListParams.topMargin = dp(10);
            monthCard.addView(dayList, dayListParams);

            if (expanded) {
                for (JSONObject day : days) {
                    LinearLayout dayRow = new LinearLayout(this);
                    dayRow.setOrientation(LinearLayout.VERTICAL);
                    dayRow.setPadding(dp(12), dp(10), dp(12), dp(10));
                    dayRow.setBackground(round(fieldColor, borderColor, 12));
                    LinearLayout.LayoutParams dayParams =
                            new LinearLayout.LayoutParams(-1, -2);
                    dayParams.bottomMargin = dp(7);
                    dayList.addView(dayRow, dayParams);

                    dayRow.addView(text(
                            formatSemesterDate(day.optString("Date", "")),
                            14, textColor, true));
                    TextView daySummary = text(
                            absenceSummaryText(day), 12, secondaryColor, false);
                    LinearLayout.LayoutParams daySummaryParams =
                            new LinearLayout.LayoutParams(-1, -2);
                    daySummaryParams.topMargin = dp(3);
                    dayRow.addView(daySummary, daySummaryParams);
                }
            }

            View.OnClickListener toggle = v -> {
                expandedAbsenceMonth = expanded ? null : monthKey;
                renderAbsencePage();
            };
            // Rozbalení řídí pouze hlavička měsíce; klepnutí do seznamu dnů
            // nesmí měsíc nechtěně zase zavřít.
            header.setOnClickListener(toggle);
            header.setClickable(true);
            header.setFocusable(true);
        }
    }

    private String absenceSummaryText(JSONObject item) {
        int[] values = {
                item.optInt("Unsolved", 0),
                item.optInt("Ok", 0),
                item.optInt("Missed", 0),
                item.optInt("Late", 0),
                item.optInt("Soon", 0),
                item.optInt("School", 0),
                item.optInt("DistanceTeaching", 0)
        };

        return absenceSummaryText(values);
    }

    private String absenceSummaryText(int[] values) {
        String[] labels = {
                "Nevyřešené",
                "Omluvená absence",
                "Zameškané",
                "Pozdní příchody",
                "Brzké odchody",
                "Školní akce",
                "Distanční výuka"
        };

        StringBuilder result = new StringBuilder();

        for (int i = 0; i < values.length; i++) {
            if (values[i] == 0) continue;

            if (result.length() > 0) {
                result.append(" · ");
            }

            result.append(labels[i])
                    .append(": ")
                    .append(values[i]);
        }

        return result.length() == 0
                ? "Žádné hodnoty absence"
                : result.toString();
    }

    private String formatAbsenceMonth(String yearMonth) {
        try {
            java.text.SimpleDateFormat input =
                    new java.text.SimpleDateFormat(
                            "yyyy-MM-dd",
                            java.util.Locale.ROOT);

            input.setLenient(false);

            java.util.Date date = input.parse(yearMonth + "-01");

            java.text.SimpleDateFormat output =
                    new java.text.SimpleDateFormat(
                            "LLLL yyyy",
                            new java.util.Locale("cs", "CZ"));

            return output.format(date);

        } catch (Exception e) {
            return yearMonth;
        }
    }
    private void openSemesterPage() {
        activePage = "semester";
        setTimetableFullWidth(false);
        executor.execute(() -> {
            try {
                // Obnovíme přístupový token stejně jako v refreshMarks().
                String access = obtainAccessToken();

                // Konečné známky a historie vysvědčení.
                JSONObject finalMarks = requestJson(
                        "GET",
                        baseUrl() + "/api/3/marks/final",
                        access,
                        null);

                // Pochvaly a kázeňská opatření.
                JSONObject measures = requestJson(
                        "GET",
                        baseUrl() + "/api/3/marks/measures",
                        access,
                        null);

                runOnUiThread(() -> {
                    semesterFinalMarks = finalMarks;
                    semesterMeasures = measures;
                    if ("semester".equals(activePage)) {
                        showSemesterPage(finalMarks, measures);
                        restoreSavedScrollPosition();
                    }
                });

            } catch (Exception e) {
                android.util.Log.e(
                        "SemesterPage",
                        "Nepodařilo se načíst pololetí",
                        e);

                runOnUiThread(() -> {
                    if (!"semester".equals(activePage)) return;
                    subjectList.removeAllViews();
                    addSemesterMessage(
                            "Pololetí se nepodařilo načíst: "
                                    + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()));
                    restoreSavedScrollPosition();
                });
            }
        });
    }
    private void showSemesterPage(
            JSONObject finalMarks,
            JSONObject measures) {
        setTimetableFullWidth(false);

        activePage = "semester";
        semesterFinalMarks = finalMarks;
        semesterMeasures = measures;

        if (mainTitle != null) {
            mainTitle.setText("Pololetí");
        }

        renderSemesterPage();
    }

    private void renderSemesterPage() {
        activePage = "semester";
        subjectList.setTranslationX(0f);
        subjectList.setAlpha(1f);
        subjectList.removeAllViews();

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams tabsParams =
                new LinearLayout.LayoutParams(-1, -2);

        tabsParams.bottomMargin = dp(16);
        subjectList.addView(tabs, tabsParams);

        addSemesterTab(tabs, "Známky", 0);
        addSemesterTab(tabs, "Přehled", 1);
        addSemesterTab(tabs, "Výchovná opatření", 2);

        if (semesterTab == 0) {
            renderFinalGrades();
        } else if (semesterTab == 1) {
            renderSemesterOverview();
        } else {
            renderPedagogicalMeasures();
        }
    }
    private void renderFinalGrades() {
        if (semesterFinalMarks == null) {
            addSemesterMessage("Konečné známky nejsou načtené.");
            return;
        }

        JSONArray terms =
                semesterFinalMarks.optJSONArray("CertificateTerms");

        if (terms == null || terms.length() == 0) {
            addSemesterMessage(
                    "Školní server nevrátil žádné vysvědčení.");
            return;
        }

        java.util.LinkedHashMap<String,
                java.util.ArrayList<JSONObject>> groups =
                new java.util.LinkedHashMap<>();

        for (int i = 0; i < terms.length(); i++) {
            JSONObject term = terms.optJSONObject(i);
            if (term == null) continue;

            String key = term.optString("YearInSchool", "?")
                    + "|" + term.optString("SchoolYear", "");

            if (!groups.containsKey(key)) {
                groups.put(key, new java.util.ArrayList<>());
            }

            groups.get(key).add(term);
        }

        java.util.ArrayList<
                java.util.Map.Entry<String,
                        java.util.ArrayList<JSONObject>>> ordered =
                new java.util.ArrayList<>(groups.entrySet());

        ordered.sort((a, b) -> Integer.compare(
                b.getValue().get(0).optInt("YearInSchool", 0),
                a.getValue().get(0).optInt("YearInSchool", 0)
        ));

        for (java.util.Map.Entry<String,
                java.util.ArrayList<JSONObject>> entry : ordered) {

            String yearKey = entry.getKey();

            // Správná proměnná pro záložku Známky.
            boolean expanded = yearKey.equals(expandedFinalYearKey);

            java.util.ArrayList<JSONObject> group = entry.getValue();

            JSONObject first = findSemesterTerm(group, "1");
            JSONObject second = findSemesterTerm(group, "2");

            JSONObject info = first != null ? first : second;
            if (info == null) continue;

            String gradeName = info.optString("GradeName", "Ročník");
            String schoolYear = info.optString("SchoolYear", "");

            LinearLayout card = createSemesterCard();

            // Hlavička ročníku zůstane viditelná.
            LinearLayout heading = new LinearLayout(this);
            heading.setOrientation(LinearLayout.HORIZONTAL);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.setPadding(dp(4), dp(4), dp(4), dp(4));
            heading.setClickable(true);
            heading.setFocusable(true);

            card.addView(heading);

            TextView gradeTitle = text(
                    (expanded ? "⌃  " : "⌄  ") + gradeName,
                    17, accentColor, true);

            heading.addView(gradeTitle,
                    new LinearLayout.LayoutParams(0, -2, 1f));

            heading.addView(text(
                    schoolYear, 13, secondaryColor, false));

            // Klepnutím se ročník rozbalí nebo sbalí.
            heading.setOnClickListener(v -> {
                expandedFinalYearKey =
                        expanded ? null : yearKey;

                renderSemesterPage();
            });

            // Všechny podrobnosti patří do tohoto kontejneru.
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(0, dp(8), 0, dp(4));

            body.setVisibility(
                    expanded ? View.VISIBLE : View.GONE);

            card.addView(body);

            // Oddělení hlavičky od obsahu.
            addSemesterDivider(body);

            LinearLayout tableHeader = new LinearLayout(this);
            tableHeader.setOrientation(LinearLayout.HORIZONTAL);
            tableHeader.setGravity(Gravity.CENTER_VERTICAL);

            body.addView(tableHeader);

            addSemesterCell(
                    tableHeader, "Předmět", 2f, secondaryColor, true);
            addSemesterCell(
                    tableHeader, "1.", 0.65f, accentColor, true);
            addSemesterCell(
                    tableHeader, "2.", 0.65f, accentColor, true);

            java.util.LinkedHashMap<String, String> subjectNames =
                    new java.util.LinkedHashMap<>();

            collectSemesterSubjects(subjectNames, first);
            collectSemesterSubjects(subjectNames, second);

            java.util.Map<String, String> firstGrades =
                    semesterGradesBySubject(first);

            java.util.Map<String, String> secondGrades =
                    semesterGradesBySubject(second);

            for (java.util.Map.Entry<String, String> subject
                    : subjectNames.entrySet()) {

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                LinearLayout.LayoutParams rowParams =
                        new LinearLayout.LayoutParams(-1, -2);

                rowParams.topMargin = dp(10);
                body.addView(row, rowParams);

                addSemesterCell(
                        row, subject.getValue(), 2f, textColor, false);

                addSemesterCell(
                        row,
                        firstGrades.getOrDefault(subject.getKey(), "—"),
                        0.65f, textColor, true);

                addSemesterCell(
                        row,
                        secondGrades.getOrDefault(subject.getKey(), "—"),
                        0.65f, textColor, true);
            }

            LinearLayout.LayoutParams cardParams =
                    new LinearLayout.LayoutParams(-1, -2);

            cardParams.bottomMargin = dp(12);
            subjectList.addView(card, cardParams);
        }
    }
    private void addOverviewComparisonRow(
            LinearLayout body,
            String label,
            String subtitle,
            String firstValue,
            String secondValue) {

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams rowParams =
                new LinearLayout.LayoutParams(-1, -2);

        rowParams.topMargin = dp(12);
        body.addView(row, rowParams);

        // Levá část s názvem položky.
        LinearLayout labelColumn = new LinearLayout(this);
        labelColumn.setOrientation(LinearLayout.VERTICAL);

        row.addView(labelColumn,
                new LinearLayout.LayoutParams(0, -2, 1.5f));

        labelColumn.addView(text(
                label, 14, textColor, false));

        if (!subtitle.isEmpty()) {
            labelColumn.addView(text(
                    subtitle, 11, secondaryColor, false));
        }

        // Hodnota prvního pololetí.
        TextView first = text(
                firstValue, 13, textColor, true);

        first.setGravity(Gravity.CENTER);

        row.addView(first,
                new LinearLayout.LayoutParams(0, -2, 0.7f));

        // Hodnota druhého pololetí.
        TextView second = text(
                secondValue, 13, textColor, true);

        second.setGravity(Gravity.CENTER);

        row.addView(second,
                new LinearLayout.LayoutParams(0, -2, 0.7f));
    }

    private String formatOverviewAverage(JSONObject term) {
        if (term == null || term.isNull("MarksAverage")
                || !term.has("MarksAverage")) {
            return "—";
        }

        return String.format(
                java.util.Locale.getDefault(),
                "%.2f",
                term.optDouble("MarksAverage", 0)
        );
    }

    private String formatAbsence(JSONObject term) {
        if (term == null) {
            return "—";
        }

        return term.optInt("AbsentHours", 0)
                + " | "
                + term.optInt("NotExcusedHours", 0);
    }

    private String formatOverviewCertificate(JSONObject term) {
        if (term == null) {
            return "—";
        }

        return formatSemesterDate(
                term.optString("CertificateDate", "")
        );
    }

    private String overviewValue(JSONObject term, String key) {
        if (term == null) {
            return "—";
        }

        String value = term.optString(key, "").trim();

        return value.isEmpty() || value.equals("null")
                ? "—"
                : value;
    }
    private JSONObject findSemesterTerm(
            java.util.ArrayList<JSONObject> terms,
            String semester) {

        for (JSONObject term : terms) {
            if (semester.equals(term.optString("Semester", ""))) {
                return term;
            }
        }

        return null;
    }

    private void collectSemesterSubjects(
            java.util.LinkedHashMap<String, String> result,
            JSONObject term) {

        if (term == null) return;

        JSONArray subjectsArray = term.optJSONArray("Subjects");
        if (subjectsArray == null) return;

        for (int i = 0; i < subjectsArray.length(); i++) {
            JSONObject subject = subjectsArray.optJSONObject(i);
            if (subject == null) continue;

            String id = subject.optString("Id", "");
            String name = subject.optString("Name", "Předmět");

            if (!id.isEmpty()) {
                result.putIfAbsent(id, name);
            }
        }
    }
    private void renderSemesterOverview() {
        if (semesterFinalMarks == null) {
            addSemesterMessage("Přehled není načtený.");
            return;
        }

        JSONArray terms =
                semesterFinalMarks.optJSONArray("CertificateTerms");

        if (terms == null || terms.length() == 0) {
            addSemesterMessage("Historie vysvědčení je prázdná.");
            return;
        }

        // Seskupíme obě pololetí do jednoho ročníku.
        java.util.LinkedHashMap<String,
                java.util.ArrayList<JSONObject>> years =
                new java.util.LinkedHashMap<>();

        for (int i = 0; i < terms.length(); i++) {
            JSONObject term = terms.optJSONObject(i);
            if (term == null) continue;

            String key = term.optString("YearInSchool", "?")
                    + "|" + term.optString("SchoolYear", "");

            if (!years.containsKey(key)) {
                years.put(key, new java.util.ArrayList<>());
            }

            years.get(key).add(term);
        }

        // Nejnovější ročník bude nahoře.
        java.util.ArrayList<
                java.util.Map.Entry<String,
                        java.util.ArrayList<JSONObject>>> ordered =
                new java.util.ArrayList<>(years.entrySet());

        ordered.sort((a, b) -> Integer.compare(
                b.getValue().get(0).optInt("YearInSchool", 0),
                a.getValue().get(0).optInt("YearInSchool", 0)
        ));

        for (java.util.Map.Entry<String,
                java.util.ArrayList<JSONObject>> entry : ordered) {

            java.util.ArrayList<JSONObject> yearTerms =
                    entry.getValue();

            JSONObject first = findSemesterTerm(yearTerms, "1");
            JSONObject second = findSemesterTerm(yearTerms, "2");

            JSONObject info = first != null ? first : second;
            if (info == null) continue;

            String gradeName =
                    info.optString("GradeName", "Ročník");
            String yearKey = entry.getKey();
            boolean expanded = yearKey.equals(expandedOverviewYearKey);

            // Celá karta jednoho ročníku.
            LinearLayout card = createSemesterCard();

            // Hlavička: ročník | 1. | 2.
            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(10), dp(14), dp(10), dp(14));

            card.addView(header);

            header.setClickable(true);
            header.setFocusable(true);

            header.setOnClickListener(v -> {
                expandedOverviewYearKey =
                        expanded ? null : yearKey;

                renderSemesterPage();
            });

            TextView gradeTitle = text(
                    (expanded ? "⌃  " : "⌄  ") + gradeName,
                    17, accentColor, true);

            header.addView(gradeTitle,
                    new LinearLayout.LayoutParams(0, -2, 1.5f));

            TextView firstTitle = text(
                    "1.", 15, accentColor, true);

            firstTitle.setGravity(Gravity.CENTER);

            header.addView(firstTitle,
                    new LinearLayout.LayoutParams(0, -2, 0.7f));

            TextView secondTitle = text(
                    "2.", 15, accentColor, true);

            secondTitle.setGravity(Gravity.CENTER);

            header.addView(secondTitle,
                    new LinearLayout.LayoutParams(0, -2, 0.7f));

            // Obsah karty.
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(12), dp(14), dp(12), dp(14));

            body.setVisibility(
                    expanded ? View.VISIBLE : View.GONE);

            card.addView(body);

            // Průměr.
            addOverviewComparisonRow(
                    body,
                    "Průměr",
                    "",
                    formatOverviewAverage(first),
                    formatOverviewAverage(second)
            );

            // Absence: celkem | neomluveno.
            addOverviewComparisonRow(
                    body,
                    "Absence",
                    "Celkem | Neomluveno",
                    formatAbsence(first),
                    formatAbsence(second)
            );

            // Výsledné hodnocení.
            addOverviewComparisonRow(
                    body,
                    "Hodnocení",
                    "",
                    overviewValue(first, "AchievementText"),
                    overviewValue(second, "AchievementText")
            );

            // Datum vysvědčení.
            addOverviewComparisonRow(
                    body,
                    "Vysvědčení",
                    "",
                    formatOverviewCertificate(first),
                    formatOverviewCertificate(second)
            );

            addSemesterCardToList(card);
        }
    }

    private java.util.ArrayList<JSONObject>
    getSortedCertificateTerms() {

        java.util.ArrayList<JSONObject> result =
                new java.util.ArrayList<>();

        if (semesterFinalMarks == null) return result;

        JSONArray terms =
                semesterFinalMarks.optJSONArray("CertificateTerms");

        if (terms == null) return result;

        for (int i = 0; i < terms.length(); i++) {
            JSONObject term = terms.optJSONObject(i);
            if (term != null) result.add(term);
        }

        result.sort((a, b) -> {
            int yearCompare = Integer.compare(
                    b.optInt("YearInSchool", 0),
                    a.optInt("YearInSchool", 0));

            if (yearCompare != 0) return yearCompare;

            return b.optString("Semester", "")
                    .compareTo(a.optString("Semester", ""));
        });

        return result;
    }
    private void renderPedagogicalMeasures() {
        if (semesterMeasures == null) {
            addSemesterMessage("Výchovná opatření nejsou načtená.");
            return;
        }

        JSONArray items =
                semesterMeasures.optJSONArray("PedagogicalMeasures");

        if (items == null || items.length() == 0) {
            addSemesterMessage(
                    "Školní server nevrátil žádná výchovná opatření.");
            return;
        }

        java.util.ArrayList<JSONObject> ordered =
                new java.util.ArrayList<>();

        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null) ordered.add(item);
        }

        ordered.sort((a, b) ->
                b.optString("Date", "")
                        .compareTo(a.optString("Date", ""))
        );

        for (JSONObject item : ordered) {

            LinearLayout card = createSemesterCard();

            card.addView(text(
                    semesterHtml(item.optString(
                            "TypeLabel", "Výchovné opatření")),
                    16, textColor, true
            ));

            String schoolYear =
                    item.optString("SchoolYear", "");

            String semester =
                    item.optString("Semester", "");

            String date = formatSemesterDate(
                    item.optString("Date", ""));

            card.addView(text(
                    date + " · " + schoolYear
                            + (semester.isEmpty()
                            ? "" : " · " + semester + ". pololetí"),
                    12, secondaryColor, false
            ));

            String description =
                    semesterHtml(item.optString("Text", ""));

            if (!description.isEmpty()) {
                LinearLayout.LayoutParams textParams =
                        new LinearLayout.LayoutParams(-1, -2);

                textParams.topMargin = dp(10);

                TextView detail = text(
                        description, 14, secondaryColor, false);

                card.addView(detail, textParams);
            }

            addSemesterCardToList(card);
        }
    }
    private LinearLayout createSemesterCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(round(cardColor, borderColor, 16));

        return card;
    }

    private void addSemesterCardToList(LinearLayout card) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);

        params.bottomMargin = dp(12);
        subjectList.addView(card, params);
    }

    private void addSemesterDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(borderColor);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, dp(1));

        params.topMargin = dp(10);
        params.bottomMargin = dp(10);

        parent.addView(divider, params);
    }

    private void addSemesterCell(
            LinearLayout row,
            String value,
            float weight,
            int color,
            boolean bold) {

        TextView cell = text(value, 13, color, bold);
        cell.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, -2, weight);

        params.rightMargin = dp(4);
        row.addView(cell, params);
    }

    private void addSemesterInfoRow(
            LinearLayout card,
            String label,
            String value) {

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);

        params.topMargin = dp(8);
        card.addView(row, params);

        row.addView(text(
                label, 13, secondaryColor, false
        ), new LinearLayout.LayoutParams(0, -2, 1f));

        TextView result = text(value, 14, textColor, true);
        result.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        row.addView(result);
    }

    private void addSemesterMessage(String message) {
        subjectList.addView(text(
                message, 14, secondaryColor, false));
    }

    private String formatSemesterDate(String value) {
        if (value == null || value.length() < 10) {
            return "Datum neuvedeno";
        }

        String date = value.substring(0, 10);

        if (date.charAt(4) != '-' || date.charAt(7) != '-') {
            return value;
        }

        return Integer.parseInt(date.substring(8, 10))
                + ". "
                + Integer.parseInt(date.substring(5, 7))
                + ". "
                + date.substring(0, 4);
    }

    private String semesterHtml(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }

        return android.text.Html.fromHtml(
                value,
                android.text.Html.FROM_HTML_MODE_LEGACY
        ).toString().trim();
    }
    private java.util.Map<String, String> semesterGradesBySubject(
            JSONObject term) {

        java.util.Map<String, String> result =
                new java.util.LinkedHashMap<>();

        if (term == null) return result;

        JSONArray marks = term.optJSONArray("FinalMarks");
        if (marks == null) return result;

        for (int i = 0; i < marks.length(); i++) {
            JSONObject mark = marks.optJSONObject(i);
            if (mark == null) continue;

            String subjectId = mark.optString("SubjectId", "");
            String value = mark.optString("MarkText", "");

            if (!subjectId.isEmpty() && !value.isEmpty()) {
                result.put(subjectId, value);
            }
        }

        return result;
    }
    private void addUnderlineTab(
            LinearLayout tabs,
            String label,
            boolean selected,
            Runnable action,
            int textSize) {
        addUnderlineTab(tabs, label, selected, action, textSize, 0);
    }

    private void addUnderlineTab(
            LinearLayout tabs,
            String label,
            boolean selected,
            Runnable action,
            int textSize,
            int titleOffsetDownDp) {

        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setClickable(true);
        item.setFocusable(true);

        LinearLayout.LayoutParams itemParams =
                new LinearLayout.LayoutParams(0, -2, 1f);
        itemParams.leftMargin = dp(3);
        itemParams.rightMargin = dp(3);
        tabs.addView(item, itemParams);

        TextView title = text(label, textSize,
                selected ? accentColor : textColor, selected);
        title.setGravity(Gravity.CENTER);
        title.setPadding(dp(6), dp(10), dp(6), dp(10));
        title.setMinHeight(dp(44));
        title.setMaxLines(2);
        title.setBackground(round(
                selected ? Color.argb(24, Color.red(accentColor),
                        Color.green(accentColor), Color.blue(accentColor)) : cardColor,
                selected ? accentColor : borderColor,
                11));
        // Drobné individuální zarovnání zůstává zachováno pouze tam, kde bylo nutné.
        if (titleOffsetDownDp != 0) title.setTranslationY(dp(titleOffsetDownDp));
        item.addView(title, new LinearLayout.LayoutParams(-1, -2));
        item.setOnClickListener(v -> action.run());
    }

    private void addSemesterTab(
            LinearLayout tabs,
            String label,
            int index) {

        addUnderlineTab(tabs, label, semesterTab == index, () -> {
            if (semesterTab != index) {
                switchSemesterTabAnimated(index);
            }
        }, 15);
    }

    /** Přepne část Pololetí okamžitě, bez posouvací nebo prolínací animace. */
    private void switchSemesterTabAnimated(int targetIndex) {
        if (!"semester".equals(activePage)
                || targetIndex < 0 || targetIndex > 2
                || targetIndex == semesterTab
                || subjectList == null) {
            return;
        }

        semesterSwipeAnimating = false;
        subjectList.animate().cancel();
        subjectList.setTranslationX(0f);
        subjectList.setAlpha(1f);
        semesterTab = targetIndex;
        renderSemesterPage();
    }

    /**
     * Vodorovné gesto v Známkách přepíná jejich režim; v Pololetí přepíná
     * Známky → Přehled → Výchovná opatření. Svislý scroll zůstává beze změny.
     */
    private class GradeSwipeScrollView extends ScrollView {
        private float downX;
        private float downY;
        private boolean swipeConsumed;
        private final int touchSlop;

        GradeSwipeScrollView(android.content.Context context) {
            super(context);
            touchSlop = android.view.ViewConfiguration.get(context)
                    .getScaledTouchSlop();
        }

        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
            boolean swipePage = "grades".equals(activePage)
                    || ("semester".equals(activePage) && !semesterSwipeAnimating);
            if (!swipePage) {
                swipeConsumed = false;
                return super.onInterceptTouchEvent(event);
            }

            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                swipeConsumed = false;
            } else if (action == android.view.MotionEvent.ACTION_MOVE && !swipeConsumed) {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                int threshold = Math.max(touchSlop * 2, dp(44));

                if (Math.abs(dx) > threshold && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    if ("grades".equals(activePage)) {
                        boolean targetRecentMode = dx > 0;
                        if (recentGradesMode != targetRecentMode) {
                            swipeConsumed = true;
                            recentGradesMode = targetRecentMode;
                            showSubjects();
                            scrollTo(0, 0);
                            return true;
                        }
                    } else if ("semester".equals(activePage)) {
                        // Přejetí doprava jde na další záložku, doleva na předchozí.
                        int targetIndex = semesterTab + (dx > 0 ? 1 : -1);
                        if (targetIndex >= 0 && targetIndex <= 2) {
                            swipeConsumed = true;
                            switchSemesterTabAnimated(targetIndex);
                            return true;
                        }
                    }
                }
            } else if (action == android.view.MotionEvent.ACTION_UP
                    || action == android.view.MotionEvent.ACTION_CANCEL) {
                swipeConsumed = false;
            }

            return super.onInterceptTouchEvent(event);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent event) {
            if (swipeConsumed) {
                if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP
                        || event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
                    swipeConsumed = false;
                }
                return true;
            }
            return super.onTouchEvent(event);
        }
    }

    private void buildScreen() {
        scroll = new GradeSwipeScrollView(this);
        scroll.setFillViewport(true);
        // Záložní spodní bezpečná oblast pro případ, kdy Android nedoručí
        // navigační inset (typicky některé režimy tří-tlačítkové navigace).
        // Po příchodu skutečných insets se použije větší z obou hodnot.
        systemInsetBottom = Math.max(systemInsetBottom, dp(56));
        scroll.setClipToPadding(true);
        scroll.setBackgroundColor(backgroundColor);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(58), dp(20), dp(28));

        scroll.addView(content,
                new ScrollView.LayoutParams(-1, -2));

        setContentView(scroll);

        ViewCompat.setOnApplyWindowInsetsListener(scroll, (view, insets) -> {
            Insets safe = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
                    || ime.bottom > dp(100);

            systemInsetLeft = safe.left;
            systemInsetTop = safe.top;
            systemInsetRight = safe.right;
            systemInsetBottom = Math.max(safe.bottom, dp(56));
            imeInsetBottom = imeVisible ? ime.bottom : 0;

            // Nejdřív zmenšíme viditelnou oblast ScrollView podle skutečného
            // překryvu IME, teprve potom posouváme aktivní vstupní pole.
            applyContentInsets();
            updateTimetableContentMargins();

            if (imeVisible && "absence".equals(activePage)) {
                View focused = getCurrentFocus();
                if (focused instanceof EditText) {
                    scheduleAbsencePredictionInputVisibility((EditText) focused);
                }
            }
            return insets;
        });

        // Vyžádáme insets také po připojení listeneru; na některých verzích
        // Androidu se první automatické doručení může odehrát ještě před ním.
        ViewCompat.requestApplyInsets(scroll);
        scroll.post(() -> ViewCompat.requestApplyInsets(scroll));

        applySystemBarAppearance();

        // 1. Horní řádek: přehled a nastavení
        LinearLayout topRow = new LinearLayout(this);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setOrientation(LinearLayout.HORIZONTAL);

        // Na stránce Menu není vlevo žádná ikona. V sekcích se zobrazí šipka zpět.
        navigationButton = text("←", 27, secondaryColor, false);
        navigationButton.setGravity(Gravity.CENTER);
        navigationButton.setContentDescription("Zpět do menu");
        topRow.addView(navigationButton,
                new LinearLayout.LayoutParams(dp(44), dp(44)));
        navigationButton.setOnClickListener(v -> showHomePage());

        // Horní popis aplikace je záměrně skrytý.
        headerSubtitle = text("", 15, secondaryColor, false);
        headerSubtitle.setVisibility(View.INVISIBLE);
        topRow.addView(headerSubtitle,
                new LinearLayout.LayoutParams(0, -2, 1));

        headerSettingsButton = text("⚙", 24, secondaryColor, false);
        headerSettingsButton.setGravity(Gravity.CENTER);
        headerSettingsButton.setContentDescription("Nastavení");
        topRow.addView(headerSettingsButton,
                new LinearLayout.LayoutParams(dp(44), dp(44)));
        headerSettingsButton.setOnClickListener(v -> showSettings());

        LinearLayout.LayoutParams topParams =
                new LinearLayout.LayoutParams(-1, -2);

        topParams.topMargin = dp(8);
        content.addView(topRow, topParams);

        // 2. Hlavní nadpis
        mainTitle = text(
                "Menu", 30, textColor, true);

        mainTitle.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams titleParams =
                new LinearLayout.LayoutParams(-1, -2);

        titleParams.topMargin = dp(8);
        titleParams.bottomMargin = dp(20);

        content.addView(mainTitle, titleParams);

        // 3. Seznam známek a přepínače zobrazení
        subjectList = new LinearLayout(this);
        subjectList.setOrientation(LinearLayout.VERTICAL);

        LinearLayout.LayoutParams listParams =
                new LinearLayout.LayoutParams(-1, -2);

        content.addView(subjectList, listParams);
        updateNavigationHeader();
    }

    private void refreshMarks() {
        lastRefreshAttemptAt = System.currentTimeMillis();

        executor.execute(() -> {
            try {
                String access = obtainAccessToken();

                JSONObject marks = requestJson(
                        "GET", baseUrl() + "/api/3/marks",
                        access, null);

                cacheAndDisplay(marks);

            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(
                        this,
                        "Známky se nepodařilo obnovit. Zkontroluj připojení nebo se znovu přihlas.",
                        Toast.LENGTH_LONG
                ).show());
            }
        });
    }

    /**
     * Kromě známek obnovuje každých 30 sekund také data právě otevřené sekce.
     * Nevoláme všechny endpointy najednou: šetříme školní server a aktualizujeme
     * přesně to, co má uživatel právě na obrazovce.
     */
    private void refreshCurrentPageData() {
        if (refreshToken == null || refreshToken.isEmpty() || isFinishing()) return;

        switch (activePage) {
            case "timetable":
                // Tichá aktualizace: překreslí rozvrh jen při skutečné změně dat.
                loadTimetableSelection(true);
                break;
            case "absence":
                refreshAbsenceDataInBackground();
                break;
            case "semester":
                openSemesterPage();
                break;
            case "messages":
                // openMessagesPage ponechá stávající data viditelná a stáhne aktuální zprávy.
                openMessagesPage();
                break;
            default:
                // Domovská stránka a známky: známky obnovuje refreshMarks().
                break;
        }
    }

    private void refreshAbsenceDataInBackground() {
        final int previousScrollY = scroll == null ? 0 : scroll.getScrollY();
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                JSONObject response = requestJson(
                        "GET", baseUrl() + "/api/3/absence/student", access, null);

                runOnUiThread(() -> {
                    absenceData = response;
                    markSuccessfulUpdate();
                    if ("absence".equals(activePage)) {
                        renderAbsencePage();
                        if (scroll != null) {
                            scroll.post(() -> {
                                if (scroll != null && "absence".equals(activePage)) {
                                    scroll.scrollTo(0, Math.max(0, previousScrollY));
                                }
                            });
                        }
                    }
                });
            } catch (Exception e) {
                android.util.Log.w("Absence", "Pravidelná aktualizace absence selhala", e);
            }
        });
    }

    /** Načte profil přihlášeného uživatele a jeho oprávnění z Bakalářů. */
    private void refreshAccountProfile() {
        if (refreshToken == null || refreshToken.isEmpty()) return;
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                JSONObject profile = requestJson(
                        "GET", baseUrl() + "/api/3/user", access, null);
                runOnUiThread(() -> {
                    applyAccountProfile(profile, true);
                    if ("absence".equals(activePage)) {
                        renderAbsencePage();
                    }
                });
            } catch (Exception e) {
                android.util.Log.w("AccountProfile",
                        "Profil účtu se nepodařilo načíst; používám poslední uložené údaje.", e);
            }
        });
    }

    private void applyAccountProfile(JSONObject profile, boolean save) {
        if (profile == null) return;
        accountProfile = profile;
        accountUserType = profile.optString("UserType", "").trim();
        if (accountUserType.isEmpty()) {
            accountUserType = profile.optString("UserTypeText", "").trim();
        }

        accountCanSendMessages = false;
        JSONArray modules = profile.optJSONArray("EnabledModules");
        if (modules != null) {
            for (int i = 0; i < modules.length(); i++) {
                JSONObject module = modules.optJSONObject(i);
                if (module == null || !"Komens".equalsIgnoreCase(
                        module.optString("Module", ""))) continue;
                JSONArray rights = module.optJSONArray("Rights");
                if (rights != null) {
                    for (int j = 0; j < rights.length(); j++) {
                        if ("SendMessages".equalsIgnoreCase(rights.optString(j, ""))) {
                            accountCanSendMessages = true;
                            break;
                        }
                    }
                }
                break;
            }
        }

        if (save && prefs != null) {
            SecurePreferences.putString(this, prefs, USER_PROFILE_CACHE_KEY, profile.toString());
        }
    }

    private boolean isParentAccount() {
        String type = accountUserType == null ? "" : accountUserType.trim();
        return "parents".equalsIgnoreCase(type)
                || "parent".equalsIgnoreCase(type)
                || "rodič".equalsIgnoreCase(type)
                || "rodic".equalsIgnoreCase(type);
    }

    private static class ApologyTarget {
        final String recipientType;
        final String recipientId;

        ApologyTarget(String recipientType, String recipientId) {
            this.recipientType = recipientType;
            this.recipientId = recipientId;
        }
    }

    /** Z typů povolených školou vybere omluvenku a jejího výchozího třídního učitele. */
    private ApologyTarget findApologyTarget(JSONObject response) {
        if (response == null) return null;
        JSONArray types = response.optJSONArray("MessageTypes");
        if (types == null) return null;

        for (int i = 0; i < types.length(); i++) {
            JSONObject type = types.optJSONObject(i);
            if (type == null || !"OMLUVENKA".equalsIgnoreCase(
                    type.optString("Abbreviation", ""))) continue;

            JSONArray recipientTypes = type.optJSONArray("RecipientsTypes");
            if (recipientTypes == null) recipientTypes = type.optJSONArray("RecipientTypes");
            if (recipientTypes == null) return null;

            for (int j = 0; j < recipientTypes.length(); j++) {
                JSONObject recipientType = recipientTypes.optJSONObject(j);
                if (recipientType == null) continue;
                String code = recipientType.optString("Code", "").trim();
                JSONArray recipients = recipientType.optJSONArray("Recipients");
                if (recipients == null || recipients.length() == 0) continue;

                String recipientId = "";
                for (int k = 0; k < recipients.length(); k++) {
                    JSONObject recipient = recipients.optJSONObject(k);
                    if (recipient != null && recipient.optBoolean("IsDefault", false)) {
                        recipientId = recipient.optString("Code", "").trim();
                        break;
                    }
                }
                if (recipientId.isEmpty() && recipients.length() == 1) {
                    JSONObject only = recipients.optJSONObject(0);
                    if (only != null) recipientId = only.optString("Code", "").trim();
                }
                if (!code.isEmpty() && !recipientId.isEmpty()) {
                    return new ApologyTarget(code, recipientId);
                }
            }
            return null;
        }
        return null;
    }

    private String displayIsoDate(String isoDate) {
        if (isoDate == null || !isoDate.matches("\\d{4}-\\d{2}-\\d{2}")) return isoDate == null ? "" : isoDate;
        return isoDate.substring(8, 10) + ". "
                + isoDate.substring(5, 7) + ". " + isoDate.substring(0, 4);
    }

    private void openApologyComposer() {
        if (!isParentAccount() || !accountCanSendMessages) {
            Toast.makeText(this,
                    "Omluvenky nejsou pro tento účet povolené.", Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(this, "Připravuji omluvenku a načítám hodiny…", Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                JSONObject types = requestJson(
                        "GET", baseUrl() + "/api/3/komens/message-types", access, null);
                ApologyTarget target = findApologyTarget(types);
                if (target == null) {
                    throw new Exception("Školní server neposkytuje tomuto účtu typ zprávy Omluvenka.");
                }

                ArrayList<JSONObject> hours = new ArrayList<>();
                try {
                    JSONObject timetable = requestJson(
                            "GET", baseUrl() + "/api/3/timetable/actual?date="
                                    + URLEncoder.encode(currentTimetableDate(), StandardCharsets.UTF_8.name()),
                            access, null);
                    hours = extractApologyHours(timetable);
                } catch (Exception timetableError) {
                    android.util.Log.w("Apology", "Časy z rozvrhu se nepodařilo načíst.", timetableError);
                }
                final ArrayList<JSONObject> availableHours = hours;
                runOnUiThread(() -> showApologyComposer(target, availableHours));
            } catch (Exception e) {
                android.util.Log.w("Apology", "Omluvenku nelze připravit.", e);
                runOnUiThread(() -> Toast.makeText(this,
                        e.getMessage() == null ? "Omluvenku se nepodařilo připravit." : e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        });
    }

    private interface ApologyHoursCallback {
        void onComplete(ArrayList<JSONObject> hours, Exception error);
    }

    /** Načte skutečné časy hodin pro datum zvolené v omluvence. */
    private void loadApologyHoursForDate(String isoDate, ApologyHoursCallback callback) {
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                String url = baseUrl() + "/api/3/timetable/actual?date="
                        + URLEncoder.encode(isoDate, StandardCharsets.UTF_8.name());
                JSONObject timetable = requestJson("GET", url, access, null);
                ArrayList<JSONObject> loaded = extractApologyHours(timetable);
                runOnUiThread(() -> callback.onComplete(loaded, null));
            } catch (Exception e) {
                runOnUiThread(() -> callback.onComplete(new ArrayList<>(), e));
            }
        });
    }

    private ArrayList<JSONObject> extractApologyHours(JSONObject timetable) {
        ArrayList<JSONObject> result = new ArrayList<>();
        if (timetable == null) return result;
        JSONArray hours = timetable.optJSONArray("Hours");
        if (hours == null) return result;
        for (int i = 0; i < hours.length(); i++) {
            JSONObject hour = hours.optJSONObject(i);
            if (hour == null) continue;
            String begin = normalizeTimetableTime(hour.optString("BeginTime", ""));
            String finish = normalizeTimetableTime(hour.optString("EndTime", ""));
            if (!begin.matches("\\d{2}:\\d{2}") || !finish.matches("\\d{2}:\\d{2}")) continue;
            result.add(hour);
        }
        result.sort((a, b) -> Integer.compare(
                timeToMinutes(a.optString("BeginTime", "")),
                timeToMinutes(b.optString("BeginTime", ""))));
        return result;
    }

    private String apologyHourLabel(JSONObject hour, int fallbackIndex) {
        if (hour == null) return (fallbackIndex + 1) + ". hodina";
        String caption = hour.optString("Caption", "").trim();
        if (caption.isEmpty()) caption = hour.optString("Name", "").trim();
        if (caption.isEmpty()) {
            int index = hour.optInt("Index", fallbackIndex + 1);
            caption = index + ". hodina";
        } else if (caption.matches("\\d+\\.?")) {
            caption = caption.replaceAll("\\.$", "") + ". hodina";
        }
        String begin = normalizeTimetableTime(hour.optString("BeginTime", ""));
        String finish = normalizeTimetableTime(hour.optString("EndTime", ""));
        if (!begin.isEmpty() && !finish.isEmpty()) caption += " (" + begin + "–" + finish + ")";
        return caption;
    }

    private void showApologyHourPicker(
            TextView button, String title, ArrayList<JSONObject> hours,
            int[] selectedIndex, Runnable onChanged) {
        String[] labels = new String[hours.size()];
        for (int i = 0; i < hours.size(); i++) labels[i] = apologyHourLabel(hours.get(i), i);
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, selectedIndex[0], (dialog, which) -> {
                    selectedIndex[0] = which;
                    button.setText(labels[which]);
                    dialog.dismiss();
                    if (onChanged != null) onChanged.run();
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    private String studentFirstNameFromProfile() {
        if (accountProfile == null) return "";
        String[] directKeys = {"StudentFirstName", "PupilFirstName", "ChildFirstName"};
        for (String key : directKeys) {
            String value = accountProfile.optString(key, "").trim();
            if (!value.isEmpty()) return value;
        }
        // FullName u rodičovského účtu identifikuje žáka; obvykle je ve tvaru
        // „Příjmení Jméno, třída“. Nebereme obecné FirstName, které může patřit rodiči.
        String fullName = accountProfile.optString("FullName", "").trim();
        if (!fullName.isEmpty()) {
            String studentPart = fullName.split(",", 2)[0].trim();
            String[] words = studentPart.split("\\s+");
            if (words.length >= 2) return words[words.length - 1];
        }
        return "";
    }

    private String guessedStudentGenitive(String firstName, boolean female) {
        if (firstName == null || firstName.trim().isEmpty()) return "";
        String name = firstName.trim();
        String lower = name.toLowerCase(Locale.ROOT);
        if (female) {
            if (lower.endsWith("ie")) return name.substring(0, name.length() - 1) + "i";
            if (lower.endsWith("a")) return name.substring(0, name.length() - 1) + "u";
            if (lower.endsWith("á")) return name.substring(0, name.length() - 1) + "ou";
            if (lower.endsWith("e") || lower.endsWith("ě")) return name.substring(0, name.length() - 1) + "i";
            return name;
        }
        if (lower.endsWith("ek") && name.length() > 2) {
            return name.substring(0, name.length() - 2) + "ka";
        }
        if (lower.endsWith("el") && name.length() > 2) {
            return name.substring(0, name.length() - 1) + "a";
        }
        if (lower.endsWith("a")) return name.substring(0, name.length() - 1) + "y";
        if (lower.endsWith("o")) return name.substring(0, name.length() - 1) + "a";
        if (lower.endsWith("š") || lower.endsWith("ž") || lower.endsWith("č")
                || lower.endsWith("j") || lower.endsWith("ň") || lower.endsWith("ť")
                || lower.endsWith("ď") || lower.endsWith("c")) return name + "e";
        return name + "a";
    }

    private boolean guessStudentIsFemale(String firstName) {
        if (firstName == null) return false;
        String n = firstName.trim().toLowerCase(Locale.ROOT);
        if (n.isEmpty()) return false;
        String[] maleA = {"kuba", "honza", "jirka", "láďa", "lada", "míša", "misa", "saša", "sasa", "nikita"};
        for (String exception : maleA) if (n.equals(exception)) return false;
        return n.endsWith("a") || n.endsWith("á") || n.endsWith("e")
                || n.endsWith("ě") || n.endsWith("ie");
    }

    private String parentSignaturePreferenceKey() {
        String username = prefs == null ? "" : SecurePreferences.getString(this, prefs, USER_KEY, "");
        return PARENT_SIGNATURE_KEY + "_"
                + Integer.toHexString((baseUrl() + "|" + username).hashCode());
    }

    private String parentSignatureFromProfile() {
        String saved = prefs == null ? "" : SecurePreferences.getString(this, prefs, parentSignaturePreferenceKey(), "");
        if (saved != null && !saved.trim().isEmpty()) return saved.trim();
        if (accountProfile == null) return "";
        String[] keys = {"ParentFullName", "FullNameOfParent", "ParentName", "AccountFullName", "LoggedUserFullName"};
        for (String key : keys) {
            String value = accountProfile.optString(key, "").trim();
            if (!value.isEmpty()) return value;
        }
        // FullName z /api/3/user je jméno žáka a třída, nikdy ho nepoužijeme jako podpis rodiče.
        return "";
    }

    private EditText createApologyTextField(String hint, String value, int minLines, int maxLines) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setText(value == null ? "" : value);
        field.setTextColor(textColor);
        field.setHintTextColor(secondaryColor);
        field.setTextSize(15 * uiScale);
        field.setSingleLine(false);
        field.setMinLines(minLines);
        field.setMaxLines(maxLines);
        field.setGravity(Gravity.TOP | Gravity.START);
        field.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setPadding(dp(12), dp(10), dp(12), dp(10));
        field.setBackground(round(fieldColor, borderColor, 12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(5);
        field.setLayoutParams(params);
        return field;
    }

    /**
     * Zajistí, aby formulář omluvenky zůstal při otevřené klávesnici dostupný.
     * Dialog se při zobrazení IME zmenší a jeho vnitřní ScrollView se přizpůsobí;
     * po získání fokusu se navíc posune právě editované pole (u vícerádkového
     * textu až na řádek s kurzorem) do viditelné části.
     */
    private void configureKeyboardAwareApologyForm(StyledDialog styled, EditText... fields) {
        if (styled == null || styled.dialog == null || styled.body == null) return;
        if (!(styled.body.getParent() instanceof ScrollView)) return;

        final ScrollView formScroll = (ScrollView) styled.body.getParent();
        if (!(formScroll.getParent() instanceof LinearLayout)) return;
        final LinearLayout panel = (LinearLayout) formScroll.getParent();
        final Window window = styled.dialog.getWindow();
        if (window == null) return;

        // Dialog musí dostat prostor k vlastnímu zmenšení. Samotný WRAP_CONTENT
        // se na některých verzích Androidu při otevření IME nezmenší a klávesnice
        // pak překryje textové pole.
        window.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                        | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int panelWidth = Math.min(dp(440), screenWidth - dp(24));

        ViewGroup.LayoutParams panelRawParams = panel.getLayoutParams();
        FrameLayout.LayoutParams panelParams;
        if (panelRawParams instanceof FrameLayout.LayoutParams) {
            panelParams = (FrameLayout.LayoutParams) panelRawParams;
        } else {
            panelParams = new FrameLayout.LayoutParams(panelWidth,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        }
        panelParams.width = panelWidth;
        panelParams.gravity = Gravity.CENTER;
        panel.setLayoutParams(panelParams);

        // ScrollView vyplní pouze volný prostor mezi titulkem a tlačítky.
        // Při zmenšení panelu kvůli klávesnici se tedy zmenší obsah, ne ovládání.
        ViewGroup.LayoutParams scrollRawParams = formScroll.getLayoutParams();
        if (scrollRawParams instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams scrollParams =
                    (LinearLayout.LayoutParams) scrollRawParams;
            scrollParams.height = 0;
            scrollParams.weight = 1f;
            formScroll.setLayoutParams(scrollParams);
        }
        formScroll.setFillViewport(false);
        formScroll.setSmoothScrollingEnabled(true);
        formScroll.setClipToPadding(false);
        formScroll.setPadding(formScroll.getPaddingLeft(),
                formScroll.getPaddingTop(), formScroll.getPaddingRight(), dp(24));

        final View decor = window.getDecorView();

        Runnable resizeDialog = () -> {
            if (!styled.dialog.isShowing()) return;
            try {
                int availableHeight = decor.getHeight() > 0
                        ? decor.getHeight() : screenHeight;
                WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
                int imeBottom = 0;
                boolean keyboardVisible = false;
                if (insets != null) {
                    imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                    keyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
                            || imeBottom > dp(100);
                }

                if (keyboardVisible) {
                    // Některé telefony už výšku decoru zmenší (adjustResize), jiné
                    // vrátí pořád plnou výšku. Použijeme proto bezpečně menší hodnotu.
                    availableHeight = Math.min(availableHeight,
                            Math.max(dp(300), screenHeight - imeBottom));
                } else {
                    availableHeight = Math.min(availableHeight, screenHeight);
                }

                android.graphics.Rect visibleFrame = new android.graphics.Rect();
                decor.getWindowVisibleDisplayFrame(visibleFrame);
                if (keyboardVisible && visibleFrame.height() > dp(240)) {
                    availableHeight = Math.min(availableHeight, visibleFrame.height());
                }

                int targetHeight = keyboardVisible
                        ? availableHeight - dp(20)
                        : Math.min((int) (screenHeight * 0.84f), screenHeight - dp(40));
                targetHeight = Math.max(dp(280), targetHeight);
                targetHeight = Math.min(targetHeight, screenHeight - dp(24));

                ViewGroup.LayoutParams current = panel.getLayoutParams();
                if (current instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) current;
                    if (lp.height != targetHeight || lp.width != panelWidth) {
                        lp.height = targetHeight;
                        lp.width = panelWidth;
                        lp.gravity = Gravity.CENTER;
                        panel.setLayoutParams(lp);
                    }
                }
            } catch (Exception e) {
                android.util.Log.w("ApologyForm",
                        "Nepodařilo se přizpůsobit dialog klávesnici.", e);
            }
        };

        Runnable[] scrollFocusedField = new Runnable[1];
        scrollFocusedField[0] = () -> {
            if (!styled.dialog.isShowing() || formScroll.getHeight() <= 0) return;
            for (EditText field : fields) {
                if (field == null || !field.hasFocus()) continue;

                android.graphics.Rect fieldRect = new android.graphics.Rect();
                field.getDrawingRect(fieldRect);
                formScroll.offsetDescendantRectToMyCoords(field, fieldRect);

                // U dlouhé zprávy posuň zobrazení k řádku, na kterém je kurzor.
                android.text.Layout layout = field.getLayout();
                int selection = field.getSelectionStart();
                if (layout != null && selection >= 0 && layout.getLineCount() > 0) {
                    int safeSelection = Math.min(selection, layout.getText().length());
                    int line = layout.getLineForOffset(safeSelection);
                    int textTop = field.getPaddingTop();
                    fieldRect.top += textTop + layout.getLineTop(line);
                    fieldRect.bottom = fieldRect.top
                            + Math.max(dp(24), layout.getLineBottom(line) - layout.getLineTop(line));
                }

                int viewportTop = formScroll.getScrollY() + dp(12);
                int viewportBottom = formScroll.getScrollY()
                        + formScroll.getHeight() - dp(30);
                int targetY = formScroll.getScrollY();
                if (fieldRect.bottom > viewportBottom) {
                    targetY += fieldRect.bottom - viewportBottom;
                }
                if (fieldRect.top < viewportTop) {
                    targetY -= viewportTop - fieldRect.top;
                }
                targetY = Math.max(0, Math.min(targetY,
                        Math.max(0, styled.body.getHeight() - formScroll.getHeight())));
                if (targetY != formScroll.getScrollY()) {
                    // Lambda can only capture an effectively final local variable.
                    final int scrollTargetY = targetY;
                    formScroll.post(() -> formScroll.smoothScrollTo(0, scrollTargetY));
                }
                return;
            }
        };

        for (EditText field : fields) {
            if (field == null) continue;
            field.setOnFocusChangeListener((view, hasFocus) -> {
                if (hasFocus) {
                    decor.post(resizeDialog);
                    field.postDelayed(scrollFocusedField[0], 250L);
                    field.postDelayed(scrollFocusedField[0], 550L);
                }
            });
            field.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
                @Override public void afterTextChanged(android.text.Editable editable) {
                    if (field.hasFocus()) field.post(scrollFocusedField[0]);
                }
            });
            field.setOnClickListener(v -> {
                decor.postDelayed(resizeDialog, 180L);
                field.postDelayed(scrollFocusedField[0], 350L);
            });
        }

        ViewCompat.setOnApplyWindowInsetsListener(decor, (view, windowInsets) -> {
            decor.post(resizeDialog);
            if (windowInsets.isVisible(WindowInsetsCompat.Type.ime())
                    || windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom > dp(100)) {
                decor.postDelayed(scrollFocusedField[0], 250L);
                decor.postDelayed(scrollFocusedField[0], 550L);
            }
            return windowInsets;
        });
        decor.addOnLayoutChangeListener((view, left, top, right, bottom,
                                         oldLeft, oldTop, oldRight, oldBottom) -> {
            decor.post(resizeDialog);
            decor.postDelayed(scrollFocusedField[0], 120L);
        });
        decor.post(resizeDialog);
        ViewCompat.requestApplyInsets(decor);
    }

    private String buildApologyMessage(
            boolean female, String childGenitive, String parentName, String reasonPhrase,
            boolean allDay, String fromDate, String toDate,
            ArrayList<JSONObject> startHours, ArrayList<JSONObject> endHours,
            int startHourIndex, int endHourIndex) {
        String person = female ? "svou dceru" : "svého syna";
        String child = childGenitive == null ? "" : childGenitive.trim();
        String who = person + (child.isEmpty() ? "" : " " + child);

        String period;
        if (allDay) {
            period = fromDate.equals(toDate)
                    ? " dne " + displayIsoDate(fromDate)
                    : " v období od " + displayIsoDate(fromDate) + " do " + displayIsoDate(toDate);
        } else {
            if (startHours.isEmpty() || endHours.isEmpty()) {
                period = " dne " + displayIsoDate(fromDate) + " (vybrané hodiny)";
            } else {
                startHourIndex = Math.max(0, Math.min(startHourIndex, startHours.size() - 1));
                endHourIndex = Math.max(0, Math.min(endHourIndex, endHours.size() - 1));
                String startLabel = apologyHourLabel(startHours.get(startHourIndex), startHourIndex);
                String endLabel = apologyHourLabel(endHours.get(endHourIndex), endHourIndex);
                String startCaption = startLabel.contains(" (") ? startLabel.substring(0, startLabel.indexOf(" (")) : startLabel;
                String endCaption = endLabel.contains(" (") ? endLabel.substring(0, endLabel.indexOf(" (")) : endLabel;
                period = fromDate.equals(toDate)
                        ? " dne " + displayIsoDate(fromDate) + " (" + startCaption
                            + (startHourIndex == endHourIndex ? "" : " až " + endCaption) + ")"
                        : " od " + displayIsoDate(fromDate) + " (" + startCaption + ") do "
                            + displayIsoDate(toDate) + " (" + endCaption + ")";
            }
        }
        String reason = reasonPhrase == null || reasonPhrase.trim().isEmpty()
                ? "z osobních důvodů" : reasonPhrase.trim();
        String signature = parentName == null ? "" : parentName.trim();
        return "Dobrý den,\n\nomlouvám " + who + " z výuky" + period + " "
                + reason + ".\n\nDěkuji.\nS pozdravem\n" + signature;
    }

    private void showApologyComposer(ApologyTarget target, ArrayList<JSONObject> hours) {
        String today = currentTimetableDate();
        final String[] fromDate = {today};
        final String[] toDate = {today};
        final boolean[] allDay = {true};
        final boolean[] female = {guessStudentIsFemale(studentFirstNameFromProfile())};
        final ArrayList<JSONObject> startHours = new ArrayList<>(hours);
        final ArrayList<JSONObject> endHours = new ArrayList<>(hours);
        final int[] startHourIndex = {0};
        final int[] endHourIndex = {Math.max(0, endHours.size() - 1)};
        final long[] startLoadGeneration = {0L};
        final long[] endLoadGeneration = {0L};
        final String[] selectedReason = {"z důvodu návštěvy lékaře"};

        StyledDialog d = makeStyledDialog("Omluvenka – rodič");
        d.body.addView(text(
                "Vyber celý den, nebo konkrétní vyučovací hodiny. Omluvenka se odešle třídnímu učiteli přes Komens.",
                13, secondaryColor, false));

        CheckBox wholeDay = new CheckBox(this);
        wholeDay.setText("Omluvit celý den / více dní");
        wholeDay.setTextColor(textColor);
        wholeDay.setTextSize(14 * uiScale);
        wholeDay.setChecked(true);
        LinearLayout.LayoutParams wholeParams = new LinearLayout.LayoutParams(-1, -2);
        wholeParams.topMargin = dp(8);
        d.body.addView(wholeDay, wholeParams);

        d.body.addView(text("Od data", 12, secondaryColor, true));
        TextView fromButton = createDateSelectionButton(displayIsoDate(fromDate[0]));
        d.body.addView(fromButton);
        LinearLayout.LayoutParams toLabelParams = new LinearLayout.LayoutParams(-1, -2);
        toLabelParams.topMargin = dp(7);
        d.body.addView(text("Do data", 12, secondaryColor, true), toLabelParams);
        TextView toButton = createDateSelectionButton(displayIsoDate(toDate[0]));
        d.body.addView(toButton);

        LinearLayout hoursSection = new LinearLayout(this);
        hoursSection.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hoursSectionParams = new LinearLayout.LayoutParams(-1, -2);
        hoursSectionParams.topMargin = dp(8);
        d.body.addView(hoursSection, hoursSectionParams);
        hoursSection.addView(text("Rozsah vyučování", 12, secondaryColor, true));
        LinearLayout hourRow = new LinearLayout(this);
        hourRow.setOrientation(LinearLayout.HORIZONTAL);
        hourRow.setGravity(Gravity.CENTER_VERTICAL);
        hoursSection.addView(hourRow);
        TextView startHourButton = createDateSelectionButton(
                startHours.isEmpty() ? "Od hodiny" : apologyHourLabel(startHours.get(0), 0));
        TextView endHourButton = createDateSelectionButton(
                endHours.isEmpty() ? "Do hodiny" : apologyHourLabel(
                        endHours.get(endHourIndex[0]), endHourIndex[0]));
        LinearLayout.LayoutParams hourButtonParams = new LinearLayout.LayoutParams(0, -2, 1f);
        hourButtonParams.rightMargin = dp(4);
        hourRow.addView(startHourButton, hourButtonParams);
        LinearLayout.LayoutParams endHourParams = new LinearLayout.LayoutParams(0, -2, 1f);
        endHourParams.leftMargin = dp(4);
        hourRow.addView(endHourButton, endHourParams);
        hoursSection.setVisibility(View.GONE);

        TextView hoursWarning = text(
                "Časy vyučovacích hodin pro zvolené datum se nepodařilo načíst. Lze odeslat celodenní omluvenku.",
                12, secondaryColor, false);
        d.body.addView(hoursWarning);
        hoursWarning.setVisibility(startHours.isEmpty() || endHours.isEmpty()
                ? View.VISIBLE : View.GONE);

        LinearLayout personRow = new LinearLayout(this);
        personRow.setOrientation(LinearLayout.HORIZONTAL);
        personRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams personParams = new LinearLayout.LayoutParams(-1, -2);
        personParams.topMargin = dp(12);
        d.body.addView(personRow, personParams);
        TextView genderButton = createDateSelectionButton(female[0] ? "Dcera ▾" : "Syn ▾");
        personRow.addView(genderButton, new LinearLayout.LayoutParams(0, -2, 0.85f));
        EditText childName = createApologyTextField(
                "Jméno dítěte ve správném tvaru", guessedStudentGenitive(
                        studentFirstNameFromProfile(), female[0]), 1, 1);
        LinearLayout.LayoutParams childNameParams = new LinearLayout.LayoutParams(0, -2, 1.5f);
        childNameParams.leftMargin = dp(7);
        personRow.addView(childName, childNameParams);

        d.body.addView(text("Důvod – vyber předpřipravenou zprávu", 12, secondaryColor, true));
        TextView reasonButton = createDateSelectionButton("Návštěva lékaře ▾");
        d.body.addView(reasonButton);

        d.body.addView(text("Podpis rodiče", 12, secondaryColor, true));
        EditText parentName = createApologyTextField(
                "Jméno a příjmení rodiče", parentSignatureFromProfile(), 1, 1);
        d.body.addView(parentName);

        TextView refreshTemplate = createDateSelectionButton("Vložit / obnovit text šablony");
        refreshTemplate.setGravity(Gravity.CENTER);
        d.body.addView(refreshTemplate);
        d.body.addView(text("Text omluvenky (můžeš upravit)", 12, secondaryColor, true));
        EditText message = createApologyTextField("Text omluvenky", "", 5, 10);
        message.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        d.body.addView(message);

        final boolean[] updatingTemplate = {false};
        final boolean[] messageManuallyEdited = {false};
        Runnable[] updateTemplate = new Runnable[1];
        updateTemplate[0] = () -> {
            updatingTemplate[0] = true;
            message.setText(buildApologyMessage(
                    female[0], childName.getText().toString(), parentName.getText().toString(),
                    selectedReason[0], allDay[0], fromDate[0], toDate[0],
                    startHours, endHours, startHourIndex[0], endHourIndex[0]));
            message.setSelection(message.getText().length());
            updatingTemplate[0] = false;
            messageManuallyEdited[0] = false;
        };
        Runnable[] updateTemplateIfUntouched = new Runnable[1];
        updateTemplateIfUntouched[0] = () -> {
            if (!messageManuallyEdited[0]) updateTemplate[0].run();
        };
        message.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable editable) {
                if (!updatingTemplate[0]) messageManuallyEdited[0] = true;
            }
        });
        android.text.TextWatcher fieldWatcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable editable) {
                updateTemplateIfUntouched[0].run();
            }
        };
        childName.addTextChangedListener(fieldWatcher);
        parentName.addTextChangedListener(fieldWatcher);
        updateTemplate[0].run();

        Runnable[] refreshStartHours = new Runnable[1];
        Runnable[] refreshEndHours = new Runnable[1];
        refreshStartHours[0] = () -> {
            final String requestedDate = fromDate[0];
            final long generation = ++startLoadGeneration[0];
            startHours.clear();
            startHourIndex[0] = 0;
            if (requestedDate.equals(toDate[0])) {
                endLoadGeneration[0]++;
                endHours.clear();
                endHourIndex[0] = 0;
                endHourButton.setText("Načítám hodiny…");
                endHourButton.setEnabled(false);
            }
            startHourButton.setText("Načítám hodiny…");
            startHourButton.setEnabled(false);
            hoursWarning.setVisibility(View.VISIBLE);
            hoursWarning.setText("Načítám rozvrh pro " + displayIsoDate(requestedDate) + "…");
            loadApologyHoursForDate(requestedDate, (loaded, error) -> {
                if (generation != startLoadGeneration[0]
                        || !requestedDate.equals(fromDate[0])) return;
                startHours.clear();
                if (loaded != null) startHours.addAll(loaded);
                startHourIndex[0] = 0;
                startHourButton.setText(startHours.isEmpty() ? "Od hodiny"
                        : apologyHourLabel(startHours.get(0), 0));
                startHourButton.setEnabled(!startHours.isEmpty());
                if (requestedDate.equals(toDate[0])) {
                    endLoadGeneration[0]++;
                    endHours.clear();
                    endHours.addAll(startHours);
                    endHourIndex[0] = Math.max(0, endHours.size() - 1);
                    endHourButton.setText(endHours.isEmpty() ? "Do hodiny"
                            : apologyHourLabel(endHours.get(endHourIndex[0]), endHourIndex[0]));
                    endHourButton.setEnabled(!endHours.isEmpty());
                }
                boolean missing = startHours.isEmpty() || endHours.isEmpty();
                hoursWarning.setVisibility(missing ? View.VISIBLE : View.GONE);
                if (error != null) {
                    hoursWarning.setText("Rozvrh pro " + displayIsoDate(requestedDate)
                            + " se nepodařilo načíst. Zkontroluj připojení; můžeš použít celodenní omluvenku.");
                } else if (missing) {
                    hoursWarning.setText("Pro zvolené datum nejsou v rozvrhu dostupné vyučovací hodiny.");
                }
                updateTemplateIfUntouched[0].run();
            });
        };
        refreshEndHours[0] = () -> {
            final String requestedDate = toDate[0];
            final long generation = ++endLoadGeneration[0];
            endHours.clear();
            endHourIndex[0] = 0;
            if (requestedDate.equals(fromDate[0])) {
                startLoadGeneration[0]++;
                startHours.clear();
                startHourIndex[0] = 0;
                startHourButton.setText("Načítám hodiny…");
                startHourButton.setEnabled(false);
            }
            endHourButton.setText("Načítám hodiny…");
            endHourButton.setEnabled(false);
            hoursWarning.setVisibility(View.VISIBLE);
            hoursWarning.setText("Načítám rozvrh pro " + displayIsoDate(requestedDate) + "…");
            loadApologyHoursForDate(requestedDate, (loaded, error) -> {
                if (generation != endLoadGeneration[0]
                        || !requestedDate.equals(toDate[0])) return;
                endHours.clear();
                if (loaded != null) endHours.addAll(loaded);
                endHourIndex[0] = Math.max(0, endHours.size() - 1);
                endHourButton.setText(endHours.isEmpty() ? "Do hodiny"
                        : apologyHourLabel(endHours.get(endHourIndex[0]), endHourIndex[0]));
                endHourButton.setEnabled(!endHours.isEmpty());
                if (requestedDate.equals(fromDate[0])) {
                    startLoadGeneration[0]++;
                    startHours.clear();
                    startHours.addAll(endHours);
                    startHourIndex[0] = 0;
                    startHourButton.setText(startHours.isEmpty() ? "Od hodiny"
                            : apologyHourLabel(startHours.get(0), 0));
                    startHourButton.setEnabled(!startHours.isEmpty());
                }
                boolean missing = startHours.isEmpty() || endHours.isEmpty();
                hoursWarning.setVisibility(missing ? View.VISIBLE : View.GONE);
                if (error != null) {
                    hoursWarning.setText("Rozvrh pro " + displayIsoDate(requestedDate)
                            + " se nepodařilo načíst. Zkontroluj připojení; můžeš použít celodenní omluvenku.");
                } else if (missing) {
                    hoursWarning.setText("Pro zvolené datum nejsou v rozvrhu dostupné vyučovací hodiny.");
                }
                updateTemplateIfUntouched[0].run();
            });
        };

        wholeDay.setOnCheckedChangeListener((button, checked) -> {
            if (!checked && (startHours.isEmpty() || endHours.isEmpty())) {
                wholeDay.setChecked(true);
                Toast.makeText(this, "Nejdříve musí být načteny hodiny pro vybraná data.", Toast.LENGTH_LONG).show();
                return;
            }
            allDay[0] = checked;
            hoursSection.setVisibility(checked ? View.GONE : View.VISIBLE);
            updateTemplateIfUntouched[0].run();
        });

        fromButton.setOnClickListener(v -> showApologyDatePicker(
                fromButton, "Od", fromDate, toDate, toButton, true, () -> {
                    if (fromDate[0].equals(toDate[0])) refreshStartHours[0].run();
                    else refreshStartHours[0].run();
                    updateTemplateIfUntouched[0].run();
                }));
        toButton.setOnClickListener(v -> showApologyDatePicker(
                toButton, "Do", toDate, fromDate, fromButton, false, () -> {
                    if (toDate[0].equals(fromDate[0])) refreshEndHours[0].run();
                    else refreshEndHours[0].run();
                    updateTemplateIfUntouched[0].run();
                }));

        startHourButton.setOnClickListener(v -> {
            if (startHours.isEmpty()) {
                Toast.makeText(this, "Pro vybrané datum nejsou načtené hodiny.", Toast.LENGTH_SHORT).show();
                return;
            }
            showApologyHourPicker(startHourButton, "První omlouvaná hodina",
                    startHours, startHourIndex, () -> {
                        if (fromDate[0].equals(toDate[0])
                                && endHourIndex[0] < startHourIndex[0]) {
                            endHourIndex[0] = Math.min(startHourIndex[0], endHours.size() - 1);
                            endHourButton.setText(apologyHourLabel(
                                    endHours.get(endHourIndex[0]), endHourIndex[0]));
                        }
                        updateTemplateIfUntouched[0].run();
                    });
        });
        endHourButton.setOnClickListener(v -> {
            if (endHours.isEmpty()) {
                Toast.makeText(this, "Pro vybrané datum nejsou načtené hodiny.", Toast.LENGTH_SHORT).show();
                return;
            }
            showApologyHourPicker(endHourButton, "Poslední omlouvaná hodina",
                    endHours, endHourIndex, () -> {
                        if (fromDate[0].equals(toDate[0])
                                && endHourIndex[0] < startHourIndex[0]) {
                            startHourIndex[0] = Math.min(endHourIndex[0], startHours.size() - 1);
                            startHourButton.setText(apologyHourLabel(
                                    startHours.get(startHourIndex[0]), startHourIndex[0]));
                        }
                        updateTemplateIfUntouched[0].run();
                    });
        });

        genderButton.setOnClickListener(v -> {
            String[] choices = {"Syn", "Dcera"};
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Koho omlouváš?")
                    .setSingleChoiceItems(choices, female[0] ? 1 : 0, (dialog, which) -> {
                        female[0] = which == 1;
                        genderButton.setText(female[0] ? "Dcera ▾" : "Syn ▾");
                        String firstName = studentFirstNameFromProfile();
                        childName.setText(guessedStudentGenitive(firstName, female[0]));
                        dialog.dismiss();
                        updateTemplateIfUntouched[0].run();
                    })
                    .setNegativeButton("Zrušit", null)
                    .show();
        });

        String[] reasonLabels = {
                "Rodinné důvody", "Osobní důvody", "Návštěva lékaře", "Nemoc",
                "Zdravotní důvody", "Dopravní komplikace", "Jiný důvod"
        };
        String[] reasonPhrases = {
                "z rodinných důvodů", "z osobních důvodů", "z důvodu návštěvy lékaře",
                "z důvodu nemoci", "ze zdravotních důvodů", "z důvodu dopravních komplikací",
                "z jiného důvodu"
        };
        reasonButton.setOnClickListener(v -> {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Důvod absence")
                    .setItems(reasonLabels, (dialog, which) -> {
                        selectedReason[0] = reasonPhrases[which];
                        reasonButton.setText(reasonLabels[which] + " ▾");
                        updateTemplateIfUntouched[0].run();
                    })
                    .show();
        });
        refreshTemplate.setOnClickListener(v -> updateTemplate[0].run());

        dialogAction(d, "Zrušit", false, d.dialog::dismiss);
        final TextView[] sendButton = new TextView[1];
        sendButton[0] = dialogAction(d, "Odeslat omluvenku", true, () -> {
            String textValue = message.getText().toString().trim();
            if (textValue.isEmpty()) {
                message.setError("Doplň text omluvenky.");
                return;
            }
            if (parentName.getText().toString().trim().isEmpty()) {
                parentName.setError("Doplň jméno rodiče do podpisu.");
                return;
            }
            if (toDate[0].compareTo(fromDate[0]) < 0) {
                Toast.makeText(this, "Datum Do nesmí být před datem Od.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!allDay[0] && (startHours.isEmpty() || endHours.isEmpty())) {
                Toast.makeText(this, "Pro vybraná data nejsou dostupné časy vyučování.", Toast.LENGTH_LONG).show();
                return;
            }
            if (!allDay[0] && fromDate[0].equals(toDate[0])
                    && endHourIndex[0] < startHourIndex[0]) {
                Toast.makeText(this, "Koncová hodina nesmí být před počáteční hodinou.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!allDay[0] && (startHourIndex[0] < 0 || endHourIndex[0] < 0
                    || startHourIndex[0] >= startHours.size()
                    || endHourIndex[0] >= endHours.size())) {
                Toast.makeText(this, "Zvolené hodiny už neodpovídají načtenému rozvrhu. Vyber je znovu.", Toast.LENGTH_LONG).show();
                return;
            }

            JSONObject startHour = allDay[0] ? null : startHours.get(startHourIndex[0]);
            JSONObject endHour = allDay[0] ? null : endHours.get(endHourIndex[0]);
            String recipientLabel = "Třídní učitel (automatický příjemce Komens)";
            String periodLabel = allDay[0]
                    ? (fromDate[0].equals(toDate[0]) ? displayIsoDate(fromDate[0])
                        : displayIsoDate(fromDate[0]) + " až " + displayIsoDate(toDate[0]))
                    : (displayIsoDate(fromDate[0]) + " – "
                        + apologyHourLabel(startHour, startHourIndex[0]) + " až "
                        + displayIsoDate(toDate[0]) + " – "
                        + apologyHourLabel(endHour, endHourIndex[0]));
            String preview = "Příjemce: " + recipientLabel
                    + "\nObdobí: " + periodLabel
                    + "\nPotvrď, že údaje i text omluvenky souhlasí:\n\n" + textValue;
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Zkontrolovat omluvenku")
                    .setMessage(preview)
                    .setNegativeButton("Zpět k úpravám", null)
                    .setPositiveButton("Potvrdit a odeslat", (confirmDialog, which) -> {
                        if (prefs != null) {
                            SecurePreferences.putString(this, prefs, parentSignaturePreferenceKey(),
                                    parentName.getText().toString().trim());
                        }
                        sendAbsenceApology(target, fromDate[0], toDate[0], textValue,
                                allDay[0], startHour, endHour, d, sendButton[0]);
                    })
                    .show();
        });
        d.dialog.show();
        configureKeyboardAwareApologyForm(d, childName, parentName, message);
    }

    private TextView createDateSelectionButton(String value) {
        TextView button = text(value, 15, textColor, true);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(dp(13), dp(12), dp(13), dp(12));
        button.setBackground(round(fieldColor, borderColor, 12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(5);
        params.bottomMargin = dp(4);
        button.setLayoutParams(params);
        return button;
    }

    private void showApologyDatePicker(
            TextView button, String label, String[] selectedDate,
            String[] otherDate, TextView otherButton, boolean isStart,
            Runnable onDateChanged) {
        int year = Integer.parseInt(selectedDate[0].substring(0, 4));
        int month = Integer.parseInt(selectedDate[0].substring(5, 7)) - 1;
        int day = Integer.parseInt(selectedDate[0].substring(8, 10));
        DatePickerDialog picker = new DatePickerDialog(this,
                (view, selectedYear, selectedMonth, selectedDay) -> {
                    selectedDate[0] = String.format(Locale.US, "%04d-%02d-%02d",
                            selectedYear, selectedMonth + 1, selectedDay);
                    if (isStart && otherDate[0].compareTo(selectedDate[0]) < 0) {
                        otherDate[0] = selectedDate[0];
                        otherButton.setText(displayIsoDate(otherDate[0]));
                    } else if (!isStart && otherDate[0].compareTo(selectedDate[0]) > 0) {
                        otherDate[0] = selectedDate[0];
                        otherButton.setText(displayIsoDate(otherDate[0]));
                    }
                    button.setText(displayIsoDate(selectedDate[0]));
                    if (onDateChanged != null) onDateChanged.run();
                }, year, month, day);
        picker.show();
    }

    private String isoDateTimeForAbsence(String isoDate, boolean endOfDay) throws Exception {
        SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        parser.setLenient(false);
        Date date = parser.parse(isoDate);
        if (date == null) throw new Exception("Neplatné datum omluvenky.");
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.setTime(date);
        calendar.set(java.util.Calendar.HOUR_OF_DAY, endOfDay ? 23 : 0);
        calendar.set(java.util.Calendar.MINUTE, endOfDay ? 59 : 0);
        calendar.set(java.util.Calendar.SECOND, endOfDay ? 59 : 0);
        calendar.set(java.util.Calendar.MILLISECOND, 0);
        return formatAbsenceCalendar(calendar);
    }

    private String isoDateTimeForAbsenceAt(String isoDate, String time) throws Exception {
        SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        parser.setLenient(false);
        Date date = parser.parse(isoDate);
        if (date == null) throw new Exception("Neplatné datum omluvenky.");
        int minutes = timeToMinutes(normalizeTimetableTime(time));
        if (minutes == Integer.MAX_VALUE) throw new Exception("Čas vyučovací hodiny není platný.");
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.setTime(date);
        calendar.set(java.util.Calendar.HOUR_OF_DAY, minutes / 60);
        calendar.set(java.util.Calendar.MINUTE, minutes % 60);
        calendar.set(java.util.Calendar.SECOND, 0);
        calendar.set(java.util.Calendar.MILLISECOND, 0);
        return formatAbsenceCalendar(calendar);
    }

    private String formatAbsenceCalendar(java.util.Calendar calendar) {
        int offsetMinutes = calendar.getTimeZone().getOffset(calendar.getTimeInMillis()) / 60000;
        int absoluteOffset = Math.abs(offsetMinutes);
        String offset = String.format(Locale.US, "%s%02d:%02d",
                offsetMinutes >= 0 ? "+" : "-", absoluteOffset / 60, absoluteOffset % 60);
        SimpleDateFormat local = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        return local.format(calendar.getTime()) + offset;
    }

    private void sendAbsenceApology(
            ApologyTarget target, String fromDate, String toDate, String message,
            boolean allDay, JSONObject startHour, JSONObject endHour,
            StyledDialog dialog, TextView sendButton) {
        if (sendButton != null) {
            sendButton.setEnabled(false);
            sendButton.setText("Odesílám…");
        }
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                JSONObject payload = new JSONObject();
                payload.put("MessageType", "OMLUVENKA");
                payload.put("Title", "");
                payload.put("Text", message);
                payload.put("RecipientType", target.recipientType);
                JSONArray recipients = new JSONArray();
                recipients.put(target.recipientId);
                payload.put("Recipients", recipients);
                payload.put("Lifetime", JSONObject.NULL);
                String dateFrom = allDay
                        ? isoDateTimeForAbsence(fromDate, false)
                        : isoDateTimeForAbsenceAt(fromDate, startHour.optString("BeginTime", ""));
                String dateTo = allDay
                        ? isoDateTimeForAbsence(toDate, true)
                        : isoDateTimeForAbsenceAt(toDate, endHour.optString("EndTime", ""));
                payload.put("DateFrom", dateFrom);
                payload.put("DateTo", dateTo);
                payload.put("PreviousMessageId", JSONObject.NULL);
                payload.put("CopyForClassTeacher", false);
                payload.put("CopyForParent", false);
                payload.put("EmailNotification", false);
                payload.put("SendAsDirector", false);
                payload.put("RequireConfirmation", true);
                payload.put("TypeOfRatingId", JSONObject.NULL);
                payload.put("Scale", JSONObject.NULL);
                payload.put("Attachments", new JSONArray());
                payload.put("DraftDate", JSONObject.NULL);

                android.util.Log.i("Apology", demoMode
                        ? "Demo: omluvenka se uloží jen do ukázkové historie."
                        : "Odesílám omluvenku školnímu serveru.");
                JSONObject response = requestJsonPayload(
                        "POST", baseUrl() + "/api/3/komens/message", access, payload);
                String serverMessage = response.optString("Message", "").trim();
                markSuccessfulUpdate();
                runOnUiThread(() -> {
                    if (dialog != null && dialog.dialog.isShowing()) dialog.dialog.dismiss();
                    if (!serverMessage.isEmpty()) {
                        Toast.makeText(this, serverMessage, Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this,
                                "Omluvenka byla odeslána třídnímu učiteli.", Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                android.util.Log.e("Apology", "Odeslání omluvenky selhalo.", e);
                runOnUiThread(() -> {
                    if (sendButton != null) {
                        sendButton.setEnabled(true);
                        sendButton.setText("Odeslat omluvenku");
                    }
                    Toast.makeText(this,
                            "Omluvenku se nepodařilo odeslat: "
                                    + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void showLoginDialog(String error) {
        showLoginDialog(error, null);
    }

    /**
     * Přihlášení účtu Bakalářů.
     * - bez aktivního účtu: první přihlášení (s možností demo režimu),
     * - s aktivním účtem: přidání dalšího účtu – stávající účty se nemění ani neodhlašují,
     * - reauth != null: nové přihlášení účtu, jehož relace vypršela.
     * Heslo se odešle jen na zvolený školní server a nikam se neukládá.
     */
    private void showLoginDialog(String error, AccountRegistry.Account reauth) {
        setTimetableFullWidth(false);
        final boolean adding = reauth == null && account != null;
        StyledDialog d = makeStyledDialog(reauth != null ? "Přihlásit se znovu"
                : adding ? "Přidat účet" : "Přihlášení do Bakalářů");

        if (error != null) {
            d.body.addView(text(error, 13, Color.RED, false));
        }

        if (reauth != null) {
            d.body.addView(text(
                    "Zadej heslo k tomuto účtu. Ostatní účty zůstávají přihlášené.",
                    12, secondaryColor, false));
        } else if (adding) {
            d.body.addView(text(
                    "Nový účet se přidá k těm, které už máš. Mezi účty pak přepínáš v Nastavení → Změnit účet.",
                    12, secondaryColor, false));
        }
        if (reauth == null) {
            d.body.addView(text(
                    "Nejprve vyber město a školu. Školu můžeš hledat i jen podle části názvu.",
                    12, secondaryColor, false));
        }

        final String existingServer;
        final String existingSchoolName;
        if (reauth != null) {
            existingServer = reauth.server;
            existingSchoolName = reauth.schoolName.isEmpty() ? "Školní server" : reauth.schoolName;
        } else if (account == null) {
            // První přihlášení: nabídneme dříve uloženou školu (např. po odhlášení ve verzi 1.0.1).
            existingServer = prefs.contains(SERVER_KEY) ? baseUrl() : "";
            existingSchoolName = prefs.getString(SCHOOL_NAME_KEY,
                    existingServer.isEmpty() ? "" : "Dříve nastavená škola");
        } else {
            existingServer = "";
            existingSchoolName = "";
        }
        final String[] selectedServer = {existingServer};
        final String[] selectedSchool = {existingSchoolName};

        TextView selectedSchoolInfo = text(
                selectedServer[0].isEmpty()
                        ? "Škola zatím není vybrána."
                        : selectedSchool[0] + "\n" + selectedServer[0],
                13, secondaryColor, false);
        selectedSchoolInfo.setPadding(0, dp(8), 0, dp(4));
        d.body.addView(selectedSchoolInfo);

        if (reauth == null) {
            TextView chooseSchool = actionText("Vyhledat školu podle města");
            d.body.addView(chooseSchool);
            chooseSchool.setOnClickListener(v -> showSchoolDirectoryPicker(
                    selectedServer[0], (schoolName, address) -> {
                        selectedServer[0] = address;
                        selectedSchool[0] = schoolName;
                        selectedSchoolInfo.setText(schoolName + "\n" + address);
                    }));
        }

        EditText user = input("Uživatelské jméno");
        if (reauth != null) {
            user.setText(reauth.username);
            user.setEnabled(reauth.username.isEmpty());
        } else if (account == null) {
            user.setText(SecurePreferences.getString(this, prefs, USER_KEY, ""));
        }
        d.body.addView(user);

        EditText password = input("Heslo");
        password.setInputType(
                InputType.TYPE_CLASS_TEXT |
                        InputType.TYPE_TEXT_VARIATION_PASSWORD);
        d.body.addView(password);

        d.body.addView(text(
                "Přihlašovací údaje zadávej pouze do aplikace. Adresa školy se vybírá z veřejného katalogu Bakalářů; případně ji můžeš zadat ručně.",
                12, secondaryColor, false));

        if (reauth == null && !demoMode) {
            TextView tryDemo = actionText("Vyzkoušet aplikaci bez přihlášení");
            tryDemo.setContentDescription("Vyzkoušet aplikaci bez přihlášení – demo režim s ukázkovými daty");
            LinearLayout.LayoutParams demoParams = new LinearLayout.LayoutParams(-2, -2);
            demoParams.topMargin = dp(12);
            d.body.addView(tryDemo, demoParams);
            d.body.addView(text("Demo režim ukáže všechny funkce na smyšlených datech. "
                    + "Nic se nepřihlašuje ani neodesílá.", 12, secondaryColor, false));
            tryDemo.setOnClickListener(v -> {
                d.dialog.dismiss();
                enterDemoMode();
            });
        }

        dialogAction(d, "Zrušit", false, d.dialog::dismiss);

        final TextView[] submit = new TextView[1];
        submit[0] = dialogAction(d, "Přihlásit se", true, () -> {
            String username = user.getText().toString().trim();
            String pass = password.getText().toString();
            final String address;

            try {
                if (selectedServer[0] == null || selectedServer[0].trim().isEmpty()) {
                    Toast.makeText(this,
                            "Nejprve vyber školu nebo zadej její adresu ručně.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                address = normalizeServer(selectedServer[0]);
            } catch (Exception e) {
                Toast.makeText(this, "Adresa školního serveru není platná.",
                        Toast.LENGTH_LONG).show();
                return;
            }

            if (username.isEmpty() || pass.isEmpty()) {
                Toast.makeText(this,
                        "Vyplň uživatelské jméno i heslo.",
                        Toast.LENGTH_SHORT).show();
                return;
            }

            final String schoolName = selectedSchool[0] == null || selectedSchool[0].trim().isEmpty()
                    ? "Vlastní server" : selectedSchool[0].trim();
            submit[0].setEnabled(false);
            submit[0].setText("Přihlašuji…");

            executor.execute(() -> {
                try {
                    JSONObject auth = requestTokenFor(address,
                            "grant_type=password&username="
                                    + enc(username)
                                    + "&password=" + enc(pass));

                    String access = auth.optString("access_token", "");
                    String token = auth.optString("refresh_token", "");
                    if (access.isEmpty() || token.isEmpty()) {
                        throw new Exception("Server nevrátil přihlašovací token.");
                    }

                    final AccountRegistry.Account saved = saveLoggedInAccount(
                            address, username, schoolName, token);

                    runOnUiThread(() -> {
                        d.dialog.dismiss();
                        Toast.makeText(this,
                                "Přihlášeno: " + saved.username,
                                Toast.LENGTH_SHORT).show();
                        restartForAccountSwitch();
                    });

                } catch (Exception e) {
                    runOnUiThread(() -> {
                        submit[0].setEnabled(true);
                        submit[0].setText("Přihlásit se");

                        Toast.makeText(this,
                                "Přihlášení se nezdařilo: "
                                        + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                    });
                }
            });
        });

        d.dialog.show();
    }

    /**
     * Uloží úspěšně přihlášený účet do jeho vlastního úložiště a nastaví ho jako aktivní.
     * Nový účet dostane vlastní soubor a klíče; jiné účty se nepřepisují ani neodhlašují.
     */
    private AccountRegistry.Account saveLoggedInAccount(
            String address, String username, String schoolName, String token) throws Exception {
        AccountRegistry registry = AccountStore.load(this);
        AccountRegistry.Account saved = registry.upsert(address, username, schoolName,
                AccountStore.isLegacyStorageFree(this, registry), System.currentTimeMillis());
        SharedPreferences target = AccountStore.prefs(this, saved);

        SharedPreferences.Editor editor = target.edit()
                .putString(SERVER_KEY, address)
                .putString(SCHOOL_NAME_KEY, schoolName);
        if (!target.contains(DARK_KEY) && target != prefs) {
            // Nový účet převezme vzhled, na který je uživatel zvyklý.
            editor.putBoolean(DARK_KEY, dark).putFloat(SCALE_KEY, uiScale);
        }
        if (!editor.commit()) throw new java.io.IOException("Účet se nepodařilo uložit.");

        synchronized (AUTH_TOKEN_LOCK) {
            AccountStore.writeToken(target, saved.tokenKeyAlias, token);
        }
        if (!SecurePreferences.putString(this, target, USER_KEY, username)) {
            throw new java.io.IOException("Účet se nepodařilo bezpečně uložit.");
        }
        registry.setActive(saved.id);
        if (!AccountStore.save(this, registry)) {
            throw new java.io.IOException("Seznam účtů se nepodařilo uložit.");
        }
        return saved;
    }

    /**
     * School selector backed by the public Bakaláři directory.
     * The user chooses a municipality first, then searches school names by any
     * accent-insensitive fragments. A manual HTTPS URL remains available as fallback.
     */
    private void showSchoolDirectoryPicker(
            String currentAddress,
            java.util.function.BiConsumer<String, String> onSelected) {

        StyledDialog picker = makeStyledDialog("Vybrat školu");
        picker.body.addView(text(
                "1. Vyber město.  2. Napiš libovolnou část názvu školy, například „panska“ nebo „masna“.",
                12, secondaryColor, false));

        EditText cityInput = input("Vyhledat město nebo obec");
        picker.body.addView(cityInput);
        TextView cityStatus = text("Načítám seznam měst…", 12, secondaryColor, false);
        picker.body.addView(cityStatus);

        LinearLayout cityResults = new LinearLayout(this);
        cityResults.setOrientation(LinearLayout.VERTICAL);
        ScrollView cityResultsScroll = new ScrollView(this);
        cityResultsScroll.setFillViewport(false);
        cityResultsScroll.setVerticalScrollBarEnabled(true);
        cityResultsScroll.addView(cityResults,
                new ScrollView.LayoutParams(-1, -2));
        cityResultsScroll.setVisibility(View.GONE);
        picker.body.addView(cityResultsScroll,
                new LinearLayout.LayoutParams(-1, dp(150)));

        EditText schoolInput = input("Část názvu školy, např. panska");
        schoolInput.setEnabled(false);
        picker.body.addView(schoolInput);
        TextView schoolStatus = text("Nejprve vyber město.", 12, secondaryColor, false);
        picker.body.addView(schoolStatus);

        LinearLayout schoolResults = new LinearLayout(this);
        schoolResults.setOrientation(LinearLayout.VERTICAL);
        ScrollView schoolResultsScroll = new ScrollView(this);
        schoolResultsScroll.setFillViewport(false);
        schoolResultsScroll.setVerticalScrollBarEnabled(true);
        schoolResultsScroll.addView(schoolResults,
                new ScrollView.LayoutParams(-1, -2));
        schoolResultsScroll.setVisibility(View.GONE);
        picker.body.addView(schoolResultsScroll,
                new LinearLayout.LayoutParams(-1, dp(190)));

        TextView manualToggle = actionText("Nenalezl/a jsi školu? Zadat adresu ručně");
        picker.body.addView(manualToggle);
        LinearLayout manualPanel = new LinearLayout(this);
        manualPanel.setOrientation(LinearLayout.VERTICAL);
        manualPanel.setVisibility(View.GONE);
        EditText manualUrl = input("https://adresa-skoly.cz");
        manualPanel.addView(manualUrl);
        TextView manualHint = text(
                "Použij úplnou HTTPS adresu školního webu Bakalářů, bez /login.aspx.",
                11, secondaryColor, false);
        manualPanel.addView(manualHint);
        TextView applyManual = actionText("Použít tuto adresu");
        manualPanel.addView(applyManual);
        picker.body.addView(manualPanel);

        if (currentAddress != null && !currentAddress.trim().isEmpty()) {
            TextView current = text("Aktuální adresa: " + currentAddress,
                    11, secondaryColor, false);
            current.setPadding(0, dp(6), 0, 0);
            picker.body.addView(current);
            TextView useCurrent = actionText("Použít aktuální adresu");
            picker.body.addView(useCurrent);
            useCurrent.setOnClickListener(v -> {
                try {
                    String normalized = normalizeServer(currentAddress);
                    String currentSchoolName = prefs.getString(
                            SCHOOL_NAME_KEY, "Aktuální škola");
                    picker.dialog.dismiss();
                    onSelected.accept(currentSchoolName, normalized);
                } catch (Exception ex) {
                    Toast.makeText(this, "Aktuální adresa není platná.",
                            Toast.LENGTH_SHORT).show();
                }
            });
        }

        final ArrayList<String> municipalities = new ArrayList<>();
        final ArrayList<JSONObject> schools = new ArrayList<>();
        final String[] selectedCity = {null};
        final int[] schoolRequestGeneration = {0};
        final boolean[] manualExpanded = {false};

        Runnable renderCities = () -> {
            cityResults.removeAllViews();
            String query = cityInput.getText().toString().trim();
            if (query.isEmpty()) {
                cityResultsScroll.setVisibility(View.GONE);
                cityStatus.setText("Začni psát název města nebo obce.");
                return;
            }

            int shown = 0;
            int matched = 0;
            for (String municipality : municipalities) {
                if (!SchoolSearchMatcher.matches(municipality, query)) continue;
                matched++;
                if (shown >= 20) continue;
                cityResults.addView(directoryChoice(
                        municipality, "Vybrat město", () -> {
                            selectedCity[0] = municipality;
                            cityInput.setText(municipality);
                            cityResultsScroll.setVisibility(View.GONE);
                            cityStatus.setText("Vybrané město: " + municipality);
                            schools.clear();
                            schoolInput.setEnabled(false);
                            schoolInput.setText("");
                            schoolResults.removeAllViews();
                            schoolResultsScroll.setVisibility(View.GONE);
                            schoolStatus.setText("Načítám školy pro „" + municipality + "“…");
                            int generation = ++schoolRequestGeneration[0];
                            executor.execute(() -> {
                                try {
                                    String lookupCity = municipality;
                                    int dot = lookupCity.indexOf('.');
                                    if (dot >= 0) lookupCity = lookupCity.substring(0, dot);
                                    String address = "https://sluzby.bakalari.cz/api/v1/municipality/"
                                            + Uri.encode(lookupCity);
                                    JSONObject cityResponse = new JSONObject(
                                            fetchSchoolDirectoryResponse(address));
                                    JSONArray schoolArray = cityResponse.optJSONArray("schools");
                                    ArrayList<JSONObject> loadedSchools = new ArrayList<>();
                                    if (schoolArray != null) {
                                        for (int i = 0; i < schoolArray.length(); i++) {
                                            JSONObject item = schoolArray.optJSONObject(i);
                                            if (item == null) continue;
                                            String name = item.optString("name", "").trim();
                                            String url = item.optString("schoolUrl", "").trim();
                                            if (name.isEmpty() || url.isEmpty()) continue;
                                            try {
                                                normalizeServer(url);
                                                loadedSchools.add(item);
                                            } catch (Exception invalidUrl) {
                                                android.util.Log.w("SchoolDirectory",
                                                        "Katalog vrátil neplatnou adresu školy: " + name);
                                            }
                                        }
                                    }
                                    runOnUiThread(() -> {
                                        if (!picker.dialog.isShowing()
                                                || generation != schoolRequestGeneration[0]) return;
                                        schools.clear();
                                        schools.addAll(loadedSchools);
                                        schoolInput.setEnabled(true);
                                        schoolStatus.setText(loadedSchools.size()
                                                + " škol v katalogu. Napiš část názvu školy.");
                                        schoolInput.requestFocus();
                                    });
                                } catch (Exception ex) {
                                    runOnUiThread(() -> {
                                        if (!picker.dialog.isShowing()
                                                || generation != schoolRequestGeneration[0]) return;
                                        schoolInput.setEnabled(false);
                                        schoolStatus.setText("Seznam škol se nepodařilo načíst. Zkus to znovu nebo zadej adresu ručně.");
                                        Toast.makeText(this,
                                                "Katalog škol není dostupný: " + ex.getMessage(),
                                                Toast.LENGTH_LONG).show();
                                    });
                                }
                            });
                        }));
                shown++;
            }

            cityResultsScroll.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
            if (matched == 0) {
                cityStatus.setText("Město se nenašlo. Zkus jinou část názvu nebo zadej adresu ručně.");
            } else if (matched > shown) {
                cityStatus.setText("Nalezeno " + matched + " měst. Zobrazeno prvních " + shown + ". Upřesni hledání.");
            } else {
                cityStatus.setText("Nalezeno " + matched + " měst. Vyber jedno ze seznamu.");
            }
        };

        Runnable renderSchools = () -> {
            schoolResults.removeAllViews();
            String query = schoolInput.getText().toString().trim();
            if (selectedCity[0] == null) {
                schoolResultsScroll.setVisibility(View.GONE);
                return;
            }
            if (query.isEmpty()) {
                schoolResultsScroll.setVisibility(View.GONE);
                schoolStatus.setText(schools.isEmpty()
                        ? "V tomto městě nejsou dostupné žádné školy v katalogu."
                        : schools.size() + " škol v katalogu. Napiš část názvu školy.");
                return;
            }

            ArrayList<JSONObject> matches = new ArrayList<>();
            for (JSONObject school : schools) {
                if (SchoolSearchMatcher.matches(school.optString("name", ""), query)) {
                    matches.add(school);
                }
            }
            final String normalizedQuery = SchoolSearchMatcher.normalize(query);
            Collections.sort(matches, (first, second) -> {
                String firstName = SchoolSearchMatcher.normalize(first.optString("name", ""));
                String secondName = SchoolSearchMatcher.normalize(second.optString("name", ""));
                int firstRank = firstName.equals(normalizedQuery) ? 0
                        : firstName.startsWith(normalizedQuery) ? 1 : 2;
                int secondRank = secondName.equals(normalizedQuery) ? 0
                        : secondName.startsWith(normalizedQuery) ? 1 : 2;
                if (firstRank != secondRank) return Integer.compare(firstRank, secondRank);
                return firstName.compareTo(secondName);
            });
            int shown = Math.min(20, matches.size());
            for (int i = 0; i < shown; i++) {
                JSONObject school = matches.get(i);
                String name = school.optString("name", "Škola");
                String rawUrl = school.optString("schoolUrl", "");
                String safeUrl = rawUrl;
                try { safeUrl = normalizeServer(rawUrl); } catch (Exception ignored) { }
                final String schoolName = name;
                final String schoolUrl = safeUrl;
                schoolResults.addView(directoryChoice(
                        schoolName, schoolUrl, () -> {
                            try {
                                String normalized = normalizeServer(schoolUrl);
                                picker.dialog.dismiss();
                                onSelected.accept(schoolName, normalized);
                            } catch (Exception ex) {
                                Toast.makeText(this, "Adresa školy z katalogu není platná.",
                                        Toast.LENGTH_LONG).show();
                            }
                        }));
            }
            schoolResultsScroll.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
            if (matches.isEmpty()) {
                schoolStatus.setText("Žádná škola neodpovídá. Zkus kratší část názvu nebo zadej adresu ručně.");
            } else if (matches.size() > shown) {
                schoolStatus.setText("Nalezeno " + matches.size() + " škol. Zobrazeno prvních " + shown + ". Upřesni hledání.");
            } else {
                schoolStatus.setText("Nalezeno " + matches.size() + " škol. Vyber správnou školu.");
            }
        };

        cityInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable value) {
                String query = value == null ? "" : value.toString().trim();
                if (selectedCity[0] != null && !query.equals(selectedCity[0])) {
                    selectedCity[0] = null;
                    schoolRequestGeneration[0]++;
                    schools.clear();
                    schoolInput.setEnabled(false);
                    schoolInput.setText("");
                    schoolStatus.setText("Nejprve vyber město.");
                    schoolResults.removeAllViews();
                    schoolResultsScroll.setVisibility(View.GONE);
                }
                if (selectedCity[0] == null) renderCities.run();
            }
        });

        schoolInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable value) {
                renderSchools.run();
            }
        });

        manualToggle.setOnClickListener(v -> {
            manualExpanded[0] = !manualExpanded[0];
            manualPanel.setVisibility(manualExpanded[0] ? View.VISIBLE : View.GONE);
            manualToggle.setText(manualExpanded[0]
                    ? "Zavřít ruční zadání adresy"
                    : "Nenalezl/a jsi školu? Zadat adresu ručně");
            if (manualExpanded[0]) {
                manualUrl.setText(currentAddress == null ? "" : currentAddress);
                manualUrl.requestFocus();
            }
        });

        applyManual.setOnClickListener(v -> {
            try {
                String normalized = normalizeServer(manualUrl.getText().toString());
                picker.dialog.dismiss();
                onSelected.accept("Vlastní adresa", normalized);
            } catch (Exception ex) {
                manualUrl.setError("Zadej platnou HTTPS adresu školy.");
            }
        });

        dialogAction(picker, "Zavřít", false, picker.dialog::dismiss);
        picker.dialog.show();

        executor.execute(() -> {
            try {
                JSONArray response = new JSONArray(fetchSchoolDirectoryResponse(
                        "https://sluzby.bakalari.cz/api/v1/municipality"));
                ArrayList<String> loadedMunicipalities = new ArrayList<>();
                for (int i = 0; i < response.length(); i++) {
                    JSONObject item = response.optJSONObject(i);
                    if (item == null) continue;
                    String name = item.optString("name", "").trim();
                    if (!name.isEmpty()) loadedMunicipalities.add(name);
                }
                Collections.sort(loadedMunicipalities,
                        (a, b) -> a.compareToIgnoreCase(b));
                runOnUiThread(() -> {
                    if (!picker.dialog.isShowing()) return;
                    municipalities.clear();
                    municipalities.addAll(loadedMunicipalities);
                    cityStatus.setText("Seznam měst načten. Začni psát název města.");
                    if (!cityInput.getText().toString().trim().isEmpty()) renderCities.run();
                });
            } catch (Exception ex) {
                runOnUiThread(() -> {
                    if (!picker.dialog.isShowing()) return;
                    cityStatus.setText("Katalog měst není dostupný. Můžeš zadat adresu ručně.");
                    android.util.Log.w("SchoolDirectory", "Nepodařilo se načíst seznam měst.", ex);
                });
            }
        });
    }

    private View directoryChoice(String title, String subtitle, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(9), dp(12), dp(9));
        row.setBackground(round(fieldColor, borderColor, 12));
        row.setClickable(true);
        row.setFocusable(true);

        TextView titleView = text(title, 14, textColor, true);
        TextView subtitleView = text(subtitle, 11, secondaryColor, false);
        row.addView(titleView);
        row.addView(subtitleView);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(4);
        params.bottomMargin = dp(4);
        row.setLayoutParams(params);
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private String fetchSchoolDirectoryResponse(String address) throws Exception {
        // Katalog škol je veřejný a potřebuje ho i přidání účtu z demo režimu.
        HttpURLConnection connection = openSecureConnectionNetwork(address);
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "MojeZnamky/1.8");
        try {
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            StringBuilder response = new StringBuilder();
            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) response.append(line);
                }
            }
            if (status < 200 || status >= 300) {
                throw new Exception("Katalog škol vrátil HTTP " + status + ".");
            }
            if (response.length() == 0) {
                throw new Exception("Katalog škol vrátil prázdnou odpověď.");
            }
            return response.toString();
        } finally {
            connection.disconnect();
        }
    }

    private String baseUrl() {
        String server = prefs.getString(SERVER_KEY, DEFAULT_SERVER);

        if (server == null || server.trim().isEmpty()) {
            return DEFAULT_SERVER;
        }

        return trimSlash(server.trim());
    }

    private String trimSlash(String value) {
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    /** V demo režimu nesmí žádná data účtu odejít ze zařízení – pojistka pro všechny cesty. */
    private HttpURLConnection openSecureConnection(String address) throws Exception {
        if (demoMode) {
            throw new java.io.IOException("V demo režimu se nepřipojujeme ke školnímu serveru.");
        }
        return openSecureConnectionNetwork(address);
    }

    /** Creates only HTTPS connections and refuses implicit redirects that could leak Bearer tokens. */
    private HttpURLConnection openSecureConnectionNetwork(String address) throws Exception {
        URL url = new URL(address);
        if (!"https".equalsIgnoreCase(url.getProtocol())
                || url.getHost() == null || url.getHost().isEmpty()
                || url.getUserInfo() != null) {
            throw new SecurityException("Požadavek byl zablokován: povoleno je pouze HTTPS.");
        }
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        if (!(connection instanceof javax.net.ssl.HttpsURLConnection)) {
            connection.disconnect();
            throw new SecurityException("Spojení není zabezpečené HTTPS.");
        }
        connection.setInstanceFollowRedirects(false);
        return connection;
    }

    /** WebView smí načítat pouze HTTPS stránky stejného školního serveru. */
    private boolean isTrustedSchoolWebUrl(String address) {
        try {
            android.net.Uri candidate = android.net.Uri.parse(address);
            android.net.Uri configured = android.net.Uri.parse(baseUrl());
            String host = candidate.getHost();
            String configuredHost = configured.getHost();
            int candidatePort = candidate.getPort() == -1 ? 443 : candidate.getPort();
            int configuredPort = configured.getPort() == -1 ? 443 : configured.getPort();
            return "https".equalsIgnoreCase(candidate.getScheme())
                    && host != null && configuredHost != null
                    && candidate.getUserInfo() == null
                    && host.equalsIgnoreCase(configuredHost)
                    && candidatePort == configuredPort;
        } catch (Exception ignored) {
            return false;
        }
    }

    private String normalizeServer(String value) throws Exception {
        value = trimSlash(value.trim());

        if (value.isEmpty()) {
            throw new Exception("Prázdná adresa.");
        }

        String lowerValue = value.toLowerCase(Locale.ROOT);
        if (lowerValue.startsWith("http://")) {
            throw new Exception("Adresa školního serveru musí používat HTTPS.");
        }
        if (!lowerValue.startsWith("https://")) {
            value = "https://" + value;
        }

        android.net.Uri uri = android.net.Uri.parse(value);

        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new Exception("Adresa školního serveru musí používat HTTPS.");
        }
        if (uri.getHost() == null || uri.getHost().isEmpty()
                || uri.getUserInfo() != null || uri.getQuery() != null
                || uri.getFragment() != null) {
            throw new Exception("Neplatná adresa školního serveru.");
        }
        return value;
    }

    private JSONObject requestToken(String body) throws Exception {
        return requestTokenFor(baseUrl(), body);
    }

    /** Přihlášení/obnova tokenu na konkrétním serveru – vždy skutečná síť (i při přidání účtu z dema). */
    private JSONObject requestTokenFor(String server, String body) throws Exception {
        return requestJsonNetwork("POST", trimSlash(server) + "/api/login", null, "client_id=ANDR&" + body);
    }

    /** Obnoví přístupový token bezpečně i při souběžném načítání více stránek. */
    private String obtainAccessToken() throws Exception {
        if (demoMode) return DemoBackend.ACCESS_TOKEN;
        synchronized (AUTH_TOKEN_LOCK) {
            // Pozadí může mezitím obnovit a otočit refresh token. Vždy načti poslední uloženou verzi.
            String latestStoredToken = loadToken();
            if (latestStoredToken != null && !latestStoredToken.isEmpty()) {
                refreshToken = latestStoredToken;
            }
            String currentRefreshToken = refreshToken;
            if (currentRefreshToken == null || currentRefreshToken.isEmpty()) {
                throw new Exception("Nejsi přihlášený do Bakalářů.");
            }

            JSONObject auth;
            try {
                auth = requestToken(
                        "grant_type=refresh_token&refresh_token="
                                + enc(currentRefreshToken));
            } catch (Exception e) {
                if (AccountStore.isInvalidSessionError(e)) {
                    // Obnovovací token vypršel nebo byl odvolán: označíme účet a nabídneme
                    // nové přihlášení. Ostatní účty to nijak neovlivní.
                    prefs.edit().putBoolean(AccountStore.SESSION_INVALID_KEY, true).apply();
                    runOnUiThread(this::promptReloginOnce);
                    throw new Exception("Přihlášení k účtu vypršelo. Přihlas se znovu.");
                }
                throw e;
            }
            String access = auth.optString("access_token", "");
            String newRefreshToken = auth.optString(
                    "refresh_token", currentRefreshToken);

            if (access.isEmpty()) {
                throw new Exception("Server nevrátil přístupový token.");
            }

            refreshToken = newRefreshToken;
            saveToken(newRefreshToken);
            return access;
        }
    }

    /** Požadavek na API účtu; v demo režimu odpovídá lokální ukázkový server. */
    private JSONObject requestJson(
            String method,
            String address,
            String token,
            String body) throws Exception {
        if (demoMode) {
            // Svátky jsou veřejné kalendářní API bez údajů účtu (posílá se jen datum).
            if (address != null && address.startsWith("https://svatkyapi.cz/")) {
                return requestJsonNetwork(method, address, null, null);
            }
            return demoBackend.handle(method, address, body);
        }
        return requestJsonNetwork(method, address, token, body);
    }

    private JSONObject requestJsonNetwork(
            String method,
            String address,
            String token,
            String body) throws Exception {

        HttpURLConnection connection =
                openSecureConnectionNetwork(address);

        connection.setRequestMethod(method);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("Accept", "application/json");

        if (token != null) {
            connection.setRequestProperty(
                    "Authorization", "Bearer " + token);
        }

        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty(
                    "Content-Type",
                    "application/x-www-form-urlencoded; charset=UTF-8");

            try (OutputStream output = connection.getOutputStream()) {
                output.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }

        int code = connection.getResponseCode();

        InputStream stream =
                code >= 200 && code < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream();

        StringBuilder response = new StringBuilder();

        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            stream, StandardCharsets.UTF_8))) {
                String line;

                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }
        }

        connection.disconnect();

        if (code < 200 || code >= 300) {
            throw new Exception("HTTP " + code);
        }

        return new JSONObject(response.toString());
    }

    /** Pošle JSON tělo požadavku; používá se pro odeslání zprávy Komens. */
    private JSONObject requestJsonPayload(
            String method, String address, String token, JSONObject payload) throws Exception {
        if (demoMode) return demoBackend.handlePayload(method, address, payload);
        HttpURLConnection connection = openSecureConnection(address);
        connection.setRequestMethod(method);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        if (token != null) {
            connection.setRequestProperty("Authorization", "Bearer " + token);
        }
        if (payload != null) {
            connection.setDoOutput(true);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }
        }

        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 400
                ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder response = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
            }
        }
        connection.disconnect();
        if (code < 200 || code >= 300) {
            throw new Exception("HTTP " + code);
        }
        if (response.length() == 0) return new JSONObject();
        try {
            return new JSONObject(response.toString());
        } catch (Exception ignored) {
            JSONObject result = new JSONObject();
            result.put("Message", response.toString());
            return result;
        }
    }

    private void cacheAndDisplay(JSONObject response) {
        markSuccessfulUpdate();
        SecurePreferences.putString(this, prefs, CACHE_KEY, response.toString());

        runOnUiThread(() -> {
            try {
                parseMarks(response);
                if ("grades".equals(activePage)) {
                    showSubjects();
                }
            } catch (Exception e) {
                if ("grades".equals(activePage)) {
                    showMessage(
                            "Server vrátil neznámý formát známek.");
                }
            }
        });
    }

    private void parseMarks(JSONObject response) throws Exception {
        subjects.clear();

        JSONArray list = response.optJSONArray("Subjects");

        if (list == null) {
            throw new Exception("Chybí seznam předmětů.");
        }

        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;

            JSONObject data = item.optJSONObject("Subject");
            if (data == null) continue;

            Subject subject = new Subject();

            subject.name = safe(data, "Name");
            if (subject.name.isEmpty()) {
                subject.name = "Neznámý předmět";
            }

            subject.officialAverage = safe(item, "AverageText");

            if (subject.officialAverage.isEmpty()) {
                subject.officialAverage = safe(item, "Average");
            }

            JSONArray marks = item.optJSONArray("Marks");

            if (marks != null) {
                for (int j = 0; j < marks.length(); j++) {
                    JSONObject itemMark = marks.optJSONObject(j);
                    if (itemMark == null) continue;

                    Mark mark = new Mark();

                    mark.value = safe(itemMark, "MarkText");

                    if (mark.value.isEmpty()) {
                        mark.value = safe(itemMark, "Value");
                    }

                    if (mark.value.isEmpty()) {
                        mark.value = "?";
                    }

                    mark.caption = safe(itemMark, "Caption");
                    // Bakaláři API: Theme je volitelné téma/podtitulek konkrétní známky.
                    // TypeNote popisuje pouze druh hodnocení (např. písemná práce),
                    // Weight je váha a ani jedno z těchto polí sem nepatří.
                    mark.theme = safe(itemMark, "Theme");

                    mark.date = safe(itemMark, "MarkDate");

                    if (mark.date.isEmpty()) {
                        mark.date = safe(itemMark, "Date");
                    }
                    // Čas poslední úpravy známky na školním serveru
                    mark.editTime = parseBakalariTimestamp(
                            safe(itemMark, "EditDate")
                    );

                    mark.weight = itemMark.optDouble("Weight", 1);

                    if (mark.weight <= 0) {
                        mark.weight = 1;
                    }

                    mark.points = itemMark.optBoolean(
                            "IsPoints", false);

                    subject.marks.add(mark);
                }
            }

            loadLocalMarks(subject);
            subjects.add(subject);
        }
    }

    private String safe(JSONObject object, String key) {
        if (object == null
                || !object.has(key)
                || object.isNull(key)) {
            return "";
        }

        String value = object.optString(key, "").trim();

        if (value.equalsIgnoreCase("null")
                || value.equalsIgnoreCase("undefined")) {
            return "";
        }

        return value;
    }

    private void loadLocalMarks(Subject subject) {
        try {
            JSONObject root = new JSONObject(
                    SecurePreferences.getString(this, prefs, LOCAL_KEY, "{}"));

            JSONArray list = root.optJSONArray(subject.name);
            if (list == null) return;

            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null) continue;

                Mark mark = new Mark();

                mark.value = safe(item, "value");
                mark.caption = safe(item, "caption");
                mark.theme = safe(item, "theme");
                mark.date = safe(item, "date");
                mark.weight = item.optDouble("weight", 1);
                mark.local = true;
                subject.marks.add(mark);
            }
        } catch (Exception ignored) {
        }
    }

    private void addGradeModeSwitch() {
        // Přepínače známek mají vlastní pevnou výšku. Dříve jejich výška
        // závisela pouze na výšce textu a v některých velikostech písma / DPI
        // se první karta opticky tlačila do spodní části přepínačů.
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setMinimumHeight(dp(60));

        LinearLayout.LayoutParams rowParams =
                new LinearLayout.LayoutParams(-1, dp(60));
        rowParams.topMargin = dp(2);
        rowParams.bottomMargin = dp(24);
        subjectList.addView(row, rowParams);

        addGradeModeTab(row, "Nedávné známky", recentGradesMode, () -> {
            if (!recentGradesMode) {
                recentGradesMode = true;
                showSubjects();
            }
        });

        addGradeModeTab(row, "Podle předmětu", !recentGradesMode, () -> {
            if (recentGradesMode) {
                recentGradesMode = false;
                showSubjects();
            }
        });
    }

    /** Pevně vysoké tlačítko přepínače pro obrazovku Známky. */
    private void addGradeModeTab(
            LinearLayout row,
            String label,
            boolean selected,
            Runnable action) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setClickable(true);
        item.setFocusable(true);

        LinearLayout.LayoutParams itemParams =
                new LinearLayout.LayoutParams(0, dp(56), 1f);
        itemParams.leftMargin = dp(3);
        itemParams.rightMargin = dp(3);
        row.addView(item, itemParams);

        TextView title = text(label, 14,
                selected ? accentColor : textColor, selected);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(dp(6), 0, dp(6), 0);
        title.setBackground(round(
                selected ? Color.argb(24, Color.red(accentColor),
                        Color.green(accentColor), Color.blue(accentColor)) : cardColor,
                selected ? accentColor : borderColor,
                11));
        item.addView(title, new LinearLayout.LayoutParams(-1, dp(54)));
        item.setOnClickListener(v -> action.run());
    }

    private void renderRecentServerGrades() {
        String cached = SecurePreferences.getString(this, prefs, CACHE_KEY, null);

        if (cached == null || cached.isEmpty()) {
            subjectList.addView(text(
                    "Nejdřív načti známky ze školního serveru.",
                    14, secondaryColor, false
            ));
            return;
        }

        try {
            JSONObject root = new JSONObject(cached);
            JSONArray subjectsJson = root.optJSONArray("Subjects");
            ArrayList<JSONObject> recent = new ArrayList<>();

            if (subjectsJson != null) {
                for (int i = 0; i < subjectsJson.length(); i++) {
                    JSONObject subjectData = subjectsJson.optJSONObject(i);
                    if (subjectData == null) continue;

                    JSONObject subject = subjectData.optJSONObject("Subject");
                    String subjectName = subject == null
                            ? "Neznámý předmět"
                            : subject.optString("Name", "Neznámý předmět");
                    JSONArray marks = subjectData.optJSONArray("Marks");
                    if (marks == null) continue;

                    for (int j = 0; j < marks.length(); j++) {
                        JSONObject mark = marks.optJSONObject(j);
                        if (mark == null) continue;

                        String markDate = mark.optString("MarkDate", "");
                        String editDate = mark.optString("EditDate", "");
                        long editTime = parseBakalariTimestamp(editDate);
                        long markTime = parseBakalariTimestamp(markDate);

                        // Historicky ověřené chování: nedávné známky se řadí
                        // podle skutečného EditDate. MarkDate je pouze záloha
                        // pro záznamy, u kterých EditDate chybí.
                        long sortTime = editTime > 0L ? editTime : markTime;
                        String sortDate = "";
                        if (markDate.length() >= 10
                                && markDate.charAt(4) == '-'
                                && markDate.charAt(7) == '-') {
                            sortDate = markDate.substring(0, 10);
                        }

                        mark.put("_recentSubject", subjectName);
                        mark.put("_recentSortDate", sortDate);
                        mark.put("_recentEditTime", editTime);
                        mark.put("_recentMarkTime", markTime);
                        mark.put("_recentSortTime", sortTime);
                        recent.add(mark);
                    }
                }
            }

            // Nejnovější skutečný čas zadání/úpravy známky bude první.
            recent.sort((a, b) -> Long.compare(
                    b.optLong("_recentSortTime", -1L),
                    a.optLong("_recentSortTime", -1L)));

            if (recent.isEmpty()) {
                subjectList.addView(text(
                        "Žádné známky ze školního serveru.",
                        14, secondaryColor, false
                ));
                return;
            }

            for (JSONObject mark : recent) {
                String subjectName = mark.optString("_recentSubject", "Předmět");
                String rawDate = mark.optString("_recentSortDate", "");
                long editTime = mark.optLong("_recentEditTime", -1L);

                String displayDate;
                if (editTime > 0L) {
                    displayDate = new SimpleDateFormat(
                            "dd.MM.yyyy 'v' HH:mm", Locale.getDefault())
                            .format(new Date(editTime));
                } else if (rawDate.length() == 10) {
                    // Bez EditDate zobrazíme pouze datum. Nepřevádíme MarkDate
                    // na 00:00, protože to není skutečný čas zadání známky.
                    displayDate = rawDate.substring(8, 10) + "."
                            + rawDate.substring(5, 7) + "."
                            + rawDate.substring(0, 4);
                } else {
                    displayDate = "Datum neznámé";
                }

                long age = System.currentTimeMillis() - editTime;
                boolean isRecent = editTime > 0L
                        && age >= 0L
                        && age <= 24L * 60L * 60L * 1000L;

                String value = mark.optString("MarkText", "").trim();
                if (value.isEmpty()) value = mark.optString("PointsText", "").trim();
                if (value.isEmpty()) value = "—";

                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(14), dp(12), dp(14), dp(12));
                card.setBackground(round(cardColor, borderColor, 12));
                LinearLayout.LayoutParams cardParams =
                        new LinearLayout.LayoutParams(-1, -2);
                cardParams.bottomMargin = dp(9);
                subjectList.addView(card, cardParams);

                LinearLayout top = new LinearLayout(this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                card.addView(top);

                TextView name = text(subjectName, 15, textColor, true);
                top.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

                boolean pointsMark = mark.optBoolean("IsPoints", false);
                double markWeight = mark.has("Weight")
                        ? mark.optDouble("Weight", 1)
                        : mark.optDouble("weight", 1);
                if (markWeight <= 0 || Double.isNaN(markWeight)
                        || Double.isInfinite(markWeight)) markWeight = 1;

                TextView grade = text(
                        value,
                        gradeTextSizeForWeight(markWeight),
                        isRecent ? Color.rgb(229, 57, 53) : accentColor,
                        true);
                grade.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                grade.setIncludeFontPadding(false);
                grade.setMinWidth(dp(42));
                top.addView(grade);

                String weightText = pointsMark
                        ? "Bodová známka"
                        : "Váha: " + format(markWeight);
                String caption = mark.optString("Caption", "").trim();
                String theme = mark.optString("Theme", "").trim();

                if (!caption.isEmpty()) {
                    card.addView(text(caption, 13, textColor, true));
                }
                card.addView(text(
                        displayDate + "  •  " + weightText,
                        12, secondaryColor, false));
                if (!theme.isEmpty()) {
                    card.addView(text(theme, 11, secondaryColor, false));
                }
            }
        } catch (Exception e) {
            android.util.Log.e("RecentGrades", "Nepodařilo se zobrazit známky", e);
            subjectList.addView(text(
                    "Známky se nepodařilo načíst.",
                    14, secondaryColor, false
            ));
        }
    }

    private void openMessagesPage() {
        activePage = "messages";
        setTimetableFullWidth(false);
        if (mainTitle != null) mainTitle.setText("Zprávy");
        subjectList.removeAllViews();
        if (komensMessageCount(receivedMessagesData) > 0
                || komensMessageCount(noticeboardMessagesData) > 0) {
            renderMessagesPage();
        } else {
            addSemesterMessage("Načítám přijaté zprávy a nástěnku…");
        }

        // Starší zprávy načítáme souběžně s API/nástěnkou, aby se čekání nesčítalo.
        if (!receivedWebViewAttempted) {
            loadReceivedMessagesWebView();
        }

        executor.execute(() -> {
            final JSONObject[] result = new JSONObject[2];
            final String[] errors = new String[2];

            try {
                if (refreshToken == null || refreshToken.isEmpty()) {
                    throw new Exception("Nejsi přihlášený do Bakalářů.");
                }

                String access = obtainAccessToken();

                // Dokumentovaný endpoint nepoužívá parametry from/to.
                try {
                    result[0] = requestJson(
                            "POST",
                            baseUrl() + "/api/3/komens/messages/received",
                            access,
                            "");
                    JSONArray received = result[0].optJSONArray("Messages");
                    android.util.Log.d("KomensReceived", "API vrátilo "
                            + (received == null ? "neznámý počet" : received.length())
                            + " přijatých zpráv.");
                } catch (Exception e) {
                    errors[0] = e.getMessage();
                    result[0] = emptyKomensResponse();
                    android.util.Log.w("KomensReceived", "API přijatých zpráv selhalo", e);
                }

                try {
                    result[1] = requestJson(
                            "POST",
                            baseUrl() + "/api/3/komens/messages/noticeboard",
                            access,
                            "");
                } catch (Exception e) {
                    errors[1] = e.getMessage();
                    result[1] = emptyKomensResponse();
                }

                runOnUiThread(() -> {
                    boolean apiReturnedReceivedMessages = komensMessageCount(result[0]) > 0;
                    if (!apiReturnedReceivedMessages
                            && komensMessageCount(receivedMessagesData) > 0) {
                        result[0] = receivedMessagesData;
                    } else if (apiReturnedReceivedMessages) {
                        receivedMessagesFromWebHistory = false;
                    }
                    receivedMessagesData = result[0];
                    if (komensMessageCount(receivedMessagesData) > 0) {
                        SecurePreferences.putString(this, prefs, RECEIVED_MESSAGES_CACHE_KEY, receivedMessagesData.toString());
                    }
                    noticeboardMessagesData = result[1];
                    receivedMessagesError = errors[0];
                    noticeboardMessagesError = errors[1];

                    if ("messages".equals(activePage)) {
                        // Aktualizace seznamu nesmí vrátit stránku na starou pozici.
                        rerenderMessagesPreservingScroll();
                        restoreSavedScrollPosition();
                    }
                });
            } catch (Exception e) {
                android.util.Log.e("Komens", "Nepodařilo se načíst zprávy", e);
                runOnUiThread(() -> {
                    if (!"messages".equals(activePage)) return;
                    subjectList.removeAllViews();
                    addSemesterMessage("Zprávy se nepodařilo načíst: "
                            + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()));
                    TextView retry = actionText("Zkusit znovu");
                    LinearLayout.LayoutParams retryParams =
                            new LinearLayout.LayoutParams(-2, -2);
                    retryParams.topMargin = dp(12);
                    subjectList.addView(retry, retryParams);
                    retry.setOnClickListener(v -> openMessagesPage());
                });
            }
        });
    }

    /**
     * Načte starší zprávy z webové historie, ale WebView zůstane skryté.
     * JavaScript přečte jednotlivé položky z HTML a aplikace je vykreslí
     * stejnými nativními kartami jako zprávy z API.
     */
    private void loadReceivedMessagesWebView() {
        if (receivedWebViewLoading) return;
        if (demoMode) {
            // Demo zprávy přicházejí jen z ukázkového API; webová historie školy se neotevírá.
            receivedWebViewAttempted = true;
            return;
        }

        receivedWebViewAttempted = true;
        receivedWebViewLoading = true;
        receivedWebViewError = null;
        receivedWebViewExtractionAttempts = 0;
        receivedWebViewExtractionRunning = false;

        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                String tokenResponse = requestText(
                        "GET", baseUrl() + "/api/3/logintoken", access).trim();

                String loginToken = tokenResponse;
                try {
                    Object parsed = new org.json.JSONTokener(tokenResponse).nextValue();
                    if (parsed instanceof String) loginToken = (String) parsed;
                } catch (Exception ignored) {
                    // Některé servery vracejí token jako prostý text.
                }
                if (loginToken == null || loginToken.trim().isEmpty()) {
                    throw new Exception("Server nevrátil jednorázový přihlašovací token.");
                }

                String filterJson = "{\"Managers\":true,\"Teachers\":true,"
                        + "\"Parents\":true,\"ParentsOnlyMyClass\":false,"
                        + "\"ParentsOneStudent\":false,\"ParentStudentId\":null,"
                        + "\"Students\":true,\"StudentsOnlyMyClass\":false,"
                        + "\"OnlyOneClass\":false,\"ClassId\":null,"
                        + "\"OnlyOneStudent\":false,\"OnlyOneTeacher\":false,"
                        + "\"StudentId\":null,\"TeacherId\":null,\"Search\":\"\"}";
                String filter = URLEncoder.encode(filterJson, StandardCharsets.UTF_8.name());
                String returnPath = "next/komens.aspx?s=starsi&l=prijate&filter=" + filter;
                String encodedReturnPath = URLEncoder.encode(
                        returnPath, StandardCharsets.UTF_8.name());
                String encodedLoginToken = URLEncoder.encode(
                        loginToken.trim(), StandardCharsets.UTF_8.name());
                String loginUrl = baseUrl() + "/api/3/login/" + encodedLoginToken
                        + "?returnUrl=" + encodedReturnPath;

                runOnUiThread(() -> {
                    if (isFinishing()) {
                        receivedWebViewLoading = false;
                        return;
                    }

                    if (receivedMessagesWebView == null) {
                        receivedMessagesWebView = new WebView(MainActivity.this);
                        receivedMessagesWebView.setAlpha(0f);
                        receivedMessagesWebView.setVisibility(View.INVISIBLE);
                        // Tento WebView je pouze stroj na načtení HTML historie;
                        // nesmí získat fokus a posouvat viditelnou aplikaci.
                        receivedMessagesWebView.setSaveEnabled(false);
                        receivedMessagesWebView.setFocusable(false);
                        receivedMessagesWebView.setFocusableInTouchMode(false);
                        receivedMessagesWebView.setDescendantFocusability(
                                ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                        receivedMessagesWebView.clearFocus();
                        receivedMessagesWebView.setImportantForAccessibility(
                                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                        WebSettings messageSettings = receivedMessagesWebView.getSettings();
                        messageSettings.setJavaScriptEnabled(true); // Needed for Bakaláři Komens.
                        messageSettings.setDomStorageEnabled(true);
                        messageSettings.setLoadsImagesAutomatically(false);
                        messageSettings.setAllowFileAccess(false);
                        messageSettings.setAllowContentAccess(false);
                        messageSettings.setAllowFileAccessFromFileURLs(false);
                        messageSettings.setAllowUniversalAccessFromFileURLs(false);
                        messageSettings.setJavaScriptCanOpenWindowsAutomatically(false);
                        messageSettings.setSupportMultipleWindows(false);
                        messageSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                        if (android.os.Build.VERSION.SDK_INT >= 26) messageSettings.setSafeBrowsingEnabled(true);
                        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(
                                receivedMessagesWebView, false);
                        receivedMessagesWebView.setWebViewClient(new WebViewClient() {
                            @Override
                            public void onPageFinished(WebView view, String url) {
                                super.onPageFinished(view, url);
                                if (url != null && url.contains("komens.aspx")) {
                                    // Seznam je v HTML vykreslený serverem, takže není nutné
                                    // čekat další skoro sekundu po dokončení dokumentu.
                                    view.post(() -> extractReceivedMessagesFromPage(view));
                                }
                            }

                            // JavaScript a XHR/fetch zůstávají povolené na školním originu.
                            // Cizí originy blokujeme, aby nemohly číst obsah školní stránky.
                            // Velké statické obrázky a fonty parser zpráv nepotřebuje.
                            @Override
                            public boolean shouldOverrideUrlLoading(WebView view,
                                    android.webkit.WebResourceRequest request) {
                                if (request != null && !isTrustedSchoolWebUrl(request.getUrl().toString())) {
                                    android.util.Log.w("WebViewSecurity", "Zablokována navigace WebView mimo školní HTTPS server.");
                                    return true;
                                }
                                return false;
                            }

                            @Override
                            public android.webkit.WebResourceResponse shouldInterceptRequest(
                                    WebView view, android.webkit.WebResourceRequest request) {
                                if (request != null
                                        && !isTrustedSchoolWebUrl(request.getUrl().toString())) {
                                    return new android.webkit.WebResourceResponse(
                                            "text/plain", "UTF-8",
                                            new ByteArrayInputStream(new byte[0]));
                                }
                                return super.shouldInterceptRequest(view, request);
                            }

                            @Override
                            public void onReceivedSslError(WebView view,
                                    android.webkit.SslErrorHandler handler,
                                    android.net.http.SslError error) {
                                handler.cancel();
                                android.util.Log.w("WebViewSecurity", "Certifikát školního serveru nebyl ověřen; spojení zrušeno.");
                            }

                            @Override
                            public void onReceivedError(WebView view,
                                                        android.webkit.WebResourceRequest request,
                                                        android.webkit.WebResourceError error) {
                                super.onReceivedError(view, request, error);
                                if (request != null && request.isForMainFrame()
                                        && receivedWebViewLoading) {
                                    receivedWebViewLoading = false;
                                    receivedWebViewError = "Webovou historii se nepodařilo načíst.";
                                    if ("messages".equals(activePage) && messagesTab == 0) {
                                        renderMessagesPage();
                                    }
                                }
                            }
                        });

                        // Připojíme WebView mimo viditelnou plochu, aby mohl provést JavaScript.
                        View root = findViewById(android.R.id.content);
                        if (root instanceof ViewGroup) {
                            FrameLayout.LayoutParams hiddenParams =
                                    new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.START);
                            receivedMessagesWebView.setLayoutParams(hiddenParams);
                            ((ViewGroup) root).addView(receivedMessagesWebView, hiddenParams);
                        }
                    }

                    receivedMessagesWebView.loadUrl(loginUrl);
                });
            } catch (Exception e) {
                android.util.Log.w("KomensReceived", "Webová historie se nepodařila načíst", e);
                runOnUiThread(() -> {
                    receivedWebViewLoading = false;
                    receivedWebViewError = e.getMessage() == null
                            ? "Neznámá chyba při načítání historie." : e.getMessage();
                    if ("messages".equals(activePage) && messagesTab == 0) {
                        renderMessagesPage();
                    }
                });
            }
        });
    }

    /** Převede položky seznamu HTML na objekty zpráv, které kreslí nativní UI. */
    private void extractReceivedMessagesFromPage(WebView view) {
        if (!receivedWebViewLoading || receivedWebViewExtractionRunning || view == null) return;
        receivedWebViewExtractionRunning = true;
        receivedWebViewExtractionAttempts++;

        String script = "(function(){"
                + "var root=document.getElementById('ctl00_cphmain_message_list_content')"
                + "||document.querySelector('[id*=\"message_list_content\"]')||document.body;"
                + "function txt(e){return ((e&&e.innerText)||'').replace(/\\u00a0/g,' ').replace(/\\r/g,'').trim();}"
                + "function linesOf(t){return t.split(/\\n+/).map(function(x){return x.trim();}).filter(Boolean);}"
                + "var dateRe=/\\b\\d{1,2}\\.\\s*\\d{1,2}\\.(?:\\s*\\d{2,4})?/;"
                + "function info(e){var t=txt(e);if(t.length<35||t.length>20000)return null;"
                + "if(!dateRe.test(t)||/\\d{1,2}\\.\\d{1,2}\\.\\d{4}\\s*[-]\\s*\\d{1,2}\\.\\d{1,2}\\.\\d{4}/.test(t))return null;"
                + "var ls=linesOf(t);if(ls.length<2)return null;return {el:e,text:t,lines:ls};}"
                + "var nodes=Array.prototype.slice.call(root.querySelectorAll('tr,li,article,[class*=\\\"message\\\"],[id*=\\\"message\\\"]'));"
                + "var valid=[];nodes.forEach(function(e){var x=info(e);if(x)valid.push(x);});"
                + "if(!valid.length){nodes=Array.prototype.slice.call(root.querySelectorAll('div,section,td'));nodes.forEach(function(e){var x=info(e);if(x)valid.push(x);});}"
                + "var validElements=new Set(valid.map(function(x){return x.el;}));var hasValidChild=new Set();"
                + "valid.forEach(function(a){for(var p=a.el.parentElement;p&&p!==root;p=p.parentElement){if(validElements.has(p))hasValidChild.add(p);}});"
                + "var leaves=valid.filter(function(a){return !hasValidChild.has(a.el);});"
                + "if(!leaves.length)leaves=valid;"
                + "var seen={};var out=[];"
                + "leaves.forEach(function(item){var raw=item.text;var key=raw.replace(/\\s+/g,' ').trim();if(seen[key])return;seen[key]=true;"
                + "var ls=item.lines.slice();var dateLine=ls.find(function(x){return dateRe.test(x)&&x.length<90;})||ls.find(function(x){return dateRe.test(x);})||raw;"
                + "var dm=dateLine.match(/(\\d{1,2})\\.\\s*(\\d{1,2})\\.\\s*(\\d{2,4})?(?:\\s+(\\d{1,2}):(\\d{2}))?/);"
                + "var sent='';if(dm){var dd=('0'+dm[1]).slice(-2),mm=('0'+dm[2]).slice(-2),yy=dm[3]||String(new Date().getFullYear());if(yy.length===2)yy='20'+yy;sent=yy+'-'+mm+'-'+dd+'T'+(dm[4]||'00')+':'+(dm[5]||'00')+':00';}"
                + "var clean=ls.map(function(x){return x.replace(/\\d{1,2}\\.\\s*\\d{1,2}\\.(?:\\s*\\d{2,4})?(?:\\s+\\d{1,2}:\\d{2})?/,'').replace(/[●•]/g,'').trim();})"
                + ".filter(function(x){return x&&!/^od nejnov\\u011bj\\u0161\\u00edch|^od nejstar\\u0161\\u00edch/i.test(x);});"
                + "if(clean.length<2)return;var sender=clean[0],title=clean[1],body=clean.slice(2).join('\\n');"
                + "if(!sender||!title||/^(Přijaté zprávy|Nástěnka|Zprávy)$/i.test(sender))return;"
                + "var cls=String(item.el.className||'')+' '+String(item.el.id||'');"
                + "function findId(el){var n=el;for(var depth=0;n&&depth<7;depth++,n=n.parentElement){"
                + "var keys=['data-message-id','data-messageid','data-id','data-key','data-keyvalue','messageid'];"
                + "for(var k=0;k<keys.length;k++){var v=n.getAttribute&&n.getAttribute(keys[k]);if(v&&v.length<180&&!/^ctl00[_$]/i.test(v))return v;}"
                + "var child=n.querySelector&&n.querySelector('[data-message-id],[data-messageid],[data-id],[data-key],[data-keyvalue]');"
                + "if(child){for(var q=0;q<keys.length;q++){var cv=child.getAttribute(keys[q]);if(cv&&cv.length<180&&!/^ctl00[_$]/i.test(cv))return cv;}}"
                + "var attrs=['href','onclick','name','value'];for(var a=0;a<attrs.length;a++){var av=n.getAttribute&&n.getAttribute(attrs[a]);if(!av)continue;"
                + "var m=av.match(/\\/api\\/3\\/komens\\/messages\\/received\\/([^\\/?#&'\"]+)/i);if(m)return decodeURIComponent(m[1]);"
                + "m=av.match(/(?:messageId|MessageId|messageID|message_id|idMessage|IdMessage|komensId)\\s*[:=]\\s*['\"]([^'\"]+)['\"]/i);if(m)return m[1];"
                + "m=av.match(/(?:ShowMessage|OpenMessage|ShowDetail|MessageDetail|openMessage)\\s*\\(\\s*['\"]([^'\"]+)['\"]/i);if(m)return m[1];}"
                + "}return '';}"
                + "var msgId=findId(item.el);"
                + "var unread=/unread|notread|not-read|unreadmessage/i.test(cls)||!!item.el.querySelector('[class*=\"unread\"],[title*=\"nepřeč\"],[aria-label*=\"nepřeč\"]');"
                + "out.push({Id:msgId,Title:title,Text:body,SentDate:sent,Sender:{Name:sender},Attachments:[],Read:!unread,Type:'OBECNA',Hidden:false,RelevantName:sender});"
                + "});"
                 + "return JSON.stringify({Messages:out,debug:'root='+((root&&root.id)||'body')+'; found='+out.length+'; candidates='+valid.length+'; children='+(root?root.children.length:0)+'; textLength='+txt(root).length});"
                + "})()";

        view.evaluateJavascript(script, value -> {
            receivedWebViewExtractionRunning = false;
            String decoded = value;
            try {
                Object parsedValue = new org.json.JSONTokener(value == null ? "null" : value).nextValue();
                if (parsedValue instanceof String) decoded = (String) parsedValue;
            } catch (Exception ignored) {
            }

            JSONObject extracted = null;
            String debug = "bez výsledku";
            try {
                extracted = new JSONObject(decoded == null ? "{}" : decoded);
                debug = extracted.optString("debug", debug);
            } catch (Exception parseError) {
                android.util.Log.w("KomensReceived", "Výsledek parsování HTML není JSON: " + debug, parseError);
            }

            JSONArray messages = extracted == null ? null : extracted.optJSONArray("Messages");
            if (messages != null && messages.length() > 0) {
                try {
                    JSONObject nativeData = new JSONObject();
                    nativeData.put("Messages", messages);
                    // Pokud mezitím API vrátilo skutečné zprávy, nepřepisuj je starším HTML.
                    if (komensMessageCount(receivedMessagesData) > 0
                            && !receivedMessagesFromWebHistory) {
                        receivedWebViewLoading = false;
                        return;
                    }
                    receivedMessagesData = nativeData;
                    receivedMessagesFromWebHistory = true;
                    if (prefs != null) {
                        SecurePreferences.putString(this, prefs, RECEIVED_MESSAGES_CACHE_KEY, nativeData.toString());
                    }
                    receivedMessagesError = null;
                    receivedWebViewError = null;
                    receivedWebViewLoading = false;
                    android.util.Log.d("KomensReceived", "Z HTML získáno " + messages.length() + " zpráv; " + debug);
                    if ("messages".equals(activePage) && messagesTab == 0) {
                        rerenderMessagesPreservingScroll();
                    }
                    return;
                } catch (Exception e) {
                    android.util.Log.w("KomensReceived", "Zprávy z HTML se nepodařilo připravit", e);
                }
            }

            if (receivedWebViewExtractionAttempts < 9 && receivedWebViewLoading) {
                // Některé verze Bakalářů doplňují seznam po onPageFinished.
                // Několik krátkých kontrol dovolí dokončení XHR bez dlouhého čekání.
                new Handler(Looper.getMainLooper()).postDelayed(
                        () -> extractReceivedMessagesFromPage(view), 450L);
            } else {
                receivedWebViewLoading = false;
                receivedWebViewError = "Bakaláři načetli stránku, ale nepodařilo se rozpoznat zprávy. (" + debug + ")";
                android.util.Log.w("KomensReceived", receivedWebViewError);
                if ("messages".equals(activePage) && messagesTab == 0) renderMessagesPage();
            }
        });
    }

    private String requestText(String method, String address, String token) throws Exception {
        if (demoMode) throw new Exception("Webová část Bakalářů není v demo režimu dostupná.");
        HttpURLConnection connection = openSecureConnection(address);
        connection.setRequestMethod(method);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("Accept", "application/json, text/plain, */*");
        if (token != null && !token.isEmpty()) {
            connection.setRequestProperty("Authorization", "Bearer " + token);
        }

        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 400
                ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder response = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
            }
        }
        connection.disconnect();
        if (code < 200 || code >= 300) {
            throw new Exception("HTTP " + code);
        }
        return response.toString();
    }

    private int komensMessageCount(JSONObject data) {
        if (data == null) return 0;
        JSONArray messages = data.optJSONArray("Messages");
        return messages == null ? 0 : messages.length();
    }

    private JSONObject emptyKomensResponse() {
        try {
            return new JSONObject("{\"Messages\":[]}");
        } catch (Exception ignored) {
            return new JSONObject();
        }
    }

    private void renderMessagesPage() {
        activePage = "messages";
        setTimetableFullWidth(false);
        if (mainTitle != null) mainTitle.setText("Zprávy");
        subjectList.removeAllViews();

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams tabsParams =
                new LinearLayout.LayoutParams(-1, -2);
        tabsParams.bottomMargin = dp(14);
        subjectList.addView(tabs, tabsParams);

        int receivedUnread = unreadKomensCount(receivedMessagesData);
        int noticeboardUnread = unreadKomensCount(noticeboardMessagesData);

        addMessagesTab(tabs,
                receivedUnread > 0 ? "Přijaté · " + receivedUnread : "Přijaté", 0);
        addMessagesTab(tabs,
                noticeboardUnread > 0 ? "Nástěnka · " + noticeboardUnread : "Nástěnka", 1);

        JSONObject selectedData = messagesTab == 0
                ? receivedMessagesData : noticeboardMessagesData;
        String selectedError = messagesTab == 0
                ? receivedMessagesError : noticeboardMessagesError;

        JSONArray messages = selectedData == null
                ? null : selectedData.optJSONArray("Messages");

        if (messagesTab == 0 && (messages == null || messages.length() == 0)) {
            if (!receivedWebViewAttempted) {
                addSemesterMessage("Načítám starší zprávy…");
                loadReceivedMessagesWebView();
            } else if (receivedWebViewLoading) {
                addSemesterMessage("Načítám starší zprávy…");
            } else if (receivedWebViewError != null && !receivedWebViewError.isEmpty()) {
                addSemesterMessage(receivedWebViewError);
                TextView retry = actionText("Zkusit znovu");
                LinearLayout.LayoutParams retryParams = new LinearLayout.LayoutParams(-2, -2);
                retryParams.topMargin = dp(10);
                subjectList.addView(retry, retryParams);
                retry.setOnClickListener(v -> {
                    receivedWebViewAttempted = false;
                    receivedWebViewError = null;
                    receivedWebViewExtractionAttempts = 0;
                    loadReceivedMessagesWebView();
                    renderMessagesPage();
                });
            } else {
                addSemesterMessage("Žádné přijaté zprávy se nepodařilo najít.");
            }
            return;
        }

        if (selectedError != null && !selectedError.isEmpty()) {
            addSemesterMessage("Tuto část zpráv se nepodařilo načíst.");
            TextView retry = actionText("Načíst znovu");
            LinearLayout.LayoutParams retryParams =
                    new LinearLayout.LayoutParams(-2, -2);
            retryParams.topMargin = dp(10);
            subjectList.addView(retry, retryParams);
            retry.setOnClickListener(v -> openMessagesPage());
        }

        if (messages == null || messages.length() == 0) {
            if (selectedError == null || selectedError.isEmpty()) {
                addSemesterMessage("Na nástěnce nejsou žádné zprávy.");
            }
            return;
        }

        ArrayList<JSONObject> orderedMessages = new ArrayList<>();
        for (int i = 0; i < messages.length(); i++) {
            JSONObject message = messages.optJSONObject(i);
            if (message != null && !message.optBoolean("Hidden", false)) {
                orderedMessages.add(message);
            }
        }
        orderedMessages.sort((first, second) ->
                second.optString("SentDate", "")
                        .compareTo(first.optString("SentDate", "")));

        for (JSONObject message : orderedMessages) {
            addKomensMessageCard(message, messagesTab == 1);
        }

    }

    private void addMessagesTab(LinearLayout tabs, String label, int index) {
        addUnderlineTab(tabs, label, messagesTab == index, () -> {
            messagesTab = index;
            renderMessagesPage();
        }, 15);
    }

    private int unreadKomensCount(JSONObject data) {
        if (data == null) return 0;
        JSONArray messages = data.optJSONArray("Messages");
        if (messages == null) return 0;
        int count = 0;
        for (int i = 0; i < messages.length(); i++) {
            JSONObject message = messages.optJSONObject(i);
            if (message != null
                    && !message.optBoolean("Read", true)
                    && !message.optBoolean("Hidden", false)) {
                count++;
            }
        }
        return count;
    }

    private void addKomensMessageCard(JSONObject message, boolean noticeboard) {
        boolean read = message.optBoolean("Read", true);
        LinearLayout card = createSemesterCard();
        card.setBackground(round(cardColor, read ? borderColor : accentColor, 16));
        addSemesterCardToList(card);

        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.HORIZONTAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        String titleText = message.optString("Title", "").trim();
        if (titleText.isEmpty()) {
            titleText = komensTypeName(message.optString("Type", ""));
        }
        if (titleText.isEmpty()) titleText = "Zpráva";

        TextView title = text(titleText, 16, textColor, !read);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        if (!read) {
            TextView unreadBadge = text("NOVÉ", 10, accentColor, true);
            unreadBadge.setPadding(dp(7), dp(4), dp(7), dp(4));
            unreadBadge.setBackground(round(
                    dark ? Color.rgb(35, 52, 67) : Color.rgb(234, 244, 255),
                    accentColor, 8));
            LinearLayout.LayoutParams badgeParams =
                    new LinearLayout.LayoutParams(-2, -2);
            badgeParams.leftMargin = dp(8);
            heading.addView(unreadBadge, badgeParams);
        }

        JSONObject sender = message.optJSONObject("Sender");
        String senderName = sender == null ? "" : sender.optString("Name", "").trim();
        if (senderName.isEmpty()) senderName = message.optString("RelevantName", "Odesílatel neuveden");

        LinearLayout.LayoutParams metaParams =
                new LinearLayout.LayoutParams(-1, -2);
        metaParams.topMargin = dp(6);
        card.addView(text(senderName, 12, secondaryColor, false), metaParams);

        String date = formatKomensDate(message.optString("SentDate", ""));
        LinearLayout.LayoutParams dateParams =
                new LinearLayout.LayoutParams(-1, -2);
        dateParams.topMargin = dp(2);
        card.addView(text(date, 11, secondaryColor, false), dateParams);

        String preview = komensPlainText(message.optString("Text", ""));
        if (preview.isEmpty()) preview = "Bez textu";
        if (preview.length() > 180) preview = preview.substring(0, 177).trim() + "…";

        TextView previewView = text(preview, 13, textColor, false);
        previewView.setMaxLines(3);
        previewView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams previewParams =
                new LinearLayout.LayoutParams(-1, -2);
        previewParams.topMargin = dp(9);
        card.addView(previewView, previewParams);

        JSONArray attachments = message.optJSONArray("Attachments");
        if (attachments != null && attachments.length() > 0) {
            LinearLayout.LayoutParams attachmentParams =
                    new LinearLayout.LayoutParams(-1, -2);
            attachmentParams.topMargin = dp(8);
            card.addView(text("📎 " + attachments.length()
                    + (attachments.length() == 1 ? " příloha" : " přílohy"),
                    12, secondaryColor, false), attachmentParams);
        }

        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> showKomensMessageDialog(message, noticeboard));
    }

    private String komensPlainText(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        return android.text.Html.fromHtml(
                value,
                android.text.Html.FROM_HTML_MODE_LEGACY
        ).toString().replace('\u00a0', ' ').trim();
    }

    private String formatKomensDate(String value) {
        if (value == null || value.length() < 16) return "Datum neuvedeno";
        try {
            return value.substring(8, 10) + "."
                    + value.substring(5, 7) + "."
                    + value.substring(0, 4) + "  "
                    + value.substring(11, 16);
        } catch (Exception ignored) {
            return value;
        }
    }

    private String komensTypeName(String type) {
        switch (type == null ? "" : type.toUpperCase(Locale.ROOT)) {
            case "OBECNA": return "Zpráva";
            case "OMLUVENKA": return "Omluvenka";
            case "HODNOCENI": return "Hodnocení";
            case "POCHVALA": return "Pochvala";
            case "POZNAMKA": return "Poznámka";
            case "NAPOMENUTI": return "Napomenutí";
            default: return type == null ? "Zpráva" : type;
        }
    }

    private void showKomensMessageDialog(JSONObject message, boolean noticeboard) {
        String titleValue = message.optString("Title", "").trim();
        if (titleValue.isEmpty()) {
            titleValue = komensTypeName(message.optString("Type", ""));
        }
        if (titleValue.isEmpty()) titleValue = "Zpráva";

        StyledDialog d = makeStyledDialog(titleValue);

        JSONObject sender = message.optJSONObject("Sender");
        String senderName = sender == null ? "" : sender.optString("Name", "").trim();
        if (senderName.isEmpty()) senderName = message.optString("RelevantName", "Odesílatel neuveden");

        d.body.addView(text("Od: " + senderName, 13, secondaryColor, true));
        LinearLayout.LayoutParams dateParams =
                new LinearLayout.LayoutParams(-1, -2);
        dateParams.topMargin = dp(4);
        d.body.addView(text(
                formatKomensDate(message.optString("SentDate", "")),
                12, secondaryColor, false), dateParams);

        String type = komensTypeName(message.optString("Type", ""));
        if (!type.isEmpty()) {
            LinearLayout.LayoutParams typeParams =
                    new LinearLayout.LayoutParams(-1, -2);
            typeParams.topMargin = dp(4);
            d.body.addView(text("Typ: " + type, 12, secondaryColor, false), typeParams);
        }

        addSemesterDivider(d.body);
        String fullText = komensPlainText(message.optString("Text", ""));
        TextView bodyText = text(
                fullText.isEmpty() ? "Zpráva neobsahuje text." : fullText,
                14, textColor, false);
        bodyText.setTextIsSelectable(true);
        bodyText.setLineSpacing(dp(2), 1.0f);
        d.body.addView(bodyText, new LinearLayout.LayoutParams(-1, -2));

        JSONArray attachments = message.optJSONArray("Attachments");
        if (attachments != null && attachments.length() > 0) {
            LinearLayout.LayoutParams attachmentParams =
                    new LinearLayout.LayoutParams(-1, -2);
            attachmentParams.topMargin = dp(12);
            d.body.addView(text("📎 Zpráva obsahuje " + attachments.length()
                    + (attachments.length() == 1 ? " přílohu. " : " přílohy. ")
                    + "Zobrazení příloh zatím není podporováno.",
                    12, secondaryColor, false), attachmentParams);
        }

        dialogAction(d, "Zavřít", true, d.dialog::dismiss);
        d.dialog.setOnDismissListener(dialog -> {
            if ("messages".equals(activePage)) {
                rerenderMessagesPreservingScroll();
            }
        });
        d.dialog.show();

        String id = message.optString("Id", "").trim();
        if (!noticeboard && !id.isEmpty()) {
            loadFullReceivedMessageText(id, bodyText);
        }
        if (!message.optBoolean("Read", true) && !id.isEmpty()) {
            markKomensMessageRead(id, d.dialog);
        }
    }

    /** Načte kompletní text zprávy z oficiálního API, pokud se podařilo získat její ID. */
    private void loadFullReceivedMessageText(String messageId, TextView target) {
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                String encodedId = URLEncoder.encode(messageId, StandardCharsets.UTF_8.name());
                JSONObject response = requestJson(
                        "GET",
                        baseUrl() + "/api/3/komens/messages/received/" + encodedId,
                        access, null);
                JSONObject detail = response.optJSONObject("Message");
                if (detail == null) detail = response;
                String fullText = komensPlainText(detail.optString("Text", ""));
                if (fullText.isEmpty()) return;
                final String resultText = fullText;
                runOnUiThread(() -> {
                    if (target.isAttachedToWindow()) {
                        target.setText(resultText);
                    }
                });
            } catch (Exception e) {
                android.util.Log.w("Komens",
                        "Nepodařilo se načíst úplný text zprávy.", e);
            }
        });
    }

    private void markKomensMessageRead(String messageId, Dialog detailDialog) {
        executor.execute(() -> {
            try {
                if (refreshToken == null || refreshToken.isEmpty()) return;

                String access = obtainAccessToken();

                String encodedId = URLEncoder.encode(messageId, StandardCharsets.UTF_8.name());
                String markReadUrl = baseUrl() + "/api/3/komens/message/" + encodedId + "/mark-as-read";
                if (demoMode) {
                    demoBackend.handle("PUT", markReadUrl, null);
                } else {
                    HttpURLConnection connection = openSecureConnection(markReadUrl);
                    connection.setRequestMethod("PUT");
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(20000);
                    connection.setRequestProperty("Accept", "application/json");
                    connection.setRequestProperty(
                            "Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                    connection.setRequestProperty("Authorization", "Bearer " + access);

                    int code = connection.getResponseCode();
                    connection.disconnect();
                    if (code < 200 || code >= 300) {
                        throw new Exception("HTTP " + code);
                    }
                }

                runOnUiThread(() -> {
                    setKomensReadFlag(receivedMessagesData, messageId);
                    setKomensReadFlag(noticeboardMessagesData, messageId);
                    if ("messages".equals(activePage)
                            && (detailDialog == null || !detailDialog.isShowing())) {
                        rerenderMessagesPreservingScroll();
                    }
                });
            } catch (Exception e) {
                android.util.Log.w("Komens", "Zpráva se nepodařila označit jako přečtená", e);
            }
        });
    }

    private void rerenderMessagesPreservingScroll() {
        if (!"messages".equals(activePage)) return;

        final int oldScrollY = scroll == null ? 0 : scroll.getScrollY();
        final long generationWhenScheduled = navigationGeneration;
        renderMessagesPage();
        if (scroll != null) {
            scroll.post(() -> {
                // Při rychlém přepnutí na jinou sekci nesmí aktualizace zpráv
                // vrátit hlavní obrazovku na předchozí pozici.
                if (scroll != null
                        && "messages".equals(activePage)
                        && generationWhenScheduled == navigationGeneration) {
                    scroll.scrollTo(0, Math.max(0, oldScrollY));
                }
            });
        }
    }

    private void setKomensReadFlag(JSONObject data, String messageId) {
        if (data == null) return;
        JSONArray messages = data.optJSONArray("Messages");
        if (messages == null) return;
        for (int i = 0; i < messages.length(); i++) {
            JSONObject message = messages.optJSONObject(i);
            if (message != null && messageId.equals(message.optString("Id", ""))) {
                try {
                    message.put("Read", true);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void openAbsencePage() {
        activePage = "absence";
        setTimetableFullWidth(false);
        if (mainTitle != null) {
            mainTitle.setText("Absence");
        }

        subjectList.removeAllViews();
        addSemesterMessage("Načítám absenci…");

        executor.execute(() -> {
            try {
                String access = obtainAccessToken();

                JSONObject response = requestJson(
                        "GET",
                        baseUrl() + "/api/3/absence/student",
                        access,
                        null
                );

                runOnUiThread(() -> {
                    absenceData = response;
                    markSuccessfulUpdate();
                    if ("absence".equals(activePage)) {
                        renderAbsencePage();
                        restoreSavedScrollPosition();
                    }
                });

            } catch (Exception e) {
                android.util.Log.e(
                        "Absence",
                        "Nepodařilo se načíst absenci",
                        e);

                runOnUiThread(() -> {
                    if (!"absence".equals(activePage)) return;
                    subjectList.removeAllViews();
                    addSemesterMessage(
                            "Absenci se nepodařilo načíst: "
                                    + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()));
                    restoreSavedScrollPosition();
                });
            }
        });
    }
    private void openSentApologyHistory() {
        if (!isParentAccount()) {
            Toast.makeText(this, "Historie omluvenek je dostupná na rodičovském účtu.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "Načítám odeslané omluvenky…", Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            try {
                String access = obtainAccessToken();
                JSONObject response = requestJson(
                        "POST", baseUrl() + "/api/3/komens/messages/sent", access, "");
                JSONArray messages = response.optJSONArray("Messages");
                ArrayList<JSONObject> apologies = new ArrayList<>();
                if (messages != null) {
                    for (int i = 0; i < messages.length(); i++) {
                        JSONObject item = messages.optJSONObject(i);
                        if (item == null) continue;
                        String type = item.optString("Type",
                                item.optString("MessageType", ""));
                        if ("OMLUVENKA".equalsIgnoreCase(type)) apologies.add(item);
                    }
                }
                apologies.sort((a, b) -> b.optString("SentDate", "")
                        .compareTo(a.optString("SentDate", "")));
                runOnUiThread(() -> showSentApologyHistory(apologies));
            } catch (Exception e) {
                android.util.Log.w("ApologyHistory", "Historii omluvenek se nepodařilo načíst.", e);
                runOnUiThread(() -> new android.app.AlertDialog.Builder(this)
                        .setTitle("Odeslané omluvenky")
                        .setMessage("Historii se nepodařilo načíst: "
                                + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()))
                        .setPositiveButton("Zavřít", null)
                        .show());
            }
        });
    }

    private String apologyHistoryPeriod(JSONObject item) {
        String from = item == null ? "" : item.optString("DateFrom", "").trim();
        String to = item == null ? "" : item.optString("DateTo", "").trim();
        if (from.length() >= 10 && to.length() >= 10) {
            String first = displayIsoDate(from.substring(0, 10));
            String last = displayIsoDate(to.substring(0, 10));
            return first.equals(last) ? first : first + " – " + last;
        }
        return "Období neuvedeno";
    }

    private String apologyHistorySentLabel(JSONObject item) {
        String sent = item == null ? "" : item.optString("SentDate", "").trim();
        if (sent.length() >= 16 && sent.charAt(4) == '-') {
            return sent.substring(8, 10) + ". " + sent.substring(5, 7) + ". "
                    + sent.substring(0, 4) + " · " + sent.substring(11, 16);
        }
        return "Datum odeslání neuvedeno";
    }

    private void showSentApologyDetail(JSONObject item) {
        if (item == null) return;
        StyledDialog detail = makeStyledDialog("Detail omluvenky");

        String recipient = item.optString("RelevantName", "Třídní učitel").trim();
        if (recipient.isEmpty()) recipient = "Třídní učitel";
        detail.body.addView(text("Období", 12, secondaryColor, true));
        detail.body.addView(text(apologyHistoryPeriod(item), 16, textColor, true));

        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(-1, -2);
        metaParams.topMargin = dp(12);
        detail.body.addView(text("Odesláno", 12, secondaryColor, true), metaParams);
        detail.body.addView(text(apologyHistorySentLabel(item), 14, textColor, false));

        LinearLayout.LayoutParams recipientParams = new LinearLayout.LayoutParams(-1, -2);
        recipientParams.topMargin = dp(12);
        detail.body.addView(text("Příjemce", 12, secondaryColor, true), recipientParams);
        detail.body.addView(text(recipient, 14, textColor, false));

        boolean read = item.optBoolean("Confirmed", false);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, -2);
        statusParams.topMargin = dp(12);
        detail.body.addView(text("Stav zprávy", 12, secondaryColor, true), statusParams);
        detail.body.addView(text(read ? "Přečtení potvrzeno" : "Zatím bez potvrzení přečtení",
                14, read ? accentColor : secondaryColor, true));

        String title = item.optString("Title", "Omluvenka").trim();
        String message = komensPlainText(item.optString("Text", "")).trim();
        if (message.isEmpty()) message = title.isEmpty() ? "Text omluvenky není k dispozici." : title;
        LinearLayout.LayoutParams messageTitleParams = new LinearLayout.LayoutParams(-1, -2);
        messageTitleParams.topMargin = dp(16);
        detail.body.addView(text("Text zprávy", 12, secondaryColor, true), messageTitleParams);
        TextView messageView = text(message, 14, textColor, false);
        messageView.setPadding(dp(12), dp(12), dp(12), dp(12));
        messageView.setBackground(round(fieldColor, borderColor, 12));
        LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(-1, -2);
        messageParams.topMargin = dp(6);
        detail.body.addView(messageView, messageParams);

        detail.body.addView(text(
                "Poznámka: potvrzení přečtení není totéž jako schválení omluvenky učitelem.",
                11, secondaryColor, false));
        dialogAction(detail, "Zavřít", true, detail.dialog::dismiss);
        detail.dialog.show();
    }

    private void showSentApologyHistory(ArrayList<JSONObject> apologies) {
        StyledDialog history = makeStyledDialog("Odeslané omluvenky");
        TextView intro = text(
                "Přehled zpráv odeslaných třídnímu učiteli přes Komens.",
                12, secondaryColor, false);
        history.body.addView(intro);

        if (apologies == null || apologies.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(18), dp(30), dp(18), dp(30));
            empty.setBackground(round(fieldColor, borderColor, 14));
            LinearLayout.LayoutParams emptyParams = new LinearLayout.LayoutParams(-1, -2);
            emptyParams.topMargin = dp(14);
            history.body.addView(empty, emptyParams);
            empty.addView(text("Žádné odeslané omluvenky", 16, textColor, true));
            empty.addView(text("Až nějakou odešleš, objeví se tady.", 12, secondaryColor, false));
        } else {
            for (int i = 0; i < apologies.size(); i++) {
                JSONObject item = apologies.get(i);
                if (item == null) continue;

                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(14), dp(13), dp(14), dp(13));
                card.setBackground(round(cardColor, borderColor, 15));
                card.setClickable(true);
                card.setFocusable(true);
                LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
                cardParams.topMargin = dp(10);
                history.body.addView(card, cardParams);

                LinearLayout top = new LinearLayout(this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                card.addView(top);

                TextView period = text(apologyHistoryPeriod(item), 15, textColor, true);
                top.addView(period, new LinearLayout.LayoutParams(0, -2, 1f));

                boolean read = item.optBoolean("Confirmed", false);
                TextView status = text(read ? "Přečteno" : "Odesláno", 11,
                        read ? accentColor : secondaryColor, true);
                status.setGravity(Gravity.CENTER);
                status.setPadding(dp(9), dp(5), dp(9), dp(5));
                status.setBackground(round(fieldColor, read ? accentColor : borderColor, 9));
                top.addView(status);

                LinearLayout.LayoutParams sentParams = new LinearLayout.LayoutParams(-1, -2);
                sentParams.topMargin = dp(7);
                card.addView(text(apologyHistorySentLabel(item), 12, secondaryColor, false), sentParams);

                String recipient = item.optString("RelevantName", "Třídní učitel").trim();
                if (recipient.isEmpty()) recipient = "Třídní učitel";
                card.addView(text("Příjemce: " + recipient, 12, secondaryColor, false));

                String preview = komensPlainText(item.optString("Text", "")).trim();
                if (preview.isEmpty()) preview = item.optString("Title", "Omluvenka");
                TextView bodyPreview = text(preview, 13, textColor, false);
                bodyPreview.setMaxLines(3);
                bodyPreview.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, -2);
                previewParams.topMargin = dp(8);
                card.addView(bodyPreview, previewParams);

                TextView detailLink = text("Zobrazit detail  →", 12, accentColor, true);
                LinearLayout.LayoutParams linkParams = new LinearLayout.LayoutParams(-1, -2);
                linkParams.topMargin = dp(9);
                card.addView(detailLink, linkParams);
                card.setOnClickListener(v -> showSentApologyDetail(item));
            }
        }

        dialogAction(history, "Zavřít", true, history.dialog::dismiss);
        history.dialog.show();
    }

    private void renderAbsencePage() {
        activePage = "absence";
        subjectList.removeAllViews();

        if (isParentAccount()) {
            LinearLayout apologyCard = new LinearLayout(this);
            apologyCard.setOrientation(LinearLayout.VERTICAL);
            apologyCard.setPadding(dp(15), dp(13), dp(15), dp(13));
            apologyCard.setBackground(round(cardColor, borderColor, 16));
            LinearLayout.LayoutParams apologyParams =
                    new LinearLayout.LayoutParams(-1, -2);
            apologyParams.bottomMargin = dp(14);
            subjectList.addView(apologyCard, apologyParams);
            apologyCard.addView(text("Omluvenka", 16, textColor, true));
            TextView hint = text(
                    accountCanSendMessages
                            ? "Odeslat omluvení absence třídnímu učiteli přes Komens."
                            : "Tento rodičovský účet nemá v Bakalářích povolené odesílání zpráv.",
                    12, secondaryColor, false);
            LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
            hintParams.topMargin = dp(3);
            apologyCard.addView(hint, hintParams);
            if (accountCanSendMessages) {
                TextView action = text("Omluvit absenci  →", 14, accentColor, true);
                action.setGravity(Gravity.CENTER_VERTICAL);
                action.setPadding(0, dp(10), 0, 0);
                apologyCard.addView(action);
                apologyCard.setClickable(true);
                apologyCard.setFocusable(true);
                apologyCard.setOnClickListener(v -> openApologyComposer());
                TextView historyAction = text("Odeslané omluvenky  →", 13, secondaryColor, true);
                historyAction.setGravity(Gravity.CENTER_VERTICAL);
                historyAction.setPadding(0, dp(10), 0, 0);
                historyAction.setOnClickListener(v -> openSentApologyHistory());
                apologyCard.addView(historyAction);
            } else {
                TextView historyAction = text("Zobrazit odeslané omluvenky  →", 13, secondaryColor, true);
                historyAction.setPadding(0, dp(10), 0, 0);
                historyAction.setOnClickListener(v -> openSentApologyHistory());
                apologyCard.addView(historyAction);
            }
        }

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout.LayoutParams tabsParams =
                new LinearLayout.LayoutParams(-1, -2);

        tabsParams.bottomMargin = dp(14);
        subjectList.addView(tabs, tabsParams);

        // Dřívější samostatné pohledy Po dnech a Po měsících jsou sjednocené.
        addAbsenceTab(tabs, "Předměty", 0);
        addAbsenceTab(tabs, "Po měsících", 1);
        addAbsenceTab(tabs, "Predikce", 2);

        if (absenceTab == 0) {
            renderAbsenceBySubject();
        } else if (absenceTab == 1) {
            renderAbsenceByMonths();
        } else {
            renderAbsencePrediction();
        }
    }

    private void addAbsenceTab(
            LinearLayout tabs,
            String label,
            int index) {
        addUnderlineTab(tabs, label, absenceTab == index, () -> {
            absenceTab = index;
            renderAbsencePage();
        }, 14);
    }
    private double absencePredictionLimit() {
        return prefs == null ? 25.0 : prefs.getFloat(ABSENCE_PREDICTION_LIMIT_KEY, 25.0f);
    }

    /**
     * Počet dalších zameškaných hodin, které lze přidat, aniž by projekce
     * překročila nastavený limit. Každá další hodina zvyšuje čitatel i jmenovatel.
     */
    private int maximumAdditionalAbsences(int absent, int lessons, double limitPercent) {
        if (lessons <= 0 || limitPercent <= 0.0 || limitPercent >= 100.0) return 0;

        double limit = limitPercent / 100.0;
        double remaining = (limit * lessons - absent) / (1.0 - limit);
        if (remaining <= 0.0) return 0;
        if (remaining >= 10000.0) return 10000;
        return (int) Math.floor(remaining + 1.0e-9);
    }

    private JSONObject loadAbsencePredictionOverrides() {
        if (prefs == null) return new JSONObject();
        try {
            return new JSONObject(SecurePreferences.getString(this, prefs, ABSENCE_PREDICTION_OVERRIDES_KEY, "{}"));
        } catch (Exception e) {
            android.util.Log.w("AbsencePrediction", "Lokální nastavení predikce je poškozené.", e);
            return new JSONObject();
        }
    }

    private int[] absencePredictionValues(String subjectName, int defaultAbsent, int defaultLessons) {
        JSONObject overrides = loadAbsencePredictionOverrides();
        JSONObject saved = overrides.optJSONObject(subjectName == null ? "" : subjectName);
        if (saved == null) return new int[]{Math.max(0, defaultAbsent), Math.max(0, defaultLessons)};
        return new int[]{
                Math.max(0, saved.optInt("absent", defaultAbsent)),
                Math.max(0, saved.optInt("lessons", defaultLessons))
        };
    }

    private void saveAbsencePredictionValues(String subjectName, int absent, int lessons) {
        JSONObject overrides = loadAbsencePredictionOverrides();
        try {
            JSONObject value = new JSONObject();
            value.put("absent", absent);
            value.put("lessons", lessons);
            overrides.put(subjectName, value);
            if (prefs != null) SecurePreferences.putString(
                    this, prefs, ABSENCE_PREDICTION_OVERRIDES_KEY, overrides.toString());
        } catch (Exception e) {
            android.util.Log.e("AbsencePrediction", "Nastavení předmětu se nepodařilo uložit.", e);
        }
    }

    private void clearAbsencePredictionValues(String subjectName) {
        JSONObject overrides = loadAbsencePredictionOverrides();
        overrides.remove(subjectName);
        if (prefs != null) SecurePreferences.putString(
                this, prefs, ABSENCE_PREDICTION_OVERRIDES_KEY, overrides.toString());
    }

    private void renderAbsencePrediction() {
        if (absenceData == null) {
            addSemesterMessage("Načítám údaje potřebné pro predikci…");
            return;
        }

        JSONArray list = absenceData.optJSONArray("AbsencesPerSubject");
        if (list == null || list.length() == 0) {
            addSemesterMessage("Predikci nelze vypočítat, protože Bakaláři neposkytli přehled absence podle předmětů.");
            return;
        }

        ArrayList<String> subjectNames = new ArrayList<>();
        JSONObject selectedItem = null;
        String savedSelection = prefs == null ? ""
                : SecurePreferences.getString(this, prefs, ABSENCE_PREDICTION_SELECTED_SUBJECT_KEY, "");
        String firstName = "";

        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;

            // Některé záznamy Bakalářů nemají vyplněný název předmětu.
            // JSON pak dříve doplnil obecný text „Předmět“, který se chybně
            // zobrazoval jako skutečná položka ve výběru predikce.
            String name = item.optString("SubjectName", "").trim();
            if (name.isEmpty() || name.equalsIgnoreCase("Předmět")
                    || name.equalsIgnoreCase("Predmet")) {
                continue;
            }

            if (!subjectNames.contains(name)) subjectNames.add(name);
            if (firstName.isEmpty()) firstName = name;
            if (name.equals(savedSelection)) selectedItem = item;
        }

        if (subjectNames.isEmpty()) {
            addSemesterMessage("Pro predikci nejsou dostupné žádné předměty.");
            return;
        }

        String selectedName = selectedItem == null ? firstName : savedSelection;
        if (selectedItem == null) {
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null) continue;
                String candidateName = item.optString("SubjectName", "").trim();
                if (candidateName.isEmpty()
                        || candidateName.equalsIgnoreCase("Předmět")
                        || candidateName.equalsIgnoreCase("Predmet")) {
                    continue;
                }
                if (selectedName.equals(candidateName)) {
                    selectedItem = item;
                    break;
                }
            }
        }
        if (prefs != null) {
            SecurePreferences.putString(this, prefs, ABSENCE_PREDICTION_SELECTED_SUBJECT_KEY, selectedName);
        }
        if (selectedItem == null) {
            addSemesterMessage("Vybraný předmět nemá dostupná data.");
            return;
        }

        TextView predictionHeading = text("Predikce absence", 17, textColor, true);
        LinearLayout.LayoutParams predictionHeadingParams =
                new LinearLayout.LayoutParams(-1, -2);
        predictionHeadingParams.bottomMargin = dp(10);
        subjectList.addView(predictionHeading, predictionHeadingParams);

        LinearLayout selectorCard = new LinearLayout(this);
        selectorCard.setOrientation(LinearLayout.VERTICAL);
        selectorCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        selectorCard.setBackground(round(cardColor, borderColor, 16));
        LinearLayout.LayoutParams selectorParams = new LinearLayout.LayoutParams(-1, -2);
        selectorParams.bottomMargin = dp(12);
        subjectList.addView(selectorCard, selectorParams);

        TextView selectorLabel = text("VYBRANÝ PŘEDMĚT", 10, secondaryColor, true);
        selectorLabel.setLetterSpacing(0.06f);
        selectorCard.addView(selectorLabel);

        LinearLayout selector = new LinearLayout(this);
        selector.setOrientation(LinearLayout.HORIZONTAL);
        selector.setGravity(Gravity.CENTER_VERTICAL);
        selector.setPadding(dp(13), 0, dp(13), 0);
        selector.setMinimumHeight(dp(54));
        selector.setBackground(round(fieldColor, borderColor, 12));
        selector.setClickable(true);
        selector.setFocusable(true);
        LinearLayout.LayoutParams selectorTextParams =
                new LinearLayout.LayoutParams(-1, dp(54));
        selectorTextParams.topMargin = dp(7);
        selectorCard.addView(selector, selectorTextParams);

        TextView selectedSubjectText = text(selectedName, 15, textColor, true);
        selectedSubjectText.setGravity(Gravity.CENTER_VERTICAL);
        selector.addView(selectedSubjectText,
                new LinearLayout.LayoutParams(0, -1, 1f));
        TextView selectorArrow = text("⌄", 23, accentColor, true);
        selectorArrow.setGravity(Gravity.CENTER);
        selector.addView(selectorArrow,
                new LinearLayout.LayoutParams(dp(30), -1));

        selector.setOnClickListener(v ->
                showAbsencePredictionSubjectPicker(subjectNames, selectedName));

        int originalAbsent = Math.max(0, selectedItem.optInt("Base", 0));
        int originalLessons = Math.max(0, selectedItem.optInt("LessonsCount", 0));
        int[] values = absencePredictionValues(selectedName, originalAbsent, originalLessons);
        int absent = values[0];
        int lessons = values[1];
        // Při načtení starších uložených hodnot vždy zachováme logickou podmínku
        // zameškaných hodin <= celkový počet hodin. Chybné staré hodnoty neopravujeme tiše.
        boolean validValues = absent <= lessons;
        if (!validValues) {
            addSemesterMessage("Uložené hodnoty predikce nejsou platné. Obnov původní údaje předmětu.");
            TextView resetInvalid = actionText("Obnovit údaje z Bakalářů");
            resetInvalid.setOnClickListener(v -> {
                clearAbsencePredictionValues(selectedName);
                renderAbsencePage();
            });
            subjectList.addView(resetInvalid);
            return;
        }
        final int originalAbsentValue = originalAbsent;
        final int originalLessonsValue = originalLessons;
        final int[] liveValues = new int[]{lessons, absent}; // [počet hodin, počet absencí]

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.VERTICAL);
        stats.setPadding(dp(16), dp(15), dp(16), dp(15));
        stats.setBackground(round(cardColor, borderColor, 15));
        subjectList.addView(stats, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout statsHeading = new LinearLayout(this);
        statsHeading.setOrientation(LinearLayout.HORIZONTAL);
        statsHeading.setGravity(Gravity.CENTER_VERTICAL);
        stats.addView(statsHeading);
        statsHeading.addView(text(selectedName, 16, textColor, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView adjustedBadge = text("UPRAVENO", 9, accentColor, true);
        adjustedBadge.setPadding(dp(7), dp(4), dp(7), dp(4));
        adjustedBadge.setBackground(round(fieldColor, accentColor, 8));
        statsHeading.addView(adjustedBadge);

        LinearLayout counters = new LinearLayout(this);
        counters.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams countersParams = new LinearLayout.LayoutParams(-1, -2);
        countersParams.topMargin = dp(14);
        stats.addView(counters, countersParams);

        TextView unavailableView = text(
                "Nastav celkový počet hodin pomocí tlačítka + nebo přímým zadáním.",
                13, secondaryColor, false);
        LinearLayout.LayoutParams unavailableParams = new LinearLayout.LayoutParams(-1, -2);
        unavailableParams.topMargin = dp(13);
        stats.addView(unavailableView, unavailableParams);

        TextView percentView = text("", 30, accentColor, true);
        LinearLayout.LayoutParams percentParams = new LinearLayout.LayoutParams(-1, -2);
        percentParams.topMargin = dp(15);
        stats.addView(percentView, percentParams);
        TextView ratioView = text("", 14, textColor, false);
        stats.addView(ratioView);
        TextView remainingView = text("", 13, accentColor, true);
        LinearLayout.LayoutParams remainingParams = new LinearLayout.LayoutParams(-1, -2);
        remainingParams.topMargin = dp(8);
        stats.addView(remainingView, remainingParams);

        TextView sourceView = text(
                "Původní údaje Bakalářů: " + originalAbsentValue + " z "
                        + originalLessonsValue + " hodin",
                11, secondaryColor, false);
        LinearLayout.LayoutParams sourceParams = new LinearLayout.LayoutParams(-1, -2);
        sourceParams.topMargin = dp(10);
        stats.addView(sourceView, sourceParams);
        TextView reset = text("Obnovit", 12, secondaryColor, true);
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(dp(14), dp(9), dp(14), dp(9));
        reset.setBackground(round(fieldColor, borderColor, 9));
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(-2, -2);
        resetParams.topMargin = dp(10);
        stats.addView(reset, resetParams);
        reset.setOnClickListener(v -> {
            clearAbsencePredictionValues(selectedName);
            renderAbsencePage();
        });

        final double limit = absencePredictionLimit();
        Runnable updatePredictionSummary = () -> {
            int currentLessons = liveValues[0];
            int currentAbsent = liveValues[1];
            boolean manual = currentAbsent != originalAbsentValue
                    || currentLessons != originalLessonsValue;
            adjustedBadge.setVisibility(manual ? View.VISIBLE : View.GONE);
            sourceView.setVisibility(manual ? View.VISIBLE : View.GONE);
            reset.setVisibility(manual ? View.VISIBLE : View.GONE);

            if (currentLessons <= 0) {
                unavailableView.setVisibility(View.VISIBLE);
                percentView.setVisibility(View.GONE);
                ratioView.setVisibility(View.GONE);
                remainingView.setVisibility(View.GONE);
                return;
            }

            unavailableView.setVisibility(View.GONE);
            percentView.setVisibility(View.VISIBLE);
            ratioView.setVisibility(View.VISIBLE);
            remainingView.setVisibility(View.VISIBLE);
            double percent = currentAbsent * 100.0 / currentLessons;
            boolean overLimit = percent >= limit;
            int statusColor = overLimit ? Color.rgb(220, 60, 60) : accentColor;
            percentView.setText(String.format(Locale.getDefault(), "%.2f %%", percent));
            percentView.setTextColor(statusColor);
            ratioView.setText(currentAbsent + " z " + currentLessons + " hodin absence");
            ratioView.setTextColor(overLimit ? Color.rgb(220, 60, 60) : textColor);

            int remaining = maximumAdditionalAbsences(currentAbsent, currentLessons, limit);
            String remainingText;
            int remainingColor;
            if (overLimit) {
                remainingText = "Nastavený limit je dosažen nebo překročen.";
                remainingColor = Color.rgb(220, 60, 60);
            } else if (remaining == 0) {
                remainingText = "Další zameškaná hodina by překročila limit.";
                remainingColor = Color.rgb(220, 130, 30);
            } else {
                remainingText = "Do dosažení limitu zbývá přibližně " + remaining
                        + (remaining == 1 ? " další hodina absence." : " dalších hodin absence.");
                remainingColor = accentColor;
            }
            remainingView.setText(remainingText);
            remainingView.setTextColor(remainingColor);
        };

        addAbsencePredictionCounter(
                counters,
                "Počet hodin",
                lessons,
                candidate -> candidate <= 100000
                        && (candidate > 0 || liveValues[1] == 0)
                        && candidate >= liveValues[1],
                newValue -> {
                    liveValues[0] = newValue;
                    saveAbsencePredictionValues(selectedName, liveValues[1], liveValues[0]);
                    updatePredictionSummary.run();
                });

        addAbsencePredictionCounter(
                counters,
                "Počet absencí",
                absent,
                candidate -> candidate >= 0 && candidate <= liveValues[0],
                newValue -> {
                    liveValues[1] = newValue;
                    saveAbsencePredictionValues(selectedName, liveValues[1], liveValues[0]);
                    updatePredictionSummary.run();
                });

        updatePredictionSummary.run();
    }

    private void showAbsencePredictionSubjectPicker(
            ArrayList<String> subjectNames,
            String selectedName) {
        if (subjectNames == null || subjectNames.isEmpty()) return;

        StyledDialog picker = makeStyledDialog("Vyber předmět");
        TextView subtitle = text(
                "Zvol předmět, pro který chceš zobrazit predikci.",
                12, secondaryColor, false);
        LinearLayout.LayoutParams subtitleParams =
                new LinearLayout.LayoutParams(-1, -2);
        subtitleParams.bottomMargin = dp(10);
        picker.body.addView(subtitle, subtitleParams);

        for (String subjectName : subjectNames) {
            if (subjectName == null || subjectName.trim().isEmpty()) continue;
            boolean selected = subjectName.equals(selectedName);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(13), 0, dp(13), 0);
            row.setMinimumHeight(dp(50));
            row.setBackground(round(
                    selected ? fieldColor : cardColor,
                    selected ? accentColor : borderColor,
                    12));
            row.setClickable(true);
            row.setFocusable(true);

            LinearLayout.LayoutParams rowParams =
                    new LinearLayout.LayoutParams(-1, dp(50));
            rowParams.bottomMargin = dp(7);
            picker.body.addView(row, rowParams);

            TextView name = text(subjectName, 14,
                    selected ? accentColor : textColor, selected);
            name.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(name, new LinearLayout.LayoutParams(0, -1, 1f));

            TextView marker = text(selected ? "✓" : "", 17,
                    accentColor, true);
            marker.setGravity(Gravity.CENTER);
            row.addView(marker, new LinearLayout.LayoutParams(dp(28), -1));

            row.setOnClickListener(v -> {
                if (prefs != null) {
                    SecurePreferences.putString(MainActivity.this, prefs,
                            ABSENCE_PREDICTION_SELECTED_SUBJECT_KEY, subjectName);
                }
                picker.dialog.dismiss();
                renderAbsencePage();
            });
        }

        dialogAction(picker, "Zavřít", false, picker.dialog::dismiss);
        picker.dialog.show();
    }

    /**
     * Vrátí horní hranu klávesnice v souřadnicích obrazovky. IME inset je
     * preferovaný zdroj; visible display frame slouží jako kompatibilní záloha.
     */
    private int getImeTopOnScreen() {
        View decor = getWindow() == null ? null : getWindow().getDecorView();
        if (decor == null) return Integer.MAX_VALUE;

        int[] decorLocation = new int[2];
        decor.getLocationOnScreen(decorLocation);
        int decorBottom = decorLocation[1] + decor.getHeight();

        if (imeInsetBottom > dp(100)) {
            return decorBottom - imeInsetBottom;
        }

        android.graphics.Rect visibleFrame = new android.graphics.Rect();
        decor.getWindowVisibleDisplayFrame(visibleFrame);
        if (visibleFrame.bottom > 0 && visibleFrame.bottom < decorBottom - dp(100)) {
            return visibleFrame.bottom;
        }
        return Integer.MAX_VALUE;
    }

    /**
     * Vypočítá pouze tu část otevřené klávesnice, která reálně překrývá
     * ScrollView. Zabraňuje dvojitému započítání, pokud systém již okno zmenšil.
     */
    private int getImeOverlapWithScroll() {
        if (scroll == null || scroll.getHeight() <= 0) {
            return 0;
        }
        // Pokud výrobce nedoručí Type.ime(), zkusíme viditelný frame okna.
        int imeTop = getImeTopOnScreen();
        if (imeTop == Integer.MAX_VALUE) return 0;

        int[] scrollLocation = new int[2];
        scroll.getLocationOnScreen(scrollLocation);
        int scrollBottom = scrollLocation[1] + scroll.getHeight();
        return Math.max(0, scrollBottom - imeTop);
    }

    /**
     * Udrží právě editované pole predikce absence nad klávesnicí. Využívá
     * IME insets (Android 15+ edge-to-edge) a po dokončení animace ještě jednou
     * dopočítá skutečnou viditelnou oblast na telefonech Samsung/One UI.
     */
    private void scheduleAbsencePredictionInputVisibility(EditText field) {
        if (field == null || scroll == null) return;

        Runnable keepVisible = () -> {
            if (!field.hasFocus() || scroll == null || scroll.getHeight() <= 0
                    || field.getHeight() <= 0 || !"absence".equals(activePage)) {
                return;
            }

            // Native request rectangle nechá ScrollView použít vlastní clipping
            // a scroll range; funguje i když je EditText hluboko v layoutu.
            android.graphics.Rect localRect = new android.graphics.Rect(
                    0, 0, field.getWidth(), field.getHeight());
            field.requestRectangleOnScreen(localRect, true);

            int[] scrollLocation = new int[2];
            int[] fieldLocation = new int[2];
            scroll.getLocationOnScreen(scrollLocation);
            field.getLocationOnScreen(fieldLocation);

            int viewportTop = scrollLocation[1] + scroll.getPaddingTop() + dp(10);
            int viewportBottom = scrollLocation[1] + scroll.getHeight()
                    - scroll.getPaddingBottom() - dp(16);

            int imeTop = getImeTopOnScreen();
            if (imeTop != Integer.MAX_VALUE) {
                viewportBottom = Math.min(viewportBottom, imeTop - dp(16));
            }

            int fieldTop = fieldLocation[1];
            int fieldBottom = fieldTop + field.getHeight();
            int scrollBy = 0;
            if (fieldBottom > viewportBottom) {
                scrollBy = fieldBottom - viewportBottom + dp(18);
            } else if (fieldTop < viewportTop) {
                scrollBy = fieldTop - viewportTop - dp(18);
            }

            if (scrollBy != 0) {
                scroll.smoothScrollBy(0, scrollBy);
            }
        };

        // První pokus reaguje na fokus, další po naběhnutí IME animace a po
        // přepočtu insets. To je důležité zejména pro Samsung One UI.
        field.post(keepVisible);
        field.postDelayed(keepVisible, 140L);
        field.postDelayed(keepVisible, 320L);
        field.postDelayed(keepVisible, 560L);
        field.postDelayed(keepVisible, 850L);
    }

    private void addAbsencePredictionCounter(
            LinearLayout parent,
            String label,
            int value,
            IntPredicate isValidValue,
            IntConsumer onValueChanged) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(dp(8), dp(10), dp(8), dp(10));
        column.setBackground(round(fieldColor, borderColor, 12));
        LinearLayout.LayoutParams columnParams = new LinearLayout.LayoutParams(0, -2, 1f);
        columnParams.rightMargin = dp(5);
        columnParams.leftMargin = dp(5);
        parent.addView(column, columnParams);

        TextView title = text(label, 12, secondaryColor, true);
        title.setGravity(Gravity.CENTER);
        column.addView(title, new LinearLayout.LayoutParams(-1, -2));

        // Plus/minus zůstávají zachována, ale hodnota je nyní přímo editovatelná.
        TextView plus = actionText("+");
        plus.setTextSize(22 * uiScale);
        plus.setGravity(Gravity.CENTER);
        plus.setMinimumWidth(dp(48));
        plus.setMinimumHeight(dp(40));
        plus.setContentDescription("Zvýšit " + label.toLowerCase(Locale.ROOT));
        LinearLayout.LayoutParams plusParams = new LinearLayout.LayoutParams(-1, dp(42));
        plusParams.topMargin = dp(7);
        column.addView(plus, plusParams);

        EditText count = new EditText(this);
        count.setText(String.valueOf(value));
        count.setSingleLine(true);
        count.setSelectAllOnFocus(true);
        count.setInputType(InputType.TYPE_CLASS_NUMBER);
        count.setImeOptions(EditorInfo.IME_ACTION_DONE);
        count.setTextSize(27 * uiScale);
        count.setTextColor(textColor);
        count.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        count.setGravity(Gravity.CENTER);
        count.setPadding(dp(4), 0, dp(4), 0);
        count.setBackground(round(cardColor, borderColor, 9));
        count.setContentDescription(label + ", upravitelný počet");
        count.setMinHeight(dp(44));
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(-1, dp(46));
        column.addView(count, countParams);

        final int[] lastValidValue = {value};
        count.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable editable) {
                String raw = editable == null ? "" : editable.toString().trim();
                if (raw.isEmpty()) return; // prázdná mezifáze při přepisování hodnoty
                try {
                    int parsed = Integer.parseInt(raw);
                    if (parsed < 0 || parsed > 100000 || !isValidValue.test(parsed)) return;
                    if (parsed != lastValidValue[0]) {
                        lastValidValue[0] = parsed;
                        count.setError(null);
                        onValueChanged.accept(parsed);
                    }
                } catch (NumberFormatException ignored) {
                    // Neplatný mezistav necháme uživateli opravit; při opuštění pole se vrátí.
                }
            }
        });

        count.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                scheduleAbsencePredictionInputVisibility(count);
            } else {
                String raw = count.getText() == null ? "" : count.getText().toString().trim();
                boolean valid = false;
                try {
                    int parsed = Integer.parseInt(raw);
                    valid = parsed >= 0 && parsed <= 100000 && isValidValue.test(parsed);
                } catch (NumberFormatException ignored) {
                }
                if (!valid) {
                    count.setError("Zadej platné celé číslo.");
                    count.setText(String.valueOf(lastValidValue[0]));
                } else {
                    count.setError(null);
                }
            }
        });

        count.setOnClickListener(v -> scheduleAbsencePredictionInputVisibility(count));

        count.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                count.clearFocus();
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(count.getWindowToken(), 0);
                return true;
            }
            return false;
        });

        plus.setOnClickListener(v -> {
            if (lastValidValue[0] >= 100000) return;
            int next = lastValidValue[0] + 1;
            if (!isValidValue.test(next)) {
                Toast.makeText(this,
                        "Počet hodin musí být alespoň stejně vysoký jako počet absencí.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            count.setText(String.valueOf(next));
        });

        TextView minus = actionText("−");
        minus.setTextSize(22 * uiScale);
        minus.setGravity(Gravity.CENTER);
        minus.setMinimumWidth(dp(48));
        minus.setMinimumHeight(dp(40));
        minus.setContentDescription("Snížit " + label.toLowerCase(Locale.ROOT));
        LinearLayout.LayoutParams minusParams = new LinearLayout.LayoutParams(-1, dp(42));
        column.addView(minus, minusParams);
        minus.setOnClickListener(v -> {
            if (lastValidValue[0] <= 0) return;
            int next = lastValidValue[0] - 1;
            if (!isValidValue.test(next)) {
                Toast.makeText(this,
                        "Tato hodnota nemůže být nižší než počet absencí.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            count.setText(String.valueOf(next));
        });
    }

    private void showAbsencePredictionLimitDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setSingleLine(true);
        input.setText(String.format(Locale.US, "%.0f", absencePredictionLimit()));
        input.setSelection(input.getText().length());
        input.setHint("Např. 25");

        int padding = dp(22);
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setPadding(padding, dp(8), padding, 0);
        wrapper.addView(input, new LinearLayout.LayoutParams(-1, -2));

        new android.app.AlertDialog.Builder(this)
                .setTitle("Orientační limit absence")
                .setMessage("Zadej limit v procentech (1–99). Nejde o automaticky ověřené pravidlo školy.")
                .setView(wrapper)
                .setNegativeButton("Zrušit", null)
                .setPositiveButton("Uložit", (dialog, which) -> {
                    try {
                        double value = Double.parseDouble(input.getText().toString().trim().replace(',', '.'));
                        if (value < 1.0 || value > 99.0) throw new NumberFormatException();
                        if (prefs != null) prefs.edit()
                                .putFloat(ABSENCE_PREDICTION_LIMIT_KEY, (float) value).apply();
                        if ("absence".equals(activePage)) renderAbsencePage();
                    } catch (Exception e) {
                        Toast.makeText(this, "Zadej číslo od 1 do 99.", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void renderAbsenceBySubject() {
        // Profil rodičovského účtu a data absence se načítají paralelně.
        // Obnovení profilu může znovu vykreslit tuto stránku dříve, než
        // dorazí /api/3/absence/student. V takovém případě nesmíme volat
        // optJSONArray() na null a shodit celou aplikaci.
        if (absenceData == null) {
            addSemesterMessage("Načítám přehled absence…");
            return;
        }

        JSONArray list = absenceData.optJSONArray("AbsencesPerSubject");

        if (list == null || list.length() == 0) {
            addSemesterMessage(
                    "Přehled absence podle předmětů není dostupný. "
                            + "Škola ho možná nepovoluje.");
            return;
        }

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setPadding(0, dp(8), 0, dp(12));
        subjectList.addView(header);

        addAbsenceCell(header, "Předměty", 1.5f, accentColor, true);
        addAbsenceCell(header, "Absence", 0.8f, accentColor, true);
        addAbsenceCell(header, "%", 0.55f, accentColor, true);

        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;

            String name = item.optString("SubjectName", "Předmět");
            int absent = item.optInt("Base", 0);
            int lessons = item.optInt("LessonsCount", 0);

            double percentage = lessons > 0
                    ? absent * 100.0 / lessons
                    : 0.0;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(12), 0, dp(12));

            subjectList.addView(row,
                    new LinearLayout.LayoutParams(-1, -2));

            addAbsenceCell(row, name, 1.5f, textColor, false);

            addAbsenceCell(
                    row,
                    absent + " | " + lessons,
                    0.8f,
                    textColor,
                    false
            );

            double warningLimit = absencePredictionLimit();
            int percentageColor = percentage >= warningLimit
                    ? Color.rgb(235, 64, 64)
                    : textColor;

            addAbsenceCell(
                    row,
                    String.format(
                            java.util.Locale.US, "%.2f%%", percentage),
                    0.55f,
                    percentageColor,
                    percentage >= warningLimit
            );

            View divider = new View(this);
            divider.setBackgroundColor(borderColor);

            subjectList.addView(divider,
                    new LinearLayout.LayoutParams(-1, dp(1)));
        }
    }

    private void addAbsenceCell(
            LinearLayout row,
            String value,
            float weight,
            int color,
            boolean bold) {

        TextView cell = text(value, 13, color, bold);
        cell.setGravity(
                Gravity.CENTER_VERTICAL | Gravity.START);

        cell.setPadding(dp(2), 0, dp(4), 0);

        row.addView(cell,
                new LinearLayout.LayoutParams(0, -2, weight));
    }

    private void showSubjects() {
        activePage = "grades";
        setTimetableFullWidth(false);
        if (mainTitle != null) {
            mainTitle.setText("Známky");
        }
        subjectList.removeAllViews();

        addGradeModeSwitch();

        if (recentGradesMode) {
            renderRecentServerGrades();
            return;
        }

        if (subjects.isEmpty()) {
            showMessage("Zatím nejsou načtené žádné předměty.");
            return;
        }

        for (Subject subject : subjects) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(15), dp(16), dp(14));
            card.setBackground(round(cardColor, borderColor, 16));

            LinearLayout.LayoutParams cardParams =
                    new LinearLayout.LayoutParams(-1, -2);

            cardParams.topMargin = dp(2);
            cardParams.bottomMargin = dp(12);
            subjectList.addView(card, cardParams);

            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setClickable(true);
            header.setFocusable(true);

            card.addView(header);
            header.setClickable(true);
            header.setFocusable(true);

            TextView name = text(subject.name, 17, textColor, true);

            header.addView(name,
                    new LinearLayout.LayoutParams(0, -2, 1));

            TextView average = text(
                    averageLabel(subject), 14, accentColor, true);

            average.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

            header.addView(average);

            TextView arrow = text(
                    "⌄", 22, secondaryColor, false);

            arrow.setGravity(Gravity.CENTER);

            header.addView(arrow,
                    new LinearLayout.LayoutParams(dp(24), dp(32)));

            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);

            boolean expanded =
                    subject.name.equals(expandedSubject);

            details.setVisibility(
                    expanded ? View.VISIBLE : View.GONE);

            if (expanded) arrow.setText("⌃");

            LinearLayout.LayoutParams detailsParams =
                    new LinearLayout.LayoutParams(-1, -2);

            detailsParams.topMargin = dp(8);
            card.addView(details, detailsParams);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.START);

            LinearLayout.LayoutParams actionParams =
                    new LinearLayout.LayoutParams(-1, -2);

            actionParams.topMargin = dp(10);
            card.addView(actions, actionParams);

            TextView add = actionText("+  Přidat známku");

            actions.addView(add);
            add.setOnClickListener(v -> {
                expandedSubject = subject.name;
                showSubjects();
                showAddMarkDialog(subject);
            });

            int localMarkCount = 0;
            for (Mark mark : subject.marks) {
                if (mark != null && mark.local) localMarkCount++;
            }
            if (localMarkCount > 0) {
                TextView restoreSubject = text("Obnovit", 12, secondaryColor, true);
                restoreSubject.setPadding(dp(14), dp(8), dp(8), dp(8));
                restoreSubject.setContentDescription(
                        "Obnovit předmět " + subject.name + ", odebrat "
                                + localMarkCount + " vlastní známky");
                actions.addView(restoreSubject);
                restoreSubject.setOnClickListener(v -> confirmRestoreSubjectMarks(subject));
            }

            if (subject.marks.isEmpty()) {
                details.addView(text(
                        "Zatím žádné známky.",
                        14, secondaryColor, false));
            } else {
                ArrayList<Mark> subjectMarks = new ArrayList<>(subject.marks);
                // Řazení podle EditDate patří pouze do zobrazení podle předmětů.
                // Známky bez časové značky necháme za známkami s ověřeným časem;
                // mezi sebou si zachovají původní pořadí. Datum MarkDate se
                // nepřevádí na 00:00 a nepředstírá přesný čas zadání.
                subjectMarks.sort((first, second) -> {
                    boolean firstHasTime = first.editTime > 0L;
                    boolean secondHasTime = second.editTime > 0L;
                    if (firstHasTime && secondHasTime) {
                        return Long.compare(second.editTime, first.editTime);
                    }
                    if (firstHasTime) return -1;
                    if (secondHasTime) return 1;
                    return 0;
                });
                for (Mark mark : subjectMarks) {
                    addMarkRow(details, subject, mark);
                }
            }

            header.setOnClickListener(v -> {
                expandedSubject =
                        expanded ? null : subject.name;
                showSubjects();
            });
        }
    }

    private String averageLabel(Subject subject) {
        double average = subject.average();

        if (!Double.isNaN(average)) {
            return formatAverage(average);
        }

        if (!subject.officialAverage.isEmpty()) {
            try {
                double value = Double.parseDouble(
                        subject.officialAverage.trim().replace(',', '.')
                );
                return formatAverage(value);
            } catch (NumberFormatException ignored) {
                return subject.officialAverage;
            }
        }

        return "—";
    }

    private String formatAverage(double value) {
        DecimalFormatSymbols symbols =
                new DecimalFormatSymbols(
                        Locale.forLanguageTag("cs-CZ"));

        return new DecimalFormat("0.00", symbols).format(value);
    }

    private boolean isRecentTeacherMark(Mark mark) {
        if (mark.local || mark.editTime <= 0L) {
            return false;
        }

        long age = System.currentTimeMillis() - mark.editTime;

        return age >= 0
                && age <= 24L * 60 * 60 * 1000;
    }
    /**
     * Keeps grade labels consistently aligned while making heavier marks
     * visually more prominent. Weight 2 is 18sp; weight 9 is 32sp.
     */
    private float gradeTextSizeForWeight(double weight) {
        if (Double.isNaN(weight) || Double.isInfinite(weight) || weight <= 0) {
            weight = 1;
        }
        return (float) Math.max(16.0, Math.min(36.0, 14.0 + weight * 2.0));
    }

    /** Vrátí pouze skutečný volitelný podtitulek známky z pole Theme. */
    private String resolveGradeSmallDescription(String theme) {
        return theme == null ? "" : theme.trim();
    }

    private void addMarkRow(
            LinearLayout details,
            Subject subject,
            Mark mark) {

        View divider = new View(this);
        divider.setBackgroundColor(borderColor);

        LinearLayout.LayoutParams dividerParams =
                new LinearLayout.LayoutParams(-1, dp(1));

        dividerParams.topMargin = dp(7);
        dividerParams.bottomMargin = dp(9);

        details.addView(divider, dividerParams);

        LinearLayout row = new LinearLayout(this);
        // The grade sits in a fixed-width column and is vertically centered
        // against the full detail block, no matter how many note lines it has.
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));

        details.addView(row);

        TextView grade = text(
                mark.value,
                gradeTextSizeForWeight(mark.points ? 1 : mark.weight),
                isRecentTeacherMark(mark)
                        ? android.graphics.Color.rgb(229, 57, 53)
                        : accentColor,
                true
        );
        grade.setGravity(Gravity.CENTER);
        grade.setIncludeFontPadding(false);

        row.addView(grade,
                new LinearLayout.LayoutParams(dp(62), -2));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(8), 0, dp(6), dp(8));

        row.addView(info,
                new LinearLayout.LayoutParams(0, -2, 1));

        info.addView(text(
                mark.caption.isEmpty()
                        ? "Bez popisu" : mark.caption,
                14, textColor, true));

        String weightText = mark.points
                ? "Bodová známka"
                : "Váha: " + format(mark.weight);
        info.addView(text(
                formatDate(mark.date) + "  •  " + weightText,
                12, secondaryColor, false));

        // Theme je volitelný: známky bez něj nedostanou prázdný řádek ani náhradní váhu.
        String smallDescription = resolveGradeSmallDescription(mark.theme);
        if (!smallDescription.isEmpty()) {
            info.addView(text(smallDescription, 11, secondaryColor, false));
        }

        if (mark.local) {
            LinearLayout buttons = new LinearLayout(this);
            buttons.setOrientation(LinearLayout.VERTICAL);

            row.addView(buttons,
                    new LinearLayout.LayoutParams(dp(66), -2));

            TextView edit = text(
                    "Upravit", 12, accentColor, true);

            edit.setGravity(Gravity.CENTER);
            edit.setPadding(0, dp(5), 0, dp(5));

            buttons.addView(edit);

            edit.setOnClickListener(v -> {
                expandedSubject = subject.name;
                showSubjects();
                showEditMarkDialog(subject, mark);
            });

            TextView remove = text(
                    "Odebrat", 12, secondaryColor, false);

            remove.setGravity(Gravity.CENTER);
            remove.setPadding(0, dp(5), 0, dp(5));

            buttons.addView(remove);

            remove.setOnClickListener(v -> confirmRemove(subject, mark));
        }
    }

    private static final String[] GRADE_OPTIONS = {
            "1", "1-", "2", "2-", "3", "3-", "4", "4-", "5"
    };

    private String[] weightOptions() {
        String[] options = new String[10];

        for (int i = 0; i < 10; i++) {
            options[i] = String.valueOf(i + 1);
        }

        return options;
    }

    private boolean isGradeOption(String value) {
        for (String option : GRADE_OPTIONS) {
            if (option.equals(value)) return true;
        }
        return false;
    }

    private String weightSelection(double weight) {
        if (weight >= 1 && weight <= 10
                && weight == Math.rint(weight)) {
            return String.valueOf((int) weight);
        }

        return null;
    }

    private TextView choiceField(String hint, String selected) {
        TextView field = text(
                selected == null ? hint + "  ▾" : selected + "  ▾",
                15,
                selected == null ? secondaryColor : textColor,
                false
        );

        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(dp(12), 0, dp(12), 0);
        field.setMinHeight(dp(50));
        field.setBackground(round(fieldColor, borderColor, 12));
        field.setTag(selected);

        return field;
    }

    private void addChoiceField(
            LinearLayout container, TextView field) {

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, dp(50));

        params.topMargin = dp(7);
        params.bottomMargin = dp(7);

        container.addView(field, params);
    }

    private void showPicker(

            String title, String[] options, TextView field) {
        setTimetableFullWidth(false);

        StyledDialog d = makeStyledDialog(title);

        String selected = (String) field.getTag();

        for (String option : options) {
            boolean isSelected = option.equals(selected);

            TextView button = text(
                    option,
                    14,
                    isSelected ? Color.WHITE : textColor,
                    true
            );

            button.setGravity(Gravity.CENTER_VERTICAL);
            button.setPadding(dp(14), 0, dp(14), 0);
            button.setMinHeight(dp(32));

            button.setBackground(round(
                    isSelected ? accentColor : fieldColor,
                    isSelected ? accentColor : borderColor,
                    9
            ));

            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(-1, dp(34));

            params.bottomMargin = dp(3);
            d.body.addView(button, params);

            button.setOnClickListener(v -> {
                field.setTag(option);
                field.setText(option + "  ▾");
                field.setTextColor(textColor);
                d.dialog.dismiss();
            });
        }

        dialogAction(d, "Zavřít", false, d.dialog::dismiss);

        d.dialog.show();
    }

    private void showAddMarkDialog(Subject subject) {
        setTimetableFullWidth(false);
        StyledDialog d = makeStyledDialog("Přidat známku");

        d.body.addView(text(
                subject.name, 14, accentColor, true));

        TextView grade = choiceField("Vyber známku", null);
        addChoiceField(d.body, grade);

        grade.setOnClickListener(v ->
                showPicker("Vyber známku", GRADE_OPTIONS, grade));

        TextView weight = choiceField("Vyber váhu", null);
        addChoiceField(d.body, weight);

        weight.setOnClickListener(v ->
                showPicker("Vyber váhu", weightOptions(), weight));

        EditText caption = input("Popis známky");
        d.body.addView(caption);

        d.body.addView(text(
                "Známka se uloží pouze do této aplikace.",
                12, secondaryColor, false));

        dialogAction(d, "Zrušit", false, d.dialog::dismiss);

        dialogAction(d, "Přidat", true, () -> {
            try {
                String value = (String) grade.getTag();
                String selectedWeight = (String) weight.getTag();

                if (value == null || selectedWeight == null) {
                    Toast.makeText(this,
                            "Vyber známku i váhu.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }

                gradeToNumber(value);
                double w = Double.parseDouble(selectedWeight);

                Mark mark = new Mark();
                mark.value = value;
                mark.weight = w;

                mark.caption = caption.getText().toString().trim();

                if (mark.caption.isEmpty()) {
                    mark.caption = "Vlastní známka";
                }

                mark.date = new SimpleDateFormat(
                        "yyyy-MM-dd", Locale.ROOT).format(new Date());

                mark.note = "";
                mark.local = true;

                subject.marks.add(mark);
                expandedSubject = subject.name;

                saveLocalMarks();
                d.dialog.dismiss();
                showSubjects();

            } catch (Exception e) {
                Toast.makeText(this,
                        "Nepodařilo se přidat známku.",
                        Toast.LENGTH_SHORT).show();
            }
        });

        d.dialog.show();
    }

    private void showEditMarkDialog(
            Subject subject, Mark mark) {
        setTimetableFullWidth(false);

        StyledDialog d = makeStyledDialog("Upravit známku");

        d.body.addView(text(
                subject.name, 14, accentColor, true));

        TextView grade = choiceField(
                "Vyber známku",
                isGradeOption(mark.value) ? mark.value : null
        );

        addChoiceField(d.body, grade);

        grade.setOnClickListener(v ->
                showPicker("Vyber známku", GRADE_OPTIONS, grade));

        TextView weight = choiceField(
                "Vyber váhu", weightSelection(mark.weight));

        addChoiceField(d.body, weight);

        weight.setOnClickListener(v ->
                showPicker("Vyber váhu", weightOptions(), weight));

        EditText caption = input("Popis známky");
        caption.setText(mark.caption);
        d.body.addView(caption);

        d.body.addView(text(
                "Datum: " + formatDate(mark.date),
                12, secondaryColor, false));

        dialogAction(d, "Zrušit", false, d.dialog::dismiss);

        dialogAction(d, "Uložit", true, () -> {
            try {
                String value = (String) grade.getTag();
                String selectedWeight = (String) weight.getTag();

                if (value == null || selectedWeight == null) {
                    Toast.makeText(this,
                            "Vyber známku i váhu.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }

                gradeToNumber(value);

                mark.value = value;
                mark.weight = Double.parseDouble(selectedWeight);
                mark.caption = caption.getText().toString().trim();

                if (mark.caption.isEmpty()) {
                    mark.caption = "Vlastní známka";
                }

                expandedSubject = subject.name;
                saveLocalMarks();

                d.dialog.dismiss();
                showSubjects();

            } catch (Exception e) {
                Toast.makeText(this,
                        "Nepodařilo se uložit změny.",
                        Toast.LENGTH_SHORT).show();
            }
        });

        d.dialog.show();
    }

    private void confirmRestoreSubjectMarks(Subject subject) {
        if (subject == null) return;
        int localCount = 0;
        for (Mark mark : subject.marks) {
            if (mark != null && mark.local) localCount++;
        }
        if (localCount == 0) {
            Toast.makeText(this,
                    "U tohoto předmětu nejsou žádné vlastní známky k obnovení.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        StyledDialog d = makeStyledDialog("Obnovit předmět?");
        d.body.addView(text(
                "Odstraní se " + localCount + (localCount == 1
                        ? " ručně přidaná nebo upravená známka" : " ručně přidaných nebo upravených známek")
                        + " u předmětu „" + subject.name + "“. Oficiální známky z Bakalářů zůstanou beze změny.",
                14, secondaryColor, false));
        dialogAction(d, "Zrušit", false, d.dialog::dismiss);
        dialogAction(d, "Obnovit", true, () -> {
            for (int i = subject.marks.size() - 1; i >= 0; i--) {
                Mark mark = subject.marks.get(i);
                if (mark != null && mark.local) subject.marks.remove(i);
            }
            expandedSubject = subject.name;
            saveLocalMarks();
            d.dialog.dismiss();
            showSubjects();
            Toast.makeText(this, "Předmět byl obnoven podle Bakalářů.",
                    Toast.LENGTH_SHORT).show();
        });
        d.dialog.show();
    }

    private void confirmRemove(Subject subject, Mark mark) {
        StyledDialog d = makeStyledDialog("Odebrat známku?");

        d.body.addView(text(
                "Známka bude odstraněna pouze z této aplikace.",
                14, secondaryColor, false));

        dialogAction(d, "Zrušit", false, d.dialog::dismiss);

        dialogAction(d, "Odebrat", true, () -> {
            subject.marks.remove(mark);
            expandedSubject = subject.name;

            saveLocalMarks();
            d.dialog.dismiss();
            showSubjects();
        });

        d.dialog.show();
    }

    private void saveLocalMarks() {
        try {
            JSONObject root = new JSONObject();

            for (Subject subject : subjects) {
                JSONArray list = new JSONArray();

                for (Mark mark : subject.marks) {
                    if (!mark.local) continue;

                    JSONObject item = new JSONObject();
                    item.put("value", mark.value);
                    item.put("caption", mark.caption);
                    item.put("theme", mark.theme);
                    item.put("date", mark.date);
                    item.put("weight", mark.weight);
                    list.put(item);
                }

                if (list.length() > 0) {
                    root.put(subject.name, list);
                }
            }

            if (!SecurePreferences.putString(this, prefs, LOCAL_KEY, root.toString())) {
                Toast.makeText(this,
                        "Vlastní známky se nepodařilo bezpečně uložit. Původní data zůstala zachována.",
                        Toast.LENGTH_LONG).show();
            }

        } catch (Exception e) {
            android.util.Log.w("LocalMarks", "Vlastní známky se nepodařilo uložit.", e);
        }
    }

    private void showSettings() {
        // Nastavení je dialog nad aktuální stránkou; neměň rozložení stránky pod ním.
        StyledDialog d = makeStyledDialog("Nastavení");

        if (demoMode) {
            d.body.addView(text("DEMO režim · ukázková data, nic se neodesílá",
                    13, accentColor, true));
        } else {
            d.body.addView(text(baseUrl(), 13, secondaryColor, false));
            String username = SecurePreferences.getString(this, prefs, USER_KEY, "");
            if (!username.isEmpty()) {
                d.body.addView(text(
                        "Účet: " + username, 13, secondaryColor, false));
            }
        }

        settingRow(d.body, "Změnit účet",
                "Přepnout, přidat nebo odebrat účet",
                () -> {
                    d.dialog.dismiss();
                    showAccountsScreen();
                });

        settingRow(d.body,
                dark ? "Zapnout světlý režim" : "Zapnout tmavý režim",
                "Změna se použije okamžitě",
                () -> {
                    d.dialog.dismiss();
                    dark = !dark;
                    prefs.edit().putBoolean(DARK_KEY, dark).apply();
                    rebuildVisiblePageAfterAppearanceChange();
                });

        d.body.addView(text(
                "Velikost aplikace", 15, textColor, true));

        LinearLayout sizes = new LinearLayout(this);
        sizes.setGravity(Gravity.CENTER);
        sizes.setOrientation(LinearLayout.HORIZONTAL);

        addSizeOption(sizes, "A−", 0.85f);
        addSizeOption(sizes, "A", 1.0f);
        addSizeOption(sizes, "A+", 1.15f);

        LinearLayout.LayoutParams sizesParams =
                new LinearLayout.LayoutParams(-1, -2);
        sizesParams.topMargin = dp(8);
        sizesParams.bottomMargin = dp(16);
        d.body.addView(sizes, sizesParams);

        // Technické informace o intervalu a poslední aktualizaci nejsou součástí
        // uživatelského nastavení. Aktualizace a interní evidence běží beze změny.
        addNotificationSettingsRow(d.body);

        settingRow(d.body, "Obnovit známky",
                "Načíst aktuální data",
                () -> {
                    d.dialog.dismiss();
                    refreshMarks();
                });

        settingRow(d.body, "Limit upozornění na absenci",
                String.format(Locale.getDefault(), "Červené upozornění od %.0f %%", absencePredictionLimit()),
                () -> {
                    d.dialog.dismiss();
                    showAbsencePredictionLimitDialog();
                });

        settingRow(d.body, "Zásady ochrany osobních údajů",
                "Jak aplikace pracuje s údaji",
                () -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                android.net.Uri.parse(PRIVACY_POLICY_URL)));
                    } catch (android.content.ActivityNotFoundException e) {
                        Toast.makeText(this, PRIVACY_POLICY_URL, Toast.LENGTH_LONG).show();
                    }
                });

        if (demoMode) {
            settingRow(d.body, "Obnovit demo data",
                    "Vrátit ukázková data do původního stavu",
                    () -> {
                        d.dialog.dismiss();
                        confirmResetDemoData();
                    });
        }

        settingRow(d.body, demoMode ? "Ukončit demo režim" : "Odhlásit se",
                demoMode ? "Přejít na skutečný účet nebo přihlášení"
                        : "Odebrat tento účet z telefonu; ostatní účty zůstanou",
                () -> {
                    d.dialog.dismiss();
                    logout();
                });

        dialogAction(d, "Zavřít", false, d.dialog::dismiss);
        d.dialog.show();
    }

    private void addNotificationSettingsRow(LinearLayout container) {
        boolean enabled = prefs.getBoolean(NOTIFICATIONS_ENABLED_KEY, false);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(12), dp(10));
        row.setBackground(round(fieldColor, borderColor, 14));
        row.setClickable(true);
        row.setFocusable(true);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));

        labels.addView(text("Oznámení", 15, textColor, true));
        TextView subtitle = text(notificationSettingsSummary(enabled), 12, secondaryColor, false);
        LinearLayout.LayoutParams subtitleParams =
                new LinearLayout.LayoutParams(-1, -2);
        subtitleParams.topMargin = dp(4);
        labels.addView(subtitle, subtitleParams);

        android.widget.Switch toggle = new android.widget.Switch(this);
        toggle.setChecked(enabled);
        row.addView(toggle, new LinearLayout.LayoutParams(-2, -2));
        attachNotificationSwitchListener(toggle, subtitle);
        row.setOnClickListener(v -> toggle.performClick());

        LinearLayout.LayoutParams rowParams =
                new LinearLayout.LayoutParams(-1, -2);
        rowParams.bottomMargin = dp(9);
        container.addView(row, rowParams);

        if (!enabled) return;
        // Bez výjimky z optimalizace baterie Android kontroly málo otevírané aplikace
        // odkládá i o půl dne (originální aplikace dostává push ze serveru Bakalářů).
        boolean unrestricted = NotificationJobService.isIgnoringBatteryOptimizations(this);
        settingRow(container, "Rychlejší oznámení",
                unrestricted
                        ? "Zapnuto · Android kontroly na pozadí neomezuje"
                        : "Doporučeno · vypni optimalizaci baterie pro Moje Známky",
                this::openBatteryOptimizationSettings);
        settingRow(container, "Stav kontrol na pozadí",
                "Kdy proběhla poslední kontrola a co ji zdržuje",
                () -> {
                    StyledDialog d = makeStyledDialog("Stav kontrol");
                    d.body.addView(text(NotificationJobService.getDiagnostics(this),
                            13, textColor, false));
                    dialogAction(d, "Zavřít", false, d.dialog::dismiss);
                    d.dialog.show();
                });
    }

    /** Systémový seznam optimalizace baterie (nevyžaduje zvláštní oprávnění ani schválení Google Play). */
    private void openBatteryOptimizationSettings() {
        Toast.makeText(this,
                "Najdi Moje Známky a nastav „Neoptimalizovat“ / „Bez omezení“.",
                Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Exception e) {
            // Některé úpravy Androidu tuto obrazovku nemají – otevřeme detail aplikace (Baterie).
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName())));
        }
    }

    private String notificationSettingsSummary(boolean enabled) {
        if (!enabled) return "Vypnuto · nové známky, přijaté zprávy a nástěnka";
        return areSystemNotificationsAllowed()
                ? "Zapnuto · upozornění se kontrolují na pozadí"
                : "Zapnuto · povol oznámení také v Androidu";
    }

    private void attachNotificationSwitchListener(android.widget.Switch toggle,
                                                   TextView subtitle) {
        toggle.setOnCheckedChangeListener((button, checked) -> {
            if (!setAppNotificationsEnabled(checked)) {
                button.setOnCheckedChangeListener(null);
                button.setChecked(!checked);
                attachNotificationSwitchListener(toggle, subtitle);
                return;
            }
            subtitle.setText(notificationSettingsSummary(checked));
        });
    }

    private boolean setAppNotificationsEnabled(boolean enabled) {
        if (enabled && demoMode) {
            Toast.makeText(this,
                    "V demo režimu se oznámení nekontrolují – přihlas se ke skutečnému účtu.",
                    Toast.LENGTH_LONG).show();
            return false;
        }
        if (enabled) {
            if (refreshToken == null || refreshToken.isEmpty()) {
                Toast.makeText(this,
                        "Nejdříve se přihlas do Bakalářů.", Toast.LENGTH_LONG).show();
                return false;
            }
            prefs.edit().putBoolean(NOTIFICATIONS_ENABLED_KEY, true).apply();
            if (!NotificationJobService.schedule(this, true)) {
                prefs.edit().putBoolean(NOTIFICATIONS_ENABLED_KEY, false).apply();
                NotificationJobService.cancel(this);
                String scheduleError = NotificationJobService.getLastScheduleError();
                if (scheduleError == null || scheduleError.trim().isEmpty()) {
                    scheduleError = "Příčina není známá. V Logcatu vyhledej MojeZnamkyNotifications.";
                }
                Toast.makeText(this,
                        "Oznámení se nepodařilo naplánovat: " + scheduleError,
                        Toast.LENGTH_LONG).show();
                return false;
            }
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFICATION_PERMISSION_REQUEST_CODE);
            } else if (!areSystemNotificationsAllowed()) {
                openSystemNotificationSettings();
            } else {
                Toast.makeText(this,
                        "Upozornění zapnuta. Kontrola na pozadí může být systémem odložena.",
                        Toast.LENGTH_LONG).show();
            }
            return true;
        }

        prefs.edit().putBoolean(NOTIFICATIONS_ENABLED_KEY, false).apply();
        NotificationJobService.cancel(this);
        Toast.makeText(this, "Upozornění vypnuta.", Toast.LENGTH_SHORT).show();
        return true;
    }

    private boolean areSystemNotificationsAllowed() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            android.app.NotificationManager manager =
                    (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager == null || !manager.areNotificationsEnabled()) return false;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.app.NotificationChannel grades =
                        manager.getNotificationChannel("baka_new_grades");
                android.app.NotificationChannel messages =
                        manager.getNotificationChannel("baka_new_messages");
                if (grades != null && grades.getImportance()
                        == android.app.NotificationManager.IMPORTANCE_NONE) return false;
                if (messages != null && messages.getImportance()
                        == android.app.NotificationManager.IMPORTANCE_NONE) return false;
            }
            return true;
        }
        return true;
    }

    private void openSystemNotificationSettings() {
        android.content.Intent intent;
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            intent = new android.content.Intent(
                    android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
        } else {
            intent = new android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName()));
        }
        try {
            startActivity(intent);
        } catch (Exception e) {
            android.content.Intent fallback = new android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName()));
            try {
                startActivity(fallback);
            } catch (Exception ignored) {
                Toast.makeText(this,
                        "Otevři nastavení aplikace a povol její oznámení.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    /**
     * Překreslí rozhraní po změně vzhledu, ale ponechá otevřenou stránku
     * a pozici posunu. Data se použijí z aktuální paměti, pokud už byla načtena.
     */
    private void rebuildVisiblePageAfterAppearanceChange() {
        String pageToRestore = (activePage == null || activePage.isEmpty())
                ? "grades" : activePage;
        int savedScrollY = scroll == null ? 0 : scroll.getScrollY();
        if (timetableHorizontalScrollView != null) {
            timetableHorizontalScrollX = timetableHorizontalScrollView.getScrollX();
        }

        pendingRestoreScrollY = savedScrollY;
        pendingScrollRestore = true;

        applyColors();
        activePage = pageToRestore;
        buildScreen();
        activePage = pageToRestore;
        restoreActivePage();

        // restoreActivePage řeší pozici stránky; pojistka udrží aktuální
        // svislý posun i tehdy, když už není aktivní obnova po otočení.
        final int targetY = "timetable".equals(pageToRestore) ? 0 : savedScrollY;
        if (scroll != null) {
            scroll.post(() -> {
                if (scroll != null) scroll.scrollTo(0, Math.max(0, targetY));
            });
        }
    }

    private void addSizeOption(
            LinearLayout container, String label, float scale) {

        TextView option = text(label, 14, textColor, true);
        option.setGravity(Gravity.CENTER);
        option.setPadding(dp(8), dp(12), dp(8), dp(12));
        option.setBackground(round(fieldColor, borderColor, 12));

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, -2, 1);

        params.leftMargin = dp(4);
        params.rightMargin = dp(4);

        container.addView(option, params);

        option.setOnClickListener(v -> {
            uiScale = scale;
            prefs.edit().putFloat(SCALE_KEY, scale).apply();

            rebuildVisiblePageAfterAppearanceChange();

            if ("A".equals(label)) {
                normalScaleTapCount++;

                if (normalScaleTapCount >= 10) {
                    normalScaleTapCount = 0;
                    showSecretMessage();
                }
            }
        });
    }

    private void settingRow(
            LinearLayout container,
            String title,
            String description,
            Runnable action) {

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(round(fieldColor, borderColor, 14));
        row.setClickable(true);
        row.setFocusable(true);

        row.addView(text(title, 15, textColor, true));

        if (description != null && !description.isEmpty()) {
            TextView subtitle =
                    text(description, 12, secondaryColor, false);

            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(-1, -2);

            params.topMargin = dp(4);
            row.addView(subtitle, params);
        }

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);

        params.bottomMargin = dp(9);
        container.addView(row, params);

        row.setOnClickListener(v -> action.run());
    }

    private void clearWebSessionData() {
        try {
            android.webkit.CookieManager cookieManager = android.webkit.CookieManager.getInstance();
            cookieManager.removeAllCookies(null);
            cookieManager.flush();
        } catch (Exception e) {
            android.util.Log.w("WebViewSecurity", "Cookies WebView se nepodařilo odstranit.", e);
        }
        try {
            android.webkit.WebStorage.getInstance().deleteAllData();
        } catch (Exception e) {
            android.util.Log.w("WebViewSecurity", "Lokální data WebView se nepodařilo odstranit.", e);
        }

        if (receivedMessagesWebView != null) {
            receivedMessagesWebView.stopLoading();
            View parent = (View) receivedMessagesWebView.getParent();
            if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(receivedMessagesWebView);
            receivedMessagesWebView.destroy();
            receivedMessagesWebView = null;
        }
        receivedWebViewLoading = false;
        receivedWebViewAttempted = false;
        receivedWebViewExtractionRunning = false;
        receivedWebViewExtractionAttempts = 0;

        if (timetableAttendanceWebView != null) {
            timetableAttendanceWebView.stopLoading();
            View parent = (View) timetableAttendanceWebView.getParent();
            if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(timetableAttendanceWebView);
            timetableAttendanceWebView.destroy();
            timetableAttendanceWebView = null;
        }
        timetableAttendanceRequestGeneration++;
        timetableAttendanceWebViewLoading = false;
        timetableAttendanceWebViewReady = false;
    }

    private void clearInMemoryAccountData() {
        subjects.clear();
        accountProfile = null;
        accountUserType = "";
        accountCanSendMessages = false;
        absenceData = null;
        semesterFinalMarks = null;
        semesterMeasures = null;
        receivedMessagesData = null;
        noticeboardMessagesData = null;
        receivedMessagesError = null;
        noticeboardMessagesError = null;
        receivedWebViewError = null;
        receivedMessagesFromWebHistory = false;
        timetableData = null;
        timetableSubjectsData = null;
        timetableAttendanceData = null;
        timetableAttendanceMode = "";
        timetableAttendanceDate = "";
    }

    /** Jiná škola = další účet. Stávající účet zůstává přihlášený (dříve se jeho data mazala). */
    private void changeServer() {
        showLoginDialog(null, null);
    }

    private void confirmClearLocalMarks() {
        int count = 0;

        for (Subject subject : subjects) {
            for (Mark mark : subject.marks) {
                if (mark.local) {
                    count++;
                }
            }
        }

        StyledDialog d = makeStyledDialog("Smazat vlastní známky?");

        d.body.addView(text(
                "Opravdu chceš odstranit všech " + count
                        + " vlastních známek? Oficiální známky "
                        + "v Bakalářích se nezmění.",
                14, secondaryColor, false));

        dialogAction(d, "Zrušit", false, d.dialog::dismiss);

        dialogAction(d, "Smazat vše", true, () -> {
            for (Subject subject : subjects) {
                for (int i = subject.marks.size() - 1; i >= 0; i--) {
                    if (subject.marks.get(i).local) {
                        subject.marks.remove(i);
                    }
                }
            }

            prefs.edit().remove(LOCAL_KEY).apply();

            d.dialog.dismiss();
            showSubjects();

            Toast.makeText(
                    this,
                    "Vlastní známky byly odstraněny.",
                    Toast.LENGTH_SHORT
            ).show();
        });

        d.dialog.show();
    }

    /** Odhlášení aktivního účtu = jeho odebrání z telefonu; v demo režimu ukončení dema. */
    private void logout() {
        if (demoMode) {
            exitDemoMode();
        } else if (account != null) {
            confirmRemoveAccount(account);
        } else {
            showLoginDialog(null);
        }
    }

    // ================================================================ účty a demo režim

    /** Seznam účtů: přepnutí, přidání, odebrání a demo režim. */
    private void showAccountsScreen() {
        setTimetableFullWidth(false);
        StyledDialog d = makeStyledDialog("Účty");
        d.body.addView(text(
                "Každý účet má vlastní známky, rozvrh, absenci, zprávy i nastavení. "
                        + "Přepnutí nevyžaduje nové přihlášení.",
                12, secondaryColor, false));

        AccountRegistry registry = AccountStore.load(this);
        String activeId = account == null ? "" : account.id;
        for (AccountRegistry.Account item : registry.accounts()) {
            addAccountRow(d, item, item.id.equals(activeId));
        }
        // Demo nabízíme jen tehdy, když není přihlášený žádný skutečný účet
        // (nebo když je demo právě zapnuté, aby bylo vidět, kde uživatel je).
        if (demoMode || registry.accounts().isEmpty()) {
            addAccountRow(d, AccountRegistry.demo(), demoMode);
        }

        TextView add = actionText("+ Přidat účet");
        add.setContentDescription("Přidat účet Bakalářů");
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(-2, -2);
        addParams.topMargin = dp(8);
        d.body.addView(add, addParams);
        add.setOnClickListener(v -> {
            d.dialog.dismiss();
            showLoginDialog(null, null);
        });

        dialogAction(d, "Zavřít", false, d.dialog::dismiss);
        d.dialog.show();
    }

    private void addAccountRow(StyledDialog d, AccountRegistry.Account item, boolean active) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(10), dp(12));
        row.setBackground(round(active ? cardColor : fieldColor,
                active ? accentColor : borderColor, 14));
        row.setClickable(true);
        row.setFocusable(true);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        labels.addView(titleRow, new LinearLayout.LayoutParams(-1, -2));

        String title = item.isDemo() ? "Demo režim"
                : item.username.isEmpty() ? "Účet Bakalářů" : item.username;
        TextView titleView = text(title, 15, textColor, true);
        titleView.setMaxLines(1);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleRow.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1f));
        if (item.isDemo()) titleRow.addView(accountBadge("DEMO", false));
        if (active) titleRow.addView(accountBadge("AKTIVNÍ", true));

        String place;
        String status;
        boolean warning = false;
        if (item.isDemo()) {
            place = "Ukázková data bez přihlášení";
            status = "Nic se neodesílá do Bakalářů";
        } else {
            place = (item.schoolName.isEmpty() ? "" : item.schoolName + "\n") + item.server;
            SharedPreferences itemPrefs = AccountStore.prefs(this, item);
            String storedToken = itemPrefs.getString(TOKEN_KEY, null);
            if (storedToken == null || storedToken.isEmpty()) {
                status = "Nepřihlášen · klepni a přihlas se znovu";
                warning = true;
            } else if (itemPrefs.getBoolean(AccountStore.SESSION_INVALID_KEY, false)) {
                status = "Přihlášení vypršelo · klepni a přihlas se znovu";
                warning = true;
            } else {
                status = "Přihlášen";
            }
        }
        TextView placeView = text(place, 12, secondaryColor, false);
        LinearLayout.LayoutParams placeParams = new LinearLayout.LayoutParams(-1, -2);
        placeParams.topMargin = dp(3);
        labels.addView(placeView, placeParams);
        TextView statusView = text(status, 12,
                warning ? Color.rgb(225, 75, 80) : secondaryColor, warning);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, -2);
        statusParams.topMargin = dp(3);
        labels.addView(statusView, statusParams);

        if (!item.isDemo()) {
            TextView remove = actionText("Odebrat");
            remove.setContentDescription("Odebrat účet " + title);
            remove.setPadding(dp(10), dp(8), dp(4), dp(8));
            row.addView(remove, new LinearLayout.LayoutParams(-2, -2));
            remove.setOnClickListener(v -> {
                d.dialog.dismiss();
                confirmRemoveAccount(item);
            });
        }

        String description = title + (active ? ", aktivní účet" : "") + ", " + status;
        row.setContentDescription(description);
        row.setOnClickListener(v -> {
            if (active) {
                if (!item.isDemo() && !"Přihlášen".equals(status)) {
                    d.dialog.dismiss();
                    showLoginDialog(null, item);
                } else {
                    Toast.makeText(this, "Tento účet je právě aktivní.", Toast.LENGTH_SHORT).show();
                }
                return;
            }
            d.dialog.dismiss();
            if (item.isDemo()) enterDemoMode();
            else switchToAccount(item);
        });

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = dp(9);
        d.body.addView(row, rowParams);
    }

    private TextView accountBadge(String label, boolean accent) {
        TextView badge = text(label, 10, accent ? Color.WHITE : accentColor, true);
        badge.setPadding(dp(7), dp(2), dp(7), dp(2));
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(8));
        if (accent) {
            shape.setColor(accentColor);
        } else {
            shape.setColor(Color.TRANSPARENT);
            shape.setStroke(dp(1), accentColor);
        }
        badge.setBackground(shape);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.leftMargin = dp(6);
        badge.setLayoutParams(params);
        return badge;
    }

    /** Pruh na hlavní stránce, aby demo nebylo možné zaměnit se skutečným účtem. */
    private void addDemoBanner() {
        // Kompaktní jednořádkový pruh, aby se všechny dlaždice menu vešly na obrazovku.
        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(14), dp(8), dp(8), dp(8));
        banner.setBackground(round(cardColor, accentColor, 14));
        banner.setContentDescription("Demo režim: ukázková smyšlená data. Nic se neodesílá.");

        TextView info = text("DEMO · smyšlená data", 13, accentColor, true);
        info.setMaxLines(1);
        info.setEllipsize(android.text.TextUtils.TruncateAt.END);
        banner.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView login = text("Přihlásit se →", 13, accentColor, true);
        login.setPadding(dp(10), dp(6), dp(6), dp(6));
        login.setClickable(true);
        login.setFocusable(true);
        login.setContentDescription("Přihlásit se ke skutečnému účtu");
        login.setOnClickListener(v -> showLoginDialog(null, null));
        banner.addView(login, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout.LayoutParams bannerParams = new LinearLayout.LayoutParams(-1, -2);
        bannerParams.bottomMargin = dp(8);
        subjectList.addView(banner, bannerParams);
    }

    /** Připraví izolované úložiště demo režimu a lokální ukázkový server. */
    private void prepareDemoMode() {
        prefs.edit()
                .putString(SERVER_KEY, DemoBackend.SERVER)
                .putString(SCHOOL_NAME_KEY, "Ukázková střední škola (DEMO)")
                .putBoolean(NOTIFICATIONS_ENABLED_KEY, false)
                .apply();
        final SharedPreferences demoPrefs = prefs;
        demoBackend = new DemoBackend(new DemoBackend.State() {
            @Override public String load() { return demoPrefs.getString(DEMO_STATE_KEY, ""); }
            @Override public void save(String json) { demoPrefs.edit().putString(DEMO_STATE_KEY, json).apply(); }
        }, java.time.LocalDate.now(java.time.ZoneId.of("Europe/Prague")));
    }

    private void enterDemoMode() {
        AccountRegistry registry = AccountStore.load(this);
        registry.setActive(AccountRegistry.DEMO_ID);
        if (!AccountStore.save(this, registry)) {
            Toast.makeText(this, "Demo režim se nepodařilo zapnout.", Toast.LENGTH_LONG).show();
            return;
        }
        restartForAccountSwitch();
    }

    /** Konec dema: první skutečný účet, nebo přihlašovací obrazovka. */
    private void exitDemoMode() {
        AccountRegistry registry = AccountStore.load(this);
        if (registry.accounts().isEmpty()) {
            registry.clearActive();
        } else {
            registry.setActive(registry.accounts().get(0).id);
        }
        AccountStore.save(this, registry);
        restartForAccountSwitch();
    }

    @android.annotation.SuppressLint("ApplySharedPref") // záměrně synchronní zápis
    private void confirmResetDemoData() {
        StyledDialog d = makeStyledDialog("Obnovit demo data?");
        d.body.addView(text("Vlastní známky, přečtené zprávy a ukázkové omluvenky v demo režimu "
                + "se vrátí do původního stavu. Skutečné účty to neovlivní.", 14, secondaryColor, false));
        dialogAction(d, "Zrušit", false, d.dialog::dismiss);
        dialogAction(d, "Obnovit", true, () -> {
            d.dialog.dismiss();
            boolean keepDark = dark;
            float keepScale = uiScale;
            prefs.edit().clear().putBoolean(DARK_KEY, keepDark).putFloat(SCALE_KEY, keepScale).commit();
            SecurePreferences.deleteKey(prefs);
            Toast.makeText(this, "Demo data byla obnovena.", Toast.LENGTH_SHORT).show();
            restartForAccountSwitch();
        });
        d.dialog.show();
    }

    private void switchToAccount(AccountRegistry.Account target) {
        AccountRegistry registry = AccountStore.load(this);
        if (registry.find(target.id) == null) {
            Toast.makeText(this, "Účet už neexistuje.", Toast.LENGTH_SHORT).show();
            return;
        }
        registry.setActive(target.id);
        if (!AccountStore.save(this, registry)) {
            Toast.makeText(this, "Účet se nepodařilo přepnout.", Toast.LENGTH_LONG).show();
            return;
        }
        restartForAccountSwitch();
    }

    private void confirmRemoveAccount(AccountRegistry.Account target) {
        StyledDialog d = makeStyledDialog("Odebrat účet?");
        String name = target.username.isEmpty() ? "Účet" : target.username;
        d.body.addView(text(name + "\n" + target.server, 14, textColor, true));
        d.body.addView(text("Účet se odhlásí a jeho data v telefonu (známky, rozvrh, zprávy, vlastní "
                + "známky a nastavení) se odstraní. Ostatní účty zůstanou beze změny. "
                + "Údaje ve škole se nemění.", 13, secondaryColor, false));
        dialogAction(d, "Zrušit", false, d.dialog::dismiss);
        dialogAction(d, "Odebrat", true, () -> {
            d.dialog.dismiss();
            removeAccount(target);
        });
        d.dialog.show();
    }

    /** Odstraní účet a jen jeho data i klíče; aktivní účet nahradí jiný účet nebo demo režim. */
    @android.annotation.SuppressLint("ApplySharedPref") // záměrně synchronní zápis
    private void removeAccount(AccountRegistry.Account target) {
        if (removingAccount) return;
        removingAccount = true;
        final boolean wasActive = account != null && target.id.equals(account.id);
        if (wasActive) {
            // Žádné nové obnovení dat aktivního účtu během odhlašování.
            autoRefreshHandler.removeCallbacks(autoRefreshRunnable);
            NotificationJobService.cancel(this);
        }
        Toast.makeText(this, "Odhlašuji účet…", Toast.LENGTH_SHORT).show();

        // Zámek přihlášení může právě držet obnova tokenu přes síť (aplikace nebo kontrola
        // na pozadí). Na hlavním vlákně by se na něj čekalo a aplikace by zamrzla, proto
        // odhlášení běží ve vlastním vlákně a obrazovku přepneme až po dokončení.
        new Thread(() -> {
            boolean ok;
            SharedPreferences targetPrefs = AccountStore.prefs(this, target);
            synchronized (AUTH_TOKEN_LOCK) {
                ok = SecurePreferences.clearAccountData(targetPrefs);
                if (ok) {
                    SecurePreferences.deleteKey(targetPrefs);
                    SecurePreferences.deleteKeyAlias(target.tokenKeyAlias);
                    if (target.usesLegacyStorage()) {
                        // Původní soubor si ponechá nastavení vzhledu pro další účet.
                        targetPrefs.edit().remove(AccountStore.SESSION_INVALID_KEY).commit();
                    } else {
                        targetPrefs.edit().clear().commit();
                        deleteSharedPreferences(target.prefsName);
                    }
                    AccountRegistry registry = AccountStore.load(this);
                    registry.remove(target.id);
                    ok = AccountStore.save(this, registry);
                }
            }
            final boolean removed = ok;
            runOnUiThread(() -> {
                removingAccount = false;
                if (isFinishing() || isDestroyed()) return;
                if (!removed) {
                    if (wasActive) {
                        NotificationJobService.ensureScheduled(this);
                        startAutoRefresh();
                    }
                    Toast.makeText(this,
                            "Lokální data účtu se nepodařilo bezpečně odstranit. Účet zůstal přihlášený.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                Toast.makeText(this, "Účet byl odebrán.", Toast.LENGTH_SHORT).show();
                if (wasActive) {
                    restartForAccountSwitch();
                } else {
                    showAccountsScreen();
                }
            });
        }, "MojeZnamkyRemoveAccount").start();
    }

    /** Nabídne nové přihlášení účtu s vypršelou relací (nejvýš jednou za spuštění). */
    private void promptReloginOnce() {
        if (reloginPromptShown || demoMode || account == null || isFinishing() || isDestroyed()) return;
        reloginPromptShown = true;
        showLoginDialog("Přihlášení k účtu vypršelo.", account);
    }

    /**
     * Bezpečné přepnutí účtu: zastaví kontroly a oznámení předchozího účtu, smaže cookies
     * webových částí a spustí hlavní obrazovku znovu bez dat předchozího účtu v paměti.
     */
    private void restartForAccountSwitch() {
        NotificationJobService.cancel(this);
        clearWebSessionData();
        android.app.NotificationManager manager =
                (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.cancelAll();
        NewsWidget.updateAll(this);
        Intent restart = new Intent(this, MainActivity.class);
        restart.putExtra(EXTRA_ACCOUNT_SWITCH, true);
        restart.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(restart);
        finish();
        overridePendingTransition(0, 0);
    }

    private void showSecretMessage() {
        setTimetableFullWidth(false);
        StyledDialog d = makeStyledDialog("Proč Moje Známky");

        d.body.addView(text(
                "Tato aplikace vznikla jako protest proti zrušení přehledu průměru a možnosti předvídání známek.",
                16,
                textColor,
                false
        ));

        dialogAction(d, "Zavřít", true, d.dialog::dismiss);
        d.dialog.show();
    }

    private void showMessage(String message) {
        setTimetableFullWidth(false);
        subjectList.removeAllViews();

        TextView view = text(
                message, 14, secondaryColor, false);

        view.setPadding(dp(2), dp(8), dp(2), dp(16));
        subjectList.addView(view);
    }

    private class StyledDialog {
        final Dialog dialog;
        final LinearLayout body;
        final LinearLayout actions;

        StyledDialog(Dialog dialog,
                     LinearLayout body,
                     LinearLayout actions) {
            this.dialog = dialog;
            this.body = body;
            this.actions = actions;
        }
    }

    private StyledDialog makeStyledDialog(String title) {
        Dialog dialog = new Dialog(this);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(22), dp(20), dp(22), dp(14));
        panel.setBackground(round(cardColor, borderColor, 22));

        panel.addView(text(title, 22, textColor, true));

        ScrollView bodyScroll = new ScrollView(this);
        bodyScroll.setFillViewport(false);
        bodyScroll.setVerticalScrollBarEnabled(true);
        bodyScroll.setClipToPadding(false);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(12), 0, dp(4));

        bodyScroll.addView(
                body,
                new ScrollView.LayoutParams(-1, -2)
        );

        panel.addView(
                bodyScroll,
                new LinearLayout.LayoutParams(-1, -2)
        );

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams actionsParams =
                new LinearLayout.LayoutParams(-1, -2);
        actionsParams.topMargin = dp(12);

        panel.addView(actions, actionsParams);

        dialog.setContentView(panel);

        // Nastav polohu a šířku ještě před zobrazením dialogu.
        Window window = dialog.getWindow();

        int screenWidth = getResources()
                .getDisplayMetrics().widthPixels;

        int screenHeight = getResources()
                .getDisplayMetrics().heightPixels;

        int dialogWidth = Math.min(dp(440), screenWidth - dp(36));

        if (window != null) {
            window.setBackgroundDrawableResource(
                    android.R.color.transparent);

            WindowManager.LayoutParams params =
                    window.getAttributes();

            params.width = dialogWidth;
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.gravity = Gravity.CENTER;
            params.dimAmount = 0.5f;

            window.setAttributes(params);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        // Po zobrazení uprav pouze výšku obsahu, nikoli polohu okna.
        dialog.setOnShowListener(v -> {
            int maxBodyHeight = (int) (screenHeight * 0.72f);
            int bodyWidth = Math.max(dp(100), dialogWidth - dp(44));

            body.measure(
                    View.MeasureSpec.makeMeasureSpec(
                            bodyWidth, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(
                            0, View.MeasureSpec.UNSPECIFIED)
            );

            if (body.getMeasuredHeight() > maxBodyHeight) {
                ViewGroup.LayoutParams bodyParams =
                        bodyScroll.getLayoutParams();

                bodyParams.height = maxBodyHeight;
                bodyScroll.setLayoutParams(bodyParams);
            }
        });

        return new StyledDialog(dialog, body, actions);
    }

    private TextView dialogAction(
            StyledDialog dialog,
            String label,
            boolean primary,
            Runnable action) {

        TextView button = text(
                label, 14,
                primary ? Color.WHITE : textColor,
                true);

        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(15), dp(11), dp(15), dp(11));

        button.setBackground(round(
                primary ? accentColor : fieldColor,
                primary ? accentColor : borderColor,
                13));

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-2, -2);

        params.leftMargin = dp(8);
        dialog.actions.addView(button, params);
        button.setOnClickListener(v -> action.run());

        return button;
    }

    private EditText input(String hint) {
        EditText input = new EditText(this);

        input.setHint(hint);
        input.setTextColor(textColor);
        input.setHintTextColor(secondaryColor);
        input.setTextSize(15 * uiScale);
        input.setSingleLine(true);
        input.setPadding(dp(12), 0, dp(12), 0);
        input.setBackground(round(fieldColor, borderColor, 12));

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, dp(50));

        params.topMargin = dp(7);
        params.bottomMargin = dp(7);

        input.setLayoutParams(params);

        return input;
    }

    private TextView actionText(String label) {
        TextView button = text(label, 14, accentColor, true);

        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(12), dp(10), dp(12), dp(10));
        button.setBackground(round(
                dark
                        ? Color.rgb(35, 52, 67)
                        : Color.rgb(239, 246, 253),
                accentColor,
                12));

        return button;
    }

    private TextView text(
            String value,
            float size,
            int color,
            boolean bold) {

        TextView text = new TextView(this);

        text.setText(value);
        text.setTextSize(size * uiScale);
        text.setTextColor(color);

        if (bold) {
            text.setTypeface(null, Typeface.BOLD);
        }

        return text;
    }

    private GradientDrawable round(
            int fill, int stroke, int radius) {

        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), stroke);

        return shape;
    }

    private static double gradeToNumber(String raw) {
        return GradeAverage.gradeToNumber(raw);
    }

    private String formatDate(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "Datum neuvedeno";
        }

        String date = value.trim();

        if (date.length() >= 10) {
            String[] parts = date.substring(0, 10).split("-");

            if (parts.length == 3 && parts[0].length() == 4) {
                return parts[2] + "." + parts[1] + "." + parts[0];
            }
        }

        return date;
    }

    private String format(double value) {
        DecimalFormatSymbols symbols =
                new DecimalFormatSymbols(
                        Locale.forLanguageTag("cs-CZ"));

        return new DecimalFormat("0.##", symbols).format(value);
    }

    private String enc(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8");
    }

    private int dp(int value) {
        return (int) (value * uiScale * getResources()
                .getDisplayMetrics().density + 0.5f);
    }

    private String loadToken() {
        return AccountStore.readToken(prefs, tokenKeyAlias);
    }

    private void saveToken(String token) throws Exception {
        AccountStore.writeToken(prefs, tokenKeyAlias, token);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_SAVE_TIMETABLE_EXPORT) return;

        java.io.File pendingPdf = new java.io.File(getCacheDir(), PENDING_TIMETABLE_PDF_FILE);
        java.io.File pendingJpg = new java.io.File(getCacheDir(), PENDING_TIMETABLE_JPG_FILE);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            //noinspection ResultOfMethodCallIgnored
            pendingPdf.delete();
            //noinspection ResultOfMethodCallIgnored
            pendingJpg.delete();
            return;
        }

        java.io.File pendingFile = pendingJpg.isFile() ? pendingJpg : pendingPdf;
        boolean jpg = pendingFile.equals(pendingJpg);
        if (!pendingFile.isFile() || pendingFile.length() == 0L) {
            Toast.makeText(this, "Export už není k dispozici. Zkus ho vytvořit znovu.", Toast.LENGTH_LONG).show();
            //noinspection ResultOfMethodCallIgnored
            pendingPdf.delete();
            //noinspection ResultOfMethodCallIgnored
            pendingJpg.delete();
            return;
        }

        Uri destination = data.getData();
        try (InputStream input = new java.io.FileInputStream(pendingFile);
             OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
            if (output == null) throw new IllegalStateException("Cílový soubor nelze otevřít.");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            output.flush();
            Toast.makeText(this, jpg ? "Rozvrh byl uložen jako JPG." : "Rozvrh byl uložen jako PDF.",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            android.util.Log.e("TimetableExport", "Uložení exportu selhalo.", e);
            Toast.makeText(this, "Export se nepodařilo uložit: "
                    + (e.getMessage() == null ? "neznámá chyba" : e.getMessage()),
                    Toast.LENGTH_LONG).show();
        } finally {
            //noinspection ResultOfMethodCallIgnored
            pendingPdf.delete();
            //noinspection ResultOfMethodCallIgnored
            pendingJpg.delete();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0
                    && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                NotificationJobService.schedule(this, true);
                Toast.makeText(this, "Oznámení Androidu jsou povolena.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this,
                        "Bez oprávnění Androidu se upozornění nezobrazí. Můžeš ho povolit v nastavení aplikace.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (refreshToken != null && !refreshToken.isEmpty()) {
            NotificationJobService.ensureScheduled(this);
            long interval = autoRefreshIntervalMs();
            if (interval > 0L && lastRefreshAttemptAt > 0
                    && System.currentTimeMillis() - lastRefreshAttemptAt >= interval) {
                refreshMarks();
                refreshCurrentPageData();
            }

            startAutoRefresh();
        }
    }

    @Override
    protected void onPause() {
        autoRefreshHandler.removeCallbacks(autoRefreshRunnable);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        autoRefreshHandler.removeCallbacks(autoRefreshRunnable);
        stopTimetableClock();
        executor.shutdownNow();
        if (receivedMessagesWebView != null) {
            View parent = (View) receivedMessagesWebView.getParent();
            if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(receivedMessagesWebView);
            receivedMessagesWebView.stopLoading();
            receivedMessagesWebView.destroy();
            receivedMessagesWebView = null;
        }
        if (timetableAttendanceWebView != null) {
            View parent = (View) timetableAttendanceWebView.getParent();
            if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(timetableAttendanceWebView);
            timetableAttendanceWebView.stopLoading();
            timetableAttendanceWebView.destroy();
            timetableAttendanceWebView = null;
        }
        super.onDestroy();
    }

    private static class Subject {
        String name = "Neznámý předmět";
        String officialAverage = "";

        final ArrayList<Mark> marks = new ArrayList<>();

        double average() {
            double sum = 0;
            double weights = 0;

            for (Mark mark : marks) {
                if (mark.points || mark.weight <= 0) {
                    continue;
                }

                try {
                    double grade = gradeToNumber(mark.value);
                    sum += grade * mark.weight;
                    weights += mark.weight;
                } catch (IllegalArgumentException ignored) {
                    // Nečíselnou známku přeskočíme.
                }
            }

            return weights == 0
                    ? Double.NaN
                    : sum / weights;
        }
    }

    private static class Mark {
        String value = "?";
        String caption = "";
        String theme = "";
        String note = "";
        String typeNote = "";
        String date = "";

        double weight = 1;

        boolean points = false;
        boolean local = false;
        long editTime = -1L;
    }

    private long parseBakalariTimestamp(String value) {
        if (value == null || value.trim().isEmpty()) {
            return -1L;
        }

        String input = value.trim();

        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd"
        };

        for (String pattern : patterns) {
            try {
                java.text.SimpleDateFormat format =
                        new java.text.SimpleDateFormat(
                                pattern,
                                java.util.Locale.US
                        );

                format.setLenient(false);

                java.text.ParsePosition position =
                        new java.text.ParsePosition(0);

                java.util.Date parsed =
                        format.parse(input, position);

                if (parsed != null
                        && position.getIndex() == input.length()) {
                    return parsed.getTime();
                }
            } catch (Exception ignored) {
            }
        }

        return -1L;
    }
}
