package com.zxh.official.saver;

import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class ApiClient {
    private ApiClient() {}
    static JSONObject get(String address) throws Exception {
        HttpURLConnection connection=(HttpURLConnection)new URL(address).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("Accept","application/json");
        connection.setRequestProperty("User-Agent","ZXH-SAVER/1.0 Android");
        int code=connection.getResponseCode();
        InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
        StringBuilder body=new StringBuilder();
        if(stream!=null){try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)body.append(line);}}
        connection.disconnect();
        if(code<200||code>=300) throw new Exception("API HTTP "+code+": "+body.toString().substring(0,Math.min(180,body.length())));
        return new JSONObject(body.toString());
    }
}
