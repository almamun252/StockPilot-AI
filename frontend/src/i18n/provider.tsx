import { geminiBn } from "./gemini";
import { v12bn } from "./v12";
import { v11bn } from "./v11";
import { v10bn, v10en } from "./v10";
import {v9bn} from "./v9";
import {v8bn} from "./v8";
import {v7bn} from "./v7";
import {v5bn,v5en} from "./v5";
import {v4bn,v4en} from "./v4";
import { v3bn, v3en } from "./v3";
import { v2bn, friendly } from "./v2";
import { createContext, useContext, useState, type ReactNode } from "react";
import { label } from "@/utils/format";
const bn: Record<string, string> = {
  Dashboard: "ড্যাশবোর্ড",
  Overview: "সারসংক্ষেপ",
  Inventory: "মজুত",
  Warehouses: "গুদাম",
  Products: "পণ্য",
  Categories: "পণ্যের ধরন",
  Users: "ব্যবহারকারী",
  Requests: "সংরক্ষণের আবেদন",
  Withdrawals: "উত্তোলন",
  Releases: "পণ্য ছাড়",
  Sales: "বিক্রয়",
  Billing: "বিল ও পরিশোধ",
  Quality: "মান পর্যবেক্ষণ",
  Market: "বাজার তথ্য",
  Forecasting: "মূল্য পূর্বাভাস",
  "AI Advisor": "এআই পরামর্শ",
  Notifications: "বিজ্ঞপ্তি",
  Profile: "আমার প্রোফাইল",
  "Storage units": "সংরক্ষণ ইউনিট",
  Movements: "মজুতের ইতিহাস",
  "Sign in": "প্রবেশ করুন",
  "Create account": "অ্যাকাউন্ট খুলুন",
  "Sign out": "বের হোন",
  Email: "ইমেইল",
  Password: "পাসওয়ার্ড",
  Farmer: "কৃষক",
  Trader: "ব্যবসায়ী",
  "Display name": "নাম",
  Phone: "ফোন",
  Address: "ঠিকানা",
  Save: "সংরক্ষণ করুন",
  Cancel: "বাতিল",
  Continue: "চালিয়ে যান",
  Confirm: "নিশ্চিত করুন",
  Search: "খুঁজুন",
  Previous: "পূর্ববর্তী",
  Next: "পরবর্তী",
  Refresh: "হালনাগাদ",
  "No records yet": "এখনও কোনো তথ্য নেই",
  "No data available": "তথ্য পাওয়া যায়নি",
  Loading: "তথ্য আসছে",
  "Submit request": "আবেদন জমা দিন",
  Approve: "অনুমোদন",
  Reject: "প্রত্যাখ্যান",
  "Record inspection": "পরিদর্শন লিখুন",
  "Confirm deposit": "জমা নিশ্চিত করুন",
  "Request withdrawal": "উত্তোলনের আবেদন",
  "Record sale": "বিক্রয় লিখুন",
  "Generate recommendation": "পরামর্শ তৈরি করুন",
  "Change password": "পাসওয়ার্ড পরিবর্তন",
  "Current password": "বর্তমান পাসওয়ার্ড",
  "New password": "নতুন পাসওয়ার্ড",
  "Product id": "পণ্য",
  "Warehouse id": "গুদাম",
  "Batch id": "মজুত ব্যাচ",
  "Unit id": "ইউনিট",
  "Quantity kg": "পরিমাণ (কেজি)",
  "Received kg": "প্রাপ্ত পরিমাণ (কেজি)",
  "Accepted kg": "গৃহীত পরিমাণ (কেজি)",
  "Initial cost bdt": "মূল পণ্য খরচ (টাকা)",
  "Revenue bdt": "বিক্রয় আয় (টাকা)",
  "Transport bdt": "পরিবহন খরচ (টাকা)",
  "Handling bdt": "হ্যান্ডলিং খরচ (টাকা)",
  "Other cost bdt": "অন্যান্য খরচ (টাকা)",
  Reason: "কারণ",
  Notes: "মন্তব্য",
  Status: "অবস্থা",
  ACTIVE: "সক্রিয়",
  PENDING: "অনুমোদনের অপেক্ষায়",
  SUSPENDED: "স্থগিত",
  SUBMITTED: "জমা হয়েছে",
  APPROVED: "অনুমোদিত",
  REJECTED: "প্রত্যাখ্যাত",
  CANCELLED: "বাতিল",
  EXECUTED: "সম্পন্ন",
  ISSUED: "জারি হয়েছে",
  DRAFT: "খসড়া",
  GOOD: "ভালো",
  AT_RISK: "ঝুঁকিপূর্ণ",
  SPOILED: "নষ্ট",
  INSUFFICIENT_DATA: "অপর্যাপ্ত তথ্য",
  SELL_NOW: "এখন বিক্রি করুন",
  HOLD: "অপেক্ষা করুন",
  PARTIAL_SELL: "আংশিক বিক্রয়",
  SELL_URGENTLY: "দ্রুত বিক্রয় পর্যালোচনা",
  WITHDRAW: "অনুমোদিত উত্তোলন পর্যালোচনা",
  ACTUAL: "প্রকৃত পর্যবেক্ষণ",
  SIMULATED: "কৃত্রিম নমুনা",
  LOCAL_RULE_BASED: "স্থানীয় নিয়মভিত্তিক",
  AI_GENERATED: "এআই দ্বারা নির্বাচিত",
  UNPAID: "অপরিশোধিত",
  PAID: "পরিশোধিত",
  PARTIALLY_PAID: "আংশিক পরিশোধিত",
  Unavailable: "পাওয়া যায়নি",
  English: "ইংরেজি",
  Bangla: "বাংলা",
};

Object.assign(bn, {
  Yes: "হ্যাঁ",
  No: "না",
  SYSTEM_ADMIN: "প্রশাসক",
  WAREHOUSE_MANAGER: "গুদাম ব্যবস্থাপক",
  WAREHOUSE_STAFF: "গুদাম কর্মী",
  FARMER: "কৃষক",
  TRADER: "ব্যবসায়ী",
  COLD: "হিমায়িত সংরক্ষণ",
  GENERAL: "সাধারণ সংরক্ষণ",
  REFRIGERATED: "শীতল সংরক্ষণ",
  VENTILATED: "বায়ু চলাচলযুক্ত সংরক্ষণ",
  "Administration overview": "প্রশাসনের সারসংক্ষেপ",
  "Your storage overview": "আপনার মজুতের সারসংক্ষেপ",
  "Operations overview": "পরিচালনার সারসংক্ষেপ",
  "Stored inventory": "সংরক্ষিত মজুত",
  "Active storage batches": "সক্রিয় মজুত ব্যাচ",
  "Outstanding payments": "বকেয়া পরিশোধ",
  "Realized net profit": "প্রকৃত নিট লাভ",
  "Create products": "পণ্য তৈরি করুন",
  "Create categories": "পণ্যের ধরন তৈরি করুন",
  "Create warehouses": "গুদাম তৈরি করুন",
  "Create storage units": "ইউনিট তৈরি করুন",
  "Create users": "ব্যবহারকারী তৈরি করুন",
  "Create requests": "সংরক্ষণের আবেদন করুন",
  "Create withdrawals": "উত্তোলনের আবেদন করুন",
  "Create sales": "বিক্রয় লিখুন",
  "Edit record": "তথ্য সম্পাদনা",
  "Create storage rate": "সংরক্ষণ হার যোগ করুন",
  "Approve or reject": "অনুমোদন বা প্রত্যাখ্যান",
  "Cancel request": "আবেদন বাতিল",
  "Cancel withdrawal": "উত্তোলন বাতিল",
  "Release stock": "পণ্য ছাড় নিশ্চিত করুন",
  "Confirm direct-sale intent": "সরাসরি বিক্রয়ের সম্মতি",
  "Execute confirmed direct sale": "অনুমোদিত সরাসরি বিক্রয়",
  "Record payment": "পরিশোধ লিখুন",
  "Add approved fee": "অনুমোদিত ফি যোগ করুন",
  "Issue invoice": "বিল জারি করুন",
  "Create draft invoice": "খসড়া বিল তৈরি করুন",
  "Run storage billing": "সংরক্ষণের বিল তৈরি করুন",
  "Generate forecast": "পূর্বাভাস তৈরি করুন",
  "Compare potential outcomes": "সম্ভাব্য ফলাফল তুলনা",
  "Mark as read": "পড়া হয়েছে চিহ্নিত করুন",
  "Financial summary": "আর্থিক সারসংক্ষেপ",
  "Request queue": "আবেদনের তালিকা",
  "Pending approvals": "অনুমোদনের অপেক্ষায়",
  "Storage invoiced": "সংরক্ষণের বিল",
  Name: "নাম",
  Location: "অবস্থান",
  District: "জেলা",
  "Market id": "বাজার",
  "Price type": "মূল্যের ধরন",
  Provenance: "তথ্যের উৎস-ধরন",
  From: "শুরু",
  To: "শেষ",
  "Amount bdt": "পরিমাণ (টাকা)",
  "Receipt reference": "রসিদের নম্বর",
  "Buyer reference": "ক্রেতার তথ্য",
  "Sold at": "বিক্রয়ের সময়",
  "Expires on": "মেয়াদ শেষ",
  Condition: "মানের অবস্থা",
  Accepted: "গৃহীত",
  "Temperature celsius": "তাপমাত্রা (সেলসিয়াস)",
  "Remaining shelf days": "অবশিষ্ট সংরক্ষণ দিন",
  "Observed damaged kg": "পর্যবেক্ষিত ক্ষতি (কেজি)",
  "Review on": "পর্যালোচনার তারিখ",
  "Own produce": "নিজের উৎপাদন",
  "Harvest on": "সংগ্রহের তারিখ",
  "Supplier lot reference": "সরবরাহকারীর লট নম্বর",
  en: "ইংরেজি",
  bn: "বাংলা",
  WHOLESALE: "পাইকারি",
  RETAIL: "খুচরা",
  EMPTY: "খালি",
  DEPOSITED: "জমা সম্পন্ন",
});
Object.assign(bn, {
  "AI Configuration": "এআই কনফিগারেশন",
  "Saved key": "সংরক্ষিত চাবি",
  "Last successful test": "সর্বশেষ সফল পরীক্ষা",
  "Replace API Key": "এপিআই চাবি বদলান",
  "Gemini API key": "জেমিনি এপিআই চাবি",
  "Save Configuration": "কনফিগারেশন সংরক্ষণ",
  "Test Connection": "সংযোগ পরীক্ষা",
  "Remove API Key": "এপিআই চাবি সরান",
  "Confirm removal": "অপসারণ নিশ্চিত করুন",
  Configured: "কনফিগার করা হয়েছে",
  "Not configured": "কনফিগার করা হয়নি",
  "Configuration saved": "কনফিগারেশন সংরক্ষিত",
  "Configuration removed": "কনফিগারেশন সরানো হয়েছে",
});
const friendlyCase = Object.fromEntries(
  Object.entries(friendly).map(([k, v]) => [k.toLowerCase(), v]),
);
const v2Case = Object.fromEntries(
  Object.entries(v2bn).map(([k, v]) => [k.toLowerCase(), v]),
);
const bnCase = Object.fromEntries(
  Object.entries(bn).map(([k, v]) => [k.toLowerCase(), v]),
);
const english: Record<string, string> = {
  COLD: "Frozen storage",
  GENERAL: "General storage",
  REFRIGERATED: "Refrigerated storage",
  VENTILATED: "Ventilated storage",
  SYSTEM_ADMIN: "Administrator",
  WAREHOUSE_MANAGER: "Warehouse manager",
  WAREHOUSE_STAFF: "Warehouse staff",
  FARMER: "Farmer",
  TRADER: "Trader",
};
const v3Case = Object.fromEntries(
  Object.entries(v3bn).map(([key, value]) => [key.toLowerCase(), value]),
);
const Context = createContext({
  language: "en",
  setLanguage: (_s: string) => {},
  t: (s: string) => s,
});
export function LocaleProvider({ children }: { children: ReactNode }) {
  const [language, set] = useState(() =>
    localStorage.getItem("stockpilot.language") === "bn" ? "bn" : "en",
  );
  document.documentElement.lang = language;
  function setLanguage(s: string) {
    set(s);
    localStorage.setItem("stockpilot.language", s);
    document.documentElement.lang = s;
  }
  return (
    <Context.Provider
      value={{
        language,
        setLanguage,
        t: (s) =>
          language === "bn"
            ? geminiBn[s] || v12bn[s] || v11bn[s] || v10bn[s] || v9bn[s] || v8bn[s] || v7bn[s] || v5bn[s] || v4bn[s] || v4bn[label(s)] || v3bn[s] ||
              v3Case[s.toLowerCase()] ||
              v3bn[label(s)] ||
              v2bn[s] ||
              v2Case[s.toLowerCase()] ||
              v2bn[friendlyCase[s.toLowerCase()]] ||
              v2bn[friendly[s]] ||
              bn[s] ||
              bn[label(s)] ||
              bnCase[s.toLowerCase()] ||
              bnCase[label(s).toLowerCase()] ||
              friendly[s] ||
              label(s)
            : v10en[s] || v5en[s] || v4en[s] || v3en[s] ||
              friendly[s] ||
              friendlyCase[s.toLowerCase()] ||
              english[s] ||
              (s.includes("_") ? label(s) : s),
      }}
    >
      {children}
    </Context.Provider>
  );
}
export const useLocale = () => useContext(Context);
