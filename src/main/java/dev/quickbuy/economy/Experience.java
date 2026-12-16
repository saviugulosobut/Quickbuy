package dev.quickbuy.economy;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Integer sums of vanilla's three XP cost curves. Avoid totalExperience, stale after enchanting.
 */
public final class Experience {
  private static long threshold(long level) {
    if (level <= 16) return level * level + 6 * level;
    if (level <= 31) return (5 * level * level - 81 * level + 720) / 2;
    return (9 * level * level - 325 * level + 4440) / 2;
  }

  public static boolean spend(ServerPlayerEntity player, int points) {
    int level = player.experienceLevel;
    // Beyond vanilla's integer XP budget, reject rather than round a large float bar.
    if (points < 0 || level < 0 || level > 21863) return false;
    int bar = Math.round(player.experienceProgress * player.getNextLevelExperience());
    long current = threshold(level) + bar;
    if (points == 0) {
      if (level < 10) return false;
      player.addExperienceLevels(-10);
    } else {
      if (points > current) return false;
      long remaining = current - points;
      int low = 0, high = level;
      while (low < high) {
        int mid = (low + high + 1) / 2;
        if (threshold(mid) <= remaining) low = mid;
        else high = mid - 1;
      }
      player.setExperienceLevel(low);
      player.setExperiencePoints((int) (remaining - threshold(low)));
    }
    long actual =
        threshold(player.experienceLevel)
            + Math.round(player.experienceProgress * player.getNextLevelExperience());
    player.totalExperience = (int) Math.min(Integer.MAX_VALUE, actual);
    return true;
  }
}
