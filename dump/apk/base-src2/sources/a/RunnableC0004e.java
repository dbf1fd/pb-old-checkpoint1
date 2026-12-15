package a;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/* renamed from: a.e, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public final /* synthetic */ class RunnableC0004e implements Runnable {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f12a;
    public final /* synthetic */ C0006g b;
    public final /* synthetic */ String c;
    public final /* synthetic */ String d;
    public final /* synthetic */ Runnable e;

    public /* synthetic */ RunnableC0004e(C0006g c0006g, String str, String str2, Runnable runnable, int i) {
        this.f12a = i;
        this.b = c0006g;
        this.c = str;
        this.d = str2;
        this.e = runnable;
    }

    /* JADX WARN: Finally extract failed */
    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Removed duplicated region for block: B:205:0x034a  */
    /* JADX WARN: Type inference failed for: r2v10 */
    /* JADX WARN: Type inference failed for: r2v11 */
    /* JADX WARN: Type inference failed for: r2v13 */
    /* JADX WARN: Type inference failed for: r2v18 */
    /* JADX WARN: Type inference failed for: r2v2 */
    /* JADX WARN: Type inference failed for: r2v3, types: [boolean] */
    /* JADX WARN: Type inference failed for: r2v8, types: [int] */
    /* JADX WARN: Type inference failed for: r2v9 */
    @Override // java.lang.Runnable
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public final void run() {
        HttpsURLConnection httpsURLConnection;
        ?? r2;
        boolean z;
        HttpsURLConnection httpsURLConnection2;
        HttpsURLConnection httpsURLConnection3;
        String str;
        int i;
        switch (this.f12a) {
            case 0:
                C0006g c0006g = this.b;
                String str2 = this.c;
                String str3 = this.d;
                Runnable runnable = this.e;
                c0006g.getClass();
                try {
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put("product", "shootingpoint_mobile");
                    if (str2 == null) {
                        str2 = "";
                    }
                    jSONObject.put("license_key", str2);
                    jSONObject.put("device_id", str3 != null ? str3 : "");
                    HttpsURLConnection httpsURLConnection4 = (HttpsURLConnection) new URL("https://" + AbstractC0003d.c(new byte[]{96, 69, -69, Byte.MIN_VALUE, -1, -35, 62, 4, 120, 92, -87, -111, -4}, 81) + c0006g.i).openConnection();
                    try {
                        httpsURLConnection4.setRequestMethod("POST");
                        httpsURLConnection4.setConnectTimeout(10000);
                        httpsURLConnection4.setReadTimeout(30000);
                        httpsURLConnection4.setDoOutput(true);
                        httpsURLConnection4.setRequestProperty("Content-Type", "application/json");
                        OutputStream outputStream = httpsURLConnection4.getOutputStream();
                        try {
                            outputStream.write(jSONObject.toString().getBytes(StandardCharsets.UTF_8));
                            outputStream.close();
                            int responseCode = httpsURLConnection4.getResponseCode();
                            if (responseCode != 200) {
                                c0006g.f = "DL HTTP " + responseCode;
                                c0006g.e = false;
                            } else {
                                File file = new File(c0006g.f14a.getCacheDir(), "update.apk");
                                MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
                                InputStream inputStream = httpsURLConnection4.getInputStream();
                                try {
                                    FileOutputStream fileOutputStream = new FileOutputStream(file);
                                    try {
                                        byte[] bArr = new byte[8192];
                                        long j = 0;
                                        while (true) {
                                            int read = inputStream.read(bArr);
                                            if (read != -1) {
                                                j += read;
                                                if (j > 67108864) {
                                                    throw new IllegalStateException("APK too large");
                                                }
                                                messageDigest.update(bArr, 0, read);
                                                fileOutputStream.write(bArr, 0, read);
                                            } else {
                                                fileOutputStream.close();
                                                inputStream.close();
                                                if (C0006g.e(messageDigest.digest()).equals(c0006g.h)) {
                                                    c0006g.f = "INSTALLING...";
                                                    c0006g.e = false;
                                                    c0006g.d(runnable);
                                                    c0006g.c.post(new RunnableC0005f(c0006g, runnable, 0));
                                                } else {
                                                    file.delete();
                                                    c0006g.f = "SHA256 MISMATCH";
                                                    c0006g.e = false;
                                                }
                                            }
                                        }
                                        httpsURLConnection4.disconnect();
                                        return;
                                    } catch (Throwable th) {
                                        try {
                                            fileOutputStream.close();
                                            throw th;
                                        } catch (Throwable th2) {
                                            th.addSuppressed(th2);
                                            throw th;
                                        }
                                    }
                                } finally {
                                }
                            }
                            c0006g.d(runnable);
                            httpsURLConnection4.disconnect();
                            return;
                        } finally {
                            if (outputStream == null) {
                                throw th;
                            }
                            try {
                                outputStream.close();
                                throw th;
                            } catch (Throwable th3) {
                                th.addSuppressed(th3);
                            }
                        }
                    } catch (Exception unused) {
                        httpsURLConnection = httpsURLConnection4;
                        try {
                            c0006g.f = "DL ERR";
                            if (httpsURLConnection != null) {
                                httpsURLConnection.disconnect();
                            }
                            c0006g.e = false;
                            c0006g.d(runnable);
                            return;
                        } catch (Throwable th4) {
                            th = th4;
                            if (httpsURLConnection != null) {
                                httpsURLConnection.disconnect();
                            }
                            throw th;
                        }
                    } catch (Throwable th5) {
                        th = th5;
                        httpsURLConnection = httpsURLConnection4;
                        if (httpsURLConnection != null) {
                        }
                        throw th;
                    }
                } catch (Exception unused2) {
                    httpsURLConnection = null;
                } catch (Throwable th6) {
                    th = th6;
                    httpsURLConnection = null;
                }
            default:
                C0006g c0006g2 = this.b;
                String str4 = this.c;
                String str5 = this.d;
                Runnable runnable2 = this.e;
                c0006g2.getClass();
                try {
                    JSONObject jSONObject2 = new JSONObject();
                    jSONObject2.put("product", "shootingpoint_mobile");
                    jSONObject2.put("version", c0006g2.b);
                    if (str4 == null) {
                        str4 = "";
                    }
                    jSONObject2.put("license_key", str4);
                    if (str5 == null) {
                        str5 = "";
                    }
                    jSONObject2.put("device_id", str5);
                    try {
                        httpsURLConnection3 = (HttpsURLConnection) new URL("https://" + AbstractC0003d.c(new byte[]{96, 69, -69, Byte.MIN_VALUE, -1, -35, 62, 4, 120, 92, -87, -111, -4}, 81) + "/api/v1/update/check").openConnection();
                    } catch (Throwable th7) {
                        th = th7;
                        httpsURLConnection2 = null;
                    }
                    try {
                        httpsURLConnection3.setRequestMethod("POST");
                        httpsURLConnection3.setConnectTimeout(7000);
                        httpsURLConnection3.setReadTimeout(7000);
                        httpsURLConnection3.setDoOutput(true);
                        httpsURLConnection3.setRequestProperty("Content-Type", "application/json");
                        httpsURLConnection3.setRequestProperty("Accept", "application/json");
                        OutputStream outputStream2 = httpsURLConnection3.getOutputStream();
                        try {
                            outputStream2.write(jSONObject2.toString().getBytes(StandardCharsets.UTF_8));
                            outputStream2.close();
                            r2 = httpsURLConnection3.getResponseCode();
                            if (r2 == 200) {
                                InputStream inputStream2 = httpsURLConnection3.getInputStream();
                                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                                byte[] bArr2 = new byte[2048];
                                while (true) {
                                    int read2 = inputStream2.read(bArr2);
                                    if (read2 != -1) {
                                        byteArrayOutputStream.write(bArr2, 0, read2);
                                    } else {
                                        str = new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8);
                                    }
                                }
                            } else {
                                str = null;
                            }
                            httpsURLConnection3.disconnect();
                            try {
                                if (r2 != 200 || str == null) {
                                    r2 = 0;
                                    c0006g2.d = false;
                                    c0006g2.f = "UP TO DATE";
                                    c0006g2.e = false;
                                } else {
                                    JSONObject jSONObject3 = new JSONObject(str);
                                    try {
                                        if (!jSONObject3.optBoolean("update_available", false)) {
                                            c0006g2.d = false;
                                            c0006g2.f = "UP TO DATE";
                                            c0006g2.e = false;
                                            c0006g2.d(runnable2);
                                            return;
                                        }
                                        String trim = jSONObject3.optString("latest_version", jSONObject3.optString("version", "")).trim();
                                        String trim2 = jSONObject3.optString("filename", "").trim();
                                        String trim3 = jSONObject3.optString("sha256", "").trim();
                                        Locale locale = Locale.US;
                                        String lowerCase = trim3.toLowerCase(locale);
                                        String trim4 = jSONObject3.optString("manifest_signature", "").trim();
                                        String trim5 = jSONObject3.optString("download_path", "/api/v1/update/download").trim();
                                        if (trim5.isEmpty() || !trim5.startsWith("/")) {
                                            trim5 = "/api/v1/update/download";
                                        }
                                        if (C0006g.c(trim, c0006g2.b) && trim2 != null && !trim2.isEmpty() && !trim2.contains("/") && !trim2.contains("\\") && !trim2.contains("..") && trim2.toLowerCase(locale).endsWith(".apk") && lowerCase != null && lowerCase.length() == 64) {
                                            while (true) {
                                                if (i < 64) {
                                                    char charAt = lowerCase.charAt(i);
                                                    i = ((charAt >= '0' && charAt <= '9') || (charAt >= 'a' && charAt <= 'f')) ? i + 1 : 0;
                                                } else if (C0006g.f(trim2, lowerCase, trim, trim4)) {
                                                    c0006g2.g = trim;
                                                    c0006g2.h = lowerCase;
                                                    c0006g2.i = trim5;
                                                    c0006g2.d = true;
                                                    c0006g2.f = "AVAILABLE v" + trim;
                                                    z = false;
                                                }
                                            }
                                        }
                                        r2 = 0;
                                        c0006g2.d = false;
                                        c0006g2.f = "UP TO DATE";
                                        c0006g2.e = false;
                                    } catch (Exception unused3) {
                                        r2 = 0;
                                        c0006g2.d = r2;
                                        c0006g2.f = "UP TO DATE";
                                        z = r2;
                                        c0006g2.e = z;
                                        c0006g2.d(runnable2);
                                        return;
                                    }
                                }
                                c0006g2.d(runnable2);
                                return;
                            } catch (Exception unused4) {
                            }
                        } finally {
                        }
                    } catch (Throwable th8) {
                        th = th8;
                        httpsURLConnection2 = httpsURLConnection3;
                        if (httpsURLConnection2 != null) {
                            httpsURLConnection2.disconnect();
                        }
                        throw th;
                    }
                } catch (Exception unused5) {
                    r2 = 0;
                }
                break;
        }
    }
}
