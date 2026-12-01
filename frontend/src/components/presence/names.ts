import { dateLocale, type Locale } from "@/i18n/core";

/** "Ana", "Ana and Bruno", "Ana, Bruno and Carla", in the reader's language. */
export function listNames(names: string[], locale: Locale) {
  return new Intl.ListFormat(dateLocale(locale), { style: "long", type: "conjunction" }).format(names);
}
