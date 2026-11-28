package org.Cry_Legende.sHCompagnons.listeners;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import org.Cry_Legende.sHCompagnons.pet.Pet;
import org.Cry_Legende.sHCompagnons.pet.PetManager;

import java.util.Arrays;
import java.util.UUID;

/**
 * Le client remplace toute la liste des passagers d'une entité à chaque paquet : quand le serveur renvoie celle
 * d'un joueur (un autre joueur s'assoit sur sa tête...), le compagnon y est rajouté, sinon il tomberait. Pareil pour
 * l'entité qui porte un aperçu, dans la liste envoyée au joueur qui le regarde (le serveur envoie celle d'un double
 * qui a des passagers dès que le joueur le voit). Le compagnon caché à son propriétaire pendant un aperçu n'est pas
 * rajouté chez lui. Priorité la plus basse : UnlimitedNametags lit ensuite la liste complète et la garde pour ses
 * propres renvois. Paquet rare : une ou deux recherches de table pour les autres.
 */
public final class PassengerHook extends PacketListenerAbstract {

    private final PetManager pets;

    public PassengerHook(PetManager pets) {
        super(PacketListenerPriority.LOWEST);
        this.pets = pets;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.SET_PASSENGERS || (!pets.hasAttachedPets() && !pets.hasPreviews())) {
            return;
        }
        User user = event.getUser();
        UUID viewer = user == null ? null : user.getUUID();
        if (viewer == null) {
            return;
        }
        WrapperPlayServerSetPassengers packet = new WrapperPlayServerSetPassengers(event);
        int vehicle = packet.getEntityId();
        // Compagnon du joueur qui porte cette liste, et aperçu que ce joueur regarde sur cette entité
        int own = root(pets.byOwnerEntityId(vehicle), viewer);
        int preview = root(pets.previewOn(vehicle, viewer), viewer);
        if (own < 0 && preview < 0) {
            return;
        }
        int[] passengers = packet.getPassengers();
        int[] updated = with(with(passengers, own), preview);
        if (updated != passengers) {
            packet.setPassengers(updated);
            event.markForReEncode(true);
        }
    }

    /** Première pièce d'un compagnon porté que ce joueur a chez lui, sinon -1. */
    private static int root(Pet pet, UUID viewer) {
        if (pet == null || pet.attachedRoot() < 0 || !pet.shownTo(viewer)) {
            return -1;
        }
        return pet.attachedRoot();
    }

    /** La liste avec cette pièce à la fin (la même liste si elle y est déjà ou s'il n'y a rien à ajouter). */
    private static int[] with(int[] passengers, int root) {
        if (root < 0) {
            return passengers;
        }
        for (int passenger : passengers) {
            if (passenger == root) {
                return passengers;
            }
        }
        int[] updated = Arrays.copyOf(passengers, passengers.length + 1);
        updated[passengers.length] = root;
        return updated;
    }
}
