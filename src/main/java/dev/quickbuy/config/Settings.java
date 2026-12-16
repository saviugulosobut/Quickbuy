package dev.quickbuy.config;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;

public final class Settings {
  public static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
  public static final long LIMIT = 1_000_000_000_000_000L;
  public long initial = 25000, defaultPrice = 100, confirmAt = 10000, bedrockSell = 2000;
  public int maxBatch = 64, xpPoint = 2, tenLevels = 300, mobLimitPerMinute = 25;
  public int challengeKills = 50, challengeReward = 1500, eventMultiplier = 1;
  // UTC hours; equal start and end run the multiplier all day.
  public int eventStartHour = 0, eventEndHour = 0;
  public int robberyChance = 30, cooldownSeconds = 1800, theftPercent = 15;
  public long theftCap = 1000000000, penalty = 500, heistReward = 1000000000, preparation = 50000;
  public int heistTeamSize = 1, victimProtectionSeconds = 120;
  public int preparationSeconds = 300, maxEnchant = 10, bedrockSeconds = 35, durability = 100000;
  public boolean robbery = true, heist = true, rewards = true, exchange = true, shop = true;
  public boolean mining = true, instant = false, bedrock = true, bedrockArea = false;
  public boolean bedrockDrop = true, effects = true, operatorsOnly = false;
  public int[] efficiency = {10, 20, 40};
  public Map<String, Long> prices = new LinkedHashMap<>();
  public Map<String, Long> sales = new LinkedHashMap<>();
  public Map<String, Map<String, Integer>> enchantments = new LinkedHashMap<>();
  public Map<String, Integer> mobs = new LinkedHashMap<>();
  public Map<String, List<Integer>> categories = new LinkedHashMap<>();
  public Map<String, Map<String, Integer>> kits = new LinkedHashMap<>();
  public List<String> disabled = new ArrayList<>();

  public Settings() {
    prices.put("breaker", 50000000L);
    prices.put("minecraft:bedrock", 10000L);
    prices.put("minecraft:totem_of_undying", 1200L);
    prices.put("minecraft:diamond", 500L);
    prices.put("minecraft:netherite_ingot", 2500L);
    prices.put("minecraft:end_crystal", 350L);
    prices.put("minecraft:golden_apple", 250L);
    prices.put("minecraft:enchanted_golden_apple", 1800L);
    prices.put("minecraft:diamond_block", 4500L);
    prices.put("minecraft:diamond_ore", 700L);
    prices.put("minecraft:deepslate_diamond_ore", 700L);
    prices.put("minecraft:netherite_block", 22500L);
    prices.put("minecraft:ancient_debris", 600L);
    prices.put("minecraft:experience_bottle", 150L);
    sales.put("minecraft:diamond", 100L);
    sales.put("minecraft:netherite_ingot", 450L);
    enchantments.put("supreme", Map.of("minecraft:sharpness", 9, "minecraft:looting", 5));
    String[] names =
        "zombie skeleton spider creeper enderman blaze wither_skeleton piglin ghast slime endermite guardian ender_dragon wither elder_guardian ravager"
            .split(" ");
    int[] values = {35, 40, 30, 60, 100, 120, 180, 65, 200, 15, 25, 130, 50000, 25000, 2000, 500};
    for (int i = 0; i < names.length; i++) mobs.put("minecraft:" + names[i], values[i]);
    kit(
        "crystal",
        "obsidian:16 end_crystal:16 totem_of_undying:2 golden_apple:8 ender_pearl:8 heal:2");
    kit("anchor", "respawn_anchor:8 glowstone:16 totem_of_undying:2 obsidian:8 strength:1 heal:1");
    kit(
        "full",
        "armor_pvp:1 combat:1 fast:1 cooked_beef:32 totem_of_undying:2 end_crystal:8 obsidian:8"
            + " ender_pearl:8");
    kit(
        "survival",
        "water_bucket:1 golden_apple:4 cooked_beef:16 totem_of_undying:1 fire:1 shield:1");
  }

  private void kit(String name, String contents) {
    Map<String, Integer> items = new LinkedHashMap<>();
    for (String entry : contents.split(" ")) {
      String[] pair = entry.split(":");
      items.put(pair[0], Integer.parseInt(pair[1]));
    }
    kits.put(name, items);
  }

  public static Settings read() throws IOException {
    Path path = FabricLoader.getInstance().getConfigDir().resolve("quickbuy.json");
    if (!Files.exists(path))
      try (Writer out = Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW)) {
        JSON.toJson(new Settings(), out);
      }
    Settings s;
    try (Reader in = Files.newBufferedReader(path)) {
      s = JSON.fromJson(in, Settings.class);
    }
    for (long n :
        new long[] {
          s.initial,
          s.confirmAt,
          s.bedrockSell,
          s.theftCap,
          s.penalty,
          s.heistReward,
          s.preparation,
          s.xpPoint,
          s.tenLevels,
          s.challengeReward,
          s.preparationSeconds,
          s.cooldownSeconds
        }) range(n, 0, LIMIT);
    range(s.defaultPrice, 1, LIMIT);
    range(s.maxBatch, 1, 2304);
    range(s.maxEnchant, 1, 100);
    range(s.robberyChance, 0, 100);
    range(s.theftPercent, 1, 100);
    range(s.eventMultiplier, 1, 100);
    range(s.eventStartHour, 0, 23);
    range(s.eventEndHour, 0, 23);
    range(s.mobLimitPerMinute, 1, 10000);
    range(s.challengeKills, 1, 1000000);
    range(s.bedrockSeconds, 1, 3600);
    range(s.durability, 0, Integer.MAX_VALUE);
    range(s.cooldownSeconds, 1, Integer.MAX_VALUE);
    range(s.preparationSeconds, 1, Integer.MAX_VALUE);
    range(s.heistTeamSize, 1, 100);
    range(s.victimProtectionSeconds, 0, Integer.MAX_VALUE);
    range(s.efficiency.length, 3, 3);
    for (int n : s.efficiency) range(n, 1, 100);
    for (long price : s.prices.values()) range(price, 1, LIMIT);
    for (long price : s.sales.values()) range(price, 0, LIMIT);
    for (var preset : s.enchantments.values())
      for (int level : preset.values()) range(level, 0, 100);
    for (int reward : s.mobs.values()) range(reward, 0, Integer.MAX_VALUE);
    for (List<Integer> groups : s.categories.values()) for (int group : groups) range(group, 1, 25);
    return s;
  }

  private static void range(long n, long min, long max) {
    if (n < min || n > max)
      throw new IllegalArgumentException(
          "Valor fora do intervalo: " + n + " (" + min + ".." + max + ")");
  }
}
