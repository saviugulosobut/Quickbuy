package dev.quickbuy.shop;

import static net.minecraft.item.ItemGroup.*;

import java.util.*;
import net.minecraft.item.*;

public final class Groups {
  public static final String[] NAMES = {
    "Tudo",
    "Blocos",
    "Construção",
    "Minérios e recursos",
    "Ferramentas",
    "Espadas",
    "Machados",
    "Armaduras",
    "Capacetes",
    "Peitorais",
    "Calças",
    "Botas",
    "Encantamentos",
    "Poções",
    "Comida",
    "Redstone",
    "Transporte",
    "Utilidades",
    "Drops de mobs",
    "Nether",
    "End",
    "Decoração",
    "Crystal PvP",
    "Totens e sobrevivência",
    "Itens especiais",
    "Bedrock e mineração",
    "Favoritos",
    "Mais comprados",
    "Histórico",
    "Kits",
    "Meu kit"
  };

  public static int mask(int... ids) {
    int m = 0;
    for (int id : ids) m |= 1 << id;
    return m;
  }

  public static int classify(Item item, String name) {
    ItemGroup group = item.getGroup();
    int m = 0;
    if (item instanceof BlockItem) m |= mask(1);
    if (group == BUILDING_BLOCKS) m |= mask(2);
    if (group == MATERIALS
        || name.matches(".*(ore|ingot|diamond|emerald|coal|quartz|lapis_lazuli|ancient_debris)$"))
      m |= mask(3);
    if (group == TOOLS || item instanceof ToolItem) m |= mask(4);
    if (item instanceof SwordItem) m |= mask(5, 22);
    if (item instanceof AxeItem) m |= mask(6);
    if (item instanceof PickaxeItem) m |= mask(22);
    if (item instanceof ArmorItem) {
      m |= mask(7);
      switch (((ArmorItem) item).getSlotType()) {
        case HEAD:
          m |= mask(8);
          break;
        case CHEST:
          m |= mask(9);
          break;
        case LEGS:
          m |= mask(10);
          break;
        case FEET:
          m |= mask(11);
          break;
        default:
          break;
      }
    }
    if (name.contains("enchant") || name.equals("anvil")) m |= mask(12);
    if (group == BREWING) m |= mask(13);
    if (item.isFood()) m |= mask(14);
    if (group == REDSTONE) m |= mask(15);
    if (group == TRANSPORTATION) m |= mask(16);
    if (name.matches(
        "rotten_flesh|bone|spider_eye|gunpowder|string|ender_pearl|slime_ball|blaze_rod|ghast_tear|leather|feather|phantom_membrane|shulker_shell|magma_cream|ink_sac|prismarine_.*|rabbit_.*|.*_head|.*_skull"))
      m |= mask(18);
    if (name.matches(
        ".*(nether|crimson|warped|basalt|soul_|blackstone|quartz|glowstone|blaze|magma|ghast|respawn_anchor|gilded|ancient_debris|piglin|hoglin|strider|shroomlight).*"))
      m |= mask(19);
    if (name.matches("(end_|ender|chorus|purpur|dragon|shulker|elytra).*")) m |= mask(20);
    if (group == DECORATIONS) m |= mask(21);
    if (name.matches(
        "end_crystal|obsidian|respawn_anchor|glowstone|totem_of_undying|ender_pearl|.*golden_apple|water_bucket|lava_bucket|shield|experience_bottle"))
      m |= mask(22, 23);
    if (name.equals("bedrock")) m |= mask(24, 25);
    return m == 0 ? mask(17) : m;
  }
}
