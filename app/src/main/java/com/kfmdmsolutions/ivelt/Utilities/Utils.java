package com.kfmdmsolutions.ivelt.Utilities;

import static android.os.Build.VERSION_CODES.R;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.webkit.WebSettings;

import androidx.preference.PreferenceManager;

import com.kfmdmsolutions.ivelt.BuildConfig;

import androidx.annotation.NonNull;

import org.jsoup.Connection;
import org.jsoup.Jsoup;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

public class Utils {
    static final Executor executor = Executors.newSingleThreadExecutor();
    public static void executeAsync(Runnable runnable){
        executor.execute(runnable);
    }

    public static void executeAsync(Runnable runnable, int delay){
        ScheduledExecutorService scheduledExecutor = Executors.newSingleThreadScheduledExecutor();
        scheduledExecutor.schedule(runnable, delay, TimeUnit.SECONDS);
        scheduledExecutor.shutdown();
        try {
            scheduledExecutor.awaitTermination(delay + 1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }


    public static Map<String, String> convertCookies(String cookie){
        Map<String,String> cookies = new HashMap<>();
        if (cookie == null){
            return cookies;
        }
        String[] cookieArray = cookie.split(";");
        for (String singleCookie : cookieArray){
            String[] cookieParts = singleCookie.split("=");
            if (cookieParts.length == 2){
                cookies.put(cookieParts[0], cookieParts[1]);
            }
        }
        return cookies;
    }

    public static SSLSocketFactory socketFactory(){

        TrustManager[] trustManagers = new TrustManager[]{new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {

            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {

            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return null;
            }
        }};
        try {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustManagers, new SecureRandom());
            return sslContext.getSocketFactory();
        }catch (NoSuchAlgorithmException | KeyManagementException e){
            android.util.Log.d("SSL", "FAILED");
            throw new RuntimeException("Failed to create Factory", e);
        }
    }

    public static File getSNQFile(Context context){
        File file = new File(context.getFilesDir().getAbsoluteFile() + File.separator + "SNQ");
        if (!file.exists()){
            file.mkdirs();
        }
        return file;
    }

    public static String readTextFile(Context context, int res) throws IOException {
        String string = "";
        StringBuilder stringBuilder = new StringBuilder();
        InputStream is = context.getResources().openRawResource(res);
        BufferedReader reader = new BufferedReader(new InputStreamReader(is));
        while (true) {
            try {
                if ((string = reader.readLine()) == null) break;
            }
            catch (IOException e) {
                e.printStackTrace();
            }
            stringBuilder.append(string).append("\n");
        }
        is.close();
        return stringBuilder.toString();
    }

    /** App tag for the user agent. */
    public static final String APP_UA_TAG = "IveltApp/" + BuildConfig.VERSION_NAME;

    /** The device's WebView user agent with the app tag. */
    @NonNull
    public static String getAppUserAgent(Context context) {
        String ua;
        try {
            ua = WebSettings.getDefaultUserAgent(context);
        } catch (Exception e) {
            ua = System.getProperty("http.agent", "");
        }
        if (ua == null) ua = "";
        return ua.contains("IveltApp/") ? ua : (ua + " " + APP_UA_TAG).trim();
    }

    @NonNull
    public static Connection getConnection(String url, String useragent, Context context) {
        Connection connection = Jsoup.connect(url)
                .cookieStore(new JsoupCookieStore(context))
                .header("Connection", "keep-alive")
                .header("Host", "www.ivelt.com")
                .header("X-Requested-With", BuildConfig.APPLICATION_ID)
                .header("X-Ivelt-Client", getClientValue(context))
                .ignoreHttpErrors(true)
                .sslSocketFactory(socketFactory());
        connection = connection.userAgent(useragent != null && !useragent.isEmpty()
                ? useragent
                : getAppUserAgent(context));

        return connection;
    }

    // ---- Client value (optional site-provided value, falls back to the app id) ----
    private static final String PREF_CLIENT_TOKEN = "ivelt_client_token";
    private static final java.util.regex.Pattern VALID_TOKEN = java.util.regex.Pattern.compile("^[\\x21-\\x7E][\\x20-\\x7E]{0,1023}$");
    private static final java.util.regex.Pattern TOKEN_IN_PAGE = java.util.regex.Pattern.compile(
            "IVELT_CLIENT_TOKEN\\s*=\\s*([\"'])([\\x20-\\x7E]{1,1024}?)\\1");

    public static void saveClientToken(Context context, String token) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (token == null || !VALID_TOKEN.matcher(token.trim()).matches()) {
            prefs.edit().remove(PREF_CLIENT_TOKEN).apply();
        } else if (!token.trim().equals(prefs.getString(PREF_CLIENT_TOKEN, null))) {
            prefs.edit().putString(PREF_CLIENT_TOKEN, token.trim()).apply();
        }
    }

    /** The stored value, or the app id. */
    @NonNull
    public static String getClientValue(Context context) {
        String token = PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_CLIENT_TOKEN, null);
        return token != null && !token.isEmpty() ? token : BuildConfig.APPLICATION_ID;
    }

    /** Updates the stored value from a fetched page. */
    public static void updateClientTokenFromPage(Context context, String html) {
        if (html == null) return;
        java.util.regex.Matcher m = TOKEN_IN_PAGE.matcher(html);
        if (m.find()) saveClientToken(context, m.group(2));
    }

    /** True if this response is a Cloudflare challenge page. */
    public static boolean isCloudflareChallenge(Connection.Response response) {
        return response != null && response.statusCode() == 403
                && "challenge".equalsIgnoreCase(response.header("cf-mitigated"));
    }
}
