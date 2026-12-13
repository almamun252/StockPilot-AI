import { expect, test, type Page } from "@playwright/test";
import fs from "node:fs";
const base=()=>JSON.parse(fs.readFileSync(".e2e/demo-state.json","utf8")).web as string;
const root="/v12/chats";
const businessDate=()=>new Intl.DateTimeFormat("en-CA",{timeZone:"Asia/Dhaka",year:"numeric",month:"2-digit",day:"2-digit"}).format(new Date());

async function login(page:Page,role:string){
  await page.goto(base()+"/login");
  await page.getByRole("button",{name:"Quick Demo Access",exact:true}).click();
  await page.getByRole("button",{name:new RegExp("^"+role)}).click();
  await expect(page).toHaveURL(base()+"/");
}

async function request(page:Page,path:string,body?:object,method=body?"POST":"GET",status?:number){
  const token=method==="GET"?null:await(await page.request.get(base()+"/api/v1/auth/csrf")).json();
  const response=await page.request.fetch(base()+"/api/v1"+path,{
    method,data:body,headers:token?{[token.headerName]:token.token,"Idempotency-Key":crypto.randomUUID()}:undefined,
  });
  if(status!=null) expect(response.status(),await response.text()).toBe(status);
  else expect(response.ok(),path+" "+await response.text()).toBeTruthy();
  return response.json();
}

test("conversations use current owned facts, restrict scope and preserve authorized history",async({page,browser})=>{
  await login(page,"Farmer");
  await request(page,"/me/ai-settings",{apiKey:"isolated-v12-stub-key"},"PUT");
  const crops=await request(page,"/v5/catalog/products?size=100");
  const soybean=crops.items.find((row:{catalogKey:string})=>row.catalogKey==="Soybean");
  const storage=await request(page,"/v3/locations",{name:"V12 fixture store",storageType:"HOME",environment:"NORMAL_ROOM",ventilation:"UNKNOWN",active:true});
  const stock=await request(page,"/v3/stocks",{productId:soybean.id,locationId:storage.id,quantityKg:"50",origin:"OTHER",storedOn:businessDate(),condition:"NORMAL"});

  await page.goto(base()+"/advice?context=OWNED&stock="+stock.id);
  await page.getByRole("button",{name:"How should I care for this product?",exact:true}).click();
  await expect(page.getByRole("heading",{name:"Soybean Assistant"})).toBeVisible();
  await expect(page.getByText("Review the selected product storage conditions.",{exact:true})).toBeVisible();
  let chatId=new URL(page.url()).pathname.split("/").at(-1);
  expect((await request(page,root+"/"+chatId)).turns).toHaveLength(1);
  await expect(page.locator(".native-bottom")).toHaveCount(0);

  async function ask(question:string,answer:string){
    await page.getByRole("textbox",{name:"Your product question"}).fill(question);
    await page.getByRole("button",{name:"Send question"}).click();
    await expect(page.locator("article.v12-answer").last()).toContainText(answer);
    await expect(page.getByRole("textbox",{name:"Your product question"})).toHaveValue("");
  }
  await ask("আমার ফসলের রং পরিবর্তন হয়েছে","রং বদলানোর পেছনে আর্দ্রতা থাকতে পারে।");
  await expect(page.locator("article.v12-answer").last().locator(".v12-evidence")).toHaveCount(0);
  await ask("এখন কী করব?","রং বদলানো অংশটি আলাদা রাখুন।");
  await page.getByRole("button",{name:"স্যাঁতসেঁতে লাগছে"}).click();
  await expect(page.locator("article.v12-answer").last()).toContainText("ভেজাভাবের কারণ দেখতে বস্তা ও আশপাশ পরীক্ষা করুন।");
  expect(new URL(page.url()).pathname.split("/").at(-1)).toBe(chatId);
  await ask("Can I keep my soybean bags beside mustard bags?","Keep the bags apart if either lot shows signs of dampness.");
  await ask("Which market may offer a better return?","Compare the dated recorded prices before choosing a market.");
  const latest=page.locator("article.v12-answer").last();
  await expect(latest.locator(".v12-evidence")).toHaveCount(1);
  await expect(latest).toContainText("Recorded market information");
  const marketTurn=(await request(page,root+"/"+chatId)).turns.at(-1);
  expect(marketTurn.cards.MARKET.priceObservedOn).toBeTruthy();
  expect(marketTurn.cards.MARKET.priceSource).toBeTruthy();
  expect(marketTurn.cards.MARKET.priceBdtPerKg).toBeTruthy();
  await ask("How much stock is left?","Here is your current recorded quantity.");
  await expect(latest).toContainText("50 kg");
  await ask("How should I store potatoes?","This conversation is for Soybean.");
  await expect(page.getByRole("link",{name:"Select Another Product"})).toBeVisible();
  await ask("Tell me a joke","I can help with your selected product’s storage");
  await ask("Could we discuss abstract geometry?","I can help with your selected product’s storage");
  await request(page,"/v3/stocks/"+stock.id+"/sales",{quantityKg:"10",priceBdtPerKg:"20",soldOn:businessDate(),transportBdt:"0",handlingBdt:"0",otherBdt:"0"});
  await ask("Can you review my remaining storage now?","Review the updated stock quantity before making a storage decision.");
  const changed=page.locator(".v12-updated");
  await expect(changed).toHaveCount(1);
  await expect(changed).toContainText("50 kg → 40 kg");
  const recent=await request(page,root+"/"+chatId);
  expect(recent.turns.at(-1).quantityKg).toBe("40.000");
  expect(recent.turns[0].quantityKg).toBe("50.000");
  expect(recent.context.completeCosts).toBe(false);
  expect(recent.context.financial).toEqual({});
  await ask("Check the provider rejection for this stock","Gemini rejected the chat request.");

  const second=await browser.newContext();
  const outsider=await second.newPage();
  await login(outsider,"Trader");
  await request(outsider,root+"/"+chatId,undefined,"GET",404);
  await request(outsider,root,{stockType:"OWNED",stockId:stock.id},"POST",403);
  await second.close();

  await page.goto(base()+"/advice/history?context=OWNED&stock="+stock.id);
  await page.getByRole("link",{name:/Soybean Assistant/}).click();
  await expect(page.getByText("Review the updated stock quantity before making a storage decision.",{exact:true})).toBeVisible();
  await page.getByRole("button",{name:"Bookmark response"}).last().click();
  await expect(page.getByRole("button",{name:"Remove bookmark"})).toBeVisible();
  await page.locator("summary[aria-label='Conversation options']").click();
  await page.getByRole("button",{name:"Delete conversation",exact:true}).click();
  await page.getByRole("dialog").getByRole("button",{name:"Delete conversation",exact:true}).click();
  await expect(page.getByRole("heading",{name:"Product Assistant"})).toBeVisible();
  await request(page,root+"/"+chatId,undefined,"GET",404);

  await request(page,"/me/ai-settings",undefined,"DELETE");
  await page.getByRole("button",{name:"How should I care for this product?",exact:true}).click();
  await expect(page.getByText(/Local guidance/)).toBeVisible();
  await page.getByRole("link",{name:/Back/}).click();
  await page.getByText("History and privacy",{exact:true}).click();
  await page.getByRole("checkbox",{name:"Save conversations on this account"}).uncheck();
  await page.getByRole("button",{name:"Ask Your Own Question",exact:true}).click();
  await expect(page.getByText(/Temporary chat/)).toBeVisible();
  await ask("Can we discuss storage humidity?","AI advice needs setup");
  const temp=new URL(page.url()).pathname.split("/").at(-1);
  expect((await request(page,root+"?stockType=OWNED&stockId="+stock.id)).some((row:{id:string})=>row.id===temp)).toBeFalsy();
  await page.getByRole("link",{name:/Back/}).click();
  await expect.poll(async()=>(await page.request.get(base()+"/api/v1"+root+"/"+temp)).status()).toBe(404);
});
