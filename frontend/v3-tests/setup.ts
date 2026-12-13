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
    if (process.env.STOCKPILOT_V12_TEST === "true" && text.includes("You assist only with the authorized selected stock")) {
      const contents=JSON.parse(text).contents;
      const input=JSON.parse(contents.at(-1).parts[0].text);
      const prior=contents.slice(0,-1);
      const question=input.question as string;
      const unrelated=question.includes("abstract geometry");
      const updated=Number(input.facts.quantityKg)===40;
      let topic=input.topicHint;
      let answer=updated?"Review the updated stock quantity before making a storage decision.":"Review the selected product storage conditions.";
      let cards=["STORAGE"];
      let followUps:string[]=[];
      if(question.includes("provider rejection")) {
        response.writeHead(400,{"Content-Type":"application/json"});
        response.end(JSON.stringify({error:{status:"INVALID_ARGUMENT",message:"Synthetic rejected request"}}));
        return;
      }
      if(question==="আমার ফসলের রং পরিবর্তন হয়েছে") {
        const minimal=input.facts.completeCosts===false && !("financial" in input.facts) && !("sales" in input.facts);
        answer=minimal?"রং বদলানোর পেছনে আর্দ্রতা থাকতে পারে।":"Mock received unrelated financial context.";
        cards=["VALUE","MARKET","STORAGE"];
      } else if(question==="এখন কী করব?") {
        const pair=prior.slice(-2);
        const remembers=pair[0]?.role==="user" && pair[0]?.parts[0]?.text==="আমার ফসলের রং পরিবর্তন হয়েছে"
          && pair[1]?.role==="model" && pair[1]?.parts[0]?.text.includes("আর্দ্রতা");
        answer=remembers?"রং বদলানো অংশটি আলাদা রাখুন। ভেজাভাব আছে কি?":"Mock did not receive the previous exchange with correct roles.";
        followUps=["স্যাঁতসেঁতে লাগছে","নিশ্চিত নই"];
        topic="CARE";
        cards=[];
      } else if(question==="স্যাঁতসেঁতে লাগছে") {
        const pair=prior.slice(-2);
        answer=pair[0]?.parts[0]?.text==="এখন কী করব?" && pair[1]?.role==="model"
          ?"ভেজাভাবের কারণ দেখতে বস্তা ও আশপাশ পরীক্ষা করুন।":"Mock received no follow-up context.";
        cards=[];
      } else if(question.includes("mustard bags")) {
        answer="Keep the bags apart if either lot shows signs of dampness.";
        cards=[];
      } else if(topic==="MARKET") {
        answer=input.facts.market?.priceBdtPerKg?"Compare the dated recorded prices before choosing a market.":"No market observation in fixture.";
        cards=["MARKET","VALUE"];
      } else if(topic==="INVENTORY") {
        answer="Here is your current recorded quantity.";
        cards=[];
      }
      const reply={scope:unrelated?"UNRELATED":"PRODUCT",topic,answer:unrelated?"":answer,
        cards:unrelated?[]:cards,followUps};
      response.setHeader("Content-Type","application/json");
      response.end(JSON.stringify({candidates:[{finishReason:"STOP",content:{parts:[{text:JSON.stringify(reply)}]}}]}));
      return;
    }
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
    "--stockpilot.database.target-version=" + (process.env.STOCKPILOT_V12_TEST === "true" ? "14" : process.env.STOCKPILOT_V10_TEST === "true" ? "13" : process.env.STOCKPILOT_V6_TEST === "true" ? "12" : "11"),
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
        STOCKPILOT_AI_MODEL: process.env.STOCKPILOT_V12_TEST === "true" ? "gemini-fixture-flash" : "",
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
