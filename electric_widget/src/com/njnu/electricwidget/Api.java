package com.njnu.electricwidget;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

/**
 * 南京师范大学缴费大厅公开查询接口。
 * 接口只校验请求体字段的 MD5 签名，不需要登录。
 */
public final class Api {

    private static final String BASE = "http://apppay.njnu.edu.cn:7081";
    // 签名盐值不写入仓库；build.sh 从环境变量 NNU_SIGN_SECRET 生成同包的 Secret.java。

    private Api() {
    }

    public static class Node {
        public final String name;
        public final String id;
        public final boolean isEnd;

        Node(String name, String id, boolean isEnd) {
            this.name = name;
            this.id = id;
            this.isEnd = isEnd;
        }
    }

    /** 查询某一层级的地址选项。level 从 1 开始；nodeId 为已选地址 id 的逗号拼接。 */
    public static List<Node> getLevel(String itemNum, String appNum, int level, String nodeId) throws Exception {
        JSONObject params = new JSONObject();
        params.put("itemNum", itemNum);
        params.put("appNum", appNum);
        params.put("iLevel", String.valueOf(level));
        params.put("nodeId", nodeId == null ? "" : nodeId);

        JSONObject resp = post("/adaptor/thirdParty/getLevel", params);
        String code = resp.optString("code");
        if (!"1".equals(code)) {
            String msg = resp.optString("msg", "");
            if (msg.length() == 0 || "null".equals(msg)) {
                msg = "接口返回异常";
            }
            throw new IllegalStateException(msg);
        }
        List<Node> list = new ArrayList<Node>();
        JSONObject data = resp.optJSONObject("data");
        JSONArray arr = data == null ? null : data.optJSONArray("address");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                JSONObject m = o == null ? null : o.optJSONObject("addressMap");
                if (m == null) {
                    continue;
                }
                String name = m.optString("addressName", "");
                String id = m.optString("addressId", "");
                boolean isEnd = "true".equalsIgnoreCase(m.optString("isEnd", "false"));
                if (name.length() > 0 && id.length() > 0) {
                    list.add(new Node(name, id, isEnd));
                }
            }
        }
        return list;
    }

    /** 查询剩余电量（度）。 */
    public static String getBalance(String itemNum, String nodeId) throws Exception {
        JSONObject params = new JSONObject();
        params.put("itemNum", itemNum);
        params.put("nodeId", nodeId);
        JSONObject resp = post("/adaptor/thirdParty/getBalance", params);
        String code = resp.optString("code");
        if (!"1".equals(code)) {
            String msg = resp.optString("msg", "");
            if (msg.length() == 0 || "null".equals(msg)) {
                msg = "接口返回异常";
            }
            throw new IllegalStateException(msg);
        }
        JSONObject data = resp.optJSONObject("data");
        String kwh = data == null ? null : data.optString("usedAmp", "");
        if (kwh == null || kwh.length() == 0 || "null".equals(kwh)) {
            throw new IllegalStateException("接口未返回电量");
        }
        return kwh;
    }

    /**
     * 通用请求：字段按 key 字典序排序后用 | 拼接，末尾接固定盐值，取 MD5 作为 sign。
     * 空值字段不参与签名。
     */
    public static JSONObject post(String path, JSONObject params) throws Exception {
        JSONObject body = new JSONObject();
        JSONArray names = params.names();
        if (names != null) {
            for (int i = 0; i < names.length(); i++) {
                String k = names.optString(i);
                if (k != null && k.length() > 0 && !"sign".equals(k)) {
                    body.put(k, params.opt(k));
                }
            }
        }

        SimpleDateFormat fmt = new SimpleDateFormat("yyyyMMddHHmmss", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        String time = fmt.format(new Date());
        body.put("time", time);

        TreeMap<String, String> sorted = new TreeMap<String, String>();
        JSONArray keys = body.names();
        if (keys != null) {
            for (int i = 0; i < keys.length(); i++) {
                String k = keys.optString(i);
                if (k == null || k.length() == 0 || "sign".equals(k)) {
                    continue;
                }
                Object v = body.opt(k);
                if (v == null) {
                    continue;
                }
                String s = String.valueOf(v);
                if (s.length() == 0 || "null".equals(s)) {
                    continue;
                }
                sorted.put(k, s);
            }
        }
        StringBuilder raw = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            raw.append(e.getValue()).append('|');
        }
        raw.append(Secret.SIGN_SECRET);
        body.put("sign", md5Hex(raw.toString()));

        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(BASE + path).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) NJNU-ElectricWidget/1.3");
            OutputStream out = conn.getOutputStream();
            out.write(payload);
            out.flush();
            out.close();

            int status = conn.getResponseCode();
            InputStream in = (status >= 200 && status < 300) ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                reader.close();
            }
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("HTTP " + status);
            }
            return new JSONObject(sb.toString());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String md5Hex(String text) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] bytes = md.digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.US, "%02x", b & 0xff));
        }
        return sb.toString();
    }
}
