package se7e;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.event.extent.EditSessionEvent;
import com.sk89q.worldedit.extent.AbstractDelegateExtent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.eventbus.Subscribe;
import com.sk89q.worldedit.world.block.BlockStateHolder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** WorldEdit (machado de madeira): staff edita tudo; VIP só altera blocos dentro da própria plot. */
final class WorldEditHook {
    static void register() { WorldEdit.getInstance().getEventBus().register(new WorldEditHook()); }

    @Subscribe
    public void onEdit(EditSessionEvent e) {
        if (e.getStage() != EditSession.Stage.BEFORE_CHANGE || e.getActor() == null || !e.getActor().isPlayer()) return;
        Player p = Bukkit.getPlayer(e.getActor().getUniqueId());
        if (p == null || Hub.builder(p)) return; // staff só edita fora da plot com o /construir ligado
        World w = Bukkit.getWorld(e.getWorld().getName());
        e.setExtent(new AbstractDelegateExtent(e.getExtent()) {
            @Override
            public <T extends BlockStateHolder<T>> boolean setBlock(BlockVector3 pos, T block) throws WorldEditException {
                // ponytail: confere a plot bloco a bloco; ok para seleções do tamanho de uma plot
                if (w == null || !w.getName().equals(Plots.WORLD) || !Plots.canUse(p, new Location(w, pos.x(), pos.y(), pos.z()))) return false;
                return super.setBlock(pos, block);
            }
        });
    }
}
