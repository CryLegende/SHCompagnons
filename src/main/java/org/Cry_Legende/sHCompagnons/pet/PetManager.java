package org.Cry_Legende.sHCompagnons.pet;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.Cry_Legende.sHCompagnons.SHCompagnons;
import org.Cry_Legende.sHCompagnons.config.ConfigManager;
import org.Cry_Legende.sHCompagnons.config.PetType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Compagnons actifs des joueurs en ligne, aperçus en cours et tick unique qui les fait vivre. Le compagnon choisi est
 * en base (table player_pets) ; ce qui est en mémoire n'est que son affichage.
 *
 * Un aperçu est une couche à part : un compagnon que seul le joueur voit, porté par lui ou par une entité de son
 * monde, pendant quelques secondes. Il ne touche ni à la base ni au compagnon actif, que les autres voient toujours
 * et que les placeholders et les menus continuent de donner ; le joueur, lui, ne voit plus le sien jusqu'à la fin.
 */
public class PetManager {

    /**
     * Aperçu d'un joueur : compagnon montré (null : aucun, pour « current » sans compagnon équipé), entité qui le
     * porte, monde où il a commencé, tick de fin, et s'il suit le compagnon équipé du joueur (« current »).
     */
    private record Preview(Player owner, @Nullable Pet pet, Entity host, World world, int endTick, boolean current) {
    }

    private final SHCompagnons plugin;
    private final Map<UUID, Pet> activePets = new ConcurrentHashMap<>();
    // Numéro d'entité du propriétaire -> compagnon, pour l'écouteur des passagers
    private final Map<Integer, Pet> byOwnerEntity = new ConcurrentHashMap<>();
    // Aperçus en cours, par joueur (le seul qui voit le sien) ; lu par l'écouteur de paquets et les événements de suivi
    private final Map<UUID, Preview> previews = new ConcurrentHashMap<>();
    private final BukkitTask task;
    private volatile int tick;

    public PetManager(@NotNull SHCompagnons plugin) {
        this.plugin = plugin;
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    private void tickAll() {
        int now = ++tick;
        for (Pet pet : activePets.values()) {
            Player owner = pet.owner();
            if (!owner.isOnline()) {
                removeActivePet(owner.getUniqueId());
                continue;
            }
            // Le joueur change de numéro d'entité en réapparaissant
            int entityId = owner.getEntityId();
            if (entityId != pet.hostEntityId()) {
                byOwnerEntity.remove(pet.hostEntityId(), pet);
                byOwnerEntity.put(entityId, pet);
                pet.hostEntityId(entityId);
            }
            try {
                pet.tick(now);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Compagnon de " + owner.getName() + " retiré après une erreur", e);
                removeActivePet(owner.getUniqueId());
            }
        }
        if (!previews.isEmpty()) {
            tickPreviews(now);
        }
    }

    /**
     * Aperçus : fin à l'heure, ou dès que le porteur n'est plus là (retiré, mort, parti dans un autre monde) ou que le
     * joueur change de monde ; sinon un tick comme pour un compagnon porté.
     */
    private void tickPreviews(int now) {
        for (Preview preview : previews.values()) {
            Player owner = preview.owner();
            Entity host = preview.host();
            if (now >= preview.endTick() || !owner.isOnline() || !host.isValid() || host.getWorld() != preview.world()
                || owner.getWorld() != preview.world()) {
                endPreview(owner.getUniqueId(), preview, owner.isOnline());
                continue;
            }
            Pet pet = preview.pet();
            if (pet == null) {
                continue;
            }
            pet.hostEntityId(host.getEntityId());
            try {
                pet.tick(now);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Aperçu de " + owner.getName() + " arrêté après une erreur", e);
                endPreview(owner.getUniqueId(), preview, true);
            }
        }
    }

    /** Donne ce compagnon au joueur, l'enregistre en base et le prévient. Un aperçu en cours continue. */
    public void setPet(@NotNull Player player, @NotNull PetType type) {
        show(player, type);
        plugin.getDatabaseManager().setPlayerPetType(player.getUniqueId(), type.key())
            .thenRunAsync(() -> {
                if (player.isOnline()) {
                    plugin.getConfigManager().sendMessage(player, "pet_equipped", Map.of("{pet_display_name}", type.displayName()));
                }
            }, runnable -> Bukkit.getScheduler().runTask(plugin, runnable))
            .exceptionally(ex -> {
                plugin.getLogger().log(Level.SEVERE, "Erreur DB (setPet) pour " + player.getName(), ex);
                if (player.isOnline()) {
                    plugin.getConfigManager().sendMessage(player, "pet_save_error");
                }
                return null;
            });
    }

    /** Aperçu sur soi, sans rien enregistrer. */
    public void preview(@NotNull Player player, @NotNull PetType type, int seconds) {
        preview(player, type, false, seconds, player);
    }

    /**
     * Aperçu privé : le joueur est seul à voir ce compagnon (type null : aucun), porté par host (lui-même ou une
     * entité de son monde), pendant ce nombre de secondes. Son vrai compagnon disparaît de chez lui jusqu'à la fin et
     * reste montré aux autres ; rien n'est enregistré et le compagnon actif ne change pas. current : l'aperçu suit le
     * compagnon équipé du joueur s'il change entre-temps. Un aperçu déjà en cours pour ce joueur est remplacé.
     */
    public void preview(@NotNull Player player, @Nullable PetType type, boolean current, int seconds, @NotNull Entity host) {
        UUID id = player.getUniqueId();
        Pet real = activePets.get(id);
        if (real != null) {
            real.hideFromOwner();
        }
        Pet pet = type == null ? null : new Pet(player, type, plugin.getConfigManager().getSettings(), host, true);
        Preview previous = previews.put(id, new Preview(player, pet, host, host.getWorld(), tick + Math.max(1, seconds) * 20, current));
        if (previous != null && previous.pet() != null) {
            previous.pet().remove(true);
        }
        if (pet != null) {
            pet.start();
        }
    }

    /** Arrête l'aperçu du joueur ; false s'il n'en avait pas. */
    public boolean stopPreview(@NotNull Player player) {
        return endPreview(player.getUniqueId(), null, player.isOnline());
    }

    /**
     * Fin d'un aperçu (expected : seulement s'il est encore celui-là). Retiré de la table avant ses paquets : la
     * liste de passagers renvoyée au joueur ne le reprend pas. S'il reste en ligne, il retrouve son vrai compagnon.
     */
    private boolean endPreview(@NotNull UUID id, @Nullable Preview expected, boolean ownerStays) {
        Preview preview;
        if (expected == null) {
            preview = previews.remove(id);
        } else {
            preview = previews.remove(id, expected) ? expected : null;
        }
        if (preview == null) {
            return false;
        }
        if (preview.pet() != null) {
            preview.pet().remove(ownerStays);
        }
        Pet real = activePets.get(id);
        if (real != null && ownerStays) {
            real.showToOwnerAgain();
        }
        return true;
    }

    /** Un aperçu « current » suit le compagnon équipé du joueur : il change avec lui (null : plus de compagnon). */
    private void followCurrent(@NotNull Player player, @Nullable PetType type) {
        Preview preview = previews.get(player.getUniqueId());
        if (preview == null || !preview.current() || (preview.pet() == null ? type == null : preview.pet().type() == type)) {
            return;
        }
        Pet pet = type == null ? null : new Pet(player, type, plugin.getConfigManager().getSettings(), preview.host(), true);
        Preview next = new Preview(player, pet, preview.host(), preview.world(), preview.endTick(), true);
        if (!previews.replace(player.getUniqueId(), preview, next)) {
            return;
        }
        if (preview.pet() != null) {
            preview.pet().remove(true);
        }
        if (pet != null) {
            pet.start();
        }
    }

    /** Relit en base le compagnon du joueur et l'affiche (connexion, rechargement). */
    public void loadPetForPlayer(@NotNull Player player) {
        plugin.getDatabaseManager().getPlayerPetType(player.getUniqueId()).thenAcceptAsync(key -> {
            if (key == null || !player.isOnline()) {
                return;
            }
            PetType type = plugin.getConfigManager().getPetType(key);
            if (type == null && plugin.getConfigManager().isDeclared(key)) {
                plugin.getLogger().warning("Compagnon '" + key + "' de " + player.getName() + " indisponible (voir les avertissements du chargement) : gardé en base, non affiché.");
                return;
            }
            if (type == null) {
                plugin.getLogger().warning("Compagnon '" + key + "' de " + player.getName() + " absent de config.yml : retiré de la base.");
                plugin.getDatabaseManager().removePlayerPet(player.getUniqueId());
                return;
            }
            show(player, type);
        }, runnable -> Bukkit.getScheduler().runTask(plugin, runnable)).exceptionally(ex -> {
            plugin.getLogger().log(Level.SEVERE, "Erreur DB (loadPetForPlayer) pour " + player.getName(), ex);
            return null;
        });
    }

    private void show(@NotNull Player player, @NotNull PetType type) {
        removeActivePet(player.getUniqueId(), true);
        Pet pet = new Pet(player, type, plugin.getConfigManager().getSettings());
        if (previews.containsKey(player.getUniqueId())) {
            // Il regarde un aperçu : son compagnon ne lui revient qu'à la fin
            pet.hideFromOwner();
        }
        activePets.put(player.getUniqueId(), pet);
        byOwnerEntity.put(player.getEntityId(), pet);
        pet.start();
        followCurrent(player, type);
    }

    /** Joueur parti : compagnon retiré de la mémoire, gardé en base. */
    public void removeActivePet(@NotNull UUID playerUUID) {
        removeActivePet(playerUUID, false);
    }

    private void removeActivePet(@NotNull UUID playerUUID, boolean ownerStays) {
        Pet pet = activePets.remove(playerUUID);
        if (pet != null) {
            byOwnerEntity.remove(pet.hostEntityId(), pet);
            pet.remove(ownerStays);
        }
    }

    /** Retire le compagnon du joueur et de la base, et le prévient. */
    public void removePetAndClearDatabase(@NotNull Player player) {
        removeActivePet(player.getUniqueId(), true);
        followCurrent(player, null);
        plugin.getDatabaseManager().removePlayerPet(player.getUniqueId())
            .thenRunAsync(() -> {
                if (player.isOnline()) {
                    plugin.getConfigManager().sendMessage(player, "pet_removed");
                }
            }, runnable -> Bukkit.getScheduler().runTask(plugin, runnable))
            .exceptionally(ex -> {
                plugin.getLogger().log(Level.SEVERE, "Erreur DB (removePetAndClearDatabase) pour " + player.getName(), ex);
                if (player.isOnline()) {
                    plugin.getConfigManager().sendMessage(player, "pet_remove_db_error");
                }
                return null;
            });
    }

    /** Arrêt du plugin : plus de tick, tous les modèles retirés des clients. */
    public void shutdown() {
        task.cancel();
        for (UUID owner : new ArrayList<>(previews.keySet())) {
            endPreview(owner, null, true);
        }
        for (UUID owner : new ArrayList<>(activePets.keySet())) {
            removeActivePet(owner, true);
        }
    }

    /**
     * Après /shcompagnons reload : les aperçus s'arrêtent, chaque compagnon affiché est recréé avec sa nouvelle
     * configuration (ou retiré si son type n'existe plus), et les joueurs sans compagnon affiché sont relus en base.
     */
    public void reloadAll() {
        for (UUID owner : new ArrayList<>(previews.keySet())) {
            endPreview(owner, null, Bukkit.getPlayer(owner) != null);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            Pet pet = activePets.get(player.getUniqueId());
            if (pet == null) {
                loadPetForPlayer(player);
                continue;
            }
            PetType type = plugin.getConfigManager().getPetType(pet.type().key());
            if (type != null) {
                show(player, type);
            } else {
                // La ligne reste en base : elle est nettoyée à la prochaine connexion, jamais par un reload
                removeActivePet(player.getUniqueId(), true);
                plugin.getConfigManager().sendMessage(player, "pet_type_no_longer_available_on_reload");
            }
        }
    }

    // ---- événements (n'importe quel fil) ----

    public void onTrack(@NotNull Player viewer, @NotNull Player owner) {
        Pet pet = activePets.get(owner.getUniqueId());
        if (pet != null) {
            pet.track(viewer);
        }
    }

    public void onUntrack(@NotNull Player viewer, @NotNull Player owner) {
        Pet pet = activePets.get(owner.getUniqueId());
        if (pet != null) {
            pet.untrack(viewer);
        }
    }

    /** Le joueur commence à voir l'entité qui porte son aperçu : le modèle y monte au prochain tick. */
    public void onTrackHost(@NotNull Player viewer, @NotNull Entity entity) {
        Pet pet = previewOn(entity.getEntityId(), viewer.getUniqueId());
        if (pet != null) {
            pet.track(viewer);
        }
    }

    /** Le joueur ne voit plus l'entité qui porte son aperçu : le modèle disparaît de chez lui. */
    public void onUntrackHost(@NotNull Player viewer, @NotNull Entity entity) {
        Pet pet = previewOn(entity.getEntityId(), viewer.getUniqueId());
        if (pet != null) {
            pet.untrack(viewer);
        }
    }

    /**
     * Clic d'un joueur. S'il vise le compagnon qu'il voit comme le sien, celui-ci saute pour tous ceux qui le voient,
     * avec une particule ; le son et la phrase ne vont qu'au propriétaire.
     */
    public void onClick(@NotNull Player player) {
        Pet pet = ownPet(player.getUniqueId());
        if (pet == null || !plugin.getConfigManager().getSettings().click().enabled()) {
            return;
        }
        double[] at = pet.click();
        if (at != null) {
            playReaction(player, pet, at);
        }
    }

    /**
     * /shcompagnons react : le compagnon que le joueur voit comme le sien réagit comme à un clic, sans viser, avec le
     * même délai entre deux réactions. false s'il n'y en a pas ou qu'il ne peut pas réagir maintenant.
     */
    public boolean react(@NotNull Player player) {
        Pet pet = ownPet(player.getUniqueId());
        double[] at = pet == null ? null : pet.react();
        if (at == null) {
            return false;
        }
        playReaction(player, pet, at);
        return true;
    }

    /** Compagnon que le joueur voit comme le sien : celui de son aperçu s'il en regarde un (aucun si l'aperçu ne montre rien), sinon le sien. */
    @Nullable
    private Pet ownPet(@NotNull UUID player) {
        Preview preview = previews.isEmpty() ? null : previews.get(player);
        return preview != null ? preview.pet() : activePets.get(player);
    }

    /** Son et phrase pour le propriétaire, particule au-dessus du compagnon pour ceux qui le voient. */
    private void playReaction(@NotNull Player player, @NotNull Pet pet, double[] at) {
        ConfigManager.Click click = plugin.getConfigManager().getSettings().click();
        PetType type = pet.type();
        if (!type.clickSound().isEmpty() && click.volume() > 0) {
            player.playSound(new Location(player.getWorld(), at[0], at[1], at[2]), type.clickSound(), SoundCategory.NEUTRAL, click.volume(), type.clickPitch());
        }
        if (click.particle() != null) {
            double top = at[1] + type.radius() + click.hopHeight() + 0.15;
            for (Player viewer : pet.viewers()) {
                viewer.spawnParticle(click.particle(), at[0], top, at[2], 1);
            }
        }
        String phrase = plugin.getConfigManager().clickPhrase(type);
        if (phrase.isEmpty()) {
            return;
        }
        if (click.actionBar()) {
            player.sendActionBar(LegacyComponentSerializer.legacySection().deserialize(phrase));
        } else {
            player.sendMessage(phrase);
        }
    }

    /** Joueur déconnecté : son aperçu et son compagnon partent, et il ne voit plus ceux des autres. */
    public void onQuit(@NotNull Player player) {
        endPreview(player.getUniqueId(), null, false);
        removeActivePet(player.getUniqueId());
        for (Pet pet : activePets.values()) {
            pet.forget(player.getUniqueId());
        }
    }

    @Nullable
    public Pet getActivePet(@NotNull UUID playerUUID) {
        return activePets.get(playerUUID);
    }

    /** Compagnon de l'aperçu que le joueur porte lui-même, ou null. */
    @Nullable
    public Pet selfPreview(@NotNull UUID player) {
        Preview preview = previews.isEmpty() ? null : previews.get(player);
        return preview != null && preview.pet() != null && preview.host().getUniqueId().equals(player) ? preview.pet() : null;
    }

    @Nullable
    public Pet byOwnerEntityId(int entityId) {
        return byOwnerEntity.get(entityId);
    }

    /** Aperçu que ce joueur regarde, porté par l'entité de ce numéro, ou null. Lu par l'écouteur de paquets. */
    @Nullable
    public Pet previewOn(int hostEntityId, @NotNull UUID viewer) {
        if (previews.isEmpty()) {
            return null;
        }
        Preview preview = previews.get(viewer);
        Pet pet = preview == null ? null : preview.pet();
        return pet != null && pet.hostEntityId() == hostEntityId ? pet : null;
    }

    public boolean hasAttachedPets() {
        return !byOwnerEntity.isEmpty();
    }

    public boolean hasPreviews() {
        return !previews.isEmpty();
    }

    /** Nom du compagnon équipé (jamais celui d'un aperçu). */
    @NotNull
    public String getPlayerPetDisplayName(@NotNull Player player) {
        Pet pet = getActivePet(player.getUniqueId());
        return pet != null ? pet.type().displayName() : "";
    }

    /** Clé du compagnon équipé (jamais celle d'un aperçu). */
    @Nullable
    public String getPlayerPetTypeKey(@NotNull Player player) {
        Pet pet = getActivePet(player.getUniqueId());
        return pet != null ? pet.type().key() : null;
    }
}
