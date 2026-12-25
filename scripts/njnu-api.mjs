#!/usr/bin/env node
// 南京师范大学缴费大厅 / 生活用水只读查询参考实现（脱敏版）
//
// 签名盐值与用水码协议的固定口令不随仓库分发：
//   NNU_SIGN_SECRET      缴费大厅（:7081）签名盐值
//   NNU_UWC_DES_KEY      生活用水 UWC（:8080）3DES key（24 字节，公开 H5 前端常量）
//   NNU_UWC_MERCHANT_KEY 生活用水 UWC 签名用 merchantKey（公开 H5 前端常量）
// 本项目仅用于个人学习与查询本人 / 已授权房间的电量、本人用水码，请遵守学校相关规定。

import { createHash, createCipheriv, createDecipheriv } from "node:crypto";
import { pathToFileURL } from "node:url";

export const BASE_URL = "http://apppay.njnu.edu.cn:7081";
export const UWC_BASE_URL = "http://apppay.njnu.edu.cn:8080";

function requiredEnv(value, envName) {
  if (!value) throw new Error(`未设置 ${envName}：请通过本地环境变量提供固定口令，不要写入仓库。`);
  return value;
}

export function requiredSecret(secret = process.env.NNU_SIGN_SECRET) {
  return requiredEnv(secret, "NNU_SIGN_SECRET");
}

/** 北京时间 yyyyMMddHHmmss（Asia/Shanghai 无夏令时，固定 UTC+8）。 */
export function shanghaiTimestamp(now = new Date()) {
  return new Date(now.getTime() + 8 * 60 * 60 * 1000)
    .toISOString()
    .replace(/[-:T]/g, "")
    .slice(0, 14);
}

/**
 * 按缴费大厅前端规则对请求体签名。
 * 1. 去掉 null / undefined / "" / 空数组字段；
 * 2. 如无 time，补北京时间 yyyyMMddHHmmss；
 * 3. 按 key 字典序拼接“值 + |”（对象 / 数组用 JSON.stringify）；
 * 4. sign = MD5(拼接串 + 签名盐值)，小写 hex。
 */
export function signBody(body, secret, now = new Date()) {
  const salt = requiredSecret(secret);
  const cleaned = {};
  for (const [k, v] of Object.entries(body ?? {})) {
    if (v === null || v === undefined || v === "" || (Array.isArray(v) && v.length === 0)) continue;
    if (k === "sign") continue;
    cleaned[k] = v;
  }
  if (cleaned.time === undefined) cleaned.time = shanghaiTimestamp(now);
  let raw = "";
  for (const k of Object.keys(cleaned).sort()) {
    const v = cleaned[k];
    const s = v !== null && typeof v === "object" ? JSON.stringify(v) : String(v);
    raw += s + "|";
  }
  raw += salt;
  const sign = createHash("md5").update(raw, "utf8").digest("hex");
  return { ...cleaned, sign };
}

export async function postSigned(path, params, {
  secret = process.env.NNU_SIGN_SECRET,
  baseUrl = BASE_URL,
  fetchImpl = fetch,
  now
} = {}) {
  const body = signBody(params, secret, now);
  const res = await fetchImpl(baseUrl + path, {
    method: "POST",
    headers: {
      "Content-Type": "application/json; charset=UTF-8",
      "Accept": "application/json"
    },
    body: JSON.stringify(body)
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`HTTP ${res.status}: ${text.slice(0, 300)}`);
  let data;
  try { data = JSON.parse(text); } catch { throw new Error(`接口返回非 JSON：${text.slice(0, 300)}`); }
  if (data.code !== "1") throw new Error(`接口错误 code=${data.code} msg=${data.msg}`);
  return data;
}

export function getLevel({ itemNum, appNum, iLevel, nodeId = "", ...opts } = {}) {
  return postSigned("/adaptor/thirdParty/getLevel", { itemNum, appNum, iLevel, nodeId }, opts);
}

export function getBalance({ itemNum, nodeId, ...opts } = {}) {
  return postSigned("/adaptor/thirdParty/getBalance", { itemNum, nodeId }, opts);
}

// ---------------------------------------------------------------------------
// 生活用水 UWC WebApp（http://apppay.njnu.edu.cn:8080/uwc_web_app）
// 协议：paramStr = urlencode(Base64(3DES-CBC-PKCS7(JSON{..., sign})))
//   sign = Base64(MD5(按 key 字典序拼 k=v&...（含临时 merchantKey）))
//   3DES：DESede/CBC/PKCS5Padding，key 24 字节，iv = "00000000"，输出标准 Base64
// ---------------------------------------------------------------------------

/** UWC 请求签名：Base64(MD5(排序后的 k=v&... 拼接串，含临时 merchantKey))。 */
export function uwcSign(fields, merchantKey = process.env.NNU_UWC_MERCHANT_KEY) {
  const mk = requiredEnv(merchantKey, "NNU_UWC_MERCHANT_KEY");
  const map = {};
  for (const [k, v] of Object.entries(fields ?? {})) {
    if (v === null || v === undefined) continue;
    map[k] = String(v);
  }
  map.merchantKey = mk;
  const joined = Object.keys(map).sort().map((k) => `${k}=${map[k]}`).join("&");
  const hex = createHash("md5").update(joined, "utf8").digest("hex");
  return Buffer.from(hex, "utf8").toString("base64");
}

function uwcKeyBuffer(desKey) {
  const key = Buffer.from(desKey, "utf8");
  if (key.length !== 24) throw new Error("NNU_UWC_DES_KEY 必须是 24 字节（DESede key）");
  return key;
}

/** 3DES-CBC-PKCS7 加密，返回标准 Base64。 */
export function uwcEncrypt(plain, desKey = process.env.NNU_UWC_DES_KEY) {
  const cipher = createCipheriv("des-ede3-cbc", uwcKeyBuffer(desKey), Buffer.from("00000000", "utf8"));
  const out = Buffer.concat([cipher.update(plain, "utf8"), cipher.final()]);
  return out.toString("base64");
}

/** 3DES-CBC-PKCS7 解密 Base64。 */
export function uwcDecrypt(b64, desKey = process.env.NNU_UWC_DES_KEY) {
  const decipher = createDecipheriv("des-ede3-cbc", uwcKeyBuffer(desKey), Buffer.from("00000000", "utf8"));
  return Buffer.concat([decipher.update(Buffer.from(b64, "base64")), decipher.final()]).toString("utf8");
}

/** 构造 UWC 请求表单 body（accNum 等业务字段 + sign，整体 3DES 后 URL 编码）。 */
export function buildUwcBody(fields, {
  desKey = process.env.NNU_UWC_DES_KEY,
  merchantKey = process.env.NNU_UWC_MERCHANT_KEY
} = {}) {
  const payload = {};
  for (const [k, v] of Object.entries(fields ?? {})) {
    if (v === null || v === undefined) continue;
    payload[k] = v;
  }
  payload.sign = uwcSign(payload, merchantKey);
  return "paramStr=" + encodeURIComponent(uwcEncrypt(JSON.stringify(payload), desKey));
}

/** 解析 UWC 响应：{"resultMap":"<base64>"} → 解密 → {code, sign, data}（data 为 JSON 字符串）。 */
export function parseUwcResponse(text, desKey = process.env.NNU_UWC_DES_KEY) {
  let outer;
  try { outer = JSON.parse(text); } catch { throw new Error(`UWC 响应非 JSON：${text.slice(0, 200)}`); }
  const resultMap = outer?.resultMap;
  let envelope;
  if (typeof resultMap === "string" && resultMap.length > 0) {
    envelope = JSON.parse(uwcDecrypt(resultMap, desKey));
  } else if (outer && (outer.code !== undefined || outer.data !== undefined)) {
    envelope = outer;
  } else {
    throw new Error("UWC 响应缺少 resultMap");
  }
  if (String(envelope.code) !== "1") {
    throw new Error(`UWC 接口错误 code=${envelope.code} msg=${envelope.msg ?? ""}`);
  }
  let data = envelope.data;
  if (typeof data === "string" && data.trim() !== "") data = JSON.parse(data);
  return { ...envelope, data };
}

/**
 * 查询当前生活用水码（只读，不扣次数）。
 * 注意：另一个接口 createRanCode 会扣减当日次数，本脚本不提供。
 */
export async function queryWaterCode(accNum, {
  desKey = process.env.NNU_UWC_DES_KEY,
  merchantKey = process.env.NNU_UWC_MERCHANT_KEY,
  baseUrl = UWC_BASE_URL,
  fetchImpl = fetch,
  path = "/uwc_web_app/randomWaterCodeApp/queryRanCode"
} = {}) {
  if (!accNum) throw new Error("缺少 accNum");
  requiredEnv(desKey, "NNU_UWC_DES_KEY");
  requiredEnv(merchantKey, "NNU_UWC_MERCHANT_KEY");
  const body = buildUwcBody({ accNum }, { desKey, merchantKey });
  const res = await fetchImpl(baseUrl + path, {
    method: "POST",
    headers: {
      "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8",
      "Accept": "application/json"
    },
    body
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`HTTP ${res.status}: ${text.slice(0, 300)}`);
  return parseUwcResponse(text, desKey);
}

/** 离线自检：不联网、不需要真实口令。 */
export function selftest() {
  const s1 = signBody({ itemNum: "34", appNum: "7", iLevel: 1, nodeId: "", time: "20260101000000" }, "dummy-secret");
  if (s1.sign.length !== 32 || !/^[0-9a-f]+$/.test(s1.sign)) throw new Error("缴费大厅签名格式异常");
  if ("nodeId" in s1) throw new Error("空值字段应被移除");

  const raw = JSON.stringify({ accNum: "123456", sign: "x", time: "20260101000000" });
  if (uwcDecrypt(uwcEncrypt(raw, "0123456789abcdefghijklmn"), "0123456789abcdefghijklmn") !== raw) {
    throw new Error("UWC 3DES 往返失败");
  }
  const sig = uwcSign({ accNum: "123456" }, "dummy-merchant-key");
  if (!/^[A-Za-z0-9+/]+=*$/.test(sig) || Buffer.from(sig, "base64").toString("utf8").length !== 32) {
    throw new Error("UWC 签名格式异常");
  }
  const body = buildUwcBody({ accNum: "123456" }, { desKey: "0123456789abcdefghijklmn", merchantKey: "dummy-merchant-key" });
  if (!body.startsWith("paramStr=")) throw new Error("UWC 请求体格式异常");
  console.log("selftest ok");
}

function usage() {
  console.error("用法：");
  console.error("  NNU_SIGN_SECRET=... node scripts/njnu-api.mjs balance <itemNum> <nodeId>");
  console.error("  NNU_SIGN_SECRET=... node scripts/njnu-api.mjs level <itemNum> <appNum> <iLevel> [nodeId]");
  console.error("  NNU_UWC_DES_KEY=... NNU_UWC_MERCHANT_KEY=... node scripts/njnu-api.mjs water <accNum>");
  console.error("  node scripts/njnu-api.mjs selftest");
  console.error("提示：nodeId 形如 仙林西区,<楼栋>,<楼层>,<房间> 或 1,<楼栋ID>,<楼层ID>,<房间ID>（占位符）；实际值请用 getLevel 逐级查询。");
  console.error("提示：water 查询不扣次数；获取新码（createRanCode）会扣当日次数，本脚本不提供。");
}

async function main(argv) {
  const [cmd, ...args] = argv;
  let data;
  if (cmd === "selftest") {
    selftest();
    return;
  } else if (cmd === "water" && args.length === 1) {
    data = await queryWaterCode(args[0]);
  } else if (cmd === "balance" && args.length === 2) {
    requiredSecret();
    data = await getBalance({ itemNum: args[0], nodeId: args[1] });
  } else if (cmd === "level" && (args.length === 3 || args.length === 4)) {
    requiredSecret();
    data = await getLevel({ itemNum: args[0], appNum: args[1], iLevel: args[2], nodeId: args[3] ?? "" });
  } else {
    usage();
    process.exitCode = 2;
    return;
  }
  console.log(JSON.stringify(data, null, 2));
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main(process.argv.slice(2)).catch((err) => {
    console.error(err.message);
    process.exitCode = 1;
  });
}
