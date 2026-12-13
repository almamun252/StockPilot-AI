import { useEffect, useRef, useState, type FormEvent } from "react";
import { Link, useLocation, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { Bookmark, ClipboardCopy, History, Leaf, Mic, MoreHorizontal, PackageOpen, Send, ShieldCheck, Sprout, TrendingUp, Volume2, Wallet, Warehouse } from "lucide-react";
import { ApiError, api, params } from "@/api/client";
import { useQueryClient } from "@tanstack/react-query";
import { Button } from "@/components/ui/button";
import { Modal } from "@/components/ui/dialog";
import { PageHeading } from "@/components/common";
import { useSession } from "@/features/auth/session";
import { native, useCatalog, useMarketChoice, useStocks, stockName, stockPlace, type Stock } from "@/features/v4/shared";
import { ProductImage } from "@/features/v7/ProductImage";
import { EmptyWarehouse, LoadState, Metrics, Status, text } from "@/features/v9/shared";
import { useLocale } from "@/i18n/provider";
import { geminiErrors } from "@/i18n/gemini";
import { useApi } from "@/hooks/data";
import { amount, date } from "@/utils/format";
import type { Entity } from "@/types/api";

const root="/v12/chats";
const suggestions=[
  ["SELL","When should I sell this product?",TrendingUp],
  ["CARE","How should I care for this product?",Sprout],
  ["DURATION","How long might I be able to store it?",Warehouse],
  ["MARKET","Which market may offer a better return?",TrendingUp],
  ["COST","How can I reduce storage costs?",Wallet],
  ["CONDITION","What should I check about its condition?",ShieldCheck],
] as const;
type Intent=(typeof suggestions)[number][0];
type Draft={messageId:string;question:string;language:string;marketId:string;intent?:Intent};
type Turn=Entity & {id:string;question:string;sentAt:string;contextAt:string;status:string;answer?:string;intent?:Intent;language?:string;followUps?:string[];cards?:Record<string,Entity>;bookmarked?:boolean;contextChanged?:boolean;previousQuantityKg?:string;quantityKg?:string;reason?:string};
type Chat=Entity & {id:string;stockId:string;stockType:"OWNED"|"BATCH";product:string;productId:string;temporary?:boolean;turns:Turn[];context?:Entity;marketId?:string;title?:string;pinned?:boolean;updatedAt?:string};
const stockParams=(stock:Stock)=>({stockType:stock.context,stockId:stock.id});
const uiParams=(stock:Stock)=>params({context:stock.context,stock:stock.id});
const getFacts=(value:unknown)=>value && typeof value==="object"?value as Entity:{};
const enabledVoice=()=>native || ("speechSynthesis" in window);

function useSelection(){
  const [query,setQuery]=useSearchParams(),stocks=useStocks(),catalog=useCatalog();
  const choice=stocks.data?.find(stock=>stock.id===query.get("stock") && (!query.get("context")||stock.context===query.get("context")));
  const chosen=choice || (!query.get("stock")?stocks.data?.find(stock=>Number(stock.quantity)>0):undefined);
  return {stocks,catalog,chosen,select:(stock:Stock)=>setQuery({context:stock.context,stock:stock.id})};
}

export function ProductAssistant(){
  const {t,language}=useLocale(),{user}=useSession(),selection=useSelection(),{market}=useMarketChoice();
  const selected=selection.chosen,navigate=useNavigate(),busy=useRef(false),cache=useQueryClient();
  const [questionParams]=useSearchParams();
  const [choose,setChoose]=useState(questionParams.get("choose")==="1"),[search,setSearch]=useState(""),[pending,setPending]=useState(false),[error,setError]=useState<unknown>();
  const preference="stockpilot.chat.history."+user?.id;
  const [save,setSave]=useState(()=>localStorage.getItem(preference)!=="false");
  const context=useApi<{facts:Entity;evidence:Record<string,Entity>}>(root+"/context"+params(selected?{...stockParams(selected),marketId:market}:{}),!!selected);
  const product=selected?selection.catalog.products.find(item=>item.id===selected.product):undefined;
  const name=selected?stockName(selected,selection.catalog.products):"";
  const facts=context.data?.facts, data=getFacts(facts?.financial);
  async function start(question?:string,intent?:Intent){
    if(!selected||busy.current)return;
    busy.current=true;setPending(true);setError(undefined);
    try {
      const chat=await api<Chat>(root,{method:"POST",body:{...stockParams(selected),marketId:market,temporary:!save}});
      void cache.invalidateQueries({queryKey:["api",root+params(stockParams(selected))]});
      const seed:Draft|undefined=question?{messageId:crypto.randomUUID(),question,language,marketId:market,intent}:undefined;
      navigate("/advice/chat/"+chat.id,{state:{chat,seed}});
    } catch(error){setError(error);}
    finally{busy.current=false;setPending(false);}
  }
  return <section className="wh-page v12-assistant">
    <PageHeading title="Product Assistant" description="" action={selected&&<Button asChild variant="secondary"><Link to={"/advice/history"+uiParams(selected)}><History size={17}/>{t("Chat History")}</Link></Button>}/>
    <LoadState loading={selection.stocks.isLoading} error={selection.stocks.error}/>
    <ChatProblem error={error||context.error}/>
    {selected && <section className="card v12-product">
      <ProductImage product={product} productId={selected.product}/>
      <div><h2>{name}</h2><strong>{amount(facts?.quantityKg??selected.quantity,"kg")}</strong>
      <p>{stockPlace(selected,selection.catalog.warehouses)||text(getFacts(facts?.storage).name)||t("Unavailable")}</p>
      <Status value={facts?.condition??"UNKNOWN"}/>
      <p>{data.priceBdtPerKg!=null?<>{amount(data.priceBdtPerKg)} / {t("kg")} · {t(text(data.priceSource))} · {date(data.priceObservedOn)}</>:t("No recorded market price")}</p></div>
      <Button variant="secondary" onClick={()=>setChoose(true)}>{t("Change Product")}</Button>
    </section>}
    {!selected && !selection.stocks.isLoading && <EmptyWarehouse message={selection.stocks.data?.length?"Choose a product for advice":"Add a product to get advice"} action={selection.stocks.data?.length?undefined:"Add Product"} to="/add-products"/>}
    {!selected && !!selection.stocks.data?.length && <Button onClick={()=>setChoose(true)}>{t("Select Another Product")}</Button>}
    {selected && <>
      <Button onClick={()=>void start()} disabled={pending}>{t("Ask Your Own Question")}</Button>
      <div className="v12-suggestions">{suggestions.map(([intent,question,Icon])=><button key={intent} onClick={()=>void start(t(question),intent)} disabled={pending}><Icon size={20} aria-hidden/><span>{t(question)}</span></button>)}</div>
      <details className="card v12-options"><summary>{t("History and privacy")}</summary>
        <label><input type="checkbox" checked={save} onChange={e=>{setSave(e.target.checked);localStorage.setItem(preference,String(e.target.checked));}}/> {t("Save conversations on this account")}</label>
        <p>{t(save?"New conversations are saved in StockPilot.":"New conversations are temporary and disappear when you leave the chat.")}</p>
        <small>{t("Online questions are processed by your configured AI provider, including in temporary chats.")}</small>
      </details>
      <Link to={"/advice/tools"+uiParams(selected)}>{t("Saved guidance and analysis tools")}</Link>
    </>}
    <Modal open={choose} onOpenChange={setChoose} title={t("Select Another Product")} description={t("Choose a product for advice")}>
      <input className="wh-search" type="search" placeholder={t("Search products")} aria-label={t("Search products")} value={search} onChange={e=>setSearch(e.target.value)}/>
      <div className="v12-pick">{selection.stocks.data?.filter(stock=>(stockName(stock,selection.catalog.products)+" "+stockPlace(stock,selection.catalog.warehouses)).toLowerCase().includes(search.trim().toLowerCase())).map(stock=>
        <button key={stock.id} type="button" onClick={()=>{selection.select(stock);setChoose(false);setSearch("");}}><ProductImage productId={stock.product}/><span><strong>{stockName(stock,selection.catalog.products)}</strong><small>{stockPlace(stock,selection.catalog.warehouses)} · {amount(stock.quantity,"kg")}</small></span></button>)}</div>
    </Modal>
  </section>;
}

export function ChatHistory(){
  const {t}=useLocale(),{chosen,stocks}=useSelection(),chatList=useApi<Chat[]>(root+params(chosen?stockParams(chosen):{}),!!chosen);
  return <section className="wh-page v12-assistant">
    <Link className="wh-back" to={"/advice"+(chosen?uiParams(chosen):"")}>← {t("Product Assistant")}</Link>
    <PageHeading title="Chat History" description=""/>
    <LoadState loading={stocks.isLoading||chatList.isLoading} error={stocks.error}/>
    <ChatProblem error={chatList.error}/>
    <div className="wh-list">{chatList.data?.map(chat=><Link className="wh-line" key={chat.id} to={"/advice/chat/"+chat.id}><span><strong>{chat.title||chat.product+" "+t("Assistant")}</strong><small>{date(chat.updatedAt)}</small></span>{chat.pinned&&<Bookmark size={17} aria-label={t("Pinned")}/>}</Link>)}</div>
    {chatList.data?.length===0 && <EmptyWarehouse message="No conversations for this product" action="Ask Your Own Question" to={"/advice"+(chosen?uiParams(chosen):"")}/>}
  </section>;
}

type SpeechResult={results:ArrayLike<ArrayLike<{transcript:string}>>};
type Recognition={lang:string;onresult:(event:SpeechResult)=>void;onerror:()=>void;onend:()=>void;start():void;abort():void};
const speechWindow=()=>window as Window & {
  SpeechRecognition?:new()=>Recognition;
  webkitSpeechRecognition?:new()=>Recognition;
  Capacitor?:{nativePromise(plugin:string,method:string,body:unknown):Promise<{text?:string}>};
};
async function nativeSpeech(method:string,body:unknown={}){
  const bridge=speechWindow().Capacitor;
  if(!bridge)throw Error("Voice unavailable");
  return bridge.nativePromise("StockPilot",method,body);
}

export function ProductChat(){
  const {id=""}=useParams(),where=useLocation(),navigate=useNavigate(),{t,language}=useLocale();
  const catalog=useCatalog(),{market}=useMarketChoice();
  const initial=useRef(where.state as {chat?:Chat;seed?:Draft}|null);
  const previous=useApi<Chat>(root+"/"+id,!!id && !initial.current?.chat);
  const [conversation,setConversation]=useState<Chat|undefined>(initial.current?.chat);
  const [draft,setDraft]=useState(""),[pending,setPending]=useState<Draft>(),[failed,setFailed]=useState<Draft>(),[error,setError]=useState<unknown>(),[warning,setWarning]=useState("");
  const [voiceLanguage,setVoiceLanguage]=useState("auto");
  const [action,setAction]=useState<"rename"|"delete"|null>(null),[title,setTitle]=useState(""),[working,setWorking]=useState(false),[speaking,setSpeaking]=useState(false),[listening,setListening]=useState(false);
  const recognition=useRef<Recognition | null>(null), scroller=useRef<HTMLDivElement>(null), input=useRef<HTMLTextAreaElement>(null);
  const locked=useRef(false), started=useRef(false), nearBottom=useRef(true);
  const chat=conversation||previous.data, tmp=!!chat?.temporary;
  const latestMarket=market||chat?.marketId||"";
  const desiredLanguage=voiceLanguage==="auto"?language:voiceLanguage;
  const origin="/advice"+params({stock:chat?.stockId,context:chat?.stockType});
  const titleProduct=stockName({product:chat?.productId||"",name:chat?.product||""} as Stock,catalog.products);
  const goBottom=()=>{if(nearBottom.current && scroller.current)scroller.current.scrollTop=scroller.current.scrollHeight;};
  useEffect(goBottom,[chat?.turns.length,pending,conversation]);
  useEffect(()=>{
    if(tmp && !window.history.state?.usr?.chat) return;
    return ()=>{recognition.current?.abort(); if(native)void nativeSpeech("stopSpeech").catch(()=>{});else window.speechSynthesis?.cancel();};
  },[tmp]);
  // Temporary chats live only in memory. Explicitly close the server-side session when leaving.
  useEffect(()=>{
    if(!tmp||!id)return;
    let active=true;
    const clear=()=>{if(active){active=false;void api(root+"/"+id,{method:"DELETE"}).catch(()=>{});}};
    const leaving=()=>{clear();};
    window.addEventListener("pagehide",leaving);
    return()=>{window.removeEventListener("pagehide",leaving); if(window.location.pathname!=="/advice/chat/"+id)clear();};
  },[tmp,id]);

  async function send(message:Draft,retry=false){
    if(locked.current)return;
    locked.current=true;setPending(message);setFailed(undefined);setError(undefined);setWarning("");
    try {
      const answer=await api<Chat>(root+"/"+id+"/messages",{method:"POST",key:message.messageId,body:{...message,retry}});
      setConversation(answer);
      setDraft(value=>value.trim()===message.question?"":value);
    } catch(error){setFailed(message);setError(error);}
    finally {setPending(undefined);locked.current=false;}
  }
  useEffect(()=>{
    if(started.current||!initial.current?.seed)return;
    started.current=true;
    void send(initial.current.seed);
  },[id]);

  async function update(body:object){
    if(working)return;
    setWorking(true);setError(undefined);
    try {setConversation(await api<Chat>(root+"/"+id,{method:"PATCH",body}));setAction(null);}
    catch(error){setError(error);}
    finally{setWorking(false);}
  }
  async function remove(){
    setWorking(true);setError(undefined);
    try{await api(root+"/"+id,{method:"DELETE"});navigate(origin,{replace:true});}
    catch(error){setError(error);setAction(null);}
    finally{setWorking(false);}
  }

  async function dictate(){
    if(listening)return;
    setWarning("");setListening(true);
    if(native){
      try {const result=await nativeSpeech("dictate",{language:desiredLanguage});if(result.text)setDraft(result.text.slice(0,700));}
      catch{setWarning("Voice input is unavailable on this device or in this language.");}
      finally{setListening(false);input.current?.focus();}
      return;
    }
    const Speech=speechWindow().SpeechRecognition||speechWindow().webkitSpeechRecognition;
    if(!Speech){setListening(false);return;}
    try {
      const next=new Speech();recognition.current=next;
      next.lang=desiredLanguage==="bn"?"bn-BD":"en-BD";
      next.onerror=()=>setWarning("Voice input is unavailable on this device or in this language.");
      next.onresult=event=>setDraft(event.results[0]?.[0]?.transcript?.slice(0,700)||"");
      next.onend=()=>{setListening(false);input.current?.focus();};
      next.start();
    } catch {setListening(false);setWarning("Voice input is unavailable on this device or in this language.");}
  }
  async function speak(answer:string,locale?:string){
    setWarning("");
    if(speaking){
      if(native)await nativeSpeech("stopSpeech").catch(()=>{});else window.speechSynthesis?.cancel();
      setSpeaking(false);return;
    }
    if(native){
      try{await nativeSpeech("readAnswer",{text:answer,language:voiceLanguage==="auto"?(locale||language):voiceLanguage});setSpeaking(true);}
      catch{setWarning("Read aloud is unavailable on this device or in this language.");}
    }else{
      const request=new SpeechSynthesisUtterance(answer);
      request.lang=(voiceLanguage==="auto"?(locale||language):voiceLanguage)==="bn"?"bn-BD":"en-BD";
      const voices=window.speechSynthesis.getVoices();
      if(voices.length&&!voices.some(voice=>voice.lang.toLowerCase().startsWith(request.lang.slice(0,2)))) {
        setWarning("Read aloud is unavailable on this device or in this language.");return;
      }
      request.onend=()=>setSpeaking(false);
      request.onerror=()=>{setSpeaking(false);setWarning("Read aloud is unavailable on this device or in this language.");};
      window.speechSynthesis.speak(request);setSpeaking(true);
    }
  }
  function submit(event:FormEvent){
    event.preventDefault();
    if(!draft.trim()){setWarning("Enter a question about this product.");input.current?.focus();return;}
    void send({messageId:crypto.randomUUID(),question:draft.trim(),language,marketId:latestMarket});
  }
  const voice=native||Boolean(speechWindow().SpeechRecognition||speechWindow().webkitSpeechRecognition);
  const sendText=(question:string)=>void send({messageId:crypto.randomUUID(),question,language,marketId:latestMarket});
  if(!chat)return <section className="wh-page"><Link to="/advice">← {t("Product Assistant")}</Link><LoadState loading={previous.isLoading} error={undefined}/><ChatProblem error={previous.error}/></section>;
  return <section className="v12-chat">
    <header className="v12-chat-header">
      <Link className="wh-back" to={origin}>← {t("Back")}</Link>
      <ProductImage productId={chat.productId}/>
      <div><h1>{language==="bn"?titleProduct+" "+t("Assistant"):titleProduct+" "+t("Assistant")}</h1><small>{amount(chat.context?.quantityKg,"kg")} {tmp&&" · "+t("Temporary chat")}</small></div>
      <details className="v12-menu"><summary aria-label={t("Conversation options")}><MoreHorizontal size={23}/></summary>
        <Button variant="ghost" onClick={()=>{setTitle(chat.title||"");setAction("rename");}}>{t("Rename conversation")}</Button>
        {!tmp&&<Button disabled={working} variant="ghost" onClick={()=>void update({pinned:!chat.pinned})}>{t(chat.pinned?"Unpin conversation":"Pin conversation")}</Button>}
        <Button variant="ghost" onClick={()=>setAction("delete")}>{t("Delete conversation")}</Button>
        {(voice||enabledVoice())&&<label className="field">{t("Voice language")}<select value={voiceLanguage} onChange={e=>setVoiceLanguage(e.target.value)}>
          <option value="auto">{t("Automatic")}</option><option value="en">English</option><option value="bn">বাংলা</option>
        </select></label>}
      </details>
    </header>
    <details className="v12-context"><summary>{t("Using your product information.")}</summary>
      <ul>{(["Product","Storage","Condition","Recorded costs",...(getFacts(chat.context?.market).priceBdtPerKg!=null?["Market information"]:[])]).map(category=><li key={category}>{t(category)}</li>)}</ul>
      <small>{t("Each answer keeps the figures available when it was prepared.")}</small>
    </details>
    <div ref={scroller} className="v12-messages" onScroll={event=>{const el=event.currentTarget;nearBottom.current=el.scrollHeight-el.clientHeight-el.scrollTop<96;}}>
      {!chat.turns.length&&!pending && <EmptyWarehouse message="Ask about this product’s storage, condition, costs or selling options."/>}
      {chat.turns.map(turn=><div key={turn.id} className="v12-turn">
        <p className="v12-user">{turn.question}</p>
        <Answer turn={turn} origin={origin} chat={chat} disabled={!!pending||working} speaking={speaking} sendText={sendText} showFollowUps={turn===chat.turns.at(-1)}
          onSpeak={speak} onBookmark={()=>void update({messageId:turn.id,bookmarked:!turn.bookmarked})}
          onRetry={()=>void send({messageId:turn.id,question:turn.question,language:turn.language||language,marketId:latestMarket,intent:turn.intent},true)}/>
      </div>)}
      {pending && <div className="v12-turn">
        {!chat.turns.some(turn=>turn.id===pending.messageId)&&<p className="v12-user">{pending.question}</p>}
        <p className="v12-answer" role="status">{t("Preparing an answer…")}</p>
      </div>}
      {failed && <div className="v12-answer"><p>{failed.question}</p><ChatProblem error={error} retry={()=>void send(failed,true)}/></div>}
    </div>
    <form className="v12-composer" onSubmit={submit}>
      {warning&&<p role="alert" className="inline-validation">{t(warning)}</p>}
      {!failed&&error!=null&&<ChatProblem error={error}/>}
      <div>
        {voice&&<Button type="button" variant="secondary" aria-label={t("Voice input")} disabled={listening||!!pending} onClick={()=>void dictate()}><Mic size={19}/></Button>}
        <textarea ref={input} value={draft} maxLength={700} rows={2} aria-label={t("Your product question")} placeholder={t("Ask about this product…")}
          onChange={e=>{setDraft(e.target.value);setWarning("");}} onKeyDown={e=>{if((e.ctrlKey||e.metaKey)&&e.key==="Enter"){e.preventDefault();e.currentTarget.form?.requestSubmit();}}}/>
        <Button type="submit" aria-label={t("Send question")} disabled={!!pending}><Send size={19}/></Button>
      </div>
      <small>{t("Online AI uses your configured provider.")}</small>
    </form>
    <Modal open={action!==null} onOpenChange={open=>{if(!open)setAction(null);}} title={t(action==="delete"?"Delete conversation":"Rename conversation")}
      description={t(action==="delete"?"Delete this conversation and its bookmarked answers?":"Conversation name")}>
      {action==="delete"?<><Button variant="destructive" disabled={working} onClick={()=>void remove()}>{t("Delete conversation")}</Button></>:
        <form onSubmit={e=>{e.preventDefault();void update({title:title.trim()});}}><label className="field">{t("Conversation title")}<input required maxLength={80} value={title} onChange={e=>setTitle(e.target.value)}/></label>
          <Button type="submit" disabled={working||!title.trim()}>{t("Save")}</Button></form>}
    </Modal>
  </section>;
}

const local:Record<Intent,string>={
  SELL:"Compare recorded prices and known costs before deciding whether to sell.",
  CARE:"Check for visible damage or moisture and record changes in condition.",
  DURATION:"Use the recorded collection date and latest condition to plan your next inspection.",
  MARKET:"Compare dated prices with the same source and price type. Transport can affect the return.",
  COST:"Review your recorded fees and use the Java estimate before changing your storage plan.",
  CONDITION:"Check the product and packaging. Record any change you observe.",
};
const failures:Record<string,string>={
  CHAT_QUESTION_REQUIRED:"Enter a question about this product.",
  CHAT_NOT_FOUND:"This conversation is no longer available. Open Smart Advice to start another.",
  CHAT_CONTEXT_FAILED:"StockPilot could not prepare this product’s information. Reopen the product and try again.",
  CHAT_FORBIDDEN:"You no longer have access to this product conversation.",
  CHAT_CHANGED:"This conversation is busy or has changed. Wait a moment and retry.",
  CHAT_FULL:"This conversation has reached its message limit. Start another from Smart Advice.",
  CHAT_INTERNAL_ERROR:"StockPilot could not complete the chat request. Try again or reopen the conversation.",
  CONTEXT_TOO_LARGE:"There is too much information for this chat request. Start a new conversation or try a shorter question.",
  PROVIDER_REQUEST_REJECTED:"Gemini rejected the chat request. Try again or check the selected model in AI Settings.",
  INVALID_RESPONSE:"StockPilot could not read or verify Gemini’s answer. Try rephrasing the question.",
  NETWORK_UNAVAILABLE:"The connection was lost. Check your connection and retry this question.",
  NATIVE_CONNECTION_FAILED:"StockPilot lost its local connection. Reopen the chat and try again.",
  CONFIGURATION:"AI advice needs setup",
  QUOTA:"You have reached the AI request limit. Try again later.",
  UNVERIFIED:"The AI answer could not be verified for this product. Try rephrasing the question.",
  UNAVAILABLE:"AI is unavailable. You can retry when you are connected.",
};
function ChatProblem({error,retry}:{error:unknown;retry?:()=>void}) {
  const {t}=useLocale();
  if (!error) return null;
  const code=error instanceof ApiError
    ? (error.status===403 || error.status===401 ? "CHAT_FORBIDDEN" : error.problem.code)
    : "CHAT_INTERNAL_ERROR";
  return <div className="error-panel" role="alert">
    <p>{t(failures[code] || geminiErrors[code] || failures.CHAT_INTERNAL_ERROR)}</p>
    {retry&&<Button type="button" variant="ghost" onClick={retry}>{t("Retry")}</Button>}
  </div>;
}
const settingsReasons=new Set(["CONFIGURATION","PROVIDER_AUTHENTICATION_FAILED","AI_PROJECT_RESTRICTED","AI_MODEL_UNAVAILABLE",
  "AI_GENERATION_UNSUPPORTED","PROVIDER_REQUEST_REJECTED"]);

function Answer({turn,chat,origin,disabled,speaking,sendText,onSpeak,onBookmark,onRetry,showFollowUps}:{
  turn:Turn;chat:Chat;origin:string;disabled:boolean;speaking:boolean;showFollowUps:boolean;sendText:(text:string)=>void;
  onSpeak:(text:string,language?:string)=>Promise<void>;onBookmark:()=>void;onRetry:()=>void;
}){
  const {t}=useLocale(),[copied,setCopied]=useState(false);
  let answer=turn.answer||"";
  if(turn.status==="LOCAL")answer=t(local[turn.intent||"CARE"]);
  if(turn.status==="OTHER_PRODUCT")answer=t("This conversation is for {product}. Select another product to discuss {other}.").replace("{product}",chat.product).replace("{other}",text(turn.otherProduct)||t("a different product"));
  if(turn.status==="UNRELATED")answer=t("I can help with your selected product’s storage, condition, market prices, costs and selling decisions.");
  if(turn.status==="CLARIFY"&&!answer)answer=t("Which part of managing this product would you like help with?");
  if(turn.status==="DEPLETED")answer=t("This stock has no remaining quantity. Previous answers are still available.");
  if(turn.status==="FAILED")answer=t(failures[text(turn.reason)]||geminiErrors[text(turn.reason)]||failures.UNAVAILABLE);
  if(turn.status==="PENDING")answer=t("This question is still pending. If it does not finish, retry it later.");
  return <article className="v12-answer">
    <small>{turn.status==="LOCAL"?t("Local guidance"):turn.status==="ANSWERED"?t("AI guidance"):t("Product Assistant")} · {date(turn.contextAt)}</small>
    {turn.contextChanged===true&&<p className="v12-updated">{t("Product information has been updated.")} {turn.previousQuantityKg!=null&&turn.previousQuantityKg!==turn.quantityKg&&amount(turn.previousQuantityKg,"kg")+" → "+amount(turn.quantityKg,"kg")}</p>}
    <AnswerText value={answer}/>
    {Object.entries(turn.cards||{}).map(([key,card])=><Evidence key={key} type={key} card={card} chat={chat}/>)}
    <div className="v12-answer-actions">
      {turn.status==="OTHER_PRODUCT"&&<Link to={origin+"&choose=1"}>{t("Select Another Product")}</Link>}
      {settingsReasons.has(text(turn.reason))&&<Link to="/settings/ai">{t("AI Settings")}</Link>}
      {["FAILED","PENDING"].includes(turn.status)&&<Button type="button" variant="ghost" onClick={onRetry} disabled={disabled}>{t("Retry")}</Button>}
      {["LOCAL","ANSWERED"].includes(turn.status)&&<>
        <button aria-label={t("Copy response")} title={t("Copy response")} onClick={()=>void navigator.clipboard?.writeText(answer).then(()=>setCopied(true)).catch(()=>setCopied(false))}><ClipboardCopy size={17}/>{copied&&t("Copied")}</button>
        <button aria-label={t(turn.bookmarked?"Remove bookmark":"Bookmark response")} disabled={disabled} aria-pressed={!!turn.bookmarked} onClick={onBookmark}><Bookmark size={17}/></button>
        {enabledVoice()&&<button aria-label={t(speaking?"Stop reading":"Read aloud")} onClick={()=>void onSpeak(answer,turn.language)}><Volume2 size={18}/>{speaking&&t("Stop reading")}</button>}
        {turn.status==="LOCAL"&&<Link to={origin}>{t("More suggested questions")}</Link>}
      </>}
    </div>
    {showFollowUps&&!!turn.followUps?.length&&<div className="v12-followups">{turn.followUps.map(question=><Button key={question} variant="secondary" disabled={disabled} onClick={()=>sendText(question)}>{question}</Button>)}</div>}
  </article>;
}

function AnswerText({value}:{value:string}) {
  const blocks:{items:string[];bullet:boolean}[]=[];
  for(const line of value.split(/\n+/).map(line=>line.trim()).filter(Boolean)){
    const bullet=/^[-•*]\s+/.test(line), prior=blocks.at(-1);
    if(bullet&&prior?.bullet) prior.items.push(line.replace(/^[-•*]\s+/,""));
    else blocks.push({items:[bullet?line.replace(/^[-•*]\s+/,""):line],bullet});
  }
  return <div className="v12-answer-text">{blocks.map((block,index)=>block.bullet
    ? <ul key={index}>{block.items.map((item,itemIndex)=><li key={itemIndex}>{item}</li>)}</ul>
    : <p key={index}>{block.items[0]}</p>)}</div>;
}

function Evidence({type,card,chat}:{type:string;card:Entity;chat:Chat}){
  const {t}=useLocale();
  if(type==="QUANTITY")return <p className="v12-evidence">{t("Remaining stock")} <strong>{amount(card.quantityKg,"kg")}</strong></p>;
  if(type==="VALUE")return <section className="v12-evidence"><strong>{t("Java financial estimate")}</strong>
    <Metrics values={[["Estimated market value",card.estimatedValueBdt,"money"],["Estimated unrealized profit",card.estimatedProfitBdt,"money"],["Recorded sales revenue",card.realizedSalesBdt,"money"],["Realized Profit",card.realizedProfitBdt,"money"]]}/>
    {card.estimatedProfitBdt==null&&<small>{t("A profit estimate needs a recorded price and complete costs.")} {chat.stockType==="OWNED"&&<Link to={"/owned/"+chat.stockId+"#recorded-costs"}>{t("Add missing costs")}</Link>}</small>}
    {!!card.priceSource&&<p>{t(text(card.priceSource))} · {date(card.priceObservedOn)}</p>}
  </section>;
  if(type==="MARKET")return <section className="v12-evidence"><strong>{t("Recorded market information")}</strong>
    {card.priceBdtPerKg!=null?<p>{text(card.market)} · {amount(card.priceBdtPerKg)} / {t("kg")} · {t(text(card.priceType))} · {t(text(card.priceSource))} · {date(card.priceObservedOn)}</p>:<p>{t("No recorded market price")}</p>}
    {!!card.source&&<small>{text(card.source)} {card.verified===1&&" · "+t("Verified")}</small>}
    {!!card.earlierPriceBdtPerKg&&<p>{t("Earlier recorded price")} · {amount(card.earlierPriceBdtPerKg)}</p>}
    {Object.keys(getFacts(card.forecast)).length>0&&<p>{t("Forecast")} · {date(getFacts(card.forecast).target_on)} · {amount(getFacts(card.forecast).priceBdtPerKg)} / {t("kg")} · {t("Estimate only")}</p>}
    {Array.isArray(card.comparisons)&&card.comparisons.map((item,i)=><p key={i}>{text(getFacts(item).market)} · {amount(getFacts(item).priceBdtPerKg)} · {date(getFacts(item).observedOn)} · {t("Estimated gross value")} {amount(getFacts(item).grossBdt)}</p>)}
    <Link to={"/prices?product="+chat.productId}>{t("Market Prices")}</Link>
  </section>;
  if(type==="STORAGE")return <section className="v12-evidence"><strong>{t("Storage information")}</strong>
    <p>{text(card.name)} · {t(text(card.storage_type||"Unavailable"))}</p>
    {!!card.collectionOn&&<p>{t("Expected collection")} · {date(card.collectionOn)}</p>}
    {!!card.extra30DaysBdt&&<p>{t("Estimated storage for another 30 days")} · {amount(card.extra30DaysBdt)}</p>}
    <Link to={"/product/"+chat.stockType+"/"+chat.stockId}>{t("Product Details")}</Link>
  </section>;
  return <section className="v12-evidence"><strong>{t("Recorded condition")}</strong><p><Status value={card.condition||"UNKNOWN"}/></p>
    <Link to={"/product/"+chat.stockType+"/"+chat.stockId}>{t("Product Details")}</Link>
  </section>;
}
