package com.zxh.official.saver;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** MovieBox H5 download resolver. Only returns genuine media candidates. */
final class MovieBoxApi {
    private static final String DOWNLOAD =
        "https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/download";

    private MovieBoxApi() {}

    static JSONObject resolveDownload(String subjectId, int season, int episode) throws Exception {
        if (subjectId == null || !subjectId.matches("\\d+")) {
            throw new Exception("Invalid MovieBox subject ID");
        }
        String detailPath = "/subject/" + subjectId;
        String address = DOWNLOAD + "?subjectId=" + enc(subjectId)
            + "&se=" + season + "&ep=" + episode
            + "&detailPath=" + enc(detailPath);

        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(12000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "ZXH-SAVER/1.0 Android");
        try {
            int status = c.getResponseCode();
            InputStream in = status >= 200 && status < 300 ? c.getInputStream() : c.getErrorStream();
            StringBuilder body = new StringBuilder();
            if (in != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) body.append(line);
                }
            }
            if (status < 200 || status >= 300) {
                throw new Exception("MovieBox download API HTTP " + status);
            }
            JSONObject response = new JSONObject(body.toString());
            if (response.optInt("code", -1) != 0) {
                throw new Exception("MovieBox: " + response.optString("message", "resource unavailable"));
            }
            JSONObject data = response.optJSONObject("data");
            JSONArray downloads = data == null ? null : data.optJSONArray("downloads");
            if (downloads == null || downloads.length() == 0) {
                throw new Exception("No downloadable MovieBox resource");
            }

            JSONObject best = null;
            int bestResolution = -1;
            for (int i = 0; i < downloads.length(); i++) {
                JSONObject candidate = downloads.optJSONObject(i);
                if (candidate == null || candidate.optBoolean("vipLocked", false)) continue;
                String mediaUrl = candidate.optString("url", "");
                if (mediaUrl.isEmpty() || isUpdateStatus(candidate)) continue;
                int resolution = candidate.optInt("resolution", 0);
                if (best == null || resolution > bestResolution) {
                    best = candidate;
                    bestResolution = resolution;
                }
            }
            if (best == null) throw new Exception("Only placeholder or locked resources were returned");
            return best;
        } finally {
            c.disconnect();
        }
    }

    private static boolean isUpdateStatus(JSONObject item) {
        StringBuilder metadata = new StringBuilder();
        String[] keys = {"title", "name", "fileName", "filename", "resourceLink", "path", "url"};
        for (String key : keys) metadata.append(' ').append(item.optString(key, ""));
        String value = metadata.toString().toLowerCase(java.util.Locale.ROOT);
        if ((value.contains("update") && value.contains("status"))
                || value.contains("app-update") || value.contains("app_update")) return true;
        long duration = item.optLong("duration", -1);
        return duration > 0 && duration <= 30 && value.contains("/other/");
    }

    private static String enc(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8");
    }
}
