package org.Cry_Legende.sHCompagnons.config;

import org.Cry_Legende.sHCompagnons.SHCompagnons;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * menu.yml : cartes des compagnons du menu « Mes compagnons » des menus de cosmétiques, dans l'ordre d'affichage. Les
 * placeholders %shcompagnons_owned_...% donnent à un menu la n-ième carte que possède le joueur, pour les ranger à la
 * suite sans cases vides. Lu depuis n'importe quel thread : la liste est remplacée d'un bloc au rechargement.
 */
public final class MenuCards {

    /** Un menu lit plusieurs placeholders par case : les cartes possédées d'un joueur sont gardées ce court instant. */
    private static final long OWNED_CACHE_NANOS = TimeUnit.MILLISECONDS.toNanos(500);

    /**
     * Une carte : compagnon équipé au clic gauche (key) et au clic droit (rightKey, le même s'il n'y a pas de seconde
     * version), nom et icône de la carte, permission qui donne le compagnon.
     */
    public record Card(String key, String rightKey, String name, String icon, String permission) {

        public boolean hasVariant() {
            return !rightKey.equalsIgnoreCase(key);
        }
    }

    private record Owned(long until, List<Card> cards) {
    }

    private final SHCompagnons plugin;
    private volatile List<Card> cards = List.of();
    private final Map<UUID, Owned> owned = new ConcurrentHashMap<>();

    public MenuCards(@NotNull SHCompagnons plugin) {
        this.plugin = plugin;
    }

    /** Relit menu.yml (créé depuis le jar s'il manque). Un fichier illisible garde les cartes déjà chargées. */
    public void load() {
        File file = new File(plugin.getDataFolder(), "menu.yml");
        if (!file.exists()) {
            plugin.saveResource("menu.yml", false);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            String reason = String.valueOf(e.getMessage()).replaceAll("\\s+", " ").trim();
            plugin.getLogger().warning("menu.yml illisible, cartes précédentes gardées : " + reason);
            return;
        }
        List<Card> read = new ArrayList<>();
        int number = 0;
        for (Map<?, ?> raw : yaml.getMapList("companions")) {
            number++;
            String key = text(raw.get("key"));
            if (key.isEmpty()) {
                plugin.getLogger().warning("menu.yml : carte n°" + number + " sans key, ignorée.");
                continue;
            }
            String right = text(raw.get("right-click"));
            String permission = text(raw.get("permission"));
            read.add(new Card(key, right.isEmpty() ? key : right, text(raw.get("name")), text(raw.get("icon")),
                permission.isEmpty() ? "pet." + key.toLowerCase(Locale.ROOT) : permission));
        }
        cards = List.copyOf(read);
        owned.clear();
        plugin.getLogger().info(read.size() + " carte(s) de compagnon dans menu.yml.");
    }

    /** Cartes que le joueur possède (permission), dans l'ordre de menu.yml. */
    @NotNull
    public List<Card> owned(@NotNull Player player) {
        long now = System.nanoTime();
        Owned cached = owned.get(player.getUniqueId());
        if (cached != null && now - cached.until() < 0) {
            return cached.cards();
        }
        List<Card> list = new ArrayList<>();
        for (Card card : cards) {
            if (player.hasPermission(card.permission())) {
                list.add(card);
            }
        }
        List<Card> result = List.copyOf(list);
        owned.put(player.getUniqueId(), new Owned(now + OWNED_CACHE_NANOS, result));
        return result;
    }

    public void forget(@NotNull UUID player) {
        owned.remove(player);
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
