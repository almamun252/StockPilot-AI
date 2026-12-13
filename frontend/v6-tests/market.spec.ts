import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
const state=()=>JSON.parse(fs.readFileSync(".e2e/demo-state.json","utf8"));
async function get(page:Page,path:string) {const r=await page.request.get(state().web+"/api/v1"+path);expect(r.ok(),await r.text()).toBeTruthy();return r.json();}
async function post(page:Page,path:string,data:unknown) {const csrf=await get(page,"/auth/csrf");const r=await page.request.post(state().web+"/api/v1"+path,{headers:{[csrf.headerName]:csrf.token,"Idempotency-Key":crypto.randomUUID()},data});expect(r.ok(),await r.text()).toBeTruthy();return r.json();}
async function login(page:Page,role:string) {await page.goto(state().web+"/login");await page.getByRole("button",{name:"Quick Demo Access",exact:true}).click();await page.getByRole("button",{name:new RegExp("^"+role)}).click();await expect(page).toHaveURL(state().web+"/");await expect(page.locator(".language-chip")).toBeVisible();}
test("market administrator tasks, reporting, representative scope and clean bilingual mobile prices",async({page,browser})=>{
  await login(page,"Market Administrator");
  await expect(page.locator(".v6-tasks")).toBeVisible();
  const dashboard=await get(page,"/v5/reporting");expect(dashboard.totalMarkets).toBe(24);expect(dashboard.activeRepresentatives).toBe(0);expect(dashboard.awaitingMarkets).toBe(24);
  const reps=await get(page,"/users?size=100");expect(reps.items).toHaveLength(0);
  const rep=await post(page,"/users",{email:"v6-reporter@fixture.test",password:"FocusedPassword123",displayName:"Test Reporter",role:"MARKET_REPRESENTATIVE"});
  const markets=await get(page,"/v5/catalog/markets?size=100"),products=await get(page,"/v5/catalog/products?size=100");
  const market=markets.items[0].id,potato=products.items.find((p:any)=>p.nameEn==="Potato");
  await post(page,"/v5/assignments",{representativeId:rep.id,marketId:market,active:true});
  await page.goto(state().web+"/update-prices?market="+market);
  await page.getByLabel("Search products",{exact:true}).fill("Potato");
  const card=page.locator(".v5-entry-grid .card").filter({has:page.getByRole("heading",{name:"Potato",exact:true})});await expect(card).toHaveCount(1);
  await card.getByLabel("Price",{exact:true}).first().fill("42.1234");await page.getByRole("button",{name:"Review entered prices",exact:true}).click();await page.getByRole("button",{name:"Publish reports",exact:true}).click();await expect(page.getByText("Saved entries: 1")).toBeVisible();
  const after=await get(page,"/v5/reporting");expect(after.updatedMarkets).toBe(1);expect(after.activeRepresentatives).toBe(1);
  await page.goto(state().web+"/users");await expect(page.getByText("Test Reporter",{exact:true}).first()).toBeVisible();
  const ctx=await browser.newContext({viewport:{width:390,height:844}}),customer=await ctx.newPage();await login(customer,"Farmer");
  await customer.goto(state().web+"/prices");await customer.getByRole("combobox",{name:"Market",exact:true}).selectOption(market);
  await expect(customer.getByRole("combobox",{name:"Data source"})).toHaveCount(0);
  await customer.getByLabel("Search products",{exact:true}).fill("Potato");
  const row=customer.locator(".v6-price-row").filter({has:customer.locator("strong").filter({hasText:/^(Potato|আলু)$/})});await expect(row).toHaveCount(1);await expect(row).toContainText("৳42.12");await expect(row).toContainText("Price change unavailable");await expect(row).not.toContainText(/SIMULATED|SYNTHETIC|REPORTED DEMO SAMPLE/);
  expect(await customer.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBeTruthy();
  await customer.locator(".language-chip").click();await expect(row).toContainText("আলু");await expect(row).toContainText("৳৪২.১২");
  await row.click();await expect(customer.locator(".chart-card, .recharts-wrapper").first()).toBeVisible();
  await expect(customer.getByText("অন্যান্য বাজারের দামের তুলনা",{exact:true})).toBeVisible();
  await customer.locator(".language-chip").click();await customer.getByText("Observation details",{exact:true}).click();await expect(customer.getByText("Reported observations",{exact:true}).first()).toBeVisible();
  await customer.screenshot({path:".e2e/v6-results/market-details-mobile.png",fullPage:true});
  // All three Java algorithms consume one explicit source; no live provider is invoked.
  for(const algorithm of ["SIMPLE_MOVING_AVERAGE","WEIGHTED_MOVING_AVERAGE","LINEAR_REGRESSION"]){const result=await post(page,"/forecasts",{productId:potato.id,marketId:market,priceType:"WHOLESALE",provenance:"SIMULATED",algorithm,cutoff:dashboard.today,windowDays:30,horizonDays:7,maximumRatio:"4"});expect(result.predictedPriceBdtPerKg).toBeTruthy();expect(result.inputSources.every((r:any)=>r.provenance==="SIMULATED")).toBeTruthy();}
  await ctx.close();
});
