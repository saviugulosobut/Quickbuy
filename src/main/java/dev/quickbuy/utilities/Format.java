package dev.quickbuy.utilities;

import java.text.Normalizer;
import java.util.Locale;

public final class Format {
  public static String search(String text) {
    return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "")
        .replace('_', ' ');
  }

  public static String cash(long value) {
    return "$" + String.format(Locale.US, "%,d", value).replace(',', '.');
  }
}
