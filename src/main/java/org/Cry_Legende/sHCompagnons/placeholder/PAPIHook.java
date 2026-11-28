package org.Cry_Legende.sHCompagnons.placeholder;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.Cry_Legende.sHCompagnons.SHCompagnons;
import org.Cry_Legende.sHCompagnons.config.MenuCards;
import org.Cry_Legende.sHCompagnons.config.PetType;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class PAPIHook extends PlaceholderExpansion {

    private final SHCompagnons plugin;

    public PAPIHook(@NotNull SHCompagnons plugin) {
        this.plugin = plugin;
    }

    @Override
    @NotNull
    public String getIdentifier() {
        return "shcompagnons"; // Sera utilisé comme %shcompagnons_...%
    }

    @Override
    @NotNull
    public String getAuthor() {
        return String.join(", ", plugin.getDescription().getAuthors());
    }

    @Override
    @NotNull
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    @Nullable
    public String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        if (offlinePlayer == null) return null; // Joueur non trouvé

        Player player = offlinePlayer.getPlayer(); // Peut être null si le joueur est hors ligne

        if (params.equalsIgnoreCase("current_pet_displayname")) {
            if (player == null) return ""; // Ou une valeur par défaut pour les joueurs hors ligne
            return plugin.getPetManager().getPlayerPetDisplayName(player);
        }
        if (params.equalsIgnoreCase("current_pet_type")) {
            if (player == null) return "";
            String type = plugin.getPetManager().getPlayerPetTypeKey(player);
            return type != null ? type : "";
        }
        if (params.startsWith("owned_")) {
            return player == null ? "" : owned(player, params.substring(6));
        }

        return null; // Placeholder inconnu
    }

    /**
     * Cartes de menu.yml que le joueur possède, dans l'ordre du fichier : owned_amount, puis pour la n-ième (à partir
     * de 1) owned_n (compagnon du clic), owned_n_right (compagnon du clic droit), owned_n_variant (true quand les deux
     * diffèrent), owned_n_name et owned_n_icon (nom et icône de la carte), owned_n_left_name et owned_n_right_name
     * (noms des deux compagnons), owned_n_equipped (true quand l'un des deux est le compagnon du joueur). Après la
     * dernière carte : texte vide, false pour variant et equipped.
     */
    @Nullable
    private String owned(@NotNull Player player, @NotNull String request) {
        List<MenuCards.Card> cards = plugin.getMenuCards().owned(player);
        if (request.equals("amount")) {
            return String.valueOf(cards.size());
        }
        int separator = request.indexOf('_');
        String field = separator < 0 ? "" : request.substring(separator + 1);
        int index;
        try {
            index = Integer.parseInt(separator < 0 ? request : request.substring(0, separator)) - 1;
        } catch (NumberFormatException e) {
            return null;
        }
        if (index < 0 || index >= cards.size()) {
            return field.equals("variant") || field.equals("equipped") ? "false" : "";
        }
        MenuCards.Card card = cards.get(index);
        return switch (field) {
            case "" -> card.key();
            case "right" -> card.rightKey();
            case "variant" -> String.valueOf(card.hasVariant());
            case "name" -> card.name();
            case "icon" -> card.icon();
            case "left_name" -> displayName(card.key());
            case "right_name" -> displayName(card.rightKey());
            case "equipped" -> {
                String current = plugin.getPetManager().getPlayerPetTypeKey(player);
                yield String.valueOf(current != null
                    && (current.equalsIgnoreCase(card.key()) || current.equalsIgnoreCase(card.rightKey())));
            }
            default -> null;
        };
    }

    @NotNull
    private String displayName(@NotNull String key) {
        PetType type = plugin.getConfigManager().getPetType(key);
        return type != null ? type.displayName() : key;
    }
}