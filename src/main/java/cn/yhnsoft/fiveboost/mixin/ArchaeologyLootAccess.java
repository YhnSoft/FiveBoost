package cn.yhnsoft.fiveboost.mixin;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

public interface ArchaeologyLootAccess {
    @Mixin(LootTable.class)
    interface Table {
        @Accessor("pools")
        List<LootPool> fiveboost$getPools();
    }

    @Mixin(LootPool.class)
    interface Pool {
        @Accessor("entries")
        LootPoolEntryContainer[] fiveboost$getEntries();
    }

    @Mixin(LootItem.class)
    interface ItemEntry {
        @Accessor("item")
        Item fiveboost$getItem();
    }

    @Mixin(LootPoolSingletonContainer.class)
    interface WeightedEntry {
        @Accessor("weight")
        int fiveboost$getWeight();
    }
}
