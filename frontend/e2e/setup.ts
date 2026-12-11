import { spawn, type ChildProcess } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import net from "node:net";
import http from "node:http";
import { randomBytes } from "node:crypto";
const root = path.resolve("..");
async function port() {
  return new Promise<number>((resolve) => {
    const s = net.createServer();
    s.listen(0, "127.0.0.1", () => {
      const n = (s.address() as net.AddressInfo).port;
      s.close(() => resolve(n));
    });
  });
}
async function wait(url: string, p: ChildProcess) {
  const deadline = Date.now() + 60000;
  while (Date.now() < deadline) {
    if (p.exitCode !== null)
      throw new Error(
        "Isolated application exited before becoming healthy. Inspect ignored e2e logs.",
      );
    try {
      if ((await fetch(url)).ok) return;
    } catch {}
    await new Promise((r) => setTimeout(r, 200));
  }
  throw new Error("Isolated application startup timed out");
}
export default async function setup() {
  fs.mkdirSync(".e2e", { recursive: true });
  const dir = fs.mkdtempSync(path.resolve(".e2e/run-"));
  const children: ChildProcess[] = [];
  const handles: number[] = [];
  let stub: http.Server | undefined;
  try {
    const apiPort = await port(),
      webPort = await port(),
      stubPort = await port();
    const web = `http://127.0.0.1:${webPort}`,
      api = `http://127.0.0.1:${apiPort}/api/v1`;
    const database = path.join(dir, "synthetic.sqlite3");
    const password = randomBytes(24).toString("base64url");
    stub = http.createServer(async (req, res) => {
      try {
        let input = "";
        for await (const part of req) {
          input += part;
          if (input.length > 20000) throw new Error("Bounded request");
        }
        const key = String(req.headers["x-goog-api-key"] || "");
        if (!key.startsWith("synthetic-")) {
          res.writeHead(403);
          res.end("{}");
          return;
        }
        if (key.includes("invalid")) {
          res.writeHead(403);
          res.end("{}");
          return;
        }
        if (key.includes("limited")) {
          res.writeHead(429);
          res.end("{}");
          return;
        }
        let reply: object = { ok: true };
        const body = JSON.parse(input);
        if (body.systemInstruction) {
          const facts = JSON.parse(body.contents[0].parts[0].text);
          let best = "SELL_NOW";
          for (const [id, value] of Object.entries(facts.scenarios) as [
            string,
            any,
          ][]) {
            if (
              id !== "NO_SALE" &&
              Number(value.potentialProfitBdt) >
                Number(facts.scenarios[best].potentialProfitBdt)
            )
              best = id;
          }
          const action = best.startsWith("PARTIAL_")
            ? "PARTIAL_SELL"
            : best.startsWith("HOLD_")
              ? "HOLD"
              : "SELL_NOW";
          reply = {
            action,
            scenarioId: best,
            reviewOn: facts.businessDate,
            partialQuantityKg:
              action === "PARTIAL_SELL" ? facts.scenarios[best].sellNowKg : "0",
            reasonCodes: [
              best === "SELL_NOW"
                ? "CURRENT_OUTCOME_BEST"
                : "FUTURE_OUTCOME_AVAILABLE",
              "MARKET_UNCERTAINTY",
            ],
          };
        }
        res.writeHead(200, { "Content-Type": "application/json" });
        res.end(
          JSON.stringify({
            candidates: [
              {
                finishReason: "STOP",
                content: { parts: [{ text: JSON.stringify(reply) }] },
              },
            ],
          }),
        );
      } catch {
        res.writeHead(500);
        res.end("{}");
      }
    });
    await new Promise<void>((r) => stub!.listen(stubPort, "127.0.0.1", r));
    const env = {
      ...process.env,
      STOCKPILOT_AI_ENABLED: "false",
      GEMINI_API_KEY: "",
      STOCKPILOT_CREDENTIAL_MASTER_KEY: Buffer.alloc(32).toString("base64"),
      STOCKPILOT_AI_MODEL: "gemini-4-hydrogen",
      STOCKPILOT_AI_RETRY_ATTEMPTS: "0",
      STOCKPILOT_AI_USER_HOURLY_REQUESTS: "40",
      STOCKPILOT_ALLOWED_ORIGINS: web,
      STOCKPILOT_DEV_PROXY_TARGET: `http://127.0.0.1:${apiPort}`,
    };
    const args = [
      `-Dorg.sqlite.tmpdir=${path.join(root, "backend-java/.maven/tmp")}`,
      "-jar",
      path.join(
        root,
        "backend-java/target/stockpilot-core-0.3.0-SNAPSHOT-server.jar",
      ),
      "--spring.profiles.active=dev,test",
      `--stockpilot.database.path=${database}`,
      "--stockpilot.database.allow-create=true",
      "--stockpilot.database.migrations-enabled=true",
      "--stockpilot.database.target-version=9",
      "--server.address=127.0.0.1",
      `--server.port=${apiPort}`,
      "--server.servlet.session.cookie.secure=false",
      `--stockpilot.ai.test-endpoint=http://127.0.0.1:${stubPort}`,
    ];
    const bootLog = fs.openSync(path.join(dir, "bootstrap.log"), "w");
    handles.push(bootLog);
    const bootstrap = spawn(
      "java",
      [
        ...args,
        "--stockpilot.command=bootstrap-admin",
        "--stockpilot.bootstrap.enabled=true",
        "--stockpilot.bootstrap.stdin=true",
      ],
      { cwd: root, env, windowsHide: true, stdio: ["pipe", bootLog, bootLog] },
    );
    children.push(bootstrap);
    bootstrap.stdin!.end(
      `e2e-admin@example.invalid\nSynthetic university demo administrator\n${password}\n`,
    );
    await new Promise<void>((resolve, reject) => {
      bootstrap.on("error", reject);
      bootstrap.on("exit", (code) =>
        code === 0
          ? resolve()
          : reject(new Error("Synthetic administrator bootstrap failed")),
      );
    });
    const log = fs.openSync(path.join(dir, "backend.log"), "w");
    handles.push(log);
    const backend = spawn("java", args, {
      cwd: root,
      env,
      windowsHide: true,
      stdio: ["ignore", log, log],
    });
    children.push(backend);
    await wait(api + "/health", backend);
    const viteLog = fs.openSync(path.join(dir, "frontend.log"), "w");
    handles.push(viteLog);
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
        env,
        windowsHide: true,
        stdio: ["ignore", viteLog, viteLog],
      },
    );
    children.push(frontend);
    await wait(web, frontend);
    fs.writeFileSync(
      ".e2e/state.json",
      JSON.stringify({
        api,
        web,
        password,
        adminEmail: "e2e-admin@example.invalid",
        database,
        dir,
      }),
    );
    return async () => {
      for (const child of children.reverse()) {
        if (child.exitCode === null) {
          child.kill();
          await Promise.race([
            new Promise((r) => child.once("exit", r)),
            new Promise((r) => setTimeout(r, 10000)),
          ]);
          if (child.exitCode === null) child.kill("SIGKILL");
        }
      }
      stub?.close();
      for (const fd of handles) fs.closeSync(fd);
    };
  } catch (error) {
    for (const child of children) {
      if (child.exitCode === null) child.kill();
    }
    stub?.close();
    for (const fd of handles) fs.closeSync(fd);
    throw error;
  }
}
