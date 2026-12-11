import http from "node:http";
import { spawn, type ChildProcess } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import net from "node:net";
import { randomBytes } from "node:crypto";
async function port() {
  return new Promise<number>((resolve) => {
    const listener = net.createServer();
    listener.listen(0, "127.0.0.1", () => {
      const value = (listener.address() as net.AddressInfo).port;
      listener.close(() => resolve(value));
    });
  });
}
async function ready(url: string, process: ChildProcess) {
  for (let attempt = 0; attempt < 300; attempt++) {
    if (process.exitCode !== null)
      throw Error("Isolated demo process exited; inspect ignored demo logs");
    try {
      if ((await fetch(url)).ok) return;
    } catch {}
    await new Promise((r) => setTimeout(r, 200));
  }
  throw Error("Isolated demo startup timed out");
}
export default async function setup() {
  const stub = http.createServer(async (request, response) => {
    let text = "";
    for await (const chunk of request) text += chunk;
    const bn = text.includes("Language=bn");
    const topics = [
      "ENVIRONMENT",
      "TEMPERATURE",
      "HUMIDITY",
      "VENTILATION",
      "CARE",
      "INSPECTION",
      "WARNING",
    ];
    const payload = {
      duration: "UNAVAILABLE",
      items: topics.map((topic) => ({
        topic,
        text: bn
          ? "নিয়ন্ত্রিত পরীক্ষার পরামর্শ। পণ্যের প্রকৃত অবস্থা দেখুন।"
          : "Controlled test suggestion: review actual product conditions.",
      })),
      uncertainty: [
        bn
          ? "এটি পরীক্ষার কৃত্রিম পরামর্শ, কৃষিবিষয়ক প্রমাণ নয়।"
          : "SYNTHETIC CONTROLLED TEST PROVIDER; not agricultural evidence.",
      ],
    };
    if (
      !text.includes("purpose=CARE") &&
      !text.includes("purpose=STORAGE_DURATION")
    )
      payload.items = payload.items.slice(0, 4);
    response.setHeader("Content-Type", "application/json");
    response.end(
      JSON.stringify({
        candidates: [
          {
            finishReason: "STOP",
            content: { parts: [{ text: JSON.stringify(payload) }] },
          },
        ],
      }),
    );
  });
  await new Promise<void>((resolve) => stub.listen(0, "127.0.0.1", resolve));
  const stubEndpoint =
    "http://127.0.0.1:" + (stub.address() as net.AddressInfo).port;
  fs.mkdirSync(".e2e", { recursive: true });
  const directory = fs.mkdtempSync(path.resolve(".e2e/demo-run-"));
  const project = path.join(directory, "project");
  fs.mkdirSync(path.join(project, "backend-java"), { recursive: true });
  fs.writeFileSync(path.join(project, "AGENTS.md"), "Synthetic test root");
  fs.writeFileSync(
    path.join(project, "backend-java/pom.xml"),
    "Synthetic test marker",
  );
  const apiPort = await port(),
    webPort = await port();
  const api = `http://127.0.0.1:${apiPort}`,
    web = `http://127.0.0.1:${webPort}`;
  const root = path.resolve("..");
  const children: ChildProcess[] = [];
  const descriptors: number[] = [];
  const argumentsList = [
    `-Dorg.sqlite.tmpdir=${path.join(root, "backend-java/.maven/tmp")}`,
    "-jar",
    path.join(
      root,
      "backend-java/target/stockpilot-core-0.3.0-SNAPSHOT-server.jar",
    ),
    "--spring.profiles.active=dev,demo,test",
    `--stockpilot.ai.test-endpoint=${stubEndpoint}`,
    "--stockpilot.demo.enabled=true",
    `--stockpilot.demo.project-root=${project}`,
    `--stockpilot.database.path=${path.join(project, "database/demo/stockpilot-demo.sqlite3")}`,
    "--stockpilot.bootstrap.enabled=true",
    `--server.port=${apiPort}`,
  ];
  try {
    const backendLog = fs.openSync(path.join(directory, "backend.log"), "w");
    descriptors.push(backendLog);
    const backend = spawn("java", argumentsList, {
      cwd: root,
      env: {
        ...process.env,
        GEMINI_API_KEY: "",
        STOCKPILOT_AI_ENABLED: "false",
        STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED: "false",
        STOCKPILOT_CREDENTIAL_MASTER_KEY: randomBytes(32).toString("base64"),
      },
      windowsHide: true,
      stdio: ["ignore", backendLog, backendLog],
    });
    children.push(backend);
    await ready(api + "/api/v1/health", backend);
    const frontendLog = fs.openSync(path.join(directory, "frontend.log"), "w");
    descriptors.push(frontendLog);
    const frontend = spawn(
      process.execPath,
      [
        path.resolve("node_modules/vite/bin/vite.js"),
        "--host",
        "127.0.0.1",
        "--port",
        String(webPort),
        "--strictPort",
      ],
      {
        cwd: process.cwd(),
        env: { ...process.env, STOCKPILOT_DEV_PROXY_TARGET: api },
        windowsHide: true,
        stdio: ["ignore", frontendLog, frontendLog],
      },
    );
    children.push(frontend);
    await ready(web, frontend);
    fs.writeFileSync(
      ".e2e/demo-state.json",
      JSON.stringify({ web, api, directory, argumentsList, root }),
    );
    return async () => {
      stub.close();
      for (const child of children.reverse()) {
        if (child.exitCode === null) {
          child.kill();
          await new Promise((resolve) => {
            child.once("exit", resolve);
            setTimeout(resolve, 10000);
          });
        }
      }
      for (const file of descriptors) fs.closeSync(file);
    };
  } catch (error) {
    stub.close();
    for (const child of children) child.kill();
    for (const file of descriptors) fs.closeSync(file);
    throw error;
  }
}
