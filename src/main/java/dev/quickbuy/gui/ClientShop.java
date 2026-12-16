package dev.quickbuy.gui;

import static dev.quickbuy.networking.Network.*;

import dev.quickbuy.mining.Bedrock;
import dev.quickbuy.quickbuy.QuickBuy;
import dev.quickbuy.shop.Offer;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.hit.BlockHitResult;
import org.lwjgl.glfw.GLFW;

public final class ClientShop implements ClientModInitializer {
  private final List<Offer> offers = new ArrayList<>();
  private long loadingToken = -1;
  private boolean mining;

  private static List<String> strings(PacketByteBuf b) {
    int size = b.readVarInt();
    List<String> values = new ArrayList<>();
    for (int i = 0; i < size; i++) values.add(b.readString());
    return values;
  }

  @Override
  public void onInitializeClient() {
    KeyBinding key =
        KeyBindingHelper.registerKeyBinding(
            new KeyBinding("key.quickbuy.open", GLFW.GLFW_KEY_B, "category.quickbuy"));
    ClientPlayConnectionEvents.DISCONNECT.register(
        (handler, client) -> {
          offers.clear();
          loadingToken = -1;
          mining = false;
          QuickBuy.clientInstant = false;
        });
    ClientPlayNetworking.registerGlobalReceiver(
        SPEED,
        (c, h, b, s) -> {
          boolean instant = b.readBoolean();
          c.execute(
              () -> {
                if (c.getNetworkHandler() != h) return;
                QuickBuy.clientInstant = instant;
                offers.clear();
                if (c.currentScreen instanceof ShopScreen) c.setScreen(null);
              });
        });
    ClientPlayNetworking.registerGlobalReceiver(
        PAGE,
        (c, h, b, s) -> {
          long token = b.readLong();
          int group = b.readInt();
          long confirm = b.readLong();
          int max = b.readInt(), levels = b.readInt(), points = b.readInt(), count = b.readInt();
          List<Offer> page = new ArrayList<>();
          for (int i = 0; i < count; i++) {
            String id = b.readString(), label = b.readString();
            long price = b.readLong(), sale = b.readLong();
            int groups = b.readInt();
            boolean upgrade = b.readBoolean();
            ItemStack[] stacks = new ItemStack[b.readVarInt()];
            for (int j = 0; j < stacks.length; j++) stacks[j] = b.readItemStack();
            Offer o = new Offer(id, label, price, sale, groups, stacks);
            if (upgrade) o.level = 1;
            page.add(o);
          }
          boolean end = b.readBoolean();
          c.execute(
              () -> {
                if (c.getNetworkHandler() != h) return;
                if (loadingToken != token && !page.isEmpty()) offers.clear();
                loadingToken = token;
                offers.addAll(page);
                if (end) {
                  ShopScreen screen = new ShopScreen(token, group, confirm, max, levels, points);
                  screen.append(offers);
                  c.setScreen(screen);
                }
              });
        });
    ClientPlayNetworking.registerGlobalReceiver(
        STATE,
        (c, h, b, s) -> {
          long token = b.readLong(), money = b.readLong();
          String msg = b.readString();
          var stars = strings(b);
          var history = strings(b);
          var top = strings(b);
          long revision = b.readLong(), kitPrice = b.readLong();
          Map<String, Integer> kit = new LinkedHashMap<>();
          for (int i = b.readVarInt(); i > 0; i--) kit.put(b.readString(160), b.readVarInt());
          c.execute(
              () -> {
                if (c.currentScreen instanceof ShopScreen shop && shop.token == token)
                  shop.update(money, msg, stars, history, top, kit, revision, kitPrice);
              });
        });
    ClientTickEvents.END_CLIENT_TICK.register(
        c -> {
          if (c.player == null || c.world == null) return;
          while (key.wasPressed())
            if (c.currentScreen == null && ClientPlayNetworking.canSend(ACTION))
              c.player.sendChatMessage("/quickbuy");
          boolean held =
              c.currentScreen == null
                  && c.options.attackKey.isPressed()
                  && Bedrock.isBreaker(c.player.getMainHandStack())
                  && c.crosshairTarget instanceof BlockHitResult hit
                  && c.world.getBlockState(hit.getBlockPos()).isOf(Blocks.BEDROCK);
          if ((held || mining) && ClientPlayNetworking.canSend(MINE)) {
            PacketByteBuf b = PacketByteBufs.create();
            b.writeBoolean(held);
            ClientPlayNetworking.send(MINE, b);
          }
          mining = held;
        });
  }
}
