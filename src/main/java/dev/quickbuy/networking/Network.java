package dev.quickbuy.networking;

import static dev.quickbuy.quickbuy.QuickBuy.*;

import dev.quickbuy.economy.*;
import dev.quickbuy.mining.Bedrock;
import dev.quickbuy.shop.*;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class Network {
  public static final Identifier PAGE = new Identifier("quickbuy:page"),
      STATE = new Identifier("quickbuy:state"),
      ACTION = new Identifier("quickbuy:action"),
      MINE = new Identifier("quickbuy:mine"),
      SPEED = new Identifier("quickbuy:speed");
  private static final Map<UUID, Session> sessions = new HashMap<>();
  private static final Map<UUID, Integer> opened = new HashMap<>();
  private static final Set<UUID> sentCatalog = new HashSet<>();
  private static long nextId;

  private static final class Session {
    final long id = ++nextId;
    int sequence, tick = -1, actions;
  }

  public static void reset() {
    sessions.clear();
    opened.clear();
    sentCatalog.clear();
  }

  public static void register() {
    ServerPlayConnectionEvents.JOIN.register(
        (handler, sender, server) -> {
          Ledger.of(
              handler.player); // Lock in the starting amount on first join, before any reload.
          speed(handler.player);
        });
    ServerPlayConnectionEvents.DISCONNECT.register(
        (handler, server) -> {
          Bedrock.cancel(handler.player);
          sessions.remove(handler.player.getUuid());
          opened.remove(handler.player.getUuid());
          sentCatalog.remove(handler.player.getUuid());
        });
    ServerPlayNetworking.registerGlobalReceiver(
        MINE,
        (server, p, h, buf, sender) -> {
          if (buf.readableBytes() != 1) return;
          boolean held = buf.readBoolean();
          server.execute(
              () -> {
                if (!p.isDisconnected() && h.player == p) Bedrock.signal(p, held);
              });
        });
    ServerPlayNetworking.registerGlobalReceiver(
        ACTION,
        (server, p, h, buf, sender) -> {
          if (buf.readableBytes() < 17 || buf.readableBytes() > 660) return;
          long token = buf.readLong();
          int seq = buf.readInt(), op = buf.readUnsignedByte(), n = buf.readInt();
          String id;
          try {
            id = buf.readString(160);
          } catch (RuntimeException invalid) {
            return;
          }
          server.execute(
              () -> {
                Session session = sessions.get(p.getUuid());
                if (p.isDisconnected()
                    || p != h.player
                    || session == null
                    || token != session.id
                    || seq != session.sequence) return;
                session.sequence++;
                if (op == 0) {
                  sessions.remove(p.getUuid());
                  return;
                }
                if (session.tick != server.getTicks()) {
                  session.tick = server.getTicks();
                  session.actions = 0;
                }
                if (++session.actions > 4) {
                  if (session.actions == 5) update(p, "!Aguarde um instante");
                  return;
                }
                if (!p.isAlive() || p.isSpectator()) {
                  update(p, "!Ação indisponível");
                  return;
                }
                String result =
                    switch (op) {
                      case 1 -> Trade.buy(p, id, n, false);
                      case 2 -> Trade.sell(p, id, n);
                      case 3 -> favorite(p, id);
                      case 4 -> Economy.exchange(p, n);
                      case 5 -> PersonalKit.edit(p, id, n);
                      default -> "!Ação inválida";
                    };
                update(p, result);
              });
        });
  }

  public static void speed(ServerPlayerEntity p) {
    if (!ServerPlayNetworking.canSend(p, SPEED)) return;
    PacketByteBuf b = PacketByteBufs.create();
    b.writeBoolean(config.instant && config.mining);
    ServerPlayNetworking.send(p, SPEED, b);
  }

  private static String favorite(ServerPlayerEntity p, String id) {
    if (!catalog.offers.containsKey(id)) return "!Item inválido";
    Set<String> stars = Ledger.of(p).stars;
    if (stars.remove(id)) return "Removido dos favoritos";
    if (stars.size() >= 100) return "!Limite de 100 favoritos";
    stars.add(id);
    return "Favorito salvo";
  }

  public static int open(ServerPlayerEntity p, int group) {
    if (!config.shop || !ServerPlayNetworking.canSend(p, PAGE)) {
      notifyPlayer(p, "!Loja indisponível. Verifique o mod no cliente.");
      return 0;
    }
    int tick = p.getServer().getTicks();
    if (tick - opened.getOrDefault(p.getUuid(), -20) < 10) return 0;
    opened.put(p.getUuid(), tick);
    Session session = new Session();
    sessions.put(p.getUuid(), session);
    Iterator<Offer> all = catalog.offers.values().iterator();
    // The connection is ordered. Subsequent opens only need the session header and wallet.
    int left = sentCatalog.add(p.getUuid()) ? catalog.offers.size() : 0;
    do {
      PacketByteBuf b = PacketByteBufs.create();
      b.writeLong(session.id);
      b.writeInt(group);
      b.writeLong(config.confirmAt);
      b.writeInt(config.maxBatch);
      b.writeInt(config.tenLevels);
      b.writeInt(config.xpPoint);
      int size = Math.min(48, left);
      b.writeInt(size);
      for (int i = 0; i < size; i++) {
        Offer o = all.next();
        b.writeString(o.id);
        b.writeString(o.label);
        b.writeLong(o.price);
        b.writeLong(o.sale);
        b.writeInt(o.groups);
        b.writeBoolean(o.upgrade != null);
        b.writeVarInt(o.stacks.length);
        for (var stack : o.stacks) b.writeItemStack(stack);
      }
      left -= size;
      b.writeBoolean(left == 0);
      ServerPlayNetworking.send(p, PAGE, b);
    } while (left > 0);
    update(p, "");
    return 1;
  }

  public static void update(ServerPlayerEntity p, String message) {
    Session session = sessions.get(p.getUuid());
    if (session == null) return;
    Ledger.Account a = Ledger.of(p);
    PacketByteBuf b = PacketByteBufs.create();
    b.writeLong(session.id);
    b.writeLong(a.balance);
    b.writeString(message);
    b.writeVarInt(a.stars.size());
    a.stars.forEach(b::writeString);
    b.writeVarInt(a.history.size());
    a.history.forEach(b::writeString);
    var top =
        a.purchases.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(40)
            .toList();
    b.writeVarInt(top.size());
    for (var entry : top) b.writeString(entry.getKey());
    Offer kit = PersonalKit.quote(a.kit);
    b.writeLong(a.kitRevision);
    b.writeLong(kit == null ? 0 : kit.price);
    b.writeVarInt(a.kit.size());
    a.kit.forEach(
        (key, n) -> {
          b.writeString(key);
          b.writeVarInt(n);
        });
    ServerPlayNetworking.send(p, STATE, b);
  }
}
