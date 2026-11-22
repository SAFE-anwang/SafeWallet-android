package io.horizontalsystems.bankwallet.modules.main;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.xuexiang.xupdate.proxy.IUpdateHttpService;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Call;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class OKHttpUpdateHttpService implements IUpdateHttpService {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private final boolean mIsPostJson;
    private final OkHttpClient client;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final ConcurrentHashMap<String, Call> activeDownloads = new ConcurrentHashMap<>();

    public OKHttpUpdateHttpService() {
        this(false);
    }

    public OKHttpUpdateHttpService(boolean isPostJson) {
        mIsPostJson = isPostJson;
        client = new OkHttpClient.Builder().build();
    }

    @Override
    public void asyncGet(@NonNull String url, @NonNull Map<String, Object> params, final @NonNull Callback callBack) {
        HttpUrl.Builder urlBuilder = HttpUrl.parse(url).newBuilder();
        for (Map.Entry<String, String> entry : transform(params).entrySet()) {
            urlBuilder.addQueryParameter(entry.getKey(), entry.getValue());
        }
        Request request = new Request.Builder().url(urlBuilder.build()).get().build();
        enqueueString(request, callBack);
    }

    @Override
    public void asyncPost(@NonNull String url, @NonNull Map<String, Object> params, final @NonNull Callback callBack) {
        Request request;
        if (mIsPostJson) {
            RequestBody body = RequestBody.create(new Gson().toJson(params), JSON);
            request = new Request.Builder().url(url).post(body).build();
        } else {
            FormBody.Builder formBuilder = new FormBody.Builder();
            for (Map.Entry<String, String> entry : transform(params).entrySet()) {
                formBuilder.add(entry.getKey(), entry.getValue());
            }
            request = new Request.Builder().url(url).post(formBuilder.build()).build();
        }
        enqueueString(request, callBack);
    }

    @Override
    public void download(@NonNull String url, @NonNull String path, @NonNull String fileName, final @NonNull DownloadCallback callback) {
        Request request = new Request.Builder().url(url).tag(url).get().build();
        callback.onStart();
        Call call = client.newCall(request);
        activeDownloads.put(url, call);
        executor.execute(() -> {
            try (Response response = call.execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    callback.onError(new IOException("HTTP " + response.code()));
                    return;
                }
                ResponseBody body = response.body();
                long total = body.contentLength();
                File outFile = new File(path, fileName);
                File parent = outFile.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }
                try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buffer = new byte[8192];
                    long downloaded = 0;
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        downloaded += read;
                        float progress = total > 0 ? (float) downloaded / total : 0f;
                        callback.onProgress(progress, total);
                    }
                }
                callback.onSuccess(outFile);
            } catch (Exception e) {
                if (!call.isCanceled()) {
                    callback.onError(e);
                }
            } finally {
                activeDownloads.remove(url);
            }
        });
    }

    @Override
    public void cancelDownload(@NonNull String url) {
        Call call = activeDownloads.remove(url);
        if (call != null) {
            call.cancel();
        }
    }

    private void enqueueString(Request request, Callback callBack) {
        executor.execute(() -> {
            try (Response response = client.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    callBack.onError(new IOException("HTTP " + response.code()));
                    return;
                }
                callBack.onSuccess(response.body().string());
            } catch (Exception e) {
                callBack.onError(e);
            }
        });
    }

    private Map<String, String> transform(Map<String, Object> params) {
        Map<String, String> map = new TreeMap<>();
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            map.put(entry.getKey(), entry.getValue().toString());
        }
        return map;
    }
}
