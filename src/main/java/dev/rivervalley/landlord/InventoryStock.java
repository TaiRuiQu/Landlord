package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.Stock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;

import java.util.HashMap;
import java.util.Map;

/** Do not flatten custom components into ordinary commodities. Empty slots and exact item types only. */
public final class InventoryStock extends Stock {
    private final Container container;
    private static final Map<String,Integer> CAPS=new HashMap<>();

    public InventoryStock(Container container) {
        super(container instanceof Inventory bag ? bag.getNonEquipmentItems().size() : container.getContainerSize(),
                InventoryStock::capacity);
        this.container=container;
        for (int i=0;i<slots();i++) {
            ItemStack stack=container.getItem(i);
            if (stack.isEmpty()) continue;
            String id=stack.getComponentsPatch().isEmpty() ? key(stack.getItem()) : OPAQUE;
            if (!id.equals(OPAQUE) && id.contains(":") && !id.startsWith("landlord:")) id=OPAQUE;
            load(i,id,stack.getCount());
        }
    }

    public static String key(Item item) {
        Identifier id=BuiltInRegistries.ITEM.getKey(item);
        return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
    }

    public static Item item(String id) {
        Identifier key=Identifier.tryParse(id);
        if (key==null || !BuiltInRegistries.ITEM.containsKey(key)) return Items.AIR;
        return BuiltInRegistries.ITEM.getValue(key);
    }

    public static int capacity(String id) {
        return CAPS.computeIfAbsent(id,k -> {
            Item item=item(k);
            return item==Items.AIR ? 0 : item.getDefaultInstance().getMaxStackSize();
        });
    }

    @Override protected void write(int slot,String id,int count) {
        if (count>0 && (id==null || id.equals(OPAQUE) || item(id)==Items.AIR))
            throw new IllegalStateException("Unsupported item " + id);
        super.write(slot,id,count);
        container.setItem(slot,count==0 ? ItemStack.EMPTY : new ItemStack(item(id),count));
        container.setChanged();
    }
}
