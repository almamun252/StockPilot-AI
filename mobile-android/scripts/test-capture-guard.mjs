import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {createRequire} from 'node:module';

// Reuse the existing browser test installation; no dependency or application data is added.
process.env.PLAYWRIGHT_BROWSERS_PATH = fileURLToPath(new URL('../../frontend/.playwright', import.meta.url));
const require = createRequire(import.meta.url);
const {chromium} = require('../../frontend/node_modules/@playwright/test');
const script = readFileSync(new URL('../android/app/src/main/assets/demo-capture-guard.js', import.meta.url), 'utf8');
const browser = await chromium.launch({headless:true});
try {
  const page = await browser.newPage();
  await page.route('https://localhost/**', route => route.fulfill({contentType:'text/html',body:'<html><body><main id="content">Presentation</main></body></html>'}));
  await page.addInitScript(() => {
    window.captureEvents=[];
    window.captureCalls=[];
    window.StockPilotCapture={protect(value){window.captureEvents.push('secure:'+value);window.captureCalls.push([...arguments]);return true;}};
    const original=history.pushState;
    history.pushState=function(...args){window.captureEvents.push('navigate');return original.apply(this,args);};
  });
  await page.goto('https://localhost/');
  await page.addScriptTag({content:script});
  const last=()=>page.evaluate(()=>window.captureCalls.at(-1)[0]);
  assert.equal(await last(),false);
  for(const markup of ['<input type="password" name="password">','<input type="text" name="geminiApiKey">','<input type="text" autocomplete="new-password">','<input autocomplete="one-time-code">']){
    await page.locator('#content').evaluate((element,html)=>element.innerHTML=html,markup);
    await page.waitForFunction(()=>window.captureCalls.at(-1)[0]===true);
    assert.equal(await last(),true);
    await page.locator('#content').evaluate(element=>element.replaceChildren());
    await page.waitForFunction(()=>window.captureCalls.at(-1)[0]===false);
  }
  for(const route of ['/login','/register','/profile','/users','/settings/ai','/Settings/AI']){
    await page.evaluate(route=>{window.captureEvents=[];history.pushState({},'',route);window.StockPilotCaptureGuard.refresh();},route);
    const events=await page.evaluate(()=>window.captureEvents);
    assert.equal(events[0],'secure:true');
    assert.equal(events[1],'navigate');
    assert.equal(await last(),true);
  }
  await page.evaluate(()=>{history.pushState({},'','/prices');window.StockPilotCaptureGuard.refresh();});
  assert.equal(await last(),false);
  assert.equal(await page.evaluate(()=>window.captureCalls.every(args=>args.length===1&&typeof args[0]==='boolean')),true);
  console.log('Capture guard passed: navigation fence, credential presence/reveal, protected routes, ordinary capture, and presence-only bridge.');
} finally {
  await browser.close();
}
