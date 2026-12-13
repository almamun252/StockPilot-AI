import type { FormEvent, FocusEvent } from "react";
import { useLocale } from "@/i18n/provider";
type Control = HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement;

function isControl(target: EventTarget | null): target is Control {
  return (
    target instanceof HTMLInputElement ||
    target instanceof HTMLSelectElement ||
    target instanceof HTMLTextAreaElement
  );
}

export function focusField(control: HTMLElement | null | undefined) {
  if (!control) return;
  for (
    let parent = control.parentElement;
    parent;
    parent = parent.parentElement
  )
    if (parent instanceof HTMLDetailsElement) parent.open = true;
  control.focus({ preventScroll: true });
  control.scrollIntoView({ block: "center", behavior: "auto" });
}

let nextFeedbackId = 0;
export function inlineFeedback(control: Control, message: string) {
  const label = control.closest("label") || control.parentElement;
  if (!label) return;
  let slot = label.querySelector<HTMLElement>("[data-inline-validation]");
  if (!slot && message) {
    slot = document.createElement("small");
    slot.dataset.inlineValidation = "";
    slot.className = "inline-validation";
    slot.id = "inline-validation-" + ++nextFeedbackId;
    slot.setAttribute("aria-live", "polite");
    label.append(slot);
  }
  if (!slot) return;
  slot.textContent = message;
  slot.hidden = !message;
  if (message) control.setAttribute("aria-invalid", "true");
  else control.removeAttribute("aria-invalid");
  const descriptions = (control.getAttribute("aria-describedby") || "")
    .split(/\s+/)
    .filter((id) => id && id !== slot!.id);
  if (message) descriptions.push(slot.id);
  if (descriptions.length)
    control.setAttribute("aria-describedby", descriptions.join(" "));
  else control.removeAttribute("aria-describedby");
}

function reason(control: Control): string {
  const validity = control.validity;
  if (validity.valueMissing)
    return control instanceof HTMLSelectElement ||
      control.getAttribute("type") === "radio"
      ? "Choose an option to continue."
      : "Please complete this field.";
  if (validity.typeMismatch && control.getAttribute("type") === "email")
    return "Enter a valid email address.";
  if (
    (validity.rangeUnderflow || validity.patternMismatch) &&
    control.dataset.positive === "true"
  )
    return "Enter a quantity greater than zero.";
  if (validity.rangeUnderflow || validity.rangeOverflow)
    return control.getAttribute("type") === "date"
      ? "Choose a date within the allowed range."
      : "Enter a value within the allowed range.";
  if (validity.tooShort || validity.tooLong)
    return "Check how many characters are allowed.";
  return "Please check this value.";
}

// Browser feedback complements the authoritative Java validation.
export function useLocalizedValidation() {
  const { t } = useLocale();
  function show(control: Control) {
    inlineFeedback(control, control.validity.valid ? "" : t(reason(control)));
  }
  return {
    onInvalidCapture(event: FormEvent<HTMLFormElement>) {
      if (isControl(event.target)) show(event.target);
    },
    onBlurCapture(event: FocusEvent<HTMLFormElement>) {
      if (isControl(event.target) && event.target.value) show(event.target);
    },
    onInputCapture(event: FormEvent<HTMLFormElement>) {
      if (
        isControl(event.target) &&
        event.target.getAttribute("aria-invalid") === "true"
      )
        show(event.target);
    },
  };
}
