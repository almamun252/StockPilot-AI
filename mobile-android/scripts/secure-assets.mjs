import {readFileSync,writeFileSync} from 'node:fs';
const file=new URL('../www/index.html',import.meta.url);
let html=readFileSync(file,'utf8');
const policy="default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'; object-src 'none'; frame-src 'none'; base-uri 'self'; form-action 'self'";
if(!html.includes('Content-Security-Policy'))html=html.replace('<head>',`<head><meta http-equiv="Content-Security-Policy" content="${policy}">`);
writeFileSync(file,html);
