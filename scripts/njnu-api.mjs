#!/usr/bin/env node
// 南京师范大学缴费大厅只读查询参考实现（脱敏版）
//
// 签名盐值不随仓库分发。运行或调用前请设置环境变量 NNU_SIGN_SECRET。
// 本项目仅用于个人学习与查询本人/已授权房间的电量，请遵守学校相关规定。

import { createHash } from "node:crypto";
import { pathToFileURL } from "node:url";

export const BASE_URL = "http://apppay.njnu.edu.cn:7081";

export function requiredSecret(secret = process.env.NNU_SIGN_SECRET) {
  if (!secret) {
    throw new Error("未设置 NNU_SIGN_SECRET：请通过本地环境变量提供签名盐值，不要写入仓库。");
  }
  return secret;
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
 * 3. 按 key 字典序拼接“值 + |”（对象/数组用 JSON.stringify）；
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

function usage() {
  console.error("用法：");
  console.error("  NNU_SIGN_SECRET=... node scripts/njnu-api.mjs balance <itemNum> <nodeId>");
  console.error("  NNU_SIGN_SECRET=... node scripts/njnu-api.mjs level <itemNum> <appNum> <iLevel> [nodeId]");
  console.error("提示：nodeId 形如 仙林西区,<楼栋>,<楼层>,<房间> 或 1,<楼栋ID>,<楼层ID>,<房间ID>（占位符）；实际值请用 getLevel 逐级查询。");
}

async function main(argv) {
  requiredSecret();
  const [cmd, ...args] = argv;
  let data;
  if (cmd === "balance" && args.length === 2) {
    data = await getBalance({ itemNum: args[0], nodeId: args[1] });
  } else if (cmd === "level" && (args.length === 3 || args.length === 4)) {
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
