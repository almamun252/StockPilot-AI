import type { FormEvent } from "react";
import { useLocale } from "@/i18n/provider";

// Localizes browser feedback only. Java still validates every submitted operation.
export function useLocalizedValidation() {
  const { t } = useLocale();
  return {
    onInvalidCapture(event: FormEvent<HTMLFormElement>) {
      const control = event.target;
      if (!(
        control instanceof HTMLInputElement ||
        control instanceof HTMLSelectElement ||
        control instanceof HTMLTextAreaElement
      ))
        return;
      control.setCustomValidity("");
      if (control.validity.valueMissing)
        control.setCustomValidity(t("Please complete this field."));
      else if (control.validity.typeMismatch)
        control.setCustomValidity(t("Please enter a valid value."));
      else if (!control.validity.valid)
        control.setCustomValidity(
          t("Please check this value against the requirements shown."),
        );
    },
    onInputCapture(event: FormEvent<HTMLFormElement>) {
      const control = event.target;
      if (
        control instanceof HTMLInputElement ||
        control instanceof HTMLSelectElement ||
        control instanceof HTMLTextAreaElement
      )
        control.setCustomValidity("");
    },
  };
}
