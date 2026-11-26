package cz.bakaprumery.app;

import android.annotation.SuppressLint;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Pravidelná kontrola nových známek a zpráv i v době, kdy MainActivity neběží.
 * Používá systémový JobScheduler, takže není potřeba přidávat další Gradle knihovnu.
 */
public class NotificationJobService extends JobService {
    private static final String TAG = "MojeZnamkyNotifications";

    private static final String SERVER_KEY = "server_url";
    private static final String TOKEN_KEY = "refresh_token";
    private static final String USER_KEY = "username";
    private static final String ENABLED_KEY = "notifications_enabled";

    // Hlavní běh je jednorázová úloha, kterou po každé kontrole znovu naplánujeme.
    // Periodická úloha slouží jen jako záloha, kdyby jednorázová úloha nebyla obnovena.
    private static final int PERIODIC_JOB_ID = 48150;
    private static final int FOLLOW_UP_JOB_ID = 48151;
    // Okamžitá kontrola spouštěná budíkem. Expedited job má vlastní kvótu a v Doze
    // ani v nízkých standby skupinách se neodkládá o hodiny jako běžné úlohy.
    private static final int EXPEDITED_JOB_ID = 48152;
    private static final int ALARM_REQUEST_CODE = 48170;
    private static final long CHECK_INTERVAL_MS = 15L * 60L * 1000L;
    private static final long WATCHDOG_INTERVAL_MS = 6L * 60L * 60L * 1000L;
    private static final long WATCHDOG_FLEX_MS = 60L * 60L * 1000L;
    private static final long RETRY_BACKOFF_MS = 5L * 60L * 1000L;

    private static final String LAST_ATTEMPT_KEY = "notif_last_attempt_at";
    private static final String LAST_SUCCESS_KEY = "notif_last_success_at";
    private static final String LAST_BOARD_SUCCESS_KEY = "notif_last_board_success_at";
    private static final String LAST_BOARD_COUNT_KEY = "notif_last_board_count";
    private static final String LAST_ERROR_KEY = "notif_last_error";
    private static final String LAST_TRIGGER_KEY = "notif_last_trigger";
    private static final String LAST_DELIVERY_SUCCESS_KEY = "notif_last_delivery_success_at";
    private static final String LAST_DELIVERY_FAILURE_KEY = "notif_last_delivery_failure";

    private static final AtomicBoolean CHECK_IN_PROGRESS = new AtomicBoolean(false);

    private static final int GRADE_NOTIFICATION_ID = 48160;
    private static final int MESSAGE_NOTIFICATION_ID = 48161;
    private static final int TIMETABLE_NOTIFICATION_ID = 48162;
    private static final String CHANNEL_TIMETABLE = "baka_timetable_changes";
    private static final String CHANNEL_GRADES = "baka_new_grades";
    private static final String CHANNEL_MESSAGES = "baka_new_messages";

    private static volatile String lastScheduleError = "";

    public static String getLastScheduleError() {
        return lastScheduleError;
    }

    private final AtomicBoolean stopRequested = new AtomicBoolean(false);
    private volatile Thread runningThread;
    /** Účet, pro který běží aktuální kontrola – po přepnutí účtu se data nesmí promíchat. */
    private volatile AccountRegistry.Account jobAccount;
    private volatile SharedPreferences jobPrefsRef;

    private SharedPreferences jobPrefs() {
        SharedPreferences prefs = jobPrefsRef;
        return prefs != null ? prefs : AccountStore.activePrefs(this);
    }

    private String jobTokenAlias() {
        AccountRegistry.Account account = jobAccount;
        return account == null ? AccountRegistry.LEGACY_TOKEN_ALIAS : account.tokenKeyAlias;
    }

    /** Oznámení zobrazíme jen tehdy, když je kontrolovaný účet stále aktivní. */
    private boolean jobAccountStillActive() {
        AccountRegistry.Account checked = jobAccount;
        AccountRegistry.Account active = AccountStore.active(this);
        return checked != null && active != null && !active.isDemo() && checked.id.equals(active.id);
    }

    /**
     * Zajistí pravidelnou kontrolu po otevření aplikace. Nevyvolává opakovanou
     * okamžitou kontrolu při každém návratu na obrazovku; respektuje čas posledního pokusu.
     */
    public static void ensureScheduled(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;

        SharedPreferences prefs = AccountStore.activePrefs(context);
        if (!prefs.getBoolean(ENABLED_KEY, false)
                || empty(prefs.getString(TOKEN_KEY, null))) {
            cancel(context);
            return;
        }

        JobScheduler scheduler = (JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE);
        if (scheduler == null) return;

        if (!hasExpectedWatchdogJob(scheduler)) {
            schedulePeriodic(context, scheduler);
        }
        long lastAttempt = prefs.getLong(LAST_ATTEMPT_KEY, 0L);
        long delay = lastAttempt <= 0L
                ? 0L
                : Math.max(0L, CHECK_INTERVAL_MS - Math.max(0L, System.currentTimeMillis() - lastAttempt));
        if (!hasJob(scheduler, FOLLOW_UP_JOB_ID) && !CHECK_IN_PROGRESS.get()) {
            scheduleOneShot(context, scheduler, delay);
        }
        if (!hasAlarm(context)) scheduleAlarm(context, Math.max(delay, 60_000L));
    }

    /** Zapne plánování a při runInitialCheck=true naplánuje kontrolu hned. */
    public static boolean schedule(Context context, boolean runInitialCheck) {
        lastScheduleError = "";
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            lastScheduleError = "Android nepodporuje JobScheduler.";
            return false;
        }

        SharedPreferences prefs = AccountStore.activePrefs(context);
        if (!prefs.getBoolean(ENABLED_KEY, false)) {
            lastScheduleError = "Upozornění jsou v aplikaci vypnutá.";
            return false;
        }
        if (empty(prefs.getString(TOKEN_KEY, null))) {
            lastScheduleError = "V úložišti aplikace chybí přihlašovací token. Zkus se znovu přihlásit.";
            Log.e(TAG, lastScheduleError);
            return false;
        }

        JobScheduler scheduler = (JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE);
        if (scheduler == null) {
            lastScheduleError = "Android neposkytl službu JobScheduler.";
            Log.e(TAG, lastScheduleError);
            return false;
        }

        String declarationError = validateServiceDeclaration(context);
        if (declarationError != null) {
            lastScheduleError = declarationError;
            Log.e(TAG, declarationError);
            return false;
        }

        if (!hasExpectedWatchdogJob(scheduler)) {
            schedulePeriodic(context, scheduler);
        }
        if (!hasAlarm(context)) scheduleAlarm(context, CHECK_INTERVAL_MS);

        if (runInitialCheck) {
            // Nezastavuj kontrolu, která už právě běží; její dokončení naplánuje další běh.
            if (CHECK_IN_PROGRESS.get()) return true;
            // Při zapnutí nebo ručním vyžádání nahradíme čekající úlohu okamžitým během.
            scheduler.cancel(FOLLOW_UP_JOB_ID);
            return scheduleOneShot(context, scheduler, 0L);
        }

        if (!hasJob(scheduler, FOLLOW_UP_JOB_ID) && !CHECK_IN_PROGRESS.get()) {
            long lastAttempt = prefs.getLong(LAST_ATTEMPT_KEY, 0L);
            long delay = lastAttempt <= 0L
                    ? 0L
                    : Math.max(0L, CHECK_INTERVAL_MS - Math.max(0L, System.currentTimeMillis() - lastAttempt));
            return scheduleOneShot(context, scheduler, delay);
        }
        return true;
    }

    /** Ověří, že manifest obsahuje aktivní JobService se systémovým bind oprávněním. */
    private static String validateServiceDeclaration(Context context) {
        ComponentName component = new ComponentName(context, NotificationJobService.class);
        try {
            ServiceInfo info = context.getPackageManager().getServiceInfo(component, 0);
            if (info == null) {
                return "Android v manifestu nenalezl NotificationJobService.";
            }
            if (!info.enabled) {
                return "NotificationJobService je v AndroidManifest.xml vypnutá.";
            }
            if (!"android.permission.BIND_JOB_SERVICE".equals(info.permission)) {
                return "U NotificationJobService chybí android.permission.BIND_JOB_SERVICE v AndroidManifest.xml.";
            }
            return null;
        } catch (PackageManager.NameNotFoundException e) {
            return "NotificationJobService není deklarovaná uvnitř <application> v AndroidManifest.xml.";
        } catch (Exception e) {
            Log.e(TAG, "Kontrola deklarace JobService selhala.", e);
            return "Deklaraci NotificationJobService se nepodařilo ověřit: " + e.getClass().getSimpleName();
        }
    }

    public static void cancel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE);
            if (scheduler != null) {
                scheduler.cancel(PERIODIC_JOB_ID);
                scheduler.cancel(FOLLOW_UP_JOB_ID);
                scheduler.cancel(EXPEDITED_JOB_ID);
            }
        }
        android.app.AlarmManager alarms =
                (android.app.AlarmManager) context.getSystemService(ALARM_SERVICE);
        if (alarms != null) alarms.cancel(alarmIntent(context, PendingIntent.FLAG_UPDATE_CURRENT));
        NotificationManager manager =
                (NotificationManager) context.getSystemService(NOTIFICATION_SERVICE);
        // Oznámení obsahují známky a nadpisy zpráv, po odhlášení je proto smažeme všechna.
        if (manager != null) manager.cancelAll();
    }

    private static boolean hasExpectedWatchdogJob(JobScheduler scheduler) {
        try {
            List<JobInfo> jobs = scheduler.getAllPendingJobs();
            if (jobs == null) return false;
            for (JobInfo job : jobs) {
                if (job.getId() == PERIODIC_JOB_ID && job.isPeriodic()
                        && job.getIntervalMillis() == WATCHDOG_INTERVAL_MS
                        && job.getFlexMillis() == WATCHDOG_FLEX_MS) return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "Nepodařilo se ověřit záložní kontrolu.", e);
        }
        return false;
    }

    private static boolean hasJob(JobScheduler scheduler, int jobId) {
        try {
            List<JobInfo> jobs = scheduler.getAllPendingJobs();
            if (jobs == null) return false;
            for (JobInfo job : jobs) {
                if (job.getId() == jobId) return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "Nepodařilo se zjistit naplánované úlohy.", e);
        }
        return false;
    }

    /** Budík kontroly: spustí okamžitou kontrolu a naplánuje další budík. */
    static void onAlarm(Context context) {
        SharedPreferences prefs = AccountStore.activePrefs(context);
        if (!prefs.getBoolean(ENABLED_KEY, false) || empty(prefs.getString(TOKEN_KEY, null))) {
            cancel(context);
            return;
        }
        // Další budík nastavíme hned, aby řetěz nepřerušil ani pád kontroly.
        scheduleAlarm(context, CHECK_INTERVAL_MS);
        if (CHECK_IN_PROGRESS.get()) return;
        JobScheduler scheduler = (JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE);
        if (scheduler == null) return;
        ComponentName component = new ComponentName(context, NotificationJobService.class);
        // setExpedited existuje až od Androidu 12 (API 31); na Androidu 8–11 by
        // volání shodilo aplikaci (NoSuchMethodError), proto rovnou běžná úloha.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) try {
            JobInfo job = new JobInfo.Builder(EXPEDITED_JOB_ID, component)
                    .setExpedited(true)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .build();
            if (scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS) return;
        } catch (Exception e) {
            // Vyčerpaná kvóta okamžitých úloh – níže použijeme běžnou úlohu.
            Log.w(TAG, "Okamžitou kontrolu se nepodařilo naplánovat: " + e.getClass().getSimpleName());
        }
        scheduler.cancel(FOLLOW_UP_JOB_ID);
        scheduleOneShot(context, scheduler, 0L);
    }

    /**
     * setAndAllowWhileIdle zazvoní i v režimu Doze (nepřesně, nejvýš zhruba jednou za 9–15 min)
     * a nepotřebuje oprávnění k přesným budíkům. Běžné úlohy JobScheduleru Android u málo
     * otevíraných aplikací odkládá i o celý den.
     */
    private static void scheduleAlarm(Context context, long delayMs) {
        android.app.AlarmManager alarms =
                (android.app.AlarmManager) context.getSystemService(ALARM_SERVICE);
        if (alarms == null) return;
        try {
            alarms.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    android.os.SystemClock.elapsedRealtime() + Math.max(0L, delayMs),
                    alarmIntent(context, PendingIntent.FLAG_UPDATE_CURRENT));
        } catch (Exception e) {
            Log.w(TAG, "Budík kontroly se nepodařilo nastavit: " + e.getClass().getSimpleName());
        }
    }

    private static boolean hasAlarm(Context context) {
        return alarmIntent(context, PendingIntent.FLAG_NO_CREATE) != null;
    }

    private static PendingIntent alarmIntent(Context context, int flags) {
        Intent intent = new Intent(context, NotificationAlarmReceiver.class)
                .setAction(NotificationAlarmReceiver.ACTION_CHECK);
        return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent,
                flags | PendingIntent.FLAG_IMMUTABLE);
    }

    private static boolean schedulePeriodic(Context context, JobScheduler scheduler) {
        ComponentName component = new ComponentName(context, NotificationJobService.class);
        try {
            JobInfo watchdog = new JobInfo.Builder(PERIODIC_JOB_ID, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(WATCHDOG_INTERVAL_MS, WATCHDOG_FLEX_MS)
                    .setPersisted(true)
                    .build();
            int result = scheduler.schedule(watchdog);
            if (result == JobScheduler.RESULT_SUCCESS) return true;
            lastScheduleError = "Nepodařilo se naplánovat záložní kontrolu.";
            Log.e(TAG, lastScheduleError);
            return false;
        } catch (Exception e) {
            lastScheduleError = "Plánování záložní kontroly selhalo: " + e.getClass().getSimpleName();
            Log.e(TAG, lastScheduleError, e);
            return false;
        }
    }

    private static boolean scheduleOneShot(Context context, JobScheduler scheduler, long delayMs) {
        ComponentName component = new ComponentName(context, NotificationJobService.class);
        try {
            JobInfo.Builder builder = new JobInfo.Builder(FOLLOW_UP_JOB_ID, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .setBackoffCriteria(RETRY_BACKOFF_MS, JobInfo.BACKOFF_POLICY_LINEAR)
                    .setOverrideDeadline(Math.max(0L, delayMs) + 10L * 60L * 1000L);
            if (delayMs > 0L) builder.setMinimumLatency(delayMs);
            int result = scheduler.schedule(builder.build());
            if (result == JobScheduler.RESULT_SUCCESS) return true;
            lastScheduleError = "Android odmítl naplánovat další kontrolu.";
            Log.e(TAG, lastScheduleError);
            return false;
        } catch (Exception e) {
            lastScheduleError = "Plánování další kontroly selhalo: " + e.getClass().getSimpleName();
            Log.e(TAG, lastScheduleError, e);
            return false;
        }
    }

    /** Stav kontrol bez ukládání obsahu zpráv, známek nebo přihlašovacích údajů. */
    public static String getDiagnostics(Context context) {
        SharedPreferences prefs = AccountStore.activePrefs(context);
        long attempt = prefs.getLong(LAST_ATTEMPT_KEY, 0L);
        long success = prefs.getLong(LAST_SUCCESS_KEY, 0L);
        long boardSuccess = prefs.getLong(LAST_BOARD_SUCCESS_KEY, 0L);
        int boardCount = prefs.getInt(LAST_BOARD_COUNT_KEY, -1);
        String error = prefs.getString(LAST_ERROR_KEY, "");
        String trigger = prefs.getString(LAST_TRIGGER_KEY, "");

        StringBuilder result = new StringBuilder();
        result.append("Poslední pokus: ").append(formatTime(attempt));
        if (!empty(trigger)) result.append(" (").append(trigger).append(')');
        result.append("\nPoslední úplná kontrola: ").append(formatTime(success));
        result.append("\nNástěnka: ").append(formatTime(boardSuccess));
        if (boardCount >= 0) result.append(" · ").append(boardCount).append(" položek");
        if (!empty(error)) result.append("\nPoslední chyba: ").append(error);
        else if (attempt == 0L) result.append("\nZatím neproběhla žádná kontrola.");
        result.append("\nDostupnost oznámení: ")
                .append(notificationUnavailableReason(context, prefs) == null
                        ? "povolena" : notificationUnavailableReason(context, prefs));
        result.append("\nPoslední úspěšné předání oznámení: ")
                .append(formatTime(prefs.getLong(LAST_DELIVERY_SUCCESS_KEY, 0L)));
        String deliveryFailure = prefs.getString(LAST_DELIVERY_FAILURE_KEY, "");
        if (!empty(deliveryFailure)) result.append("\nPoslední chyba oznámení: ").append(deliveryFailure);
        result.append("\nPlánovaná kontrola: ").append(pendingJobState(context, FOLLOW_UP_JOB_ID));
        result.append("\nZáložní kontrola: ").append(pendingJobState(context, PERIODIC_JOB_ID));
        result.append("\nBudík kontroly: ").append(hasAlarm(context) ? "nastaven" : "není nastaven");
        result.append("\nOptimalizace baterie: ")
                .append(isIgnoringBatteryOptimizations(context) ? "vypnuta (kontroly bez omezení)" : "zapnuta (Android může kontroly odkládat)");
        if (Build.VERSION.SDK_INT >= 28) {
            android.app.usage.UsageStatsManager usage = (android.app.usage.UsageStatsManager)
                    context.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usage != null) result.append("\nSkupina aplikace v Androidu: ")
                    .append(standbyBucketLabel(usage.getAppStandbyBucket()));
        }
        return result.toString();
    }

    @SuppressLint("NewApi")
    private static String pendingJobState(Context context, int jobId) {
        JobScheduler scheduler = (JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE);
        if (scheduler == null) return "JobScheduler není dostupný";
        try {
            JobInfo job = scheduler.getPendingJob(jobId);
            if (job == null) return "není naplánována";
            if (Build.VERSION.SDK_INT >= 36) {
                int[] reasons = scheduler.getPendingJobReasons(jobId);
                if (reasons == null || reasons.length == 0) return "naplánována; důvod čekání není znám";
                ArrayList<String> labels = new ArrayList<>();
                for (int reason : reasons) labels.add(pendingReasonLabel(reason));
                return "čeká: " + android.text.TextUtils.join(", ", labels);
            }
            if (Build.VERSION.SDK_INT >= 34) {
                return "čeká: " + pendingReasonLabel(scheduler.getPendingJobReason(jobId));
            }
            return "naplánována; Android neposkytuje diagnostiku důvodu čekání";
        } catch (Exception e) {
            return "stav nelze zjistit (" + e.getClass().getSimpleName() + ")";
        }
    }

    private static String pendingReasonLabel(int reason) {
        if (reason == JobScheduler.PENDING_JOB_REASON_APP) return "stav aplikace";
        if (reason == JobScheduler.PENDING_JOB_REASON_APP_STANDBY) return "pohotovostní limit aplikace";
        if (reason == JobScheduler.PENDING_JOB_REASON_BACKGROUND_RESTRICTION) return "omezení běhu na pozadí";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_BATTERY_NOT_LOW) return "omezení baterie";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_CHARGING) return "čeká na nabíjení";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_CONNECTIVITY) return "čeká na připojení k síti";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_CONTENT_TRIGGER) return "čeká na změnu obsahu";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_DEVICE_IDLE) return "čeká na nečinnost zařízení";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_MINIMUM_LATENCY) return "ještě nevypršel interval";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_PREFETCH) return "odloženo kvůli přednačítání";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_STORAGE_NOT_LOW) return "omezení úložiště";
        if (reason == JobScheduler.PENDING_JOB_REASON_CONSTRAINT_DEADLINE) return "čeká na termín spuštění";
        if (reason == JobScheduler.PENDING_JOB_REASON_DEVICE_STATE) return "stav zařízení";
        if (reason == JobScheduler.PENDING_JOB_REASON_EXECUTING) return "právě probíhá";
        if (reason == JobScheduler.PENDING_JOB_REASON_INVALID_JOB_ID) return "neplatné ID úlohy";
        if (reason == JobScheduler.PENDING_JOB_REASON_JOB_SCHEDULER_OPTIMIZATION) return "optimalizace Androidu";
        if (reason == JobScheduler.PENDING_JOB_REASON_QUOTA) return "limit naplánovaných úloh";
        if (reason == JobScheduler.PENDING_JOB_REASON_USER) return "omezení uživatelem";
        if (reason == JobScheduler.PENDING_JOB_REASON_UNDEFINED) return "neznámý důvod";
        return "důvod " + reason;
    }

    static boolean isIgnoringBatteryOptimizations(Context context) {
        android.os.PowerManager power =
                (android.os.PowerManager) context.getSystemService(POWER_SERVICE);
        return power != null && power.isIgnoringBatteryOptimizations(context.getPackageName());
    }

    private static String standbyBucketLabel(int bucket) {
        switch (bucket) {
            case android.app.usage.UsageStatsManager.STANDBY_BUCKET_ACTIVE: return "aktivní";
            case android.app.usage.UsageStatsManager.STANDBY_BUCKET_WORKING_SET: return "často používaná";
            case android.app.usage.UsageStatsManager.STANDBY_BUCKET_FREQUENT: return "občas používaná";
            case android.app.usage.UsageStatsManager.STANDBY_BUCKET_RARE: return "zřídka používaná (kontroly výrazně omezeny)";
            case android.app.usage.UsageStatsManager.STANDBY_BUCKET_RESTRICTED: return "omezená (kontroly nejvýš jednou denně)";
            default: return "skupina " + bucket;
        }
    }

    private static String formatTime(long timestamp) {
        if (timestamp <= 0L) return "nikdy";
        return new SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.forLanguageTag("cs-CZ"))
                .format(new Date(timestamp));
    }

    private static String safeError(Exception error) {
        if (error == null) return "neznámá chyba";
        String message = error.getMessage();
        if (message != null && message.matches("HTTP \\d{3}")) return message;
        if (error instanceof java.net.SocketTimeoutException) return "časový limit připojení";
        if (error instanceof java.net.UnknownHostException) return "server se nepodařilo najít";
        if (error instanceof java.io.IOException) return "chyba síťového spojení";
        return error.getClass().getSimpleName();
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!CHECK_IN_PROGRESS.compareAndSet(false, true)) {
            // Druhý typ úlohy právě běží. Nesmíme resetovat jeho stop příznak;
            // jinak by souběžné spuštění mohlo způsobit, že zastavovaný běh
            // omylem zavolá jobFinished() nad již zrušenými parametry.
            Log.i(TAG, "Kontrola už běží; duplicitní úlohu přeskočím.");
            return false;
        }
        stopRequested.set(false);

        AccountRegistry.Account account = AccountStore.active(this);
        if (account == null || account.isDemo()) {
            // Demo režim ani stav bez účtu nikdy nekontroluje školní server.
            CHECK_IN_PROGRESS.set(false);
            return false;
        }
        jobAccount = account;
        jobPrefsRef = AccountStore.prefs(this, account);

        Thread thread = new Thread(() -> {
            boolean retry = false;
            try {
                runNotificationCheck(params.getJobId());
            } catch (Exception e) {
                retry = true;
                Log.w(TAG, "Kontrola Bakalářů na pozadí selhala: " + safeError(e));
            } finally {
                CHECK_IN_PROGRESS.set(false);
                if (!stopRequested.get()) {
                    jobFinished(params, retry);
                    SharedPreferences prefs = jobPrefs();
                    if (prefs.getBoolean(ENABLED_KEY, false)
                            && !empty(prefs.getString(TOKEN_KEY, null))) {
                        JobScheduler scheduler = (JobScheduler) getSystemService(JOB_SCHEDULER_SERVICE);
                        if (scheduler != null) {
                            if (retry && params.getJobId() == PERIODIC_JOB_ID) {
                                // Selhání záložní úlohy nesmí čekat dalších šest hodin.
                                if (!hasJob(scheduler, FOLLOW_UP_JOB_ID)) {
                                    scheduleOneShot(NotificationJobService.this, scheduler, RETRY_BACKOFF_MS);
                                }
                            } else if (!retry && (params.getJobId() == FOLLOW_UP_JOB_ID
                                    || params.getJobId() == EXPEDITED_JOB_ID)) {
                                // Kontrola proběhla; záložní jednorázovou úlohu posuneme o celý interval.
                                scheduleOneShot(NotificationJobService.this, scheduler, CHECK_INTERVAL_MS);
                            } else if (!retry && !hasJob(scheduler, FOLLOW_UP_JOB_ID)) {
                                // Záložní úloha doplní jednorázovou kontrolu jen tehdy, když chybí.
                                scheduleOneShot(NotificationJobService.this, scheduler, CHECK_INTERVAL_MS);
                            }
                        }
                    }
                }
            }
        }, "MojeZnamkyNotificationCheck");
        runningThread = thread;
        thread.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        stopRequested.set(true);
        Thread thread = runningThread;
        if (thread != null) thread.interrupt();
        // Android může úlohu zopakovat, například po ukončení procesu nebo při změně podmínek.
        return true;
    }

    private void runNotificationCheck(int jobId) throws Exception {
        SharedPreferences prefs = jobPrefs();
        if (!prefs.getBoolean(ENABLED_KEY, false)) return;

        long attemptTime = System.currentTimeMillis();
        String trigger = jobId == EXPEDITED_JOB_ID ? "budík (okamžitá kontrola)"
                : jobId == FOLLOW_UP_JOB_ID ? "plánovaná kontrola" : "záložní kontrola";
        prefs.edit()
                .putLong(LAST_ATTEMPT_KEY, attemptTime)
                .putString(LAST_TRIGGER_KEY, trigger)
                .remove(LAST_ERROR_KEY)
                .apply();

        String storedToken = prefs.getString(TOKEN_KEY, null);
        if (empty(storedToken)) {
            prefs.edit().putString(LAST_ERROR_KEY, "chybí přihlášení").apply();
            throw new Exception("Přihlášení do Bakalářů chybí.");
        }

        String server = prefs.getString(SERVER_KEY, "https://znamky.panska.cz");
        if (empty(server)) server = "https://znamky.panska.cz";
        server = trimSlash(server.trim());
        String account = accountKey(this, prefs);

        String accessToken;
        try {
            accessToken = obtainAccessToken(prefs, server);
        } catch (Exception e) {
            prefs.edit().putString(LAST_ERROR_KEY, "Přihlášení: " + safeError(e)).apply();
            throw e;
        }

        boolean canDeliverNotifications = notificationsAllowed();
        String deliveryUnavailable = notificationUnavailableReason(this, prefs);
        SharedPreferences.Editor deliveryState = prefs.edit();
        if (deliveryUnavailable == null) {
            deliveryState.remove(LAST_DELIVERY_FAILURE_KEY);
        } else {
            deliveryState.putString(LAST_DELIVERY_FAILURE_KEY, deliveryUnavailable);
        }
        deliveryState.apply();
        boolean shouldRetry = false;
        StringBuilder errors = new StringBuilder();
        ArrayList<NoticeItem> freshMessages = new ArrayList<>();
        ArrayList<NoticeItem> freshReceivedForCurrentRun = new ArrayList<>();
        ArrayList<NoticeItem> freshBoardForCurrentRun = new ArrayList<>();

        // Známky.
        try {
            JSONObject marksResponse = requestJson(
                    "GET", server + "/api/3/marks", accessToken, null);
            List<NoticeItem> current = collectGrades(marksResponse);
            String seenKey = "notif_known_marks_" + account;
            String baselineKey = "notif_baseline_marks_" + account;
            List<NoticeItem> fresh = findFreshItems(prefs, seenKey, baselineKey, current);
            if (canDeliverNotifications && !fresh.isEmpty()) {
                if (postGradesNotification(fresh)) {
                    if (!commitDeliveredItems(prefs, seenKey, fresh)) {
                        shouldRetry = true;
                        appendError(errors, "Známky", "historii oznámení se nepodařilo uložit");
                    } else {
                        prefs.edit().putLong(LAST_DELIVERY_SUCCESS_KEY, System.currentTimeMillis())
                                .remove(LAST_DELIVERY_FAILURE_KEY).apply();
                    }
                } else {
                    shouldRetry = true;
                    appendError(errors, "Známky", "oznámení se nepodařilo předat Androidu");
                    prefs.edit().putString(LAST_DELIVERY_FAILURE_KEY, "Známky").apply();
                }
            }
        } catch (Exception e) {
            shouldRetry = true;
            appendError(errors, "Známky", safeError(e));
            Log.w(TAG, "Kontrola nových známek selhala: " + safeError(e));
        }

        // Přijaté zprávy a nástěnka používají stejnou kategorii i ikonu oznámení.
        try {
            JSONObject received = requestJson(
                    "POST", server + "/api/3/komens/messages/received", accessToken, "");
            List<NoticeItem> current = collectMessages(received, "Přijatá zpráva");
            String seenKey = "notif_known_received_" + account;
            String baselineKey = "notif_baseline_received_" + account;
            List<NoticeItem> fresh = findFreshItems(prefs, seenKey, baselineKey, current);
            if (canDeliverNotifications && !fresh.isEmpty()) {
                freshMessages.addAll(fresh);
                freshReceivedForCurrentRun.addAll(fresh);
            }
        } catch (Exception e) {
            shouldRetry = true;
            appendError(errors, "Přijaté zprávy", safeError(e));
            Log.w(TAG, "Kontrola přijatých zpráv selhala: " + safeError(e));
        }

        try {
            JSONObject noticeboard = requestJson(
                    "POST", server + "/api/3/komens/messages/noticeboard", accessToken, "");
            List<NoticeItem> current = collectMessages(noticeboard, "Nástěnka");
            String seenKey = "notif_known_noticeboard_" + account;
            String baselineKey = "notif_baseline_noticeboard_" + account;
            List<NoticeItem> fresh = findFreshItems(prefs, seenKey, baselineKey, current);
            prefs.edit()
                    .putLong(LAST_BOARD_SUCCESS_KEY, System.currentTimeMillis())
                    .putInt(LAST_BOARD_COUNT_KEY, current.size())
                    .apply();
            if (canDeliverNotifications && !fresh.isEmpty()) {
                freshMessages.addAll(fresh);
                freshBoardForCurrentRun.addAll(fresh);
            }
        } catch (Exception e) {
            shouldRetry = true;
            appendError(errors, "Nástěnka", safeError(e));
            Log.w(TAG, "Kontrola nástěnky selhala: " + safeError(e));
        }

        if (canDeliverNotifications && !freshMessages.isEmpty()) {
            if (postMessagesNotification(freshMessages)) {
                boolean receivedSaved = commitDeliveredItems(
                        prefs, "notif_known_received_" + account, freshReceivedForCurrentRun);
                boolean boardSaved = commitDeliveredItems(
                        prefs, "notif_known_noticeboard_" + account, freshBoardForCurrentRun);
                if (!receivedSaved || !boardSaved) {
                    shouldRetry = true;
                    appendError(errors, "Zprávy", "historii oznámení se nepodařilo uložit");
                } else {
                    prefs.edit().putLong(LAST_DELIVERY_SUCCESS_KEY, System.currentTimeMillis())
                            .remove(LAST_DELIVERY_FAILURE_KEY).apply();
                }
            } else {
                shouldRetry = true;
                appendError(errors, "Zprávy", "oznámení se nepodařilo předat Androidu");
                prefs.edit().putString(LAST_DELIVERY_FAILURE_KEY, "Zprávy a nástěnka").apply();
            }
        }

        // Změny v rozvrhu (suplování, odpadlé hodiny…) – aktuální a příští týden, jen ode dneška.
        try {
            java.time.LocalDate today = java.time.LocalDate.now();
            JSONObject thisWeek = requestJson("GET", server + "/api/3/timetable/actual?date="
                    + today, accessToken, null);
            JSONObject nextWeek = requestJson("GET", server + "/api/3/timetable/actual?date="
                    + today.plusDays(7), accessToken, null);

            ArrayList<NoticeItem> current = new ArrayList<>();
            for (JSONObject week : new JSONObject[]{thisWeek, nextWeek}) {
                for (TimetableDigest.Change change : TimetableDigest.changes(
                        week, today.toString(), today.plusDays(1).toString())) {
                    current.add(new NoticeItem(sha256(change.identity), KIND_TIMETABLE,
                            change.title, change.text, change.date));
                }
            }
            String seenKey = "notif_known_timetable_" + account;
            String baselineKey = "notif_baseline_timetable_" + account;
            List<NoticeItem> fresh = findFreshItems(prefs, seenKey, baselineKey, current);
            if (canDeliverNotifications && !fresh.isEmpty()) {
                if (postItemNotifications(fresh, CHANNEL_TIMETABLE, TIMETABLE_NOTIFICATION_ID,
                        "Změny v rozvrhu")) {
                    if (!commitDeliveredItems(prefs, seenKey, fresh)) {
                        shouldRetry = true;
                        appendError(errors, "Rozvrh", "historii oznámení se nepodařilo uložit");
                    }
                } else {
                    shouldRetry = true;
                    appendError(errors, "Rozvrh", "oznámení se nepodařilo předat Androidu");
                }
            }
        } catch (Exception e) {
            shouldRetry = true;
            appendError(errors, "Rozvrh", safeError(e));
            Log.w(TAG, "Kontrola změn rozvrhu selhala: " + safeError(e));
        }

        SharedPreferences.Editor diagnostic = prefs.edit();
        if (shouldRetry) {
            diagnostic.putString(LAST_ERROR_KEY, errors.toString());
        } else {
            diagnostic.putLong(LAST_SUCCESS_KEY, System.currentTimeMillis())
                    .remove(LAST_ERROR_KEY);
        }
        diagnostic.apply();

        if (shouldRetry) throw new Exception("Některá část kontroly nebyla úspěšná.");
    }

    private static void appendError(StringBuilder errors, String section, String detail) {
        if (errors.length() > 0) errors.append("; ");
        errors.append(section).append(": ").append(detail);
    }

    private String obtainAccessToken(SharedPreferences prefs, String server) throws Exception {
        synchronized (MainActivity.AUTH_TOKEN_LOCK) {
            String refreshToken = AccountStore.readToken(prefs, jobTokenAlias());
            if (empty(refreshToken)) throw new Exception("Přihlášení do Bakalářů chybí.");

            String body = "client_id=ANDR&grant_type=refresh_token&refresh_token="
                    + encode(refreshToken);
            JSONObject auth;
            try {
                auth = requestJson("POST", server + "/api/login", null, body);
            } catch (Exception e) {
                if (AccountStore.isInvalidSessionError(e)) {
                    // Relace vypršela: účet vyžaduje nové přihlášení, další kontroly nemají smysl.
                    prefs.edit().putBoolean(AccountStore.SESSION_INVALID_KEY, true).apply();
                }
                throw e;
            }
            String access = auth.optString("access_token", "");
            String newRefresh = auth.optString("refresh_token", refreshToken);
            if (empty(access)) throw new Exception("Bakaláři nevrátili přístupový token.");

            if (!empty(newRefresh) && !newRefresh.equals(refreshToken)) {
                AccountStore.writeToken(prefs, jobTokenAlias(), newRefresh);
            }
            return access;
        }
    }

    private JSONObject requestJson(String method, String address, String token, String body)
            throws Exception {
        URL url = new URL(address);
        URL configuredServer = new URL(jobPrefs()
                .getString(SERVER_KEY, "https://znamky.panska.cz"));
        int requestedPort = url.getPort() < 0 ? 443 : url.getPort();
        int configuredPort = configuredServer.getPort() < 0 ? 443 : configuredServer.getPort();
        if (!"https".equalsIgnoreCase(url.getProtocol())
                || url.getHost() == null || url.getHost().isEmpty()
                || url.getUserInfo() != null
                || !"https".equalsIgnoreCase(configuredServer.getProtocol())
                || !url.getHost().equalsIgnoreCase(configuredServer.getHost())
                || requestedPort != configuredPort) {
            throw new SecurityException("Povoleno je pouze HTTPS spojení se zvoleným školním serverem.");
        }

        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        if (!(connection instanceof javax.net.ssl.HttpsURLConnection)) {
            connection.disconnect();
            throw new SecurityException("Spojení není zabezpečené HTTPS.");
        }
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod(method);
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept", "application/json");
        if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token);
        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type",
                    "application/x-www-form-urlencoded; charset=UTF-8");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }

        int code;
        StringBuilder response = new StringBuilder();
        try {
            code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (response.length() + line.length() > 5_000_000) {
                            throw new java.io.IOException("Odpověď serveru je příliš velká.");
                        }
                        response.append(line);
                    }
                }
            }
        } finally {
            connection.disconnect();
        }
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        return new JSONObject(response.toString());
    }

    /** Známky předmětů z poslední kontroly – pro „průměr před → po“ v oznámení. */
    private final java.util.Map<String, List<GradeAverage.Entry>> gradeEntriesBySubject =
            new java.util.HashMap<>();

    private List<NoticeItem> collectGrades(JSONObject response) throws Exception {
        ArrayList<NoticeItem> items = new ArrayList<>();
        gradeEntriesBySubject.clear();
        JSONArray subjects = response.optJSONArray("Subjects");
        if (subjects == null) throw new Exception("Odpověď neobsahuje Subjects.");
        for (int i = 0; i < subjects.length(); i++) {
            JSONObject subjectData = subjects.optJSONObject(i);
            if (subjectData == null) continue;
            JSONObject subject = subjectData.optJSONObject("Subject");
            String subjectName = subject == null ? "Předmět" : subject.optString("Name", "Předmět");
            JSONArray marks = subjectData.optJSONArray("Marks");
            if (marks == null) continue;
            List<GradeAverage.Entry> entries = new ArrayList<>();
            gradeEntriesBySubject.put(subjectName, entries);
            for (int j = 0; j < marks.length(); j++) {
                JSONObject mark = marks.optJSONObject(j);
                if (mark == null) continue;
                String markId = first(mark, "Id", "ID", "MarkId", "Guid");
                String identity = !empty(markId)
                        ? subjectName + "|id|" + markId
                        : subjectName + "|" + first(mark, "MarkText", "Value")
                            + "|" + first(mark, "MarkDate", "Date")
                            + "|" + first(mark, "Caption")
                            + "|" + first(mark, "Theme")
                            + "|" + first(mark, "Weight");
                String value = first(mark, "MarkText", "Value");
                String caption = first(mark, "Caption");
                String theme = first(mark, "Theme");
                String detail = !empty(caption) ? caption : (!empty(theme) ? theme : "Nová známka");
                String key = sha256(identity);
                entries.add(new GradeAverage.Entry(key, value,
                        mark.optDouble("Weight", 1), mark.optBoolean("IsPoints", false)));
                items.add(new NoticeItem(key, KIND_GRADE,
                        subjectName + (empty(value) ? "" : " – " + value), detail, subjectName));
            }
        }
        return items;
    }

    private List<NoticeItem> collectMessages(JSONObject response, String source) throws Exception {
        ArrayList<NoticeItem> items = new ArrayList<>();
        JSONArray messages = response.optJSONArray("Messages");
        if (messages == null) throw new Exception("Odpověď neobsahuje Messages.");
        for (int i = 0; i < messages.length(); i++) {
            JSONObject message = messages.optJSONObject(i);
            if (message == null || message.optBoolean("Hidden", false)) continue;
            String id = first(message, "Id", "ID", "MessageId", "MessageID");
            JSONObject sender = message.optJSONObject("Sender");
            String senderName = sender == null ? "" : sender.optString("Name", "");
            String title = first(message, "Title");
            String sent = first(message, "SentDate", "Date");
            String body = first(message, "Text", "Body");
            String identity = !empty(id)
                    ? source + "|id|" + id
                    : source + "|" + title + "|" + sent + "|" + senderName + "|" + body;
            String kind = "Nástěnka".equals(source) ? KIND_BOARD : KIND_RECEIVED;
            items.add(new NoticeItem(sha256(identity), kind,
                    empty(title) ? "Nová zpráva" : title,
                    source + (empty(senderName) ? "" : " · " + senderName)));
        }
        return items;
    }

    private List<NoticeItem> findFreshItems(SharedPreferences prefs, String seenKey,
                                                String baselineKey, List<NoticeItem> current)
            throws Exception {
        if (!SecurePreferences.canRead(this, prefs, seenKey)) {
            throw new Exception("Historie oznámení není čitelná; zachovávám uložená data.");
        }
        boolean initialized = prefs.getBoolean(baselineKey, false);
        LinkedHashSet<String> known = readKnownKeys(prefs, seenKey);

        if (!initialized) {
            // První úspěšná kontrola pouze vytvoří výchozí stav; staré položky neoznamujeme.
            if (!writeKnownKeys(prefs, seenKey, keysOf(current))) {
                throw new Exception("Výchozí historii oznámení se nepodařilo uložit.");
            }
            if (!prefs.edit().putBoolean(baselineKey, true).commit()) {
                throw new Exception("Stav výchozí historie oznámení se nepodařilo uložit.");
            }
            return new ArrayList<>();
        }

        ArrayList<NoticeItem> fresh = new ArrayList<>();
        for (NoticeItem item : current) {
            if (NotificationDedupePolicy.isNew(initialized, known, item.key)) fresh.add(item);
        }
        // Důležité: nové položky zatím nezapisujeme. Zůstanou čekat do úspěšného notify().
        return fresh;
    }

    private boolean commitDeliveredItems(SharedPreferences prefs, String seenKey,
                                        List<NoticeItem> delivered) {
        if (delivered == null || delivered.isEmpty()) return true;
        if (!SecurePreferences.canRead(this, prefs, seenKey)) return false;
        try {
            LinkedHashSet<String> known = readKnownKeys(prefs, seenKey);
            LinkedHashSet<String> merged = NotificationDedupePolicy.mergeDelivered(
                    known, keysOf(delivered), 2500);
            return writeKnownKeys(prefs, seenKey, merged);
        } catch (Exception e) {
            Log.w(TAG, "Historii úspěšně předaných oznámení se nepodařilo aktualizovat.", e);
            return false;
        }
    }

    private LinkedHashSet<String> readKnownKeys(SharedPreferences prefs, String seenKey)
            throws Exception {
        String stored = SecurePreferences.getString(this, prefs, seenKey, "[]");
        if (stored == null) throw new Exception("Historie oznámení je prázdná nebo nedostupná.");
        JSONArray previous = new JSONArray(stored);
        LinkedHashSet<String> known = new LinkedHashSet<>();
        for (int i = 0; i < previous.length(); i++) {
            String value = previous.optString(i, "");
            if (!empty(value)) known.add(value);
        }
        return known;
    }

    private List<String> keysOf(List<NoticeItem> items) {
        ArrayList<String> keys = new ArrayList<>();
        if (items != null) for (NoticeItem item : items) if (item != null && !empty(item.key)) keys.add(item.key);
        return keys;
    }

    private boolean writeKnownKeys(SharedPreferences prefs, String seenKey,
                                   java.util.Collection<String> keys) {
        JSONArray saved = new JSONArray();
        for (String value : keys) saved.put(value);
        return SecurePreferences.putString(this, prefs, seenKey, saved.toString());
    }

    /** Nejvýš tolik samostatných oznámení najednou; zbytek shrne souhrnné oznámení skupiny. */
    private static final int MAX_SINGLE_NOTIFICATIONS = 6;

    private boolean postGradesNotification(List<NoticeItem> fresh) {
        if (!jobAccountStillActive()) return false;
        // K popisu známky přidáme změnu průměru předmětu, např. „průměr 1,80 → 2,10“.
        Set<String> freshKeys = new java.util.HashSet<>(keysOf(fresh));
        ArrayList<NoticeItem> withAverage = new ArrayList<>();
        for (NoticeItem item : fresh) {
            List<GradeAverage.Entry> entries = gradeEntriesBySubject.get(item.group);
            String average = entries == null ? "" : GradeAverage.change(entries, freshKeys);
            withAverage.add(empty(average) ? item : new NoticeItem(item.key, item.kind,
                    item.title, item.text + " · " + average, item.group));
        }
        return postItemNotifications(withAverage, CHANNEL_GRADES, GRADE_NOTIFICATION_ID, "Nové známky");
    }

    private boolean postMessagesNotification(List<NoticeItem> fresh) {
        if (!jobAccountStillActive()) return false;
        return postItemNotifications(fresh, CHANNEL_MESSAGES, MESSAGE_NOTIFICATION_ID, "Nové zprávy");
    }

    /**
     * Každá nová známka / zpráva dostane vlastní oznámení s předmětem a známkou nebo nadpisem zprávy.
     * Na zamčené obrazovce se ukáže jen obecná verze bez obsahu (setPublicVersion).
     */
    // Oprávnění POST_NOTIFICATIONS ověřujeme v notificationsAllowed() hned na začátku metody.
    @SuppressLint("MissingPermission")
    private boolean postItemNotifications(List<NoticeItem> fresh, String channelId,
                                          int summaryId, String pluralTitle) {
        if (!jobAccountStillActive()) {
            Log.i(TAG, "Účet se během kontroly přepnul; oznámení jiného účtu nezobrazím.");
            return false;
        }
        if (!notificationsAllowed()) {
            Log.i(TAG, "Oznámení Androidu nejsou povolena; položky zůstávají neoznámené.");
            return false;
        }
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) return false;
        ensureChannel(manager, channelId);

        String group = getPackageName() + "." + channelId;
        int shown = Math.min(fresh.size(), MAX_SINGLE_NOTIFICATIONS);
        try {
            for (int i = 0; i < shown; i++) {
                NoticeItem item = fresh.get(i);
                int id = itemNotificationId(item);
                manager.notify(id, buildItemNotification(item, channelId, group, id).build());
            }
            if (fresh.size() > 1) {
                NoticeItem firstItem = fresh.get(0);
                Notification.InboxStyle inbox = new Notification.InboxStyle();
                for (int i = 0; i < shown; i++) inbox.addLine(fresh.get(i).title);
                if (fresh.size() > shown) inbox.setSummaryText("+" + (fresh.size() - shown) + " dalších");
                Notification.Builder summary = newBuilder(channelId)
                        .setSmallIcon(smallIconFor(firstItem.kind))
                        .setColor(colorFor(firstItem.kind))
                        .setContentTitle(pluralTitle + " (" + fresh.size() + ")")
                        .setContentText(firstItem.title)
                        .setStyle(inbox)
                        .setGroup(group)
                        .setGroupSummary(true)
                        .setContentIntent(openIntent(this, firstItem.kind, summaryId, firstItem.group))
                        .setAutoCancel(true)
                        .setVisibility(Notification.VISIBILITY_PRIVATE)
                        .setPublicVersion(publicVersion(firstItem.kind, channelId, pluralTitle));
                manager.notify(summaryId, summary.build());
            }
            NewsWidget.add(this, fresh);
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Android oznámení nepřijal; položka zůstává neoznámená.", e);
            return false;
        }
    }

    private Notification.Builder buildItemNotification(NoticeItem item, String channelId,
                                                       String group, int requestCode) {
        boolean grade = KIND_GRADE.equals(item.kind);
        boolean timetable = KIND_TIMETABLE.equals(item.kind);
        return newBuilder(channelId)
                .setSmallIcon(smallIconFor(item.kind))
                .setLargeIcon(android.graphics.BitmapFactory.decodeResource(getResources(),
                        grade ? R.drawable.ic_nav_grades
                                : timetable ? R.drawable.ic_nav_timetable : R.drawable.ic_nav_messages))
                .setColor(colorFor(item.kind))
                // Záhlaví oznámení: „MojeZnamky · Známka / Přijatá zpráva / Nástěnka“.
                .setSubText(kindLabel(item.kind))
                .setContentTitle(item.title)
                .setContentText(item.text)
                .setStyle(new Notification.BigTextStyle().bigText(item.text))
                .setContentIntent(openIntent(this, item.kind, requestCode, item.group))
                .setAutoCancel(true)
                .setCategory(grade || timetable ? Notification.CATEGORY_STATUS : Notification.CATEGORY_MESSAGE)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion(item.kind, channelId,
                        grade ? "Nová známka" : timetable ? "Změna v rozvrhu" : "Nová zpráva"))
                .setGroup(group)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true);
    }

    /** Verze pro zamčenou obrazovku – bez předmětu, známky i nadpisu zprávy. */
    private Notification publicVersion(String kind, String channelId, String title) {
        return newBuilder(channelId)
                .setSmallIcon(smallIconFor(kind))
                .setColor(colorFor(kind))
                .setSubText(kindLabel(kind))
                .setContentTitle(title)
                .setContentText("Odemkni telefon pro podrobnosti.")
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
    }

    /** Klepnutí otevře Nedávné známky, záložku Přijaté / Nástěnka, nebo týden v rozvrhu se změnou. */
    static PendingIntent openIntent(Context context, String kind, int requestCode, String group) {
        Intent open = new Intent(context, MainActivity.class);
        open.putExtra(MainActivity.EXTRA_OPEN_TARGET, kind);
        if (KIND_TIMETABLE.equals(kind)) open.putExtra(MainActivity.EXTRA_OPEN_DATE, group);
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context, requestCode, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification.Builder newBuilder(String channelId) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, channelId)
                : new Notification.Builder(this);
    }

    private void ensureChannel(NotificationManager manager, String channelId) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        boolean grades = CHANNEL_GRADES.equals(channelId);
        boolean timetable = CHANNEL_TIMETABLE.equals(channelId);
        NotificationChannel channel = new NotificationChannel(channelId,
                grades ? "Nové známky" : timetable ? "Změny v rozvrhu" : "Nové zprávy a nástěnka",
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(grades
                ? "Upozornění na nově přidané známky v Bakalářích."
                : timetable ? "Suplování, odpadlé a přidané hodiny a změny učeben ode dneška."
                : "Upozornění na nové přijaté zprávy a oznámení nástěnky.");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        manager.createNotificationChannel(channel);
    }

    /** Stabilní ID podle položky, ať se stejná známka nepřepíše jinou; mimo rozsah souhrnných ID. */
    private static int itemNotificationId(NoticeItem item) {
        return 0x10000000 | (item.key.hashCode() & 0x0FFFFFFF);
    }

    private static int smallIconFor(String kind) {
        if (KIND_GRADE.equals(kind)) return R.drawable.ic_notif_grade;
        return KIND_TIMETABLE.equals(kind) ? R.drawable.ic_notif_timetable : R.drawable.ic_notif_message;
    }

    static int colorFor(String kind) {
        if (KIND_GRADE.equals(kind)) return 0xFF3D6FE0;
        return KIND_TIMETABLE.equals(kind) ? 0xFFE0562F : 0xFFE3A21A;
    }

    static String kindLabel(String kind) {
        if (KIND_GRADE.equals(kind)) return "Známka";
        if (KIND_TIMETABLE.equals(kind)) return "Rozvrh";
        return KIND_BOARD.equals(kind) ? "Nástěnka" : "Přijatá zpráva";
    }

    private boolean notificationsAllowed() {
        SharedPreferences prefs = jobPrefs();
        return notificationUnavailableReason(this, prefs) == null;
    }

    /** Vrací konkrétní důvod, proč Android aktuálně nemůže zobrazit oznámení. */
    static String notificationUnavailableReason(Context context, SharedPreferences prefs) {
        if (!prefs.getBoolean(ENABLED_KEY, false)) return "upozornění jsou vypnutá v aplikaci";
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            return "chybí oprávnění POST_NOTIFICATIONS";
        }
        if (Build.VERSION.SDK_INT >= 24) {
            NotificationManager manager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return "Android neposkytl NotificationManager";
            if (!manager.areNotificationsEnabled()) return "oznámení aplikace jsou vypnutá v Androidu";
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel grades = manager.getNotificationChannel(CHANNEL_GRADES);
                NotificationChannel messages = manager.getNotificationChannel(CHANNEL_MESSAGES);
                if (grades != null && grades.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                    return "kanál oznámení pro známky je vypnutý";
                }
                if (messages != null && messages.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                    return "kanál oznámení pro zprávy je vypnutý";
                }
            }
        }
        return null;
    }

    private static String accountKey(Context context, SharedPreferences prefs) {
        String server = prefs.getString(SERVER_KEY, "https://znamky.panska.cz");
        String user = SecurePreferences.getString(context, prefs, USER_KEY, "");
        return sha256Static((server == null ? "" : server) + "|" + (user == null ? "" : user)).substring(0, 20);
    }

    private static String sha256Static(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte b : digest) out.append(String.format(Locale.ROOT, "%02x", b));
            return out.toString();
        } catch (Exception e) {
            return Integer.toHexString(value.hashCode());
        }
    }

    private String sha256(String value) { return sha256Static(value); }

    private static String first(JSONObject object, String... keys) {
        if (object == null) return "";
        for (String key : keys) {
            String value = object.optString(key, "").trim();
            if (!empty(value) && !"null".equalsIgnoreCase(value)
                    && !"undefined".equalsIgnoreCase(value)) return value;
        }
        return "";
    }

    private static String trimSlash(String value) {
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    private static String encode(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8");
    }

    private static boolean empty(String value) { return value == null || value.trim().isEmpty(); }

    static final String KIND_GRADE = "grade";
    static final String KIND_RECEIVED = "received";
    static final String KIND_BOARD = "board";
    static final String KIND_TIMETABLE = "timetable";

    static final class NoticeItem {
        final String key;
        final String kind;   // KIND_GRADE / KIND_RECEIVED / KIND_BOARD – určuje ikonu a kam oznámení vede
        final String title;  // známka: „Předmět – 1“, zpráva: nadpis zprávy
        final String text;   // známka: popis, zpráva: „Přijatá zpráva · odesílatel“
        final String group;  // známka: předmět, změna rozvrhu: datum yyyy-MM-dd, jinak ""
        NoticeItem(String key, String kind, String title, String text) {
            this(key, kind, title, text, "");
        }
        NoticeItem(String key, String kind, String title, String text, String group) {
            this.key = key; this.kind = kind; this.title = title; this.text = text;
            this.group = group == null ? "" : group;
        }
    }
}
