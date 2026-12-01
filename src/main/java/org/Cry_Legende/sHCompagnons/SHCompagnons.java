package org.Cry_Legende.sHCompagnons;

import com.github.retrooper.packetevents.PacketEvents;
import org.Cry_Legende.sHCompagnons.commands.CompagnonCommand;
import org.Cry_Legende.sHCompagnons.config.ConfigManager;
import org.Cry_Legende.sHCompagnons.config.MenuCards;
import org.Cry_Legende.sHCompagnons.database.DatabaseManager;
import org.Cry_Legende.sHCompagnons.database.MySQLManager;
import org.Cry_Legende.sHCompagnons.database.SQLiteManager;
import org.Cry_Legende.sHCompagnons.listeners.PassengerHook;
import org.Cry_Legende.sHCompagnons.listeners.PlayerListener;
import org.Cry_Legende.sHCompagnons.network.RemotePlayers;
import org.Cry_Legende.sHCompagnons.network.ShNetworkPlayers;
import org.Cry_Legende.sHCompagnons.pet.PetManager;
import org.Cry_Legende.sHCompagnons.placeholder.PAPIHook;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.logging.Level;

public class SHCompagnons extends JavaPlugin {

    private static SHCompagnons instance;
    private ConfigManager configManager;
    // Cartes de menu.yml (menu « Mes compagnons »)
    private MenuCards menuCards;
    private DatabaseManager databaseManager;
    private PetManager petManager;
    private PassengerHook passengerHook;
    // Joueurs des autres serveurs du réseau ; null sans SHNetwork
    private RemotePlayers remotePlayers;

    @Override
    public void onEnable() {
        instance = this;
        PluginManager pm = getServer().getPluginManager();
        declarePermissions(pm);

        configManager = new ConfigManager(this);
        configManager.loadConfig();
        menuCards = new MenuCards(this);
        menuCards.load();

        if (!setupDatabase()) {
            getLogger().severe("Base de données indisponible, SHCompagnons se désactive.");
            pm.disablePlugin(this);
            return;
        }

        petManager = new PetManager(this);
        passengerHook = new PassengerHook(petManager);
        PacketEvents.getAPI().getEventManager().registerListener(passengerHook);

        enableNetwork();

        CompagnonCommand compagnonCommand = new CompagnonCommand(this);
        getCommand("shcompagnons").setExecutor(compagnonCommand);
        getCommand("shcompagnons").setTabCompleter(compagnonCommand);
        pm.registerEvents(new PlayerListener(this), this);

        if (pm.getPlugin("PlaceholderAPI") != null && !new PAPIHook(this).register()) {
            getLogger().warning("PlaceholderAPI présent, mais l'enregistrement des placeholders a échoué.");
        }

        // Rechargement à chaud : les joueurs déjà en ligne retrouvent leur compagnon
        for (Player player : Bukkit.getOnlinePlayers()) {
            petManager.loadPetForPlayer(player);
        }
        getLogger().info("SHCompagnons " + getPluginMeta().getVersion() + " prêt (" + configManager.getStorageType() + ").");
    }

    @Override
    public void onDisable() {
        if (passengerHook != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(passengerHook);
        }
        if (petManager != null) {
            petManager.shutdown();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        instance = null;
    }

    /**
     * Les permissions de plugin.yml que le serveur ne connaît pas encore : un chargement à chaud (PlugMan) ne les
     * déclare pas, et une permission inconnue est refusée à qui n'est pas op. Rien à faire au démarrage du serveur.
     */
    private void declarePermissions(PluginManager pm) {
        int added = 0;
        for (org.bukkit.permissions.Permission permission : getPluginMeta().getPermissions()) {
            if (pm.getPermission(permission.getName()) == null) {
                pm.addPermission(permission);
                added++;
            }
        }
        if (added > 0) {
            getLogger().info(added + " permission(s) déclarée(s) au serveur, absentes après un chargement à chaud.");
        }
    }

    /**
     * Passe en mode réseau si SHNetwork est installé et 'reseau.actif' est vrai : /shcompagnons set et /shcompagnons unset atteignent
     * un joueur connecté sur un autre serveur. Le compagnon est déjà en base commune et relu à chaque connexion.
     * La classe qui touche à SHNetwork n'est résolue qu'ici : sans lui, rien n'est chargé.
     */
    private void enableNetwork() {
        if (!configManager.getConfig().getBoolean("reseau.actif", true)) return;
        if (!getServer().getPluginManager().isPluginEnabled("SHNetwork")) return;
        try {
            remotePlayers = ShNetworkPlayers.open();
            getLogger().info("SHNetwork détecté : /shcompagnons set et /shcompagnons unset atteignent les joueurs de tout le réseau.");
        } catch (RuntimeException | LinkageError e) {
            remotePlayers = null;
            getLogger().log(Level.SEVERE, "SHNetwork présent mais inutilisable, commandes locales à ce serveur : " + e);
        }
    }

    /**
     * Copie dans plugins/SHCompagnons/models/ les modèles fournis dans le jar (dossier models/) qui n'y sont pas
     * encore : la configuration par défaut les utilise. Un fichier déjà présent n'est jamais remplacé.
     */
    public void saveBundledModels() {
        try (java.util.jar.JarFile jar = new java.util.jar.JarFile(getFile())) {
            for (java.util.Enumeration<java.util.jar.JarEntry> entries = jar.entries(); entries.hasMoreElements(); ) {
                String name = entries.nextElement().getName();
                if (name.startsWith("models/") && name.endsWith(".txt") && !new File(getDataFolder(), name).exists()) {
                    saveResource(name, false);
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            getLogger().log(Level.WARNING, "Modèles fournis non copiés : " + e.getMessage());
        }
    }

    private boolean setupDatabase() {
        String storageType = getConfigManager().getStorageType();
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().severe("Impossible de créer le dossier du plugin !");
            return false;
        }
        if (storageType.equals("MYSQL")) {
            this.databaseManager = new MySQLManager(this);
        } else {
            if (!storageType.equals("SQLITE")) {
                getLogger().warning("Type de stockage inconnu '" + storageType + "', SQLITE utilisé.");
            }
            this.databaseManager = new SQLiteManager(this, new File(getDataFolder(), "shcompagnons.db").getAbsolutePath());
        }
        try {
            this.databaseManager.init();
            return true;
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Erreur à l'initialisation de la base de données (" + storageType + ")", e);
            return false;
        }
    }

    @NotNull
    public static SHCompagnons getInstance() {
        return instance;
    }

    @NotNull
    public MenuCards getMenuCards() {
        return menuCards;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    @NotNull
    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    @NotNull
    public PetManager getPetManager() {
        return petManager;
    }

    /** Joueurs des autres serveurs du réseau, ou null sans SHNetwork. */
    public RemotePlayers getRemotePlayers() {
        return remotePlayers;
    }
}
