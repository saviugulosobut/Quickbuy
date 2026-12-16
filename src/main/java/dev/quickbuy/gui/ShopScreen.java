package dev.quickbuy.gui;

import static dev.quickbuy.utilities.Format.cash;

import dev.quickbuy.networking.Network;
import dev.quickbuy.shop.*;
import dev.quickbuy.utilities.Format;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.*;

public final class ShopScreen extends Screen {
  private static final int WHITE = 0xfff2f5ff,
      DIM = 0xffa2aecb,
      MINT = 0xff59ebc2,
      PINK = 0xffff879f;
  private static final int[] ORDER = {
    0, 26, 27, 28, 29, 30, 22, 23, 24, 25, 4, 12, 1, 2, 3, 5, 6, 7, 8, 9, 10, 11, 13, 14, 15, 16,
    17, 18, 19, 20, 21
  };
  final long token;
  private final long confirmAt;
  private final int max, levels, points;
  private final Map<String, Offer> catalog = new LinkedHashMap<>();
  private final Map<String, String> names = new HashMap<>(), keys = new HashMap<>();
  private final List<Offer> filtered = new ArrayList<>();
  private List<String> stars = List.of(), history = List.of(), top = List.of();
  private Map<String, Integer> kit = Map.of();
  private long kitRevision, kitPrice;
  private TextFieldWidget search;
  private int group, offset, nav, quantity = 1, sequence;
  private int x, y, w, h, left, right, rows, categories, base;
  private long money, confirmUntil, feedbackUntil;
  private String feedback = "";
  private Offer selected;
  private int mx, my;
  private List<Text> tip;
  private final List<Control> controls = new ArrayList<>();

  private record Control(int x, int y, int width, int height, Runnable click) {
    boolean contains(double a, double b) {
      return a >= x && a < x + width && b >= y && b < y + height;
    }
  }

  ShopScreen(long token, int group, long confirm, int max, int levels, int points) {
    super(new LiteralText("Donut Quick Buy"));
    this.token = token;
    this.group = group;
    confirmAt = confirm;
    this.max = max;
    this.levels = levels;
    this.points = points;
  }

  void append(List<Offer> page) {
    for (Offer o : page) {
      catalog.put(o.id, o);
      String name = o.label.isEmpty() ? o.stacks[0].getName().getString() : o.label;
      if (o.level > 0)
        name =
            "Aplicar · "
                + net.minecraft.enchantment.EnchantmentHelper.get(o.stacks[0]).entrySet().stream()
                    .map(e -> e.getKey().getName(e.getValue()).getString())
                    .findFirst()
                    .orElse(name);
      names.put(o.id, name);
      keys.put(o.id, Format.search(name + " " + o.id));
    }
  }

  @Override
  protected void init() {
    w = Math.min(524, width - 12);
    h = Math.min(342, height - 12);
    x = (width - w) / 2;
    y = (height - h) / 2;
    right = x + w - 8;
    left = x + Math.min(142, w / 3) + 5;
    base = y + h - 47;
    rows = (base - y - 51) / 23;
    categories = (base - y - 51) / 15;
    String previous = search == null ? "" : search.getText();
    search =
        addDrawableChild(
            new TextFieldWidget(
                textRenderer, left + 5, y + 32, right - left - 11, 13, new LiteralText("Buscar")));
    search.setDrawsBackground(false);
    search.setMaxLength(60);
    search.setText(previous);
    search.setChangedListener(
        query -> {
          offset = 0;
          refresh();
        });
    refresh();
  }

  private void refresh() {
    confirmUntil = 0;
    filtered.clear();
    String term = Format.search(search.getText());
    Collection<Offer> source =
        group == 27
            ? top.stream().map(catalog::get).filter(Objects::nonNull).toList()
            : catalog.values();
    for (Offer o : source) {
      if (group == 28 || !keys.get(o.id).contains(term)) continue;
      if (group == 0
          || group == 27
          || (group == 30 && kit.containsKey(o.id))
          || (group == 26 ? stars.contains(o.id) : (o.groups & Groups.mask(group)) != 0))
        filtered.add(o);
    }
    if (!filtered.contains(selected)) select(filtered.isEmpty() ? null : filtered.get(0));
    scroll(0);
  }

  private void select(Offer o) {
    selected = o;
    quantity = group == 30 && o != null ? kit.getOrDefault(o.id, 1) : 1;
    confirmUntil = 0;
  }

  private void scroll(int delta) {
    int size = group == 28 ? history.size() : filtered.size();
    offset = Math.max(0, Math.min(size - rows, offset + delta));
    int index = filtered.indexOf(selected);
    if (!filtered.isEmpty() && (index < offset || index >= offset + rows))
      select(filtered.get(offset));
  }

  void update(
      long money,
      String msg,
      List<String> stars,
      List<String> history,
      List<String> top,
      Map<String, Integer> kit,
      long revision,
      long kitPrice) {
    this.kit = kit;
    this.kitRevision = revision;
    this.kitPrice = kitPrice;
    this.money = money;
    this.stars = stars;
    this.history = history;
    this.top = top;
    if (!msg.isEmpty()) {
      feedback = msg;
      feedbackUntil = System.currentTimeMillis() + 2500;
      if (client.player != null)
        client.player.playSound(
            msg.startsWith("!")
                ? SoundEvents.BLOCK_NOTE_BLOCK_BASS
                : SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP,
            .55f,
            1.25f);
    }
    refresh();
  }

  private void send(int op, String id, int n) {
    if (!ClientPlayNetworking.canSend(Network.ACTION)) return;
    var b = PacketByteBufs.create();
    b.writeLong(token);
    b.writeInt(sequence++);
    b.writeByte(op);
    b.writeInt(n);
    b.writeString(id);
    ClientPlayNetworking.send(Network.ACTION, b);
    confirmUntil = 0;
  }

  @Override
  public void removed() {
    if (client.getNetworkHandler() != null) send(0, "", 0);
  }

  @Override
  public boolean shouldPause() {
    return false;
  }

  @Override
  public void tick() {
    search.tick();
  }

  @Override
  public boolean mouseScrolled(double a, double b, double amount) {
    int delta = amount > 0 ? -1 : 1;
    if (a < left) nav = Math.max(0, Math.min(ORDER.length - categories, nav + delta * 2));
    else scroll(delta * 2);
    return true;
  }

  @Override
  public boolean mouseClicked(double a, double b, int button) {
    if (button == 0)
      for (Control control : controls)
        if (control.contains(a, b)) {
          search.setTextFieldFocused(false);
          control.click.run();
          return true;
        }
    return super.mouseClicked(a, b, button);
  }

  private boolean region(int a, int b, int width, int height, Runnable action) {
    Control control = new Control(a, b, width, height, action);
    controls.add(control);
    return control.contains(mx, my);
  }

  private void label(MatrixStack m, String text, int a, int b, int space, int color) {
    int size = textRenderer.getWidth(text);
    if (size <= space) {
      textRenderer.draw(m, text, a, b, color);
      return;
    }
    if (mx >= a && mx < a + space && my >= b - 3 && my < b + 11)
      tip = List.of(new LiteralText(text));
    float scale = (float) space / size;
    m.push();
    m.translate(a, b + 4 * (1 - scale), 0);
    m.scale(scale, scale, 1);
    textRenderer.draw(m, text, 0, 0, color);
    m.pop();
  }

  private void button(
      MatrixStack m, int a, int b, int width, String text, int color, Runnable action) {
    boolean hover = region(a, b, width, 17, action);
    fill(m, a, b, a + width, b + 17, hover ? 0xff424f72 : 0xff26324f);
    int pad = Math.max(3, (width - textRenderer.getWidth(text)) / 2);
    label(m, text, a + pad, b + 5, width - 6, color);
  }

  private void buy() {
    if (selected == null) return;
    long now = System.currentTimeMillis();
    if (confirmAt > 0 && selected.price * quantity >= confirmAt && now >= confirmUntil) {
      confirmUntil = now + 3000;
      return;
    }
    send(1, selected.id, quantity);
  }

  private void amount(int n) {
    quantity = selected != null && selected.level > 0 ? 1 : Math.max(1, Math.min(max, n));
    confirmUntil = 0;
  }

  @Override
  public void render(MatrixStack m, int mouseX, int mouseY, float delta) {
    mx = mouseX;
    my = mouseY;
    controls.clear();
    tip = null;
    renderBackground(m);
    fill(m, x - 2, y - 2, x + w + 2, y + h + 2, 0xaa060812);
    fill(m, x, y, x + w, y + h, 0xfc10172b);
    fill(m, x, y, x + w, y + 2, MINT);
    fill(m, x, y + 2, x + w, y + 23, 0xff1b2441);
    drawDonut(m, x + 8, y + 6);
    label(m, "§d§lDONUT §fQUICK BUY", x + 25, y + 9, w / 2 - 28, WHITE);
    String balance = cash(money);
    label(
        m,
        balance,
        Math.max(x + w / 2, right - 23 - textRenderer.getWidth(balance)),
        y + 9,
        w / 2 - 32,
        MINT);
    button(m, right - 16, y + 4, 16, "×", PINK, this::close);
    label(m, "CATEGORIAS", x + 10, y + 33, left - x - 55, DIM);
    button(m, left - 43, y + 28, 17, "▲", WHITE, () -> nav = Math.max(0, nav - categories));
    button(
        m,
        left - 24,
        y + 28,
        17,
        "▼",
        WHITE,
        () -> nav = Math.min(ORDER.length - categories, nav + categories));
    fill(m, left, y + 27, right, y + 45, 0xff202c49);
    search.visible = group != 30 && group != 28;
    if (group == 30)
      label(m, "Salvar altera a quantidade · × remove", left + 5, y + 32, right - left - 10, DIM);
    else if (group == 28) label(m, "Transações recentes", left + 5, y + 32, right - left - 10, DIM);
    else if (search.getText().isEmpty() && !search.isFocused())
      label(m, "Buscar por nome ou ID...", left + 5, y + 32, right - left - 10, DIM);
    super.render(m, mx, my, delta);
    for (int i = 0; i < categories && nav + i < ORDER.length; i++) {
      int id = ORDER[nav + i], cy = y + 49 + 15 * i;
      boolean hover =
          region(
              x + 6,
              cy,
              left - x - 12,
              15,
              () -> {
                group = id;
                select(null);
                offset = 0;
                search.setText("");
                refresh();
              });
      if (group == id || hover)
        fill(m, x + 6, cy, left - 6, cy + 14, group == id ? 0xff234454 : 0xff232e48);
      if (group == id) fill(m, x + 6, cy, x + 8, cy + 14, MINT);
      label(m, Groups.NAMES[id], x + 12, cy + 3, left - x - 22, group == id ? MINT : WHITE);
    }
    int size = group == 28 ? history.size() : filtered.size();
    for (int i = 0; i < rows && i + offset < size; i++) {
      int cy = y + 49 + 23 * i;
      if (group == 28) {
        label(m, history.get(i + offset), left + 4, cy + 7, right - left - 8, WHITE);
        continue;
      }
      row(m, filtered.get(i + offset), cy);
    }
    if (size == 0)
      label(
          m,
          group == 30 ? "Use + Kit em uma oferta" : "Nenhum resultado",
          left + 6,
          y + 58,
          right - left - 12,
          DIM);
    if (size > rows) {
      int track = rows * 23,
          thumb = Math.max(6, track * rows / size),
          cy = y + 49 + offset * (track - thumb) / (size - rows);
      fill(m, right + 2, cy, right + 4, cy + thumb, MINT);
    }
    footer(m);
    if (tip != null) renderTooltip(m, tip, mx, my);
  }

  private static void drawDonut(MatrixStack m, int x, int y) {
    fill(m, x + 2, y + 2, x + 10, y + 12, 0xffb86646);
    fill(m, x, y + 4, x + 12, y + 10, 0xffb86646);
    fill(m, x + 2, y, x + 10, y + 10, 0xfff184bb);
    fill(m, x, y + 2, x + 12, y + 8, 0xfff184bb);
    fill(m, x + 4, y + 3, x + 8, y + 7, 0xff1b2441);
    fill(m, x + 2, y + 1, x + 4, y + 2, WHITE);
    fill(m, x + 8, y + 7, x + 10, y + 8, MINT);
    fill(m, x + 9, y + 2, x + 10, y + 4, 0xffffd674);
  }

  private void row(MatrixStack m, Offer o, int cy) {
    boolean hover = region(left, cy, right - left - 20, 22, () -> select(o));
    fill(m, left, cy, right, cy + 21, o == selected ? 0xff26485a : hover ? 0xff303d5c : 0xff1b253e);
    if (o == selected) fill(m, left, cy, left + 2, cy + 21, MINT);
    client.getItemRenderer().renderInGui(o.stacks[0], left + 5, cy + 2);
    int priceWidth = Math.min((right - left) / 3, 96);
    label(
        m,
        (group == 30 ? kit.get(o.id) + "× " : "") + names.get(o.id),
        left + 25,
        cy + 7,
        right - left - priceWidth - 50,
        WHITE);
    label(
        m,
        cash(o.price * (group == 30 ? kit.get(o.id) : 1)),
        right - priceWidth - 21,
        cy + 7,
        priceWidth,
        MINT);
    boolean editing = group == 30;
    boolean star =
        region(right - 20, cy, 20, 21, () -> send(editing ? 5 : 3, o.id, editing ? 0 : 1));
    label(
        m,
        editing ? "×" : stars.contains(o.id) ? "★" : "☆",
        right - 15,
        cy + 6,
        13,
        star ? WHITE : editing ? PINK : 0xffffcc65);
    if (star) tip = List.of(new LiteralText(editing ? "Remover do meu kit" : "Favoritar"));
    if (hover && mx < left + 24) {
      tip = new ArrayList<>();
      if (o.stacks.length > 1)
        for (ItemStack stack : o.stacks)
          tip.add(new LiteralText(stack.getCount() + "× " + stack.getName().getString()));
      else tip.addAll(getTooltipFromItem(o.stacks[0]));
      if (o.level > 0) tip.add(new LiteralText("§bAplica no item da mão principal"));
      tip.add(new LiteralText("§a" + cash(o.price) + " §7· " + o.id));
    }
  }

  private void footer(MatrixStack m) {
    long now = System.currentTimeMillis();
    fill(m, x + 7, base - 3, right, base - 2, 0xff35415d);
    int a = x + 8;
    button(m, a, base, 20, "−", WHITE, () -> amount(quantity - (hasShiftDown() ? 10 : 1)));
    label(m, quantity + "×", a + 24, base + 5, 29, WHITE);
    button(m, a + 55, base, 20, "+", WHITE, () -> amount(quantity + (hasShiftDown() ? 10 : 1)));
    button(m, a + 78, base, 27, "64", WHITE, () -> amount(64));
    if (group == 30) {
      long revision = kitRevision;
      int start = a + 109;
      if (kitPrice > 0) {
        String verb = now < confirmUntil ? "Confirmar" : "Comprar kit";
        button(
            m,
            start,
            base,
            right - start,
            verb + " " + cash(kitPrice),
            kitPrice > money ? PINK : MINT,
            () -> {
              if (group != 30 || revision != kitRevision) return;
              long current = System.currentTimeMillis();
              if (confirmAt > 0 && kitPrice >= confirmAt && current >= confirmUntil) {
                confirmUntil = current + 3000;
                return;
              }
              send(1, "personal/" + revision, 1);
            });
      } else if (!kit.isEmpty())
        button(
            m, start, base, right - start, "Limpar kit indisponível", PINK, () -> send(5, "", 0));
    } else if (selected != null) {
      Offer displayed = selected;
      int shownCount = quantity;
      int start = a + 109, split = selected.sale > 0 ? (right - start) / 2 : right - start;
      String verb = now < confirmUntil ? "Confirmar" : selected.level > 0 ? "Aplicar" : "Comprar";
      button(
          m,
          start,
          base,
          split,
          verb + " " + cash(selected.price * quantity),
          selected.price * quantity > money ? PINK : MINT,
          () -> {
            if (displayed == selected && shownCount == quantity) buy();
          });
      if (selected.sale > 0)
        button(
            m,
            start + split + 3,
            base,
            right - start - split - 3,
            "Vender " + cash(selected.sale * quantity),
            WHITE,
            () -> {
              if (displayed == selected && shownCount == quantity)
                send(2, displayed.id, shownCount);
            });
    }
    button(m, a, base + 21, 72, "10 nv · " + cash(levels), MINT, () -> send(4, "", 0));
    button(
        m,
        a + 75,
        base + 21,
        76,
        quantity + " XP · " + cash((long) points * quantity),
        MINT,
        () -> send(4, "", quantity));
    String msg =
        now < feedbackUntil
            ? feedback
            : Groups.NAMES[group] + " · " + (group == 28 ? history.size() : filtered.size());
    boolean editable = selected != null && selected.level == 0;
    int reserve = editable ? 48 : 0;
    label(m, msg, a + 158, base + 26, right - a - 158 - reserve, msg.startsWith("!") ? PINK : DIM);
    if (editable) {
      Offer current = selected;
      boolean preset = current.id.startsWith("kit/");
      String caption = preset ? "Copiar" : kit.containsKey(current.id) ? "Salvar" : "+ Kit";
      button(
          m,
          right - 45,
          base + 21,
          45,
          caption,
          0xffffcc65,
          () -> {
            if (current == selected) send(5, current.id, preset ? 1 : quantity);
          });
      if (mx >= right - 45 && mx < right && my >= base + 21 && my < base + 38)
        tip =
            List.of(
                new LiteralText(
                    preset
                        ? "Substituir Meu kit por este modelo"
                        : "Salvar quantidade em Meu kit"));
    }
  }
}
