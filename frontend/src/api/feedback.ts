import { ApiError } from "./client";

const messages: Record<string, [string, string]> = {
  CHAT_CHANGED: ["This conversation has changed","Reopen the conversation before trying again."],
  CHAT_FULL: ["This conversation is full","Start a new conversation for this product."],
  INCOMPLETE_COSTS: [
    "Cost information is incomplete",
    "Enter the missing product cost or select that the complete cost is not known.",
  ],
  VALIDATION_FAILED: [
    "Check the highlighted fields",
    "Correct the indicated details and try again.",
  ],
  INVALID_REQUEST: [
    "Check the information entered",
    "Review the required fields, dates and amounts, then try again.",
  ],
  INVALID_QUANTITY: [
    "Check the quantity",
    "Enter a quantity greater than zero.",
  ],
  STOCK_COMMITTED: [
    "Some stock is committed",
    "Reduce the quantity or cancel an existing transfer application before trying again.",
  ],
  INSUFFICIENT_STOCK: [
    "There is not enough available stock",
    "Check the remaining stock and enter a smaller quantity.",
  ],
  INSUFFICIENT_CAPACITY: [
    "There is not enough storage space",
    "Choose another unit or warehouse, or enter a smaller quantity.",
  ],
  INCOMPATIBLE_STORAGE: [
    "This storage does not fit the product",
    "Choose another compatible storage type or warehouse.",
  ],
  INVALID_BOOKING_DATE: [
    "Check the arrival date",
    "Choose an arrival date within the next two years.",
  ],
  INVALID_DURATION: [
    "Check the storage duration",
    "Enter a whole number from 1 to 3650 days.",
  ],
  WORKFLOW_STATE: [
    "This step is unavailable",
    "Open the latest record and complete the preceding step first.",
  ],
  DUPLICATE_REQUEST: [
    "This submission conflicts with an earlier one",
    "Check the existing record before submitting again.",
  ],
  NETWORK_UNAVAILABLE: [
    "Connection unavailable",
    "Check your connection and try again. Check the record first if you already submitted it.",
  ],
  AUTHENTICATION_FAILED: [
    "Sign-in failed",
    "Check your email and password, then try again.",
  ],
  CSRF_REJECTED: [
    "Your secure session has changed",
    "Try again to refresh the secure session.",
  ],
  CSRF_SETUP_FAILED: [
    "Your secure session could not start",
    "Check your connection and sign in again.",
  ],
  STALE_BATCH: [
    "Inventory has changed",
    "Review the latest quantity and confirm the release again.",
  ],
  UPLOAD_TOO_LARGE: [
    "The file is too large",
    "Choose a smaller file and try again.",
  ],
  MOBILE_UNSUPPORTED: [
    "File upload is unavailable offline",
    "Enter prices individually in the app.",
  ],
  NATIVE_REQUIRED: [
    "Open StockPilot on Android",
    "Use the installed app to access local records.",
  ],
  CREDENTIAL_STORAGE_UNAVAILABLE: [
    "AI settings are unavailable",
    "Ask the administrator to restore access to your saved settings.",
  ],
  BILLING_RESTRICTION: [
    "Check the invoice",
    "Open warehouse accounts and review the outstanding amount or payment state.",
  ],
  AI_CONFIGURATION_REQUIRED: [
    "AI advice needs setup",
    "Open AI Settings to check your configuration.",
  ],
  AI_PROVIDER_UNAVAILABLE: [
    "AI advice is unavailable",
    "Check your connection or settings. You can still review saved advice.",
  ],
  INVALID_MARKET_PRICE: [
    "Check the market price",
    "Enter a positive price for the selected product and date.",
  ],
};
const byStatus: Record<number, [string, string]> = {
  400: messages.INVALID_REQUEST,
  401: ["Sign in again", "Your session needs attention. Sign in to continue."],
  403: [
    "Access restricted",
    "Open a record available to your account or ask an authorized person for help.",
  ],
  404: [
    "Record unavailable",
    "Return to the list and select a current record.",
  ],
  409: [
    "This operation could not be completed",
    "Check the current record and any earlier submissions before trying again.",
  ],
  412: messages.STALE_BATCH,
  428: [
    "Refresh before trying again",
    "Reopen the record and review the latest information.",
  ],
  429: ["Too many attempts", "Wait a moment and try again."],
  0: messages.NETWORK_UNAVAILABLE,
};
const fallback = [
  "Unable to complete request",
  "Try again shortly. If the problem continues, return to the overview.",
] as const;
export function feedback(error: unknown, signIn = false) {
  const problem = error instanceof ApiError ? error : null;
  const [title, detail] =
    (problem &&
      (messages[problem.problem.code] ||
        (signIn && problem.status === 401
          ? messages.AUTHENTICATION_FAILED
          : byStatus[problem.status]))) ||
    fallback;
  return {
    title,
    detail,
    fields: problem?.problem.fieldErrors ?? {},
    code: problem?.problem.code,
    retryable:
      !!problem &&
      (problem.status === 0 ||
        problem.status >= 500 ||
        problem.problem.code === "CSRF_REJECTED"),
  };
}
const fieldMessages: Record<string, string> = {
  FIELD_REQUIRED: "Please complete this field.",
  POSITIVE_VALUE_REQUIRED: "Enter a quantity greater than zero.",
  CHECK_MINIMUM: "Enter a value within the allowed range.",
  CHECK_MAXIMUM: "Enter a value within the allowed range.",
  EMAIL_REQUIRED: "Enter a valid email address.",
  CHECK_LENGTH: "Check how many characters are allowed.",
  EXPLICIT_COST_REQUIRED: "Enter the cost, or enter 0 if there was no expense.",
  NONNEGATIVE_COST_REQUIRED:
    "Enter a cost of zero or more, with no more than two decimal places.",
  CHECK_UNIT_COST: "Check the quantity and cost per kilogram.",
};
export function fieldMessage(code: string) {
  return fieldMessages[code] || "Please check this value.";
}

/** Older bulk-price endpoints return messages instead of field codes. Only known messages are shown. */
export function marketEntryMessage(message: string) {
  if (message.endsWith("Confirmation and explanation required.")) return "Confirm this unusual price and explain the change.";
  switch (message) {
    case "Duplicate product and price type in this submission": return "Keep one entry per product and price type.";
    case "Correction requires matching reported observation and a reason": return "Choose the original observation and give a correction reason.";
    case "Only your assigned-market draft can be edited": return "Choose one of your drafts in an assigned market.";
    case "Unsupported price type": return "Choose wholesale or retail.";
    default: return "Check the product, availability and price for this entry.";
  }
}
