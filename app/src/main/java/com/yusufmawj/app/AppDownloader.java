package com.yusufmawj.app;

import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;

/** HTTP layer for the NewPipe extractor (GPL-3.0, modelled on the extractor's sample downloader). */
public class AppDownloader extends Downloader {
    public static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0";

    private final OkHttpClient client = new OkHttpClient.Builder()
            .readTimeout(30, TimeUnit.SECONDS)
            .connectTimeout(20, TimeUnit.SECONDS)
            .build();

    @Override
    public Response execute(Request request) throws IOException, ReCaptchaException {
        final String method = request.httpMethod();
        final byte[] data = request.dataToSend();
        RequestBody body = null;
        if (data != null) {
            body = RequestBody.create(data, null);
        } else if ("POST".equals(method) || "PUT".equals(method)) {
            body = RequestBody.create(new byte[0], null);
        }

        okhttp3.Request.Builder b = new okhttp3.Request.Builder()
                .method(method, body)
                .url(request.url())
                .addHeader("User-Agent", USER_AGENT);

        for (Map.Entry<String, List<String>> e : request.headers().entrySet()) {
            b.removeHeader(e.getKey());
            for (String v : e.getValue()) {
                b.addHeader(e.getKey(), v);
            }
        }

        try (okhttp3.Response resp = client.newCall(b.build()).execute()) {
            if (resp.code() == 429) {
                throw new ReCaptchaException("rate limited / captcha", request.url());
            }
            ResponseBody rb = resp.body();
            String text = rb == null ? "" : rb.string();
            return new Response(resp.code(), resp.message(), resp.headers().toMultimap(),
                    text, resp.request().url().toString());
        }
    }
}
